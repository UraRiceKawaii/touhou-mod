package com.touhoumod.skill.tenshi;

import com.touhoumod.effect.Launches;
import com.touhoumod.effect.MotionGuard;
import com.touhoumod.effect.ForcedMoves;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.network.LandingPreviewPayload;
import com.touhoumod.respawn.SpawnZones;
import com.touhoumod.skill.DashManager;
import com.touhoumod.skill.LedgeAim;
import com.touhoumod.skill.Skill;
import com.touhoumod.skill.SkillContext;
import com.touhoumod.skill.SkillTargets;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.team.Relations;
import java.util.List;
import java.util.Set;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 요석 (텐시 스킬 2, 충전): 바라보는 수평 방향의 바닥에서 돌기둥({@link KeystonePillars})이 솟는다.
 *
 * <ul>
 *   <li>자리: 충전한 만큼 떨어진 곳. 벽이나 방패 너머도 된다. 바닥이 여러 층이면 텐시와 높이가 가장 비슷한 바닥, 기둥 자리에 단차가 있으면
 *       높은 쪽. 세울 바닥이 없거나 상대 부활 구역, 개인전 경계 밖이면 발동하지 않고 쿨타임도 없다.</li>
 *   <li>솟는 자리의 적은 데미지를 받고 떠오른다 ({@link Launches}). 아군과 본인은 데미지 없이 기둥 위로 올라간다.</li>
 * </ul>
 */
public final class KeystoneSkill implements Skill {
	/**
	 * @param minRange      충전하지 않았을 때 거리 (블록)
	 * @param maxRange      최대로 충전했을 때 거리
	 * @param diameter      기둥 지름
	 * @param height        기둥 높이
	 * @param launchHeight  맞은 적이 떠오르는 높이
	 * @param standSeconds  기둥이 서 있는 시간 (초)
	 */
	public record Stats(double minRange, double maxRange, double diameter, double height, double launchHeight,
			double standSeconds) {
	}

	private static final Vec3 UP = new Vec3(0.0, 1.0, 0.0);
	/** 아래층의 머리가 바닥에 닿는 것까지 맞지 않게 판정을 띄우는 높이. */
	private static final double FLOOR_GAP = 0.05;
	/** 바닥으로 치는 데 필요한 머리 위 공간 (블록). */
	private static final double HEADROOM = 1.8;
	/** 기둥 자리의 단차로 보는 최대 높이. 이보다 높으면 벽으로 본다. */
	private static final double MAX_STEP = 1.0;
	private static final int EDGE_SAMPLES = 8;

	private final Stats stats;
	private final SoundLayers sound;
	private final SoundLayers crumble;

	/** @param sound 솟을 때, crumble 부서질 때의 소리 */
	public KeystoneSkill(Stats stats, SoundLayers sound, SoundLayers crumble) {
		this.stats = stats;
		this.sound = sound;
		this.crumble = crumble;
	}

	// ===================== 자리 =====================

	/** 지금 충전 정도로 떼면 기둥이 솟을 바닥 (없으면 null). */
	public Vec3 spot(ServerPlayer player, double charge) {
		double range = stats.minRange() + (stats.maxRange() - stats.minRange()) * Math.clamp(charge, 0.0, 1.0);
		Vec3 at = player.position().add(Vec3.directionFromRotation(0.0f, player.getYRot()).scale(range));
		ServerLevel level = player.level();
		double floor = LedgeAim.nearestFloor(level, at.x, at.z, player.getY(), HEADROOM);
		if (Double.isNaN(floor)) {
			return null;
		}
		double step = floor;
		for (int i = 0; i < EDGE_SAMPLES; i++) {
			double angle = Math.PI * 2.0 * i / EDGE_SAMPLES;
			double r = stats.diameter() / 2.0 * 0.95;
			double top = LedgeAim.nearestFloor(level, at.x + Math.cos(angle) * r, at.z + Math.sin(angle) * r, floor,
					HEADROOM);
			if (!Double.isNaN(top) && top <= floor + MAX_STEP + 1.0E-3) {
				step = Math.max(step, top);
			}
		}
		Vec3 base = new Vec3(at.x, step, at.z);
		return SpawnZones.blocks(player, KeystonePillars.Pillar.at(base, stats.diameter(), stats.height()).box())
				? null : base;
	}

	@Override
	public void preview(SkillContext context) {
		Vec3 base = spot(context.player(), context.charge());
		send(context.player(), base == null ? LandingPreviewPayload.hide()
				: new LandingPreviewPayload(base, stats.diameter() / 2.0));
	}

	@Override
	public void endPreview(ServerPlayer player) {
		send(player, LandingPreviewPayload.hide());
	}

	private static void send(ServerPlayer player, LandingPreviewPayload payload) {
		if (ServerPlayNetworking.canSend(player, payload.type())) {
			ServerPlayNetworking.send(player, payload);
		}
	}

	// ===================== 발동 =====================

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		Vec3 base = spot(player, context.charge());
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
				e -> e.isAlive() && !e.isSpectator() && (e == player || Relations.isAlly(e, player)))) {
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
