package com.touhoumod.skill;

import com.touhoumod.effect.ModEffects;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.SoundLayers;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;

import java.util.List;

/**
 * 자기 자신에게 좋은 효과를 일정 시간 거는 스킬 (여러 캐릭터 공용). 효과는 버프창에 남은 시간과 함께 보인다.
 * 예: 엑시아 "차슈 애플 파이" ({@link ModEffects#CHASHU_APPLE_PIE}).
 */
public final class BuffSkill implements Skill {
	/**
	 * 이펙트.
	 *
	 * @param sound     쓰는 순간 소리
	 * @param particles 쓰는 순간 몸 주변 파티클 (density = 개수)
	 * @param spread    파티클이 퍼지는 범위 (블록)
	 */
	public record Effects(SoundLayers sound, List<ParticleFx> particles, double spread) {
	}

	private final Holder<MobEffect> effect;
	private final double seconds;
	private final double multiplier;
	private final Effects fx;

	/** @param multiplier 효과의 배율. 설명에 보여 줄 때만 쓴다 (실제 배율은 효과가 정하므로 같은 상수를 넘긴다) */
	public BuffSkill(Holder<MobEffect> effect, double seconds, double multiplier, Effects fx) {
		this.effect = effect;
		this.seconds = seconds;
		this.multiplier = multiplier;
		this.fx = fx;
	}

	@Override
	public void describe(SkillDescription description) {
		description.text(seconds, multiplier);
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		ServerLevel level = context.level();
		ModEffects.apply(player, effect, seconds);
		fx.sound().play(level, player.position());
		double height = player.getBbHeight();
		for (ParticleFx particle : fx.particles()) {
			if (!particle.isNone()) {
				level.sendParticles(particle.particle(), player.getX(), player.getY() + height * 0.5, player.getZ(),
						(int) Math.round(particle.density()), fx.spread(), height * 0.3, fx.spread(), 0.02);
			}
		}
		return true;
	}
}
