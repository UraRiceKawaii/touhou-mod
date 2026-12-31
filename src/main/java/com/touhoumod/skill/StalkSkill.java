package com.touhoumod.skill;

import com.touhoumod.effect.Dazes;
import com.touhoumod.effect.Invisibility;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.event.EnemyHits;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.network.SlashFxPayload;
import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.SlashVisual;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.skill.fx.UltimateFx;
import com.touhoumod.util.Ticks;
import com.touhoumod.zone.ZoneCapture;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 숨어 다가가 기습 (유지형 스킬, 유지 중 이동 가능 {@link SkillTiming#movable()}, 코이시 "당신의 뒤에 있어요").
 *
 * <ul>
 *   <li>누르고 있는 동안 이동 속도 증가 ({@link ModEffects#STALKING}, 시야각도 넓어진다). 투명화 전까지 발밑에 옅은 파티클.</li>
 *   <li>{@code invisibleSeconds}초 이상 계속 유지하면 투명화 ({@link Invisibility}). 그 순간 짧은 소리가 본인에게만 들린다.</li>
 *   <li>우클릭을 떼면: 투명화 상태였을 때만 기습. 주변 {@code ambushRadius}블록 안의 가장 가까운 상대 한 명에게
 *       스킬 데미지를 주고 {@code dazeSeconds}초 기절시킨다 (범위 안에 상대가 없으면 아무 일도 없음).
 *       이동 속도 증가와 투명화는 풀린다.</li>
 *   <li>유지 중 상대에게 맞거나(데미지), CC나 속박에 걸리거나, 다른 칸으로 바꾸거나, 죽거나, 점령 시도를 시작하면 바로 끊긴다:
 *       이동 속도 증가와 투명화가 풀리고 기습은 없다. (데미지, 속박으로 끊기는 것은 이 스킬만의 규칙)</li>
 * </ul>
 */
public final class StalkSkill implements Skill {
	/**
	 * 이펙트 설정.
	 *
	 * @param footParticle   유지 중(투명화 전) 발밑 파티클 (density = 한 번에 뿌리는 개수)
	 * @param footInterval   발밑 파티클 간격 (틱)
	 * @param footSpread     발밑 파티클이 퍼지는 범위 (블록)
	 * @param vanishSound    투명화되는 순간 소리 (본인에게만)
	 * @param slash          기습할 때 대상 앞에 번쩍이는 베기 (클라이언트가 그림)
	 * @param slashParticles 기습할 때 대상에게 튀는 파티클 (density = 개수)
	 * @param slashSound     기습 소리 (주변 모두에게)
	 */
	public record Effects(ParticleFx footParticle, int footInterval, double footSpread, SoundLayers vanishSound,
			SlashVisual slash, List<ParticleFx> slashParticles, SoundLayers slashSound) {
	}

	/** 유지 중인 플레이어 → 시작한 스킬 정보 (기습 데미지 계산용). */
	private static final Map<UUID, SkillContext> ACTIVE = new HashMap<>();

	private final double invisibleSeconds;
	private final double ambushRadius;
	private final double dazeSeconds;
	private final Effects fx;

	/**
	 * @param invisibleSeconds 이만큼 계속 유지하면 투명화 (초)
	 * @param ambushRadius     기습 범위 (블록, 시전자 몸 가운데에서 대상 히트박스까지)
	 * @param dazeSeconds      기습에 맞은 대상의 기절 시간 (초)
	 */
	public StalkSkill(double invisibleSeconds, double ambushRadius, double dazeSeconds, Effects fx) {
		this.invisibleSeconds = invisibleSeconds;
		this.ambushRadius = ambushRadius;
		this.dazeSeconds = dazeSeconds;
		this.fx = fx;
		FxVisual.register(fx.slash());
	}

	public static void register() {
		// 이 스킬만: 유지 중 상대에게 맞으면 바로 끊긴다 (무적 시간에 무시된 공격 포함, 다른 유지형 스킬은 데미지로 안 끊김)
		EnemyHits.EVENT.register((victim, attacker, source) -> interrupt(victim));
	}

	/**
	 * 유지 중이면 끊는다 (상대에게 맞음, CC, 속박). 이동 속도 증가와 투명화가 풀리고 기습은 없다.
	 * 속박, CC는 {@code StatusEffectHooksMixin}이 효과가 걸리는 순간 부른다.
	 */
	public static void interrupt(ServerPlayer player) {
		if (ACTIVE.containsKey(player.getUUID())) {
			SkillCasts.interruptChannel(player);
		}
	}

	@Override
	public void describe(SkillDescription description) {
		description.text(invisibleSeconds, dazeSeconds);
		description.damage();
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		ACTIVE.put(player.getUUID(), context);
		ModEffects.applyUntilRemoved(player, ModEffects.STALKING);
		return true;
	}

	@Override
	public void channelTick(SkillContext context, int age) {
		ServerPlayer player = context.player();
		if (ZoneCapture.isAttempting(player)) {
			SkillCasts.interruptChannel(player); // 점령 시도를 시작하면 끊긴다 (투명화 풀림, 기습 없음)
			return;
		}
		if (!player.hasEffect(ModEffects.STALKING)) {
			ModEffects.applyUntilRemoved(player, ModEffects.STALKING); // 우유 등으로 지워져도 다시 건다
		}
		if (Invisibility.isInvisible(player)) {
			return;
		}
		if (age >= Ticks.fromSeconds(invisibleSeconds)) {
			Invisibility.apply(player);
			fx.vanishSound().playOnlyTo(player);
			return;
		}
		if (age % Math.max(1, fx.footInterval()) == 0 && !fx.footParticle().isNone()) {
			UltimateFx.particles(context.level(), fx.footParticle().particle(), false, player.getX(),
					player.getY() + 0.05, player.getZ(), (int) Math.round(fx.footParticle().density()),
					fx.footSpread(), 0.02, fx.footSpread(), 0.0);
		}
	}

	@Override
	public void channelEnd(ServerPlayer player, boolean released) {
		SkillContext context = ACTIVE.remove(player.getUUID());
		boolean wasInvisible = Invisibility.isInvisible(player);
		player.removeEffect(ModEffects.STALKING);
		Invisibility.release(player);
		if (released && wasInvisible && context != null && player.isAlive() && player.level() == context.level()) {
			ambush(context);
		}
	}

	/** 기습: 범위 안 가장 가까운 상대 한 명에게 데미지 + 기절. */
	private void ambush(SkillContext context) {
		ServerPlayer player = context.player();
		ServerLevel level = context.level();
		Vec3 body = player.position().add(0.0, player.getBbHeight() * 0.5, 0.0);
		List<LivingEntity> targets = SkillTargets.inSphere(level, player, body, ambushRadius);
		LivingEntity target = targets.stream()
				.min(Comparator.comparingDouble(e -> e.getBoundingBox().distanceToSqr(body)))
				.orElse(null);
		if (target == null) {
			return;
		}
		SkillTargets.hurt(context, target, context.skillDamage());
		Dazes.apply(target, dazeSeconds);

		Vec3 toTarget = target.position().subtract(player.position());
		Vec3 forward = new Vec3(toTarget.x, 0.0, toTarget.z);
		forward = forward.lengthSqr() < 1.0E-6 ? player.getLookAngle().multiply(1.0, 0.0, 1.0).normalize()
				: forward.normalize();
		Vec3 center = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0).subtract(forward.scale(0.3));
		ModNetworking.sendAround(level, center, new SlashFxPayload(player.getId(), fx.slash().id(), center, forward));
		for (ParticleFx particle : fx.slashParticles()) {
			if (!particle.isNone()) {
				UltimateFx.particles(level, particle.particle(), true, center.x, center.y, center.z,
						(int) Math.round(particle.density()), 0.3, 0.4, 0.3, 0.05);
			}
		}
		fx.slashSound().play(level, center);
	}
}
