package com.touhoumod.skill.fx;

import net.minecraft.core.particles.ParticleOptions;

/**
 * 파티클 설정 (파티클 종류, 밀도). 스킬 이펙트 설정에서 이 값만 바꾸면 파티클이 바뀐다.
 * 바닐라 파티클 목록: net.minecraft.core.particles.ParticleTypes
 *
 * @param density 모양에 따라 의미가 다르다. 선, 원, 모서리: 1블록당 개수 / 구 표면: 1제곱블록당 개수
 */
public record ParticleFx(ParticleOptions particle, double density) {
	/** 파티클 없음. */
	public static final ParticleFx NONE = new ParticleFx(null, 0.0);

	public static ParticleFx of(ParticleOptions particle, double density) {
		return new ParticleFx(particle, density);
	}

	public boolean isNone() {
		return particle == null || density <= 0.0;
	}
}
