package com.touhoumod.character.roster;

import com.touhoumod.TouhouMod;
import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.skill.SkillStats;
import com.touhoumod.skill.SkillTiming;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.skill.gun.GunCrosshair;
import com.touhoumod.skill.gun.GunHold;
import com.touhoumod.skill.gun.GunSkill;
import com.touhoumod.skill.gun.GunSpec;
import com.touhoumod.skill.gun.GunVisual;
import com.touhoumod.skill.hoshino.BreakthroughSkill;
import com.touhoumod.skill.hoshino.HoshinoModes;
import com.touhoumod.skill.hoshino.ShieldWallSkill;
import com.touhoumod.skill.hoshino.StanceChangeSkill;
import com.touhoumod.skill.hoshino.StanceUltimateSkill;
import net.minecraft.sounds.SoundEvents;

/**
 * 타카나시 호시노. 방패를 든 방어모드와 권총을 든 공격모드를 오가며({@link HoshinoModes}) 샷건으로 싸운다.
 * 궁극기는 모드에 따라 방어태세 강화(방패) 또는 집중 돌파(도약)가 된다.
 */
public final class Hoshino {
	/** 캐릭터 id. */
	public static final String ID = "hoshino";

	private Hoshino() {
	}

	// ===================== 모드 =====================

	/** 이동속도 배율. */
	public static final double DEFENSE_MODE_SPEED = 0.8;
	public static final double ATTACK_MODE_SPEED = 1.2;
	/** 방어모드에서 정면 180도의 공격자에게 받는 데미지 감소 (0.4 = 40%). */
	public static final double DEFENSE_MODE_REDUCTION = 0.4;
	/** 방패 타격(방어모드에서 스킬 1을 들고 평타)의 기절 시간 (초)과 소리. */
	public static final double BASH_DAZE_SECONDS = 0.3;
	public static final SoundFx BASH_SOUND = SoundFx.of(SoundEvents.SHIELD_BLOCK, 1.0f, 0.7f);

	// ===================== 이펙트 (모습, 효과음은 여기서 바꾼다) =====================

	/** 샷건 (항목 설명은 {@link GunVisual}): 굵고 짧은 궤적, 큰 총구 화염, 묵직한 총성. */
	static final GunVisual SHOTGUN_FX = new GunVisual(TouhouMod.id("hoshino_shotgun"), 0.6f,
			0xFFD9A0, 0.06, 1.6, 0xFFB060, 0.7,
			SoundFx.of(SoundEvents.GENERIC_EXPLODE, 0.45f, 1.7f), 1,
			SoundFx.of(SoundEvents.CROSSBOW_LOADING_START, 0.9f, 0.7f),
			SoundFx.of(SoundEvents.CROSSBOW_LOADING_END, 0.9f, 0.8f));

	/** 보조권총. */
	static final GunVisual SIDEARM_FX = new GunVisual(TouhouMod.id("hoshino_sidearm"), 0.6f,
			0xFFE9C0, 0.04, 2.0, 0xFFC080, 0.35,
			SoundFx.of(SoundEvents.FIREWORK_ROCKET_BLAST, 0.5f, 1.5f), 1, SoundFx.NONE, SoundFx.NONE);

	/** 조준점: 엑시아의 평소 조준점과 같은 모습. 간격은 산탄이 사거리 끝에서 벌어지는 폭으로 계산된다. */
	public static final GunCrosshair CROSSHAIR = Exia.CROSSHAIR;

	static final SoundLayers STANCE_SOUND = SoundLayers.of(SoundFx.of(SoundEvents.ARMOR_EQUIP_IRON, 1.0f, 1.1f));

	static final ShieldWallSkill.Effects SHIELD_FX = new ShieldWallSkill.Effects(
			SoundLayers.of(SoundFx.of(SoundEvents.ANVIL_LAND, 0.5f, 0.7f),
					SoundFx.of(SoundEvents.BEACON_ACTIVATE, 0.9f, 1.5f)),
			SoundLayers.of(SoundFx.of(SoundEvents.BEACON_DEACTIVATE, 0.9f, 1.5f)));

	static final BreakthroughSkill.Effects BREAKTHROUGH_FX = new BreakthroughSkill.Effects(
			SoundLayers.of(SoundFx.of(SoundEvents.CROSSBOW_LOADING_START, 0.8f, 1.3f)),
			SoundLayers.of(SoundFx.of(SoundEvents.BEACON_ACTIVATE, 1.0f, 1.7f)),
			SoundLayers.of(SoundFx.of(SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.3f, 0.7f)),
			SoundLayers.of(SoundFx.of(SoundEvents.GENERIC_EXPLODE, 1.3f, 0.9f),
					SoundFx.of(SoundEvents.ANVIL_LAND, 0.6f, 0.6f)));

	// ===================== 총 =====================

	/** 산탄의 좌우 각도 (도). */
	private static final double[] PELLET_ANGLES = {-22.5, -7.5, 7.5, 22.5};
	private static final double SHOTGUN_RANGE = 3.0;

	/**
	 * 호루스의 눈 (샷건). GunSpec 설명은 준코 참고. 산탄은 각도가 정해져 있어 퍼짐 폭은 조준점 간격에만, 속도는 궤적 그림에만 쓰인다
	 * (판정은 쏘는 순간).
	 */
	public static final GunSkill EYE_OF_HORUS = new GunSkill(
			new GunSpec(0.8, SHOTGUN_RANGE, 60.0, 2.0 * SHOTGUN_RANGE * Math.tan(Math.toRadians(22.5)), 0.0, 0.5, 4, 1.5,
					5.0), SHOTGUN_FX)
			.hold(new GunHold(29.5f, 3.0f, false))
			.pellets(PELLET_ANGLES);

	/** 보조권총: 공격모드에서 왼손에 든다. 장전하지 않고, 공격모드로 바꿀 때 가득 찬다. */
	public static final GunSkill SIDEARM = new GunSkill(
			new GunSpec(0.6, 30.0, 50.0, 2.0, 2.0, 0.2, 17, 0.0, 0.0), SIDEARM_FX)
			.hold(new GunHold(29.0f, 2.5f, false))
			.offhand(HoshinoModes::isAttacking);
	public static final SkillStats SIDEARM_STATS = new SkillStats(0.0, 0.2, 0.0);

	// ===================== 궁극기 =====================

	/** 방어태세 강화: Stats(최대 시간(초), 앞 거리, 가로, 세로) */
	public static final ShieldWallSkill SHIELD_WALL = new ShieldWallSkill(
			new ShieldWallSkill.Stats(10.0, 1.0, 6.0, 3.0), SHIELD_FX);

	/**
	 * 집중 돌파: Stats(조준 시간(초), 사거리, 반지름, 판정 높이, 준비(초), 도약(초), 뛰어오르는 높이).
	 * 준비 1초 동안 재생할 컷신은 {@code .cutscene(...)}으로 붙인다 (마리사 마스터 스파크와 같은 방식).
	 */
	public static final BreakthroughSkill BREAKTHROUGH = new BreakthroughSkill(
			new BreakthroughSkill.Stats(5.0, 30.0, 3.0, 3.0, 1.0, 0.5, 4.0), BREAKTHROUGH_FX);

	// ===================== 캐릭터 정의 =====================

	/** 궁극기 게이지 최대치. */
	static final int ULTIMATE_GAUGE = 100;

	// 수치 순서: SkillStats(평타 배율, 스킬 배율, 고정 데미지). 평타 배율 0 = 들고 있을 때 좌클릭 불가
	public static CharacterDefinition create() {
		return CharacterDefinition.builder(ID)
				.maxHealth(20)
				.attack(6)
				.speedMultiplier(DEFENSE_MODE_SPEED) // 항상 방어모드로 시작한다 (공격모드는 HoshinoModes가 바꾼다)
				.attackSpeed(1.0)
				.ultimateGauge(ULTIMATE_GAUGE)

				// 호루스의 눈 (유지형, 이동 가능): 0.8초마다 산탄 4발 (사거리 3, 발당 공격력 × 0.4). 탄창 4발, 1.5초 장전.
				// 좌클릭: 방어모드 방패 타격(공격력 × 1.0, 기절 0.3초), 공격모드 보조권총
				.skill("hoshino_eye_of_horus", new SkillStats(1.0, 0.4, 0.0),
						SkillTiming.channel().movable().internalCooldown(0.0), EYE_OF_HORUS)

				// 태세 변화: 방어모드 ↔ 공격모드, 내부 쿨타임 3초
				.skill("hoshino_stance_change", new SkillStats(0.0, 0.0, 0.0),
						SkillTiming.normal().internalCooldown(3.0), new StanceChangeSkill(STANCE_SOUND))

				// 궁극기 (게이지 100): 방어모드 방어태세 강화, 공격모드 집중 돌파 (착륙 데미지 공격력 × 2.0)
				.ultimate("hoshino_ultimate", new SkillStats(0.0, 2.0, 0.0),
						new StanceUltimateSkill(SHIELD_WALL, BREAKTHROUGH))
				.build();
	}
}
