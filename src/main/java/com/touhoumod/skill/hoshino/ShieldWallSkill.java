package com.touhoumod.skill.hoshino;

import com.touhoumod.effect.ModEffects;
import com.touhoumod.effect.MotionGuard;
import com.touhoumod.effect.StatusDisplay;
import com.touhoumod.network.FxCancelPayload;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.network.ShieldWallPayload;
import com.touhoumod.respawn.DeathCleanup;
import com.touhoumod.skill.Skill;
import com.touhoumod.skill.SkillContext;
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
 *   <li>방패는 세운 순간의 위치와 방향 그대로 있다 (시야를 돌려도 돌아가지 않음).</li>
 *   <li>세운 동안 이동, 점프, 좌클릭, 태세 변화, 점령 시도 불가 ({@link ModEffects#SHIELD_WALL}). 샷건은 쏠 수 있다.</li>
 *   <li>세운 동안 슈퍼아머 ({@link ModEffects#SUPER_ARMOR}): 데미지는 받지만 CC와 강제 이동에 면역.</li>
 *   <li>시간이 지나거나, 한 번 더 쓰거나, 죽거나, 캐릭터를 바꾸면 사라진다.</li>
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

	/** 순간이동 등으로 이만큼(블록) 넘게 자리를 벗어나면 방패를 거둔다. */
	private static final double MAX_DRIFT = 2.0;

	private record Wall(ShieldWallSkill skill, ServerPlayer owner, ServerLevel level, int life, Vec3 stand, int castId,
			int endTick, ProjectileShields.Shield shield) {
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
		Wall wall = new Wall(this, player, player.level(), MotionGuard.life(player), player.position(),
				ModNetworking.nextCastId(), player.level().getServer().getTickCount() + ticks,
				ProjectileShields.add(player, plane));
		ACTIVE.put(player.getUUID(), wall);
		ModEffects.apply(player, ModEffects.SUPER_ARMOR, stats.seconds()); // 버프창에 남은 시간이 보인다
		ModEffects.applyUntilRemoved(player, ModEffects.SHIELD_WALL);
		ModNetworking.sendAround(wall.level, plane.bottom(), payload(wall, ticks));
		fx.raise().play(wall.level, plane.bottom());
	}

	private static ShieldWallPayload payload(Wall wall, int ticks) {
		return new ShieldWallPayload(wall.castId, wall.owner.getId(), wall.shield.plane(), Math.max(1, ticks));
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
					|| owner.position().distanceToSqr(wall.stand) > MAX_DRIFT * MAX_DRIFT) {
				cancel(owner);
			}
		}
	}
}
