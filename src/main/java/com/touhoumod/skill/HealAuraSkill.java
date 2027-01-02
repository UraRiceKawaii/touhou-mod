package com.touhoumod.skill;

import com.touhoumod.effect.HiddenBodies;
import com.touhoumod.team.Relations;
import com.touhoumod.contribution.Contributions;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.team.Teams;
import com.touhoumod.util.Ticks;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 광역 치유 (유지형 스킬, {@link SkillTiming#channel}): 누르고 있는 동안 시전자 주변 반경 안의 같은 팀 플레이어
 * (시전자 포함)의 체력을 일정 간격마다 회복한다. 최대 체력을 넘지 않는다.
 *
 * <ul>
 *   <li>체력을 직접 채우므로 자연 회복 차단(배고픔, 평화로움 회복 막기)에 막히지 않는다.</li>
 *   <li>회복받는 동안 "회복 중"({@link ModEffects#HEALING})이 걸린다. 범위를 벗어나거나 유지가 끝나면 바로 사라진다.</li>
 *   <li>실제로 찬 체력만큼 회복 기여도를 준다 ({@link Contributions#onHealed}, 자기 회복 포함).</li>
 * </ul>
 */
public final class HealAuraSkill implements Skill {
	/**
	 * 이펙트 설정.
	 *
	 * @param ring           범위 원 테두리 파티클
	 * @param ringDensity    원 테두리 1블록당 파티클 수
	 * @param ringInterval   원을 다시 그리는 간격 (틱)
	 * @param sparkle        회복받는 아군 몸의 반짝이 파티클
	 * @param sparkleCount   한 번에 뿌리는 반짝이 수
	 * @param sparkleInterval 반짝이 간격 (틱)
	 * @param startSound     유지 시작 소리
	 * @param loopSound      유지하는 동안 반복되는 잔잔한 소리
	 * @param loopInterval   반복 소리 간격 (틱)
	 */
	public record Effects(ParticleOptions ring, double ringDensity, int ringInterval, ParticleOptions sparkle,
			int sparkleCount, int sparkleInterval, SoundFx startSound, SoundFx loopSound, int loopInterval) {
	}

	/** "회복 중"을 한 번 걸 때의 지속 시간 (초). 매 틱 다시 걸어서 회복받는 동안 끊기지 않는다. */
	private static final double HEALING_MARK_SECONDS = 0.3;

	private final double radius;
	private final double healAmount;
	private final int healIntervalTicks;
	private final Effects fx;
	/** 시전자 → 지금 회복받는 플레이어 (범위를 벗어나면 "회복 중"을 바로 지운다). */
	private final Map<UUID, Set<UUID>> healing = new HashMap<>();

	/**
	 * @param radius        범위 반경 (블록, 시전자 발 위치에서 3차원 거리)
	 * @param healAmount    한 번에 회복하는 양 (체력 1 = 하트 반 칸)
	 * @param healInterval  회복 간격 (초). 유지를 시작하고 이 시간이 지난 순간 첫 회복, 그 뒤로 같은 간격마다
	 *                      (누르자마자 떼기를 반복해 회복만 챙기지 못하게, 시작 순간에는 회복하지 않는다)
	 */
	public HealAuraSkill(double radius, double healAmount, double healInterval, Effects fx) {
		this.radius = radius;
		this.healAmount = healAmount;
		this.healIntervalTicks = Ticks.fromSecondsAtLeastOne(healInterval);
		this.fx = fx;
	}

	@Override
	public void describe(SkillDescription description) {
		description.text((double) healIntervalTicks / Ticks.PER_SECOND, healAmount);
	}

	@Override
	public boolean use(SkillContext context) {
		fx.startSound().play(context.level(), context.player().position());
		return true;
	}

	@Override
	public void channelTick(SkillContext context, int age) {
		ServerPlayer caster = context.player();
		ServerLevel level = context.level();
		boolean pulse = age > 0 && age % healIntervalTicks == 0;
		Set<UUID> now = new HashSet<>();
		for (ServerPlayer target : level.players()) {
			if (!isAlly(caster, target) || !target.isAlive() || target.isSpectator() || HiddenBodies.hidden(target)
					|| target.position().distanceTo(caster.position()) > radius) {
				continue;
			}
			now.add(target.getUUID());
			if (pulse) {
				float before = target.getHealth();
				target.heal((float) healAmount);
				float healed = target.getHealth() - before;
				if (healed > 0f) {
					Contributions.onHealed(caster, target, healed);
				}
			}
			ModEffects.apply(target, ModEffects.HEALING, HEALING_MARK_SECONDS);
			if (age % fx.sparkleInterval() == 0) {
				level.sendParticles(fx.sparkle(), target.getX(), target.getY() + target.getBbHeight() * 0.6,
						target.getZ(), fx.sparkleCount(), 0.35, 0.5, 0.35, 0.0);
			}
		}
		// 범위를 벗어난 사람은 "회복 중"을 바로 지운다
		Set<UUID> before = healing.put(caster.getUUID(), now);
		if (before != null) {
			for (UUID id : before) {
				if (!now.contains(id) && level.getPlayerByUUID(id) instanceof ServerPlayer gone) {
					gone.removeEffect(ModEffects.HEALING);
				}
			}
		}

		if (age % fx.ringInterval() == 0) {
			drawRing(level, caster);
		}
		if (age > 0 && age % fx.loopInterval() == 0) {
			fx.loopSound().play(level, caster.position());
		}
	}

	@Override
	public void channelEnd(ServerPlayer player) {
		Set<UUID> targets = healing.remove(player.getUUID());
		if (targets == null) {
			return;
		}
		for (UUID id : targets) {
			if (player.level().getPlayerByUUID(id) instanceof ServerPlayer target) {
				target.removeEffect(ModEffects.HEALING);
			}
		}
	}

	/** 시전자 자신, 또는 같은 팀. */
	private static boolean isAlly(ServerPlayer caster, ServerPlayer target) {
		return target == caster || Relations.isAlly(caster, target);
	}

	/** 시전자 발밑 높이에 범위 원 테두리. */
	private void drawRing(ServerLevel level, ServerPlayer caster) {
		int points = Math.max(12, (int) Math.round(Math.PI * 2.0 * radius * fx.ringDensity()));
		double offset = level.getRandom().nextDouble() * Math.PI * 2.0;
		for (int i = 0; i < points; i++) {
			double angle = offset + Math.PI * 2.0 * i / points;
			level.sendParticles(fx.ring(), caster.getX() + Math.cos(angle) * radius, caster.getY() + 0.15,
					caster.getZ() + Math.sin(angle) * radius, 1, 0.0, 0.05, 0.0, 0.0);
		}
	}
}
