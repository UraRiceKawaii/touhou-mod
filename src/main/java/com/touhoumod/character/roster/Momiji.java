package com.touhoumod.character.roster;

import com.touhoumod.TouhouMod;
import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.Origin;
import com.touhoumod.skill.BerserkSkill;
import com.touhoumod.skill.DefenseStanceSkill;
import com.touhoumod.skill.SkillStats;
import com.touhoumod.skill.SkillTiming;
import com.touhoumod.skill.ZoneWarpSkill;
import com.touhoumod.skill.fx.BurstVisual;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.ShieldVisual;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.skill.fx.SoundLayers;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.animal.wolf.WolfSoundVariant;
import net.minecraft.world.entity.animal.wolf.WolfSoundVariants;

import java.util.List;

/** 이누바시리 모미지. 데미지를 크게 줄이며 버티고(익스펠리즈 가나안), 거점으로 순간이동하고(천리안), 광폭화한다. */
public final class Momiji {
	private Momiji() {
	}

	// ===================== 이펙트 (파티클, 효과음은 여기서 바꾼다) =====================

	/** 바닐라 늑대 소리 (보통 늑대 / 화난 늑대). 늑대 울음, 포효는 바닐라에 없어서 낮은 음으로 겹쳐 만든다. */
	private static final WolfSoundVariant.WolfSoundSet WOLF = SoundEvents.WOLF_SOUNDS
			.get(WolfSoundVariants.SoundSet.CLASSIC).adultSounds();
	private static final WolfSoundVariant.WolfSoundSet ANGRY_WOLF = SoundEvents.WOLF_SOUNDS
			.get(WolfSoundVariants.SoundSet.ANGRY).adultSounds();

	private static SoundFx sound(Holder<SoundEvent> sound, float volume, float pitch) {
		return SoundFx.of(sound, volume, pitch);
	}

	/**
	 * 익스펠리즈 가나안: 몸 주변을 도는 방패 2개 (클라이언트가 그림, 모두에게 보임, 모미지 화면에서는 반투명).
	 * 서로 반대편에서 몸통 높이로 돌고, 단풍잎 면은 항상 바깥쪽. 데미지를 받을 때마다 살짝 흔들린다.
	 * ShieldVisual(id, 모미지 화면 불투명도 비율, 바탕 색, 테두리 색, 단풍잎 색, 너비, 높이, 테두리 두께,
	 *              단풍잎 크기(너비 비율), 방패 수, 몸 중심에서 거리, 가운데 높이(발에서), 한 바퀴 시간(초),
	 *              흔들리는 폭, 기울어지는 각도(도))
	 */
	static final ShieldVisual CANAAN_SHIELD = new ShieldVisual(TouhouMod.id("momiji_canaan_shield"), 0.3f,
			0xFFFFFF, 0x111111, 0xD3201C, 1.0, 1.0, 0.06, 0.55, 2, 1.0, 1.0, 1.5, 0.08, 6.0);

	/** 익스펠리즈 가나안 이펙트: Effects(방패, 시작 소리, 데미지를 받을 때마다 금속에 막히는 둔탁한 소리) */
	static final DefenseStanceSkill.Effects CANAAN_FX = new DefenseStanceSkill.Effects(CANAAN_SHIELD,
			SoundLayers.of(sound(SoundEvents.ARMOR_EQUIP_IRON, 1.0f, 0.8f)),
			SoundLayers.of(
					sound(SoundEvents.SHIELD_BLOCK, 1.0f, 0.6f),                                    // 막는 소리 (낮게)
					SoundFx.of(SoundEvents.IRON_GOLEM_DAMAGE, 0.6f, 0.7f),                          // 둔탁한 쇳소리
					SoundFx.of(SoundEvents.ANVIL_LAND, 0.25f, 1.4f)));                              // 짧은 금속 울림

	/**
	 * 천리안: 도착 위치까지 이어지는 흰 늑대 발자국, 늑대 울음소리, 출발, 도착 위치에 흩어지는 흰 바람.
	 * Effects(발자국 파티클, 발자국 수, 발자국 간격, 다시 그리는 간격(틱), 울음소리, 바람 파티클 (density = 개수),
	 *         바람 범위, 바람 속도, 출발 소리, 도착 소리)
	 */
	static final ZoneWarpSkill.Effects SENRIGAN_FX = new ZoneWarpSkill.Effects(
			new DustParticleOptions(0xEDEDED, 0.7f), 4, 0.45, 4,
			SoundLayers.of(
					sound(WOLF.whineSound(), 1.6f, 0.55f),     // 길게 늘어지는 울음 (낮게)
					sound(WOLF.ambientSound(), 1.2f, 0.7f)),
			List.of(ParticleFx.of(ParticleTypes.CLOUD, 16),
					ParticleFx.of(new DustParticleOptions(0xFFFFFF, 1.2f), 20),
					ParticleFx.of(ParticleTypes.WHITE_ASH, 30)),
			0.5, 0.08,
			SoundLayers.of(sound(SoundEvents.BREEZE_WIND_CHARGE_BURST, 0.5f, 1.4f)),
			SoundLayers.of(sound(SoundEvents.BREEZE_WIND_CHARGE_BURST, 0.6f, 1.2f),
					sound(WOLF.pantSound(), 0.6f, 1.0f)));

	/** 광폭화 발동 순간 몸 주변으로 크게 터지는 붉은 빛 (클라이언트가 그림, 모미지 화면에서는 반투명). */
	static final BurstVisual BERSERK_BURST = new BurstVisual(TouhouMod.id("momiji_berserk"), 0.35f,
			0xFFD8C8, 0xE01818, 7.0, 0.9, 2, 5, 1.4, 6.0, 1.6, 22);

	/**
	 * 광폭화 이펙트.
	 * Effects(터지는 빛, 터지는 파티클 (density = 개수), 파티클 범위, 포효 소리,
	 *         8초 동안 몸 주변 파티클 (density = 한 번에 뿌리는 개수), 간격(틱), 몸에서 퍼지는 범위)
	 */
	static final BerserkSkill.Effects BERSERK_FX = new BerserkSkill.Effects(BERSERK_BURST,
			List.of(ParticleFx.of(new DustParticleOptions(0xE01818, 2.0f), 80),
					ParticleFx.of(new DustParticleOptions(0x7A0A0A, 1.6f), 40),
					ParticleFx.of(ParticleTypes.CRIMSON_SPORE, 40)),
			2.5,
			SoundLayers.of(
					sound(ANGRY_WOLF.growlSound(), 1.6f, 0.6f),            // 낮게 으르렁
					SoundFx.of(SoundEvents.RAVAGER_ROAR, 0.8f, 1.35f),     // 크게 터지는 포효
					sound(WOLF.whineSound(), 1.0f, 0.5f)),
			List.of(ParticleFx.of(new DustParticleOptions(0xE01818, 1.1f), 4),
					ParticleFx.of(new DustParticleOptions(0x8A0E0E, 0.9f), 2)),
			2, 0.45);

	/** 천리안 스킬 (CC 사망 테스트가 시전을 시작할 때도 쓴다, {@code /touhou cctest senrigan}). */
	public static final ZoneWarpSkill SENRIGAN = new ZoneWarpSkill(0.0, 2.0, SENRIGAN_FX); // 시전(초, 0 = 바로 이동), 기둥에서 수평 거리

	// ===================== 캐릭터 정의 =====================

	/** 궁극기 게이지 최대치. 이만큼 차야 광폭화를 쓸 수 있다. */
	static final int ULTIMATE_GAUGE = 80;

	// 수치 순서: SkillStats(평타 배율, 스킬 배율, 고정 데미지)
	// 사용 방식: SkillTiming.normal() = 우클릭하면 바로 발동 / SkillTiming.channel() = 누르고 있는 동안 계속, 떼면 끝 (유지형)
	// .internalCooldown(초) = 내부 쿨타임 (1초 이상이면 핫바에 표시). .movement() = 이동 스킬 (속박 중 사용 불가)
	public static CharacterDefinition create() {
		return CharacterDefinition.builder("momiji", Origin.TOUHOU)
				.maxHealth(26)
				.attack(8)
				.speedMultiplier(0.8)
				.attackSpeed(1.0)
				.ultimateGauge(ULTIMATE_GAUGE)

				// 익스펠리즈 가나안 (유지형): 누르고 있는 동안 받는 모든 데미지 80% 감소 ("방어 태세").
				// 유지 중 원래 속도의 40%로 걷기만 가능, 점프, 달리기, 평타, 다른 스킬, 점령 시도 불가 (시야는 자유). 데미지로는 끊기지 않고 CC에 걸리면 끊김 (속박으로는 안 끊김). 내부 쿨타임 0
				.skill("momiji_expellees_canaan", new SkillStats(1.0, 0.0, 0.0), SkillTiming.channel().walkable(0.4).internalCooldown(0.0),
						new DefenseStanceSkill(0.2, CANAAN_FX)) // 받는 데미지 비율

				// 천리안 (일반, 이동 스킬): 들고 있으면 바라보는 방향에 가장 가까운 거점(30도 안, 벽 너머 가능)을 화면에서 강조.
				// 우클릭: 바로 그 기둥에서 수평 2블록 안의 안전한 위치로 순간이동 (도착 위치에 늑대 발자국과 울음소리, 모두에게).
				// 고를 거점이나 안전한 위치가 없으면 아무 일도 없고 내부 쿨타임도 없음. 내부 쿨타임 30초 (순간이동한 순간부터)
				.skill("momiji_senrigan", new SkillStats(1.0, 0.0, 0.0), SkillTiming.normal().internalCooldown(30.0).movement(),
						SENRIGAN)

				// 광폭화 (궁극기, 게이지 80): 누르는 순간 체력 최대 회복 + 8초 동안 공격력 50% 증가 (레벨 보너스 포함 현재 공격력 기준)
				.ultimate("momiji_berserk", new SkillStats(1.0, 0.0, 0.0), new BerserkSkill(8.0, BERSERK_FX))
				.build();
	}
}
