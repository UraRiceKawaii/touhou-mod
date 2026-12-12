package com.touhoumod.character.roster;

import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.skill.AreaDamageSkill;
import com.touhoumod.skill.DashSkill;
import com.touhoumod.skill.DashTargeting;
import com.touhoumod.skill.GuardSkill;
import com.touhoumod.skill.SkillStats;
import com.touhoumod.skill.SwordWaveSkill;
import com.touhoumod.skill.fx.BladeFx;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.SoundFx;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

/** 콘파쿠 요우무. */
public final class Youmu {
	private Youmu() {
	}

	// ===================== 이펙트 (파티클, 효과음은 여기서 바꾼다) =====================

	/** 누관검: 돌진 시작 소리, 지나간 자리 잔상 */
	static final DashSkill.Effects ROUKANKEN_DASH_FX = new DashSkill.Effects(
			SoundFx.of(SoundEvents.TRIDENT_RIPTIDE_1, 0.8f, 1.6f),
			ParticleFx.of(ParticleTypes.CLOUD, 4.0));

	/** 누관검: 도착 후 반경 원형 베기 */
	static final AreaDamageSkill.Effects ROUKANKEN_SLASH_FX = new AreaDamageSkill.Effects(
			AreaDamageSkill.Shape.RING,
			List.of(ParticleFx.of(ParticleTypes.SWEEP_ATTACK, 0.8), ParticleFx.of(ParticleTypes.CRIT, 6.0)),
			SoundFx.of(SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 1.0f),
			SoundFx.NONE);

	/**
	 * 백루검: 사용 시 금속음, 몸을 감싸며 도는 빛 점 방어막 (막을 때 소리는 ModEffects.GUARD_BLOCK_SOUND).
	 * Effects(시작 소리, 점 색 0xRRGGBB, 반경, 한 번에 그리는 점 수, 틱당 회전 각도)
	 * 방어막은 스킬 지속 시간과 같은 틱 수만 보이고 바로 사라진다.
	 */
	static final GuardSkill.Effects HAKUROUKEN_FX = new GuardSkill.Effects(
			SoundFx.of(SoundEvents.ANVIL_LAND, 0.5f, 2.0f), 0xBFEFFF, 1.3, 90, 0.12);

	/**
	 * 성불득탈참: 검기 모습, 속도선, 모이는 입자와 소리, 발사음, 타격음.
	 * 칼날 BladeFx.Settings(바닥 좌우 폭, 바닥 앞뒤 길이, 높이, 꼭대기가 뒤로 휘는 거리, 호 가운데 두께,
	 *                       바닥 두께가 사라지는 높이 비율, 중심 색, 바깥 끝 색, 점 수,
	 *                       중심 강조로 더 넣는 점 비율, 중심 강조 범위, 바깥으로 줄어드는 정도)
	 *   = 빛나는 초승달 칼날. 땅에서 솟아올라 위로 갈수록 뒤로 휘고 좁아진다. 볼록한 쪽이 진행 방향을 향한다.
	 *     바닥은 좌우 3 x 앞뒤 5로 입체적이고, 위로 갈수록 얇아져 날카로운 칼날로 이어진다.
	 *     단면 중심이 가장 촘촘하고 밝으며, 바깥으로 갈수록 밀도가 (1 - 거리)^2로 매끄럽게 줄어 바깥 끝은 듬성듬성하다.
	 *     중심 강조 점을 단면 안쪽 절반에만 조금 더 넣어 가운데가 살짝 더 밝다 (중심 밀도 약 1.7배, 바깥으로 매끄럽게 이어짐).
	 * 속도선 BladeFx.SpeedLines(줄 수, 길이, 점 간격, 남는 틱, 칼날 쪽 색, 꼬리 색)
	 * 파티클 양: 칼날 한 번에 1020개(비행 중 16틱마다 다시 그림) + 속도선 2틱마다 약 55개
	 *   → 비행 중 틱당 약 90개. 줄이려면 점 수나 속도선 줄 수를 낮춘다.
	 */
	static final SwordWaveSkill.Effects JOUBUTSU_FX = new SwordWaveSkill.Effects(
			new BladeFx(new BladeFx.Settings(3.0, 5.0, 10.0, 4.0, 1.5, 0.35, 0xFFFFFF, 0x9FB3C8, 750, 0.36, 0.5, 2.0)),
			new BladeFx.SpeedLines(5, 2.5, 0.25, 4, 0xFFFFFF, 0x8C9AAA),
			ParticleFx.of(ParticleTypes.END_ROD, 4.0),
			SoundFx.of(SoundEvents.WARDEN_SONIC_CHARGE, 1.0f, 1.6f),
			SoundFx.of(SoundEvents.WARDEN_SONIC_BOOM, 1.0f, 1.4f),
			SoundFx.of(SoundEvents.PLAYER_ATTACK_STRONG, 1.0f, 1.0f));

	// ===================== 캐릭터 정의 =====================

	/** 성불득탈참 쿨타임(초). 테스트용 0. 궁극기 게이지가 생기면 이 부분을 교체한다. */
	static final double JOUBUTSU_COOLDOWN_SECONDS = 0.0;

	// 수치 순서: SkillStats(평타 배율, 스킬 배율, 고정 데미지, 쿨타임 초)
	public static CharacterDefinition create() {
		return CharacterDefinition.builder("youmu")
				.maxHealth(20)
				.attack(1)
				.speedMultiplier(1.0)

				// 누관검: 최대 5블록 돌진(속도 배율 5.0, 대상 앞에서 멈춤) → 도착 지점 반경 2블록 구 판정
				.skill("youmu_roukanken", new SkillStats(4.0, 2.0, 4.0, 5.0),
						new DashSkill(5.0, 5.0, DashTargeting.EntityMode.STOP_BEFORE, ROUKANKEN_DASH_FX)
								.then(new AreaDamageSkill(2.0, ROUKANKEN_SLASH_FX)))

				// 백루검: 1초 방어 자세 (고정됨 + 받는 데미지 최대 1 + 스킬 봉인)
				.skill("youmu_hakurouken", new SkillStats(0.0, 0.0, 0.0, 10.0),
						new GuardSkill(1.0, HAKUROUKEN_FX))

				// 성불득탈참: 1초 시전 → 폭 6, 두께 6, 높이 10 검기(뒤쪽 끝이 요우무 1블록 앞)를 초당 10블록으로 40블록 발사
				.skill("youmu_joubutsu", new SkillStats(0.0, 5.0, 10.0, JOUBUTSU_COOLDOWN_SECONDS),
						new SwordWaveSkill(new SwordWaveSkill.Shape(1.0, 1.0, 6.0, 6.0, 10.0, 10.0, 40.0), JOUBUTSU_FX))
				.build();
	}
}
