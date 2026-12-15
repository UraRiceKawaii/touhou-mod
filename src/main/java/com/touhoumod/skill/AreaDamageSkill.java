package com.touhoumod.skill;

import com.touhoumod.skill.fx.FxShapes;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.SoundFx;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 중심 기준 반경 안(구 모양)의 다른 생명체에게 스킬 데미지를 준다. 나 자신은 제외.
 * 대상의 히트박스 어느 부분이든 구 안에 들어오면 맞는다.
 * 단독으로 쓰면 내 몸 중심이 기준이고, {@link DashSkill#then(AreaDamageSkill)}로 쓰면 도착 지점이 기준이다.
 */
public class AreaDamageSkill implements Skill {
	/** 범위를 보여 주는 파티클 모양. 크기는 판정 반경과 같다. */
	public enum Shape {
		/** 구 표면 */
		SPHERE,
		/** 중심 높이의 수평 원 */
		RING
	}

	/** 범위 공격 이펙트 설정. particles는 여러 개를 겹쳐 그릴 수 있다. */
	public record Effects(Shape shape, List<ParticleFx> particles, SoundFx sound, SoundFx hitSound) {
		public static final Effects DEFAULT = new Effects(Shape.SPHERE,
				List.of(ParticleFx.of(ParticleTypes.ENCHANTED_HIT, 0.5)),
				SoundFx.of(SoundEvents.BREEZE_WIND_CHARGE_BURST, 1.0f, 1.0f),
				SoundFx.NONE);
	}

	private final double radius;

	private final Effects effects;

	public AreaDamageSkill(double radius) {
		this(radius, Effects.DEFAULT);
	}

	public AreaDamageSkill(double radius, Effects effects) {
		this.radius = radius;
		this.effects = effects;
	}

	/** 판정 반경 (블록). */
	public double radius() {
		return radius;
	}

	@Override
	public boolean use(SkillContext context) {
		strike(context, context.player().getBoundingBox().getCenter());
		return true;
	}

	/** center 기준으로 범위 공격을 한다. */
	public void strike(SkillContext context, Vec3 center) {
		ServerLevel level = context.level();
		float damage = context.skillDamage();

		for (LivingEntity target : SkillTargets.inSphere(level, context.player(), center, radius)) {
			if (SkillTargets.hurt(context, target, damage)) {
				effects.hitSound().play(level, target.position());
			}
		}

		for (ParticleFx fx : effects.particles()) {
			switch (effects.shape()) {
				case SPHERE -> FxShapes.sphere(level, fx, center, radius, 0.0);
				case RING -> FxShapes.ring(level, fx, center, radius);
			}
		}
		effects.sound().play(level, center);
	}
}
