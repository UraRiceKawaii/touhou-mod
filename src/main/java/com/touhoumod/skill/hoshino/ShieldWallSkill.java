package com.touhoumod.skill.hoshino;

import com.touhoumod.effect.ItemLocks;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.effect.MotionGuard;
import com.touhoumod.effect.StatusDisplay;
import com.touhoumod.network.FxCancelPayload;
import com.touhoumod.match.MatchEvents;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.network.ShieldWallPayload;
import com.touhoumod.respawn.DeathCleanup;
import com.touhoumod.skill.Skill;
import com.touhoumod.skill.SkillContext;
import com.touhoumod.skill.SkillDescription;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.skill.fx.UltimateFx;
import com.touhoumod.skill.shield.ProjectileShields;
import com.touhoumod.skill.shield.ShieldPlane;
import com.touhoumod.ultimate.UltimateGauge;
import com.touhoumod.util.Ticks;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 방어태세 강화 (호시노 방어모드 궁극기): 앞에 큰 방패를 세워 적의 투사체와 레이저를 막는다 ({@link ProjectileShields}).
 *
 * <ul>
 *   <li>땅 위에서, CC에 걸려 있지 않을 때만 쓸 수 있다 (속박 중에는 다른 궁극기처럼 쓸 수 있음). 못 쓰면 게이지는 그대로.</li>
 *   <li>몸, 시야, 방패의 방향은 세운 순간의 수평 방향으로 고정된다. 천천히 걸을 수 있고, 방패는 항상 앞에 붙어 함께 움직인다.</li>
 *   <li>세운 동안 달리기, 점프, 샷건, 좌클릭, 태세 변화, 아이템 바꾸기, 점령 시도 불가 ({@link ModEffects#SHIELD_WALL}).</li>
 *   <li>본인 화면은 뒤에서 내려다보는 3인칭이 된다 (클라이언트 {@code ShieldWallCamera}).</li>
 *   <li>세운 동안 슈퍼아머 ({@link ModEffects#SUPER_ARMOR}): 데미지는 받지만 CC와 강제 이동에 면역.</li>
 *   <li>시간이 지나거나, 한 번 더 쓰거나, 죽거나, 캐릭터를 바꾸거나, 게임이 끝나면 사라진다.</li>
 * </ul>
 */
public final class ShieldWallSkill implements Skill {
	/**
	 * @param seconds  최대 유지 시간 (초)
	 * @param distance 시전자 앞 거리 (블록)
	 * @param width    가로 (블록)
	 * @param height   세로 (블록)
	 */
	public record Stats(double seconds, double distance, double width, double height) {
	}

	/** @param raise 세우는 소리, lower 사라지는 소리 */
	public record Effects(SoundLayers raise, SoundLayers lower) {
	}

	/** 순간이동 등으로 한 틱에 이만큼(블록, 수평) 넘게 움직이면 방패를 거둔다. */
	private static final double MAX_STEP = 2.0;
	/** 고정한 방향에서 이만큼(도) 넘게 벗어나면 되돌린다. */
	private static final float ROTATION_TOLERANCE = 0.5f;
	/** 방패를 세운 동안 아이템 잠금 이유. */
	private static final String ITEM_LOCK = "shield_wall";

	private record Wall(ShieldWallSkill skill, ServerPlayer owner, ServerLevel level, int life, float yaw, float pitch,
			int castId, int endTick, ProjectileShields.Shield shield) {
		/** 지금 서 있는 자리에서 방패가 있을 곳. */
		Vec3 bottom() {
			return owner.position().add(shield.plane().forward().scale(skill.stats.distance()));
		}
	}

	private static final Map<UUID, Wall> ACTIVE = new HashMap<>();

	private final Stats stats;
	private final Effects fx;

	public ShieldWallSkill(Stats stats, Effects fx) {
		this.stats = stats;
		this.fx = fx;
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(ShieldWallSkill::tick);
		DeathCleanup.EVENT.register(entity -> {
			if (entity instanceof ServerPlayer player) {
				cancel(player);
			}
		});
		// 이미 세워진 방패를 새로 들어온 사람에게도 보여 준다
		ServerPlayerEvents.JOIN.register(player -> {
			int now = player.level().getServer().getTickCount();
			for (Wall wall : ACTIVE.values()) {
				if (wall.level == player.level() && ServerPlayNetworking.canSend(player, ShieldWallPayload.TYPE)) {
					ServerPlayNetworking.send(player, payload(wall, wall.endTick - now));
				}
			}
		});
		MatchEvents.ENDED.register((server, winner, forced) -> {
			for (Wall wall : List.copyOf(ACTIVE.values())) {
				cancel(wall.owner);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			ACTIVE.clear();
			ProjectileShields.clear();
		});
	}

	public static boolean isActive(ServerPlayer player) {
		return ACTIVE.containsKey(player.getUUID());
	}

	@Override
	public boolean isFollowUpUse(ServerPlayer player) {
		return isActive(player);
	}

	@Override
	public void describe(SkillDescription description) {
		description.text(stats.seconds());
	}

	@Override
	public boolean endInSpawnZone(ServerPlayer player) {
		boolean active = isActive(player);
		cancel(player);
		return active;
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		if (isActive(player)) {
			cancel(player);
			return true;
		}
		if (!player.onGround() || player.isPassenger() || StatusDisplay.hasCrowdControl(player)) {
			return false;
		}
		raise(player);
		UltimateGauge.consume(player);
		return true;
	}

	/** 지금 자리에 방패를 세운다 (조건과 게이지는 보지 않음. CC 사망 테스트도 쓴다). */
	public void raise(ServerPlayer player) {
		cancel(player);
		Vec3 forward = Vec3.directionFromRotation(0.0f, player.getYRot());
		ShieldPlane plane = new ShieldPlane(player.position().add(forward.scale(stats.distance())), forward,
				stats.width(), stats.height());
		int ticks = Ticks.fromSecondsAtLeastOne(stats.seconds());
		int castId = ModNetworking.nextCastId();
		Wall wall = new Wall(this, player, player.level(), MotionGuard.life(player), player.getYRot(), player.getXRot(),
				castId, player.level().getServer().getTickCount() + ticks, ProjectileShields.add(castId, player, plane));
		ACTIVE.put(player.getUUID(), wall);
		player.setSprinting(false);
		ItemLocks.set(player, ITEM_LOCK, true);
		ModEffects.apply(player, ModEffects.SUPER_ARMOR, stats.seconds()); // 버프창에 남은 시간이 보인다
		ModEffects.applyUntilRemoved(player, ModEffects.SHIELD_WALL);
		ModNetworking.sendAround(wall.level, plane.bottom(), payload(wall, ticks));
		fx.raise().play(wall.level, plane.bottom());
	}

	private static ShieldWallPayload payload(Wall wall, int ticks) {
		return new ShieldWallPayload(wall.castId, wall.owner.getId(), wall.shield.plane(),
				wall.skill.stats.distance(), Math.max(1, ticks));
	}

	/** 방패를 거두고 행동 제한과 슈퍼아머를 푼다. 세운 방패가 없으면 아무 일도 없다. */
	public static void cancel(ServerPlayer player) {
		Wall wall = ACTIVE.remove(player.getUUID());
		if (wall == null) {
			return;
		}
		ProjectileShields.remove(wall.shield);
		player.removeEffect(ModEffects.SHIELD_WALL);
		player.removeEffect(ModEffects.SUPER_ARMOR);
		ItemLocks.set(player, ITEM_LOCK, false);
		UltimateFx.run(() -> {
			ModNetworking.sendAround(wall.level, wall.shield.plane().bottom(), new FxCancelPayload(wall.castId));
			wall.skill.fx.lower().play(wall.level, wall.shield.plane().bottom());
		});
	}

	private static void tick(MinecraftServer server) {
		for (Wall wall : List.copyOf(ACTIVE.values())) {
			ServerPlayer owner = wall.owner;
			if (owner.isRemoved() || !MotionGuard.stillSameLife(owner, wall.life) || owner.level() != wall.level
					|| !owner.hasEffect(ModEffects.SHIELD_WALL) || server.getTickCount() >= wall.endTick
					|| wall.bottom().subtract(wall.shield.plane().bottom()).horizontalDistanceSqr() > MAX_STEP * MAX_STEP) {
				cancel(owner);
				continue;
			}
			// 방향은 클라이언트가 고정한다. 효과가 도착하기 전에 돌린 만큼만 여기서 되돌린다
			if (Math.abs(Mth.wrapDegrees(owner.getYRot() - wall.yaw)) > ROTATION_TOLERANCE
					|| Math.abs(owner.getXRot() - wall.pitch) > ROTATION_TOLERANCE) {
				owner.forceSetRotation(wall.yaw, false, wall.pitch, false);
			}
			wall.shield.moveTo(wall.bottom());
		}
	}
}
