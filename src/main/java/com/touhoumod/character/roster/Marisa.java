package com.touhoumod.character.roster;

import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.skill.BeamSkill;
import com.touhoumod.skill.ProjectileSkill;
import com.touhoumod.skill.ProjectileSpec;
import com.touhoumod.skill.Projectiles;
import com.touhoumod.skill.SkillStats;
import com.touhoumod.skill.fx.BeamFx;
import com.touhoumod.skill.fx.MagicCircleFx;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.SoundFx;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;

/** 키리사메 마리사. */
public final class Marisa {
	private Marisa() {
	}

	// ===================== 이펙트 (파티클, 효과음은 여기서 바꾼다) =====================

	/**
	 * 매직 미사일: 노란 별 모양 머리 + 지나간 자리에 잠깐 남는 꼬리 + 반짝이, 맞으면 작게 터진다.
	 * Effects(발사음, 머리 색, 머리 크기, 꼬리 색, 꼬리 점 수(1블록당), 꼬리 남는 틱, 반짝이 입자(1블록당 개수),
	 *         터지는 빛 점 색, 터지는 빛 점 수, 터지는 거리, 터질 때 입자(개수), 타격음)
	 * 파티클 양: 비행 중 틱당 약 13개 (머리 6 + 꼬리 약 6 + 반짝이 약 1), 맞을 때 약 18개.
	 */
	static final Projectiles.Effects MAGIC_MISSILE_FX = new Projectiles.Effects(
			SoundFx.of(SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.0f, 1.6f),
			0xFFF6A8, 0.22, 0xFFC21A, 2.4, 5,
			ParticleFx.of(ParticleTypes.WAX_ON, 0.4),
			0xFFE066, 12, 1.0,
			ParticleFx.of(ParticleTypes.FIREWORK, 6),
			SoundFx.of(SoundEvents.FIREWORK_ROCKET_BLAST, 1.0f, 1.4f));

	/**
	 * 마스터 스파크 마법진. Settings(바깥 반경, 점 간격, 테두리 색, 오각별 색, 가운데 원 색)
	 * 파티클 양: 3초 동안 모두 합쳐 약 550개 (틱당 약 9개, 새로 그려지는 부분만 보냄).
	 */
	static final MagicCircleFx MASTER_SPARK_CIRCLE = new MagicCircleFx(
			new MagicCircleFx.Settings(4.0, 0.2, 0xFFD54A, 0xFFF4B0, 0xFFE57A));

	/**
	 * 마스터 스파크 레이저. 흰 중심에 노란빛이 퍼지는 모습.
	 * Settings(중심 색, 바깥 끝 색, 기본 점 수, 중심 강조 비율, 중심 강조 범위, 바깥으로 줄어드는 정도,
	 *          중심축 빛 줄기 점 간격, 앞으로 흘러가는 거리)
	 * 파티클 양: 발사 순간 한 번 약 1950개 (기본 1100 + 중심 강조 600 + 중심축 250), 1초 뒤 모두 사라짐.
	 *   바깥쪽 양은 기본 점 수와 바깥으로 줄어드는 정도(클수록 바깥이 적음)로 조절한다.
	 */
	static final BeamFx MASTER_SPARK_BEAM = new BeamFx(
			new BeamFx.Settings(0xFFFFFF, 0xFFC928, 1100, 0.55, 0.4, 2.5, 0.2, 1.5));

	static final BeamSkill.Effects MASTER_SPARK_FX = new BeamSkill.Effects(
			MASTER_SPARK_CIRCLE,
			MASTER_SPARK_BEAM,
			ParticleFx.of(ParticleTypes.END_ROD, 1.5),
			SoundFx.of(SoundEvents.BEACON_ACTIVATE, 1.5f, 1.2f),
			SoundFx.of(SoundEvents.GENERIC_EXPLODE, 2.0f, 1.4f));

	// ===================== 캐릭터 정의 =====================

	/** 마스터 스파크 쿨타임(초). 테스트용 0. 궁극기 게이지가 생기면 이 부분을 교체한다. */
	static final double MASTER_SPARK_COOLDOWN_SECONDS = 0.0;

	// 수치 순서: SkillStats(평타 배율, 스킬 배율, 고정 데미지, 쿨타임 초)
	public static CharacterDefinition create() {
		return CharacterDefinition.builder("marisa")
				.maxHealth(15)
				.attack(4)
				.speedMultiplier(0.9)

				// 매직 미사일: 바라보는 방향(위아래 포함)으로 초당 50블록, 사거리 50, 판정 1x1x1, 처음 맞은 대상 하나에게 데미지 후 사라짐
				.skill("marisa_magic_missile", new SkillStats(1.0, 1.0, 0.0, 1.5),
						new ProjectileSkill(new ProjectileSpec(50.0, 50.0, 1.0, 1.0, 1.0, true), MAGIC_MISSILE_FX))

				// 스킬 아이템 2: 미정. 여기에 .skill("marisa_...", new SkillStats(...), 스킬) 한 줄을 넣으면
				// 핫바 2번 칸에 들어가고 마스터 스파크는 3번 칸으로 밀린다.
				// (아이템 모델 assets/touhoumod/items/<id>.json 과 lang 번역도 같이 추가)

				// 마스터 스파크: 3초 시전(고정됨 + 스킬 봉인, 마법진) → 눈 1블록 앞에서 지름 8, 길이 50 원기둥 레이저 (1초 보임)
				.skill("marisa_master_spark", new SkillStats(0.0, 3.0, 10.0, MASTER_SPARK_COOLDOWN_SECONDS),
						new BeamSkill(new BeamSkill.Shape(3.0, 1.0, 8.0, 50.0, 1.0), MASTER_SPARK_FX))
				.build();
	}
}
