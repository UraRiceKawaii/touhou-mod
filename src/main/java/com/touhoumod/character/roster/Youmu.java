package com.touhoumod.character.roster;

import com.touhoumod.TouhouMod;
import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.Origin;
import com.touhoumod.skill.AreaDamageSkill;
import com.touhoumod.skill.CastFx;
import com.touhoumod.skill.DashSkill;
import com.touhoumod.skill.DashTargeting;
import com.touhoumod.skill.GuardSkill;
import com.touhoumod.skill.SkillStats;
import com.touhoumod.skill.SkillTiming;
import com.touhoumod.skill.SwordWaveSkill;
import com.touhoumod.skill.fx.BladeShape;
import com.touhoumod.skill.fx.BladeVisual;
import com.touhoumod.skill.fx.Cutscene;
import com.touhoumod.skill.fx.Cutscene.Shot;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.skill.fx.SpeedLineFx;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

/** 콘파쿠 요우무. */
public final class Youmu {
	private Youmu() {
	}

	// ===================== 이펙트 (파티클, 효과음은 여기서 바꾼다) =====================

	/**
	 * 누관검: 돌진 시작 소리, 지나간 자리 잔상.
	 * 청량한 돌진음 = 짧게 바람 가르는 소리 두 겹 + 맑고 높은 금속(수정) 울림 한 겹. SoundFx.of(소리, 볼륨, 피치)
	 */
	static final DashSkill.Effects ROUKANKEN_DASH_FX = new DashSkill.Effects(
			SoundLayers.of(
					SoundFx.of(SoundEvents.WIND_CHARGE_THROW, 0.7f, 1.6f),    // 휙: 빠르게 바람을 가름
					SoundFx.of(SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 1.9f),  // 칼날이 공기를 가르는 높은 쉭
					SoundFx.of(SoundEvents.AMETHYST_BLOCK_CHIME, 0.7f, 1.7f)), // 맑고 높은 금속 울림 (살짝)
			ParticleFx.of(ParticleTypes.CLOUD, 4.0));

	/** 누관검: 도착 후 반경 원형 베기 */
	static final AreaDamageSkill.Effects ROUKANKEN_SLASH_FX = new AreaDamageSkill.Effects(
			AreaDamageSkill.Shape.RING,
			List.of(ParticleFx.of(ParticleTypes.SWEEP_ATTACK, 0.8), ParticleFx.of(ParticleTypes.CRIT, 6.0)),
			SoundFx.of(SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 1.0f),
			SoundFx.NONE);

	/**
	 * 백루검: 사용 시 금속음, 몸을 감싸며 도는 빛 점 방어막 (막을 때 소리는 HAKUROUKEN_BLOCK_SOUND).
	 * Effects(시작 소리, 점 색 0xRRGGBB, 반경, 한 번에 그리는 점 수, 틱당 회전 각도)
	 * 방어막은 스킬 지속 시간과 같은 틱 수만 보이고 바로 사라진다.
	 */
	static final GuardSkill.Effects HAKUROUKEN_FX = new GuardSkill.Effects(
			SoundFx.of(SoundEvents.ANVIL_LAND, 0.5f, 2.0f), 0xBFEFFF, 1.3, 90, 0.12);

	/**
	 * 백루검 가드 성공 반격: 앞쪽 반원을 따라 크게 베는 흰 궤적 (오른쪽에서 왼쪽으로) + 베는 소리.
	 * 베는 소리는 가드 성공음(높은 금속음)이 묻히지 않게 낮은 음 높이, 작은 볼륨으로 둔다.
	 * Counter(반지름, 궤적 색 0xRRGGBB, 베는 소리)
	 */
	static final GuardSkill.Counter HAKUROUKEN_COUNTER = new GuardSkill.Counter(3.0, 0xFFFFFF,
			SoundFx.of(SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 0.8f));

	/**
	 * 백루검 가드 성공음 ("챙!"): 상대 공격을 막을 때마다. 요우무에게는 거리와 상관없이 크고 또렷하게, 주변에도 들린다.
	 * 방어 시작 소리(모루)와 구분되게 모루 소리는 쓰지 않는다.
	 */
	static final SoundLayers HAKUROUKEN_BLOCK_SOUND = SoundLayers.of(
			SoundFx.of(SoundEvents.TRIDENT_HIT, 1.0f, 1.8f),        // 칼끼리 부딪히는 날카로운 금속 타격
			SoundFx.of(SoundEvents.BELL_BLOCK, 0.8f, 2.0f),         // 맑게 울리는 높은 금속 울림 ("챙~")
			SoundFx.of(SoundEvents.NOTE_BLOCK_BELL, 0.9f, 2.0f));   // 또렷한 고음 (반격 베기 소리 위로 들리게)

	/**
	 * 성불득탈참 칼날 모습 (클라이언트가 매 프레임 직접 그림, 파티클 아님).
	 * 빛나는 흰 초승달 칼날: 땅에서 솟아올라 위로 갈수록 뒤로 휘고 좁아지며 끝이 뾰족하다. 볼록한 쪽이 진행 방향을 향한다.
	 * 높이 15, 바닥은 좌우 6 x 앞뒤 5로 입체적이고, 위로 갈수록 얇아져 날카로운 칼날로 이어진다.
	 * 칼날 모양 BladeShape(바닥 좌우 폭, 바닥 앞뒤 길이, 높이, 꼭대기가 뒤로 휘는 거리, 호 가운데 두께, 바닥 두께가 사라지는 높이 비율)
	 * 몸통 Shell(단면 크기 비율, 불투명도, 색): 같은 모양을 크기만 줄인 껍질을 반투명하게 겹친다.
	 *   바깥 껍질은 옅고 안쪽일수록 진해서, 중심은 밝고 진하며 가장자리로 갈수록 부드럽게 흐려진다.
	 * 결 Fringe(색, 뿌리 불투명도, 길이(단면 반경 대비), 길이가 제각각인 정도 0~1, 뿌리 굵기, 한 바퀴 줄무늬 수, 높이 줄 수):
	 *   몸통 표면에서 바깥으로 삐죽삐죽 뻗는 가는 줄무늬. 끝으로 갈수록 투명해져 붓으로 그은 듯한 가장자리가 된다.
	 *   예시 그림처럼 먹색 결을 바깥에 길게, 흰 결을 안쪽에 짧게 둔다. 먹색 결을 빼려면 목록에서 지우면 된다.
	 * 번쩍임 Flash(틱, 칼날 덧빛 세기 0~1, 빛 덩어리 가운데 색, 바깥 빛 색, 빛 덩어리 반경, 높이(칼날 높이 대비)):
	 *   궁극기를 쓰는 순간 검기가 완성된 모습으로 한 번에 나타나며 짧게 번쩍인다. 솟아오르는 연출은 없다.
	 * BladeVisual(id, 시전자 화면 불투명도 비율, 칼날 모양, 결 목록(먼저 그릴 것부터), 껍질 목록, 번쩍임)
	 */
	static final BladeVisual JOUBUTSU_BLADE = new BladeVisual(TouhouMod.id("joubutsu_blade"), 0.35f,
			new BladeShape(6.0, 5.0, 15.0, 6.0, 1.5, 0.35),
			List.of(
					new BladeVisual.Fringe(0x0A0A12, 0.75f, 1.1, 0.75, 0.10, 56, 44),   // 먹색 결 (바깥, 길게)
					new BladeVisual.Fringe(0xFFFFFF, 0.55f, 0.45, 0.6, 0.08, 48, 44)),  // 흰 결 (안쪽, 짧게)
			List.of(
					new BladeVisual.Shell(1.00, 0.16f, 0xF2F6FF),
					new BladeVisual.Shell(0.80, 0.22f, 0xFFFFFF),
					new BladeVisual.Shell(0.60, 0.30f, 0xFFFFFF),
					new BladeVisual.Shell(0.40, 0.45f, 0xFFFFFF),
					new BladeVisual.Shell(0.22, 0.70f, 0xFFFFFF)),
			new BladeVisual.Flash(6, 0.8f, 0xFFFFFF, 0xCFE6FF, 2.5, 0.35));  // 0.3초 동안 번쩍임

	/**
	 * 성불득탈참 이펙트: 칼날 모습, 비행 중 속도선(파티클), 모이는 입자(없음), 나타날 때 소리, 발사음, 타격음.
	 * 속도선 SpeedLineFx(줄 수, 길이, 점 간격, 남는 틱, 칼날 쪽 색, 꼬리 색). 2틱마다 약 55개.
	 */
	static final SwordWaveSkill.Effects JOUBUTSU_FX = new SwordWaveSkill.Effects(
			JOUBUTSU_BLADE,
			new SpeedLineFx(5, 2.5, 0.25, 4, 0xFFFFFF, 0x8C9AAA),
			ParticleFx.NONE, // 모여드는 입자 없음 (검기가 한 번에 나타난다)
			SoundFx.of(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2f, 0.9f),
			SoundFx.of(SoundEvents.TRIDENT_RIPTIDE_3, 1.0f, 1.2f),
			SoundFx.of(SoundEvents.PLAYER_ATTACK_STRONG, 1.0f, 1.0f));

	/**
	 * 성불득탈참 카메라 연출 (시전자 화면에서만, 시전 1초 동안). 좌표는 요우무 기준 (오른쪽, 위, 앞), 시간은 초.
	 * Shot.at(시간, 카메라 오른쪽, 위, 앞, 바라볼 지점 오른쪽, 위, 앞, 시야각) / Shot.firstPerson(시간) = 1인칭
	 * Shake(시작 시간, 흔들리는 초, 세기(도)). 1.0초 = 발사 순간 (1인칭으로 돌아온 뒤 흔들림)
	 * 검기: 요우무 앞 약 4블록, 폭 6, 높이 15. 시전 순간 한 번에 나타나 1초 동안 머문다.
	 */
	static final Cutscene JOUBUTSU_CUTSCENE = new Cutscene(TouhouMod.id("youmu_joubutsu"),
			List.of(
					Shot.firstPerson(0.0),
					// 검기가 번쩍이며 나타나는 동안 바로 뒤쪽으로 빠르게 빠져, 요우무 등 너머로 검기 전체를 비춤
					Shot.at(0.25, 0.0, 2.8, -5.5, 0.0, 5.5, 5.0, 86.0),
					// 발사 직전까지 천천히 다가가며 살짝 줌인
					Shot.at(1.0, 0.0, 2.5, -4.2, 0.0, 5.5, 5.0, 76.0)),
			List.of(new Cutscene.Shake(1.0, 0.25, 1.5)));  // 발사 순간 짧은 흔들림

	// ===================== 캐릭터 정의 =====================

	/** 궁극기 게이지 최대치. 이만큼 차야 성불득탈참을 쓸 수 있다. */
	static final int ULTIMATE_GAUGE = 70;

	// 수치 순서: SkillStats(평타 배율, 스킬 배율, 고정 데미지)
	// 사용 방식: SkillTiming.normal() = 우클릭하면 바로 발동 / SkillTiming.charge(최대 충전 초) = 누르고 있다가 떼면 발동
	// .internalCooldown(초) = 내부 쿨타임 (다시 쓸 수 있을 때까지, 표시 없음. 충전 스킬은 동작이 끝난 뒤부터). 기본 0.8초
	public static CharacterDefinition create() {
		return CharacterDefinition.builder("youmu", Origin.TOUHOU)
				.maxHealth(20)
				.attack(6)
				.speedMultiplier(1.0)
				.attackSpeed(1.6) // 초당 꽉 찬 평타 횟수 (검과 같음)
				.ultimateGauge(ULTIMATE_GAUGE)

				// 누관검 (충전): 누르는 동안 충전, 떼면 돌진. 바로 떼면 1블록, 0.6초 충전하면 최대 7블록, 사이는 충전 시간에 비례
				// (그 뒤로도 계속 누를 수 있음). 충전 중 소리 없음 (빛 고리 이펙트만)
				// 속도 배율 10.0 (초당 약 43블록), 대상 앞에서 멈춤 → 도착 지점 반경 2블록 구 판정. 돌진이 끝난 뒤 내부 쿨타임 0.5초
				// 범위 데미지: 최대 충전이면 0 + 공격력 × 1.0, 충전 0이면 그 30%, 사이는 충전 시간에 비례
				// 지형 따라가기: 땅에서만 쓸 수 있고 항상 수평으로 돌진. 계단, 반 블록, 1블록 턱은 타고 올라가고 2블록 이상 벽 앞에서 멈춤.
				//   바닥이 1블록까지 낮아지면 따라 내려가고, 더 깊으면(성벽 끝 등) 수평으로 계속 간 뒤 돌진이 끝나면 떨어짐
				// 충전 중 요우무 화면에만 실제 도착 위치(턱 위로 올라간 위치)와 반경 2 범위가 도착 지점 바닥 높이에 보인다
				.skill("youmu_roukanken", new SkillStats(1.0, 1.0, 0.0), SkillTiming.charge(0.6).fx(CastFx.DEFAULT.silent()).internalCooldown(0.5).movement(),
						new DashSkill(7.0, 10.0, DashTargeting.EntityMode.STOP_BEFORE, ROUKANKEN_DASH_FX)
								.then(new AreaDamageSkill(2.0, ROUKANKEN_SLASH_FX).chargedDamage(0.3))
								.charged(1.0)
								.followTerrain())

				// 백루검 (일반): 0.5초 방어 자세 (고정됨 + 받는 데미지 최대 1 + 스킬 봉인), 방어가 끝나면 바로 움직일 수 있음 (1 이하 데미지는 그대로 받음)
				// 내부 쿨타임 (사용한 순간부터): 상대 공격을 막으면 0.8초, 아무것도 못 막으면 2초 (핫바에 표시, 막는 순간 사라짐)
				// 가드 성공 반격: 방어 자세 중 상대의 공격(평타, 스킬, 궁극기, 팀 없는 플레이어 포함)을 처음 막는 순간 한 번,
				//   바라보는(고정된) 방향 앞쪽 180도, 반지름 3블록 반원 (높이: 발밑부터 요우무 키만큼) 안의 상대에게 0 + 공격력 × 0.5.
				//   반격 뒤에도 방어 자세는 남은 시간 동안 유지
				.skill("youmu_hakurouken", new SkillStats(1.0, 0.5, 0.0), SkillTiming.normal().internalCooldown(2.0),
						new GuardSkill(0.5, HAKUROUKEN_FX).counter(HAKUROUKEN_COUNTER).blockSound(HAKUROUKEN_BLOCK_SOUND).successCooldown(0.8))

				// 성불득탈참 (궁극기, 게이지 사용): 1초 시전 → 폭 6, 두께 6, 높이 15 검기(뒤쪽 끝이 요우무 1블록 앞)를 초당 15블록으로 100블록 발사
				// 판정 높이 15 = 칼날 모습(JOUBUTSU_BLADE) 높이 15
				.ultimate("youmu_joubutsu", new SkillStats(1.0, 2.0, 5.0),
						new SwordWaveSkill(new SwordWaveSkill.Shape(1.0, 1.0, 6.0, 6.0, 15.0, 15.0, 100.0), JOUBUTSU_FX)
								.cutscene(JOUBUTSU_CUTSCENE))
				.build();
	}
}
