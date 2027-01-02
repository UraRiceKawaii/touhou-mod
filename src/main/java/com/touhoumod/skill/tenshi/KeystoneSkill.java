package com.touhoumod.skill.tenshi;

import com.touhoumod.effect.HiddenBodies;
import com.touhoumod.effect.Launches;
import com.touhoumod.effect.MotionGuard;
import com.touhoumod.effect.ForcedMoves;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.network.KeystoneAimPayload;
import com.touhoumod.network.KeystoneReleasePayload;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.respawn.SpawnZones;
import com.touhoumod.skill.DashManager;
import com.touhoumod.skill.Floors;
import com.touhoumod.skill.Skill;
import com.touhoumod.skill.SkillContext;
import com.touhoumod.skill.SkillDescription;
import com.touhoumod.skill.SkillTargets;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.team.Relations;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 요석 (텐시 스킬 2, 충전): 바라보는 수평 방향의 바닥에서 돌기둥({@link KeystonePillars})이 솟는다.
 *
 * <ul>
 *   <li>자리: 충전한 만큼 떨어진 곳. 시전자에게 보인 위치 표시와 정확히 같은 자리에 솟는다. 벽이나 방패 너머도 된다. 바닥이 여러 층이면 텐시와 높이가 가장 비슷한 바닥, 기둥 자리에 단차가 있으면
 *       높은 쪽. 세울 바닥이 없거나 상대 부활 구역, 개인전 경계 밖이면 발동하지 않고 쿨타임도 없다.</li>
 *   <li>솟는 자리의 적은 데미지를 받고 떠오른다 ({@link Launches}). 아군과 본인은 데미지 없이 기둥 위로 올라간다.</li>
 * </ul>
 */
public final class KeystoneSkill implements Skill {
	/**
	 * @param chargeSeconds 최소 거리에서 최대 거리까지 나아가는 시간 (초) = 최대 충전 시간
	 * @param minRange      충전하지 않았을 때 거리 (블록)
	 * @param maxRange      최대로 충전했을 때 거리
	 * @param diameter      기둥 지름
	 * @param height        기둥 높이
	 * @param launchHeight  맞은 적이 떠오르는 높이
	 * @param standSeconds  기둥이 서 있는 시간 (초)
	 */
	public record Stats(double chargeSeconds, double minRange, double maxRange, double diameter, double height,
			double launchHeight, double standSeconds) {
	}

	private static final Vec3 UP = new Vec3(0.0, 1.0, 0.0);
	/** 아래층의 머리가 바닥에 닿는 것까지 맞지 않게 판정을 띄우는 높이. */
	private static final double FLOOR_GAP = 0.05;
	/** 바닥으로 치는 데 필요한 머리 위 공간 (블록). */
	private static final double HEADROOM = 1.8;
	/** 기둥 자리의 단차로 보는 최대 높이. 이보다 높으면 벽으로 본다. */
	private static final double MAX_STEP = 1.0;
	private static final int EDGE_SAMPLES = 8;
	/** 화면에 보인 거리가 서버의 충전 시간보다 앞설 수 있는 시간 (초). 서버가 잠깐 느려지거나 지연이 흔들려도 보인 자리에 솟게 한다. */
	private static final double CHARGE_SLACK_SECONDS = 0.5;
	/** 화면 속 시전자 위치(틱 사이를 이은 위치)가 서버 위치와 다를 수 있는 거리 (블록). 떨어지는 중에는 위아래로 더 벌어진다. */
	private static final double ORIGIN_SLACK = 1.0;
	private static final double ORIGIN_FALL_SLACK = 4.0;

	private final Stats stats;
	private final SoundLayers sound;
	private final SoundLayers crumble;

	/** @param sound 솟을 때, crumble 부서질 때의 소리 */
	public KeystoneSkill(Stats stats, SoundLayers sound, SoundLayers crumble) {
		this.stats = stats;
		this.sound = sound;
		this.crumble = crumble;
	}

	public Stats stats() {
		return stats;
	}

	@Override
	public void describe(SkillDescription description) {
		description.text(stats.chargeSeconds(), stats.minRange(), stats.maxRange());
		description.damage();
	}

	// ===================== 자리 =====================

	/** 충전을 시작한 뒤 seconds초가 지났을 때의 거리: 최소 거리에서 최대 거리까지 일정한 속도로 나아가고, 끝에서 멈춘다. */
	public double rangeAfter(double seconds) {
		return rangeAt(seconds / stats.chargeSeconds());
	}

	private double rangeAt(double charge) {
		return stats.minRange() + (stats.maxRange() - stats.minRange()) * Math.clamp(charge, 0.0, 1.0);
	}

	/**
	 * origin에서 yaw 쪽으로 range만큼 떨어진 곳에 기둥이 솟을 바닥 (없으면 null).
	 * 클라이언트의 위치 표시와 서버의 발동이 함께 쓴다: 같은 값을 넣으면 같은 자리가 나와야 한다.
	 */
	public Vec3 spot(Player player, Vec3 origin, float yaw, double range) {
		Vec3 at = origin.add(Vec3.directionFromRotation(0.0f, yaw).scale(range));
		Level level = player.level();
		double floor = Floors.nearestFloor(level, at.x, at.z, origin.y, HEADROOM);
		if (Double.isNaN(floor)) {
			return null;
		}
		double step = floor;
		for (int i = 0; i < EDGE_SAMPLES; i++) {
			double angle = Math.PI * 2.0 * i / EDGE_SAMPLES;
			double r = stats.diameter() / 2.0 * 0.95;
			double top = Floors.nearestFloor(level, at.x + Math.cos(angle) * r, at.z + Math.sin(angle) * r, floor,
					HEADROOM);
			if (!Double.isNaN(top) && top <= floor + MAX_STEP + 1.0E-3) {
				step = Math.max(step, top);
			}
		}
		Vec3 base = new Vec3(at.x, step, at.z);
		return SpawnZones.blocks(player, KeystonePillars.Pillar.at(base, stats.diameter(), stats.height()).box())
				? null : base;
	}

	// ===================== 위치 표시 =====================
	// 표시는 클라이언트(KeystoneAim)가 매 프레임 계산해 그린다. 서버는 시작과 끝만 알리고, 뗄 때 마지막으로 그린 조준을 받는다.

	/** 충전 한 번. release = 클라이언트가 떼면서 보낸 조준 (아직 없으면 null). */
	private static final class Aim {
		final int castId = ModNetworking.nextCastId();
		KeystoneReleasePayload release;
	}

	private static final Map<UUID, Aim> AIMS = new HashMap<>();

	public static void register() {
		ServerPlayNetworking.registerGlobalReceiver(KeystoneReleasePayload.TYPE, (payload, context) -> {
			Aim aim = AIMS.get(context.player().getUUID());
			if (aim != null && aim.castId == payload.castId()) {
				aim.release = payload;
			}
		});
		ServerPlayerEvents.LEAVE.register(player -> AIMS.remove(player.getUUID()));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> AIMS.clear());
	}

	@Override
	public void preview(SkillContext context) {
		if (context.charge() <= 0.0) { // 충전을 시작한 순간
			Aim aim = new Aim();
			AIMS.put(context.player().getUUID(), aim);
			send(context.player(), new KeystoneAimPayload(aim.castId));
		}
	}

	@Override
	public void endPreview(ServerPlayer player) {
		send(player, new KeystoneAimPayload(KeystoneAimPayload.HIDE));
	}

	private static void send(ServerPlayer player, KeystoneAimPayload payload) {
		if (ServerPlayNetworking.canSend(player, payload.type())) {
			ServerPlayNetworking.send(player, payload);
		}
	}

	/**
	 * 뗀 순간의 자리: 시전자 화면에 마지막으로 보인 조준 그대로. 충전한 시간보다 멀거나 시전자에게서 벗어난 값은 믿지 않는다.
	 * 받은 조준이 없으면 (표시가 나타나기도 전에 뗌) 서버의 충전 정도로 정한다.
	 */
	private Vec3 releasedSpot(ServerPlayer player, double charge) {
		Aim aim = AIMS.remove(player.getUUID());
		KeystoneReleasePayload shown = aim == null ? null : aim.release;
		if (shown == null || !Float.isFinite(shown.yaw()) || !Double.isFinite(shown.range())) {
			return spot(player, player.position(), player.getYRot(), rangeAt(charge));
		}
		Vec3 offset = shown.origin().subtract(player.position());
		boolean near = offset.horizontalDistance() <= ORIGIN_SLACK && Math.abs(offset.y) <= ORIGIN_FALL_SLACK;
		double farthest = rangeAt(charge + CHARGE_SLACK_SECONDS / stats.chargeSeconds());
		return spot(player, near ? shown.origin() : player.position(), shown.yaw(),
				Math.clamp(shown.range(), stats.minRange(), farthest));
	}

	// ===================== 발동 =====================

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		Vec3 base = releasedSpot(player, context.charge());
		if (base == null) {
			player.sendOverlayMessage(Component.translatable("message.touhoumod.keystone.no_floor"));
			return false;
		}
		ServerLevel level = context.level();
		List<LivingEntity> enemies = SkillTargets.inCylinder(level, player, base.add(0.0, FLOOR_GAP, 0.0), UP,
				stats.diameter() / 2.0, stats.height() - FLOOR_GAP);
		KeystonePillars.Pillar pillar = KeystonePillars.add(player, base, stats.diameter(), stats.height(),
				stats.standSeconds(), crumble);
		sound.play(level, base);
		// 밟고 있던 땅의 조각과 흙먼지. 갈라지는 땅과 튀는 돌은 클라이언트가 그린다
		BlockState ground = level.getBlockState(BlockPos.containing(base.x, base.y - 0.1, base.z));
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,
						ground.isAir() ? Blocks.STONE.defaultBlockState() : ground),
				base.x, base.y + 0.2, base.z, 60, stats.diameter() * 0.45, 0.2, stats.diameter() * 0.45, 0.15);
		level.sendParticles(KeystonePillars.DUST, base.x, base.y + 0.15, base.z, 24, stats.diameter() * 0.5, 0.1,
				stats.diameter() * 0.5, 0.0);

		for (LivingEntity ally : level.getEntitiesOfClass(LivingEntity.class, pillar.box(),
				e -> e.isAlive() && !e.isSpectator() && !HiddenBodies.hidden(e) && (e == player || Relations.isAlly(e, player)))) {
			lift(ally, pillar.box());
		}
		float damage = context.skillDamage();
		for (LivingEntity target : enemies) {
			if (SkillTargets.hurt(context, target, damage)) {
				Launches.apply(target, stats.launchHeight());
			}
		}
		return true;
	}

	/** 아군을 기둥 위로 올린다. 천장이 낮아 설 수 없거나 스스로 고정된 상태면 그대로 둔다 (기둥은 빠져나올 때까지 통과한다). */
	private static void lift(LivingEntity ally, AABB box) {
		Vec3 top = new Vec3(ally.getX(), box.maxY, ally.getZ());
		if (!MotionGuard.canCrowdControl(ally) || ally.hasEffect(ModEffects.ROOTED)
				|| ally.isPassenger() || !DashManager.fitsAt(ally, top)) {
			return;
		}
		ForcedMoves.interrupt(ally); // 위치를 바꾸는 효과: 하던 일이 끊긴다
		if (ally instanceof ServerPlayer player) {
			player.connection.teleport(new PositionMoveRotation(top, Vec3.ZERO, 0.0f, 0.0f), Relative.ROTATION);
		} else {
			ally.teleportTo(ally.level() instanceof ServerLevel level ? level : null, top.x, top.y, top.z, Set.of(),
					ally.getYRot(), ally.getXRot(), true);
		}
		ally.resetFallDistance();
		ally.needsSync = true;
	}
}
