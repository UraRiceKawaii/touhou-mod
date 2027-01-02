package com.touhoumod.character.roster;

import com.touhoumod.TouhouMod;
import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.Origin;
import com.touhoumod.skill.HungerBeamSkill;
import com.touhoumod.skill.HungerPassiveSkill;
import com.touhoumod.skill.SkillStats;
import com.touhoumod.skill.SkillTiming;
import com.touhoumod.skill.fx.BeamVisual;
import com.touhoumod.skill.fx.BurstVisual;
import com.touhoumod.skill.fx.DevilScope;
import com.touhoumod.skill.fx.DodgeVisual;
import com.touhoumod.skill.fx.GlowOrb;
import com.touhoumod.skill.fx.MagicCircle;
import com.touhoumod.skill.fx.RuneRings;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.skill.gun.GunCrosshair;
import com.touhoumod.skill.gun.GunHold;
import com.touhoumod.skill.gun.GunSkill;
import com.touhoumod.skill.gun.GunSpec;
import com.touhoumod.skill.gun.GunVisual;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

/** 아카시 준코. 쌍권총처럼 두 총을 난사하고(식탁 위의 무법자), 배고플수록 강하고 질기며(패시브), 굵은 레이저를 쏜다(공복의 분노). */
public final class Junko {
	/** 캐릭터 id. */
	public static final String ID = "junko";

	private Junko() {
	}

	// ===================== 이펙트 (모습, 효과음은 여기서 바꾼다) =====================

	/**
	 * 식탁 위의 무법자 총 이펙트 (항목 설명은 {@link GunVisual}): 총구 화염, 얇은 붉은빛 궤적, 묵직한 연사음.
	 * 마지막 LowHealth(색, 굵기 배율): 쏘는 사람의 체력이 낮을수록 궤적이 이 색과 굵기에 가까워진다.
	 */
	static final GunVisual TABLE_OUTLAW_FX = new GunVisual(TouhouMod.id("junko_table_outlaw"), 0.6f,
			0xFF9C9C, 0.035, 2.5, 0xFF8A5A, 0.4,
			SoundFx.of(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 0.3f, 1.25f), 1,
			SoundFx.of(SoundEvents.CROSSBOW_LOADING_START, 0.9f, 0.9f),
			SoundFx.of(SoundEvents.CROSSBOW_LOADING_END, 0.9f, 1.0f))
			.lowHealth(new GunVisual.LowHealth(0xE00010, 1.8));

	/** 조준점: 엑시아의 평소 조준점과 같은 모습 (궁극기 조준점은 없음). 간격은 이 총의 탄퍼짐으로 계산된다. */
	public static final GunCrosshair CROSSHAIR = Exia.CROSSHAIR;

	/**
	 * 패시브 이펙트: Effects(회피 모습, 회피 바람 소리, 불사 충격파, 불사 발동 소리)
	 * DodgeVisual(id, 본인 화면 글자 불투명도, 글자, 색, 글자 높이, 글자 시간(틱), 몸이 흐릿한 시간(틱))
	 */
	static final HungerPassiveSkill.Effects PASSIVE_FX = new HungerPassiveSkill.Effects(
			new DodgeVisual(TouhouMod.id("junko_dodge"), 0.7f, "fx.touhoumod.dodge", 0xE8F4FF, 0.22, 12, 6),
			SoundLayers.of(SoundFx.of(SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 1.8f)),
			new BurstVisual(TouhouMod.id("junko_undying"), 0.35f,
					0xFFC0B0, 0xF01020, 6.0, 0.9, 3, 3, 1.3, 0.0, 0.0, 16),
			SoundLayers.of(SoundFx.of(SoundEvents.TOTEM_USE, 0.7f, 0.8f),
					SoundFx.of(SoundEvents.GENERIC_EXPLODE, 0.8f, 0.7f),
					SoundFx.of(SoundEvents.ANVIL_LAND, 0.5f, 0.6f)));

	/**
	 * 공복의 분노 이펙트: Effects(빔, 누르는 순간 소리, 발사 소리)
	 * BeamVisual 설명은 마리사 마스터 스파크 참고.
	 */
	static final HungerBeamSkill.Effects HUNGER_FURY_FX = new HungerBeamSkill.Effects(
			new BeamVisual(TouhouMod.id("junko_hunger_beam"), 0.35f,
					List.of(
							new BeamVisual.Layer(0.50, 0xFFFFFF),          // 하얀 중심
							new BeamVisual.Layer(0.62, 0xFFD0D0),
							new BeamVisual.Layer(0.76, 0xFF7078),
							new BeamVisual.Layer(0.90, 0xF02038),          // 감싸는 붉은빛
							new BeamVisual.Layer(1.00, 0xB00820, 0.5f)),   // 반투명한 테두리
					16,
					new MagicCircle(List.of(), 0.0, 1.0, 0.0, 0.0, 1.0, 0.0), // 마법진 없음
					RuneRings.NONE,
					GlowOrb.NONE,
					// 발사할 때 앞에 나타나는 악마 조준경: DevilScope(빔 지름 대비 원 지름, 빔 시작점에서 거리 (눈에서는 +1.2),
					//   시전자 화면 불투명도, 어두운 색, 날개 막 색, 빛나는 선 색, 날개를 펄럭이는 틱 (끝나면 사라짐), 옅어지는 틱)
					new DevilScope(2.0, 3.8, 0.6f, 0x1C040A, 0x7A0A1C, 0xFF2840, 28, 16)),
			SoundLayers.of(SoundFx.of(SoundEvents.BEACON_ACTIVATE, 1.2f, 1.9f),
					SoundFx.of(SoundEvents.PLAYER_BURP, 0.8f, 0.6f)),
			SoundLayers.of(SoundFx.of(SoundEvents.GENERIC_EXPLODE, 1.6f, 1.2f),
					SoundFx.of(SoundEvents.WARDEN_SONIC_BOOM, 1.2f, 1.2f)));

	// ===================== 스킬 =====================

	/**
	 * 식탁 위의 무법자 총.
	 * GunSpec(발사 간격(초), 사거리, 총알 속도(초당 블록), 사거리 끝 탄퍼짐 가로, 세로(블록), 총알 판정 크기,
	 *         탄창, 장전 시간(초), 쏘지 않고 들고 있으면 자동 장전되는 시간(초))
	 * GunHold(손에 드는 그림의 총구 끝 x, y(픽셀, 왼쪽 위 기준), 양손)
	 */
	public static final GunSkill TABLE_OUTLAW = new GunSkill(
			new GunSpec(0.1, 50.0, 100.0, 2.0, 2.0, 0.2, 30, 1.0, 5.0), TABLE_OUTLAW_FX)
			.hold(new GunHold(29.0f, 2.5f, true));

	// ===================== 캐릭터 정의 =====================

	/** 궁극기 게이지 최대치. */
	static final int ULTIMATE_GAUGE = 80;

	// 수치 순서: SkillStats(평타 배율, 스킬 배율, 고정 데미지). 모든 아이템의 좌클릭은 공통 평타 (공격력 × 1.0)
	public static CharacterDefinition create() {
		return CharacterDefinition.builder(ID, Origin.BLUE_ARCHIVE)
				.maxHealth(16)
				.attack(4)
				.speedMultiplier(1.0)
				.attackSpeed(1.6)
				.ultimateGauge(ULTIMATE_GAUGE)

				// 식탁 위의 무법자 (유지형, 이동 가능): 0.1초마다 한 발 (사거리 50, 공격력 × 0.1). 탄창 30발, 1초 장전.
				// 손을 떼면 0.2초 뒤부터 다시 쏠 수 있다 (내부 쿨타임)
				.skill("junko_table_outlaw", new SkillStats(1.0, 0.1, 0.0),
						SkillTiming.channel().movable().internalCooldown(0.2), TABLE_OUTLAW)

				// 배고플 땐 말 걸지 마 (패시브). Stats(회피 확률, 분노 최대 증가 비율, 불사 발동 체력 비율, 불사 시간(초), 불사 쿨타임(초))
				.skill("junko_hungry_passive", new SkillStats(1.0, 0.0, 0.0), SkillTiming.normal().internalCooldown(0.0),
						new HungerPassiveSkill(new HungerPassiveSkill.Stats(0.2, 1.0, 0.2, 3.0, 60.0), PASSIVE_FX))

				// 공복의 분노 (궁극기, 게이지 80, 컷신 없음): 체력 절반, 0.2초 뒤 길이 50, 폭 2 레이저 (공격력 × 2.0)
				// Stats(발사까지(초), 길이, 폭, 남는 체력 비율, 빔 모습 시작 거리, 빔이 보이는 시간(초))
				.ultimate("junko_hunger_fury", new SkillStats(1.0, 2.0, 0.0),
						new HungerBeamSkill(new HungerBeamSkill.Stats(0.2, 50.0, 2.0, 0.5, 1.2, 1.4), HUNGER_FURY_FX))
				.build();
	}
}
