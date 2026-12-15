package com.touhoumod.character.roster;

import com.touhoumod.TouhouMod;
import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.skill.BeamSkill;
import com.touhoumod.skill.ProjectileSkill;
import com.touhoumod.skill.ProjectileSpec;
import com.touhoumod.skill.Projectiles;
import com.touhoumod.skill.SkillStats;
import com.touhoumod.skill.SkillTiming;
import com.touhoumod.skill.fx.BeamVisual;
import com.touhoumod.skill.fx.Cutscene;
import com.touhoumod.skill.fx.Cutscene.Shot;
import com.touhoumod.skill.fx.GlowOrb;
import com.touhoumod.skill.fx.MagicCircle;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.RuneRings;
import com.touhoumod.skill.fx.SoundFx;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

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
	 * 마스터 스파크 모습. 클라이언트가 매 프레임 직접 그리므로 파티클을 쓰지 않는다.
	 * 서버는 시전할 때 주변 플레이어에게 작은 패킷 하나만 보낸다.
	 *
	 * 빔: 테두리가 또렷한 굵은 원기둥. 대부분이 눈부신 흰색이고, 바깥 가장자리만 무지개 띠가 층층이 감싼다.
	 *   Layer(빔 반경 대비 층의 바깥 반경 0~1, 색[, 불투명도 0~1, 생략하면 1]). 안쪽부터 순서대로. 마지막 층은 1.0 (판정 테두리와 일치)
	 *   어느 방향에서 봐도 층끼리 섞이지 않고 또렷한 띠로 보인다. 띠 두께 = 층 반경 차이.
	 * 마법진: 크기가 다른 무지개색 원 다섯 겹, 각 원 안쪽을 따라 룬 무늬. 원마다 다른 방향, 다른 속도로 천천히 돈다.
	 *   MagicCircle.Ring(반경, 색, 초당 회전 각도(+ 시계 / - 반시계, 라디안), 룬 간격(블록))
	 *   MagicCircle(원 목록, 원 선 굵기, 룬 크기, 룬 선 굵기, 룬이 원 선에서 안쪽으로 들어간 거리,
	 *               원 하나가 나타나는 시간(초), 다음 원이 나타나는 간격(초))
	 * 룬 고리: 빔을 따라 같은 간격으로 빔을 감싸는 무지개색 고리 띠 (테두리 선 + 사다리 모양 룬 무늬).
	 *   발사 순간 시작점 쪽부터 차례로 튀어나오고, 서로 반대 방향으로 돌며, 빔이 가늘어질 때 같이 줄어든다.
	 *   RuneRings(개수, 첫 고리 거리, 간격, 빔 반경 대비 고리 반경, 띠 폭, 테두리 선 굵기, 룬 간격, 룬 선 굵기,
	 *             띠 바탕 불투명도, 초당 회전 각도, 튀어나오는 틱, 다음 고리까지 틱, 색 목록(시작점 쪽부터))
	 * 구체: 빔 시작점(마법진 중심)에서 하얗게 빛나는 구. 시전 중 점점 커지고 발사 순간 더 커진다.
	 *   GlowOrb(가운데 색, 테두리 빛 색, 충전 끝 반경, 발사 뒤 반경, 테두리 빛 바깥 반경 비율, 커지는 틱)
	 * 시전자(마리사) 화면에서는 빔, 룬 고리, 구체가 시야를 가리지 않게 반투명(불투명도 35%)으로,
	 *   다른 플레이어 화면에서는 선명하게 보인다. 마법진은 시전자 화면에서도 선명하다.
	 * BeamVisual(id, 시전자 화면 불투명도 비율, 빔 층 목록, 줄어들며 사라지는 시간(틱), 마법진, 룬 고리, 구체)
	 */
	static final BeamVisual MASTER_SPARK_VISUAL = new BeamVisual(TouhouMod.id("master_spark"), 0.35f,
			List.of(
					new BeamVisual.Layer(0.64, 0xFFFFFF),   // 중심 (눈부신 흰색, 꽉 채움)
					new BeamVisual.Layer(0.70, 0xFFEB3B),   // 노랑
					new BeamVisual.Layer(0.76, 0x4CFF5A),   // 초록
					new BeamVisual.Layer(0.82, 0x5AD8FF),   // 하늘
					new BeamVisual.Layer(0.88, 0x3A6BFF),   // 파랑
					new BeamVisual.Layer(0.94, 0xA64DFF),   // 보라
					new BeamVisual.Layer(1.00, 0xFFFFFF, 0.45f)),  // 반투명한 흰색 (바깥 테두리)
			15, // 0.75초 동안 줄어들며 사라짐
			new MagicCircle(
					List.of(
							new MagicCircle.Ring(4.00, 0xFF3A3A, 0.30, 1.8),   // 빨강
							new MagicCircle.Ring(3.35, 0xFFE83B, -0.45, 1.8),  // 노랑
							new MagicCircle.Ring(2.70, 0x4CFF5A, 0.60, 1.8),   // 초록
							new MagicCircle.Ring(2.05, 0x4FC8FF, -0.75, 1.8),  // 하늘
							new MagicCircle.Ring(1.40, 0xA64DFF, 0.90, 1.8)),  // 보라
					0.09, 0.16, 0.045, 0.3, 1.0, 0.3),
			new RuneRings(6, 4.0, 7.5, 1.3, 1.4, 0.09, 0.55, 0.08, 0.28f, 0.8, 5, 2,
					List.of(0xFF4A3A,    // 빨강 (시작점 쪽)
							0xFFD23A,    // 노랑
							0x5CFF4A,    // 초록
							0x3AE6FF,    // 하늘
							0x4A6BFF,    // 파랑
							0xB04AFF)),  // 보라 (먼 쪽)
			new GlowOrb(0xFFFFFF, 0xFFF4C0, 1.0, 3.2, 1.8, 4));

	static final BeamSkill.Effects MASTER_SPARK_FX = new BeamSkill.Effects(
			MASTER_SPARK_VISUAL,
			ParticleFx.of(ParticleTypes.END_ROD, 1.5),
			SoundFx.of(SoundEvents.BEACON_ACTIVATE, 1.5f, 1.2f),
			SoundFx.of(SoundEvents.GENERIC_EXPLODE, 2.0f, 1.4f));

	/**
	 * 마스터 스파크 카메라 연출 (시전자 화면에서만, 시전 3초 동안). 좌표는 마리사 기준 (오른쪽, 위, 앞), 시간은 초.
	 * Shot.at(시간, 카메라 오른쪽, 위, 앞, 바라볼 지점 오른쪽, 위, 앞, 시야각) / Shot.firstPerson(시간) = 1인칭
	 * Shake(시작 시간, 흔들리는 초, 세기(도)). 3.0초 = 발사 순간 (1인칭으로 돌아와 레이저가 뻗는 걸 보며 흔들림)
	 * 마법진: 마리사 눈 앞 3블록, 반경 4. 카메라는 마리사 뒤 위에서 오른쪽으로 반 바퀴 돌아 옆 앞쪽에서 멈춘다
	 * (중간 키프레임이 마리사를 중심으로 반경 약 7의 원 위에 있다).
	 */
	static final Cutscene MASTER_SPARK_CUTSCENE = new Cutscene(TouhouMod.id("marisa_master_spark"),
			List.of(
					Shot.firstPerson(0.0),
					// 뒤쪽 위로 빠져서 마리사와 마법진을 함께 비춤
					Shot.at(0.6, 1.5, 4.5, -6.5, 0.0, 1.8, 2.0, 75.0),
					// 천천히 오른쪽으로 돈다
					Shot.at(1.4, 5.2, 3.8, -4.6, 0.0, 1.8, 2.0, 74.0),
					Shot.at(2.2, 7.2, 3.0, 0.2, 0.0, 1.8, 2.0, 72.0),
					// 옆 앞쪽에서 마리사와 마법진을 함께 비춤
					Shot.at(3.0, 6.2, 2.3, 4.8, 0.0, 1.8, 2.0, 70.0)),
			List.of(new Cutscene.Shake(3.0, 0.7, 3.5)));  // 발사 순간 강한 흔들림

	// ===================== 캐릭터 정의 =====================

	/** 궁극기 게이지 최대치. 이만큼 차야 마스터 스파크를 쓸 수 있다. */
	static final int ULTIMATE_GAUGE = 100;

	// 수치 순서: SkillStats(평타 배율, 스킬 배율, 고정 데미지)
	// 발동 방식: SkillTiming.normal(선딜 초, 후딜 초) = 우클릭 한 번 / SkillTiming.charge(최대 충전 초, 후딜 초) = 누르고 있다가 떼면 발동
	public static CharacterDefinition create() {
		return CharacterDefinition.builder("marisa")
				.maxHealth(15)
				.attack(4)
				.speedMultiplier(0.9)
				.attackSpeed(1.6) // 초당 꽉 찬 평타 횟수 (검과 같음)
				.ultimateGauge(ULTIMATE_GAUGE)

				// 매직 미사일 (일반): 선딜 0.05초, 후딜 0.75초. 데미지 0 + 공격력 × 0.8
				// 바라보는 방향(위아래 포함)으로 초당 50블록, 사거리 50, 판정 1x1x1, 처음 맞은 대상 하나에게 데미지 후 사라짐
				.skill("marisa_magic_missile", new SkillStats(1.0, 0.8, 0.0), SkillTiming.normal(0.05, 0.75),
						new ProjectileSkill(new ProjectileSpec(50.0, 50.0, 1.0, 1.0, 1.0, true), MAGIC_MISSILE_FX))

				// 스킬 아이템 2: 미정. 여기에 .skill("marisa_...", new SkillStats(...), SkillTiming.normal(선딜, 후딜), 스킬) 한 줄을 넣으면
				// 핫바 2번 칸에 들어가고 마스터 스파크는 3번 칸으로 밀린다.
				// (아이템 모델 assets/touhoumod/items/<id>.json 과 lang 번역도 같이 추가)

				// 마스터 스파크 (궁극기, 게이지 사용): 3초 시전(고정됨 + 스킬 봉인, 눈 3블록 앞 마법진) → 지름 8 원기둥 빔
				// 판정: 눈 1블록 앞에서 시작해 길이 100 / 모습: 마법진에서 시작해 판정과 같은 지점에서 끝남
				// 빔 모습은 1.5초 보임 (0.75초 유지 후 0.75초 동안 줄어들며 사라짐)
				// Shape(시전 초, 판정 시작 거리, 마법진 거리, 지름, 판정 길이, 빔이 보이는 초)
				.ultimate("marisa_master_spark", new SkillStats(0.0, 3.0, 10.0),
						new BeamSkill(new BeamSkill.Shape(3.0, 1.0, 3.0, 8.0, 100.0, 1.5), MASTER_SPARK_FX)
								.cutscene(MASTER_SPARK_CUTSCENE))
				.build();
	}
}
