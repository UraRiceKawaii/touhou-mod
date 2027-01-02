package com.touhoumod.character.roster;

import com.touhoumod.TouhouMod;
import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.Origin;
import com.touhoumod.skill.SkillStats;
import com.touhoumod.skill.SkillTiming;
import com.touhoumod.skill.CastFx;
import com.touhoumod.skill.fx.Cutscene;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.skill.tenshi.KeystoneSkill;
import com.touhoumod.skill.tenshi.KeystoneTuning;
import com.touhoumod.skill.tenshi.RiftBeam;
import com.touhoumod.skill.tenshi.RiftBeamSkill;
import com.touhoumod.skill.tenshi.WeatherSwordSkill;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/**
 * 히나나위 텐시. 게임마다 정해지는 날씨가 평타를 강화하고({@link com.touhoumod.skill.tenshi.TenshiWeather}), 돌기둥으로 적을 띄우고,
 * 머리 위의 균열에서 거대한 빔을 뿜는다.
 */
public final class Tenshi {
	/** 캐릭터 id. */
	public static final String ID = "tenshi";

	private Tenshi() {
	}

	// ===================== 날씨 (평타에만 적용) =====================

	/** 쾌청: 평타 데미지 배율. */
	public static final float CLEAR_DAMAGE = 1.2f;
	/** 황사: 맞은 적의 시야가 좁아지는 시간 (초)과 보이는 거리 (블록). */
	public static final double DUST_SECONDS = 1.0;
	public static final double DUST_SIGHT = 6.0;
	/** 눈: 맞은 적이 느려지는 시간 (초). 배율은 {@code ModEffects.SNOW_SLOW_MULTIPLIER}. */
	public static final double SNOW_SECONDS = 0.3;
	/** 장마: 맞은 적이 더 밀려나는 거리 (블록). */
	public static final double RAIN_PUSH = 1.0;

	// ===================== 스킬 =====================

	/** 요석: Stats(지름, 높이, 띄우는 높이, 서 있는 시간(초)). 충전 시간과 사거리는 {@link KeystoneTuning}(설정 파일)에 있다. */
	public static final KeystoneSkill KEYSTONE = new KeystoneSkill(
			new KeystoneSkill.Stats(1.5, 2.0, 10.0, 1.0),
			SoundLayers.of(SoundFx.of(SoundEvents.ANVIL_LAND, 0.6f, 0.6f),
					SoundFx.of(SoundEvents.GENERIC_EXPLODE, 0.5f, 1.4f)),
			SoundLayers.of(SoundFx.of(SoundEvents.STONE_BREAK, 1.2f, 0.6f),
					SoundFx.of(SoundEvents.DEEPSLATE_BREAK, 1.2f, 0.7f)));

	/**
	 * 비상천 컷신 (발사까지 1초 + 빔 1초). 검을 휘두르는 텐시 → 머리 위에서 벌어지는 균열 → 옆에서 본 빔.
	 */
	static final Cutscene HISOUTEN_CUTSCENE = new Cutscene(TouhouMod.id("tenshi_hisouten"),
			List.of(
					Cutscene.Shot.at(0.0, 1.5, 1.3, 2.6, 0.0, 1.3, 0.0, 60.0),
					Cutscene.Shot.at(0.3, 2.0, 1.4, 3.0, 0.0, 1.9, 0.0, 62.0),
					Cutscene.Shot.at(0.75, 5.0, 4.5, 5.5, 0.0, 5.6, 0.0, 65.0),
					Cutscene.Shot.at(1.0, 7.0, 6.0, 4.0, 0.0, 5.4, 1.5, 70.0),
					Cutscene.Shot.at(1.35, 11.0, 7.5, -1.0, 0.0, 2.0, 10.0, 80.0),
					Cutscene.Shot.at(2.0, 10.0, 8.0, -7.0, 0.0, 0.0, 16.0, 80.0)),
			List.of(new Cutscene.Shake(0.28, 0.2, 1.5),  // 검을 휘두르는 순간
					new Cutscene.Shake(1.0, 0.9, 3.5))); // 빔이 나가는 동안

	/**
	 * 전 인류의 비상천. Stats(발사까지(초), 빔이 보이는 시간(초), 균열 높이, 모양).
	 * 모양: 아래로 20도, 사거리 50, 균열 세로 4 × 가로 3, 5블록마다 세로 2, 가로 1씩 넓어짐.
	 */
	public static final RiftBeamSkill HISOUTEN = new RiftBeamSkill(
			new RiftBeamSkill.Stats(1.0, 1.0, 6.0, new RiftBeam(Vec3.ZERO, new Vec3(0.0, 0.0, 1.0), 20.0, 50.0, 4.0, 3.0,
					2.0 / 5.0, 1.0 / 5.0, Double.POSITIVE_INFINITY)),
			new RiftBeamSkill.Effects(
					SoundLayers.of(SoundFx.of(SoundEvents.PLAYER_ATTACK_SWEEP, 1.2f, 0.6f),
							SoundFx.of(SoundEvents.TRIDENT_THROW, 1.0f, 0.7f)),
					SoundLayers.of(SoundFx.of(SoundEvents.GLASS_BREAK, 1.0f, 0.5f),
							SoundFx.of(SoundEvents.BEACON_ACTIVATE, 1.0f, 0.6f)),
					SoundLayers.of(SoundFx.of(SoundEvents.ENDER_DRAGON_GROWL, 0.6f, 1.6f),
							SoundFx.of(SoundEvents.BLAZE_SHOOT, 1.5f, 0.5f),
							SoundFx.of(SoundEvents.GENERIC_EXPLODE, 1.3f, 0.7f))),
			HISOUTEN_CUTSCENE);

	// ===================== 캐릭터 정의 =====================

	/** 궁극기 게이지 최대치. */
	static final int ULTIMATE_GAUGE = 100;

	// 수치 순서: SkillStats(평타 배율, 스킬 배율, 고정 데미지)
	public static CharacterDefinition create() {
		return CharacterDefinition.builder(ID, Origin.TOUHOU)
				.maxHealth(20)
				.attack(6)
				.speedMultiplier(1.0)
				.attackSpeed(1.6)
				.ultimateGauge(ULTIMATE_GAUGE)

				// 비상의 검 (패시브): 우클릭 효과 없음. 그 판의 날씨가 텐시의 모든 평타에 적용된다
				.skill("tenshi_hisou_sword", new SkillStats(1.0, 0.0, 0.0), SkillTiming.normal().internalCooldown(0.0),
						new WeatherSwordSkill())

				// 요석 (충전, 최대 1.5초): 거리 3 → 15에 돌기둥 (공격력 × 1.0, 띄워짐). 내부 쿨타임 1초
				.skill("tenshi_keystone", new SkillStats(1.0, 1.0, 0.0),
						SkillTiming.charge(() -> KeystoneTuning.current().chargeSeconds()).fx(CastFx.DEFAULT.silent()).internalCooldown(1.0), KEYSTONE)

				// 전 인류의 비상천 (궁극기, 게이지 100): 1초 뒤 균열에서 빔 (공격력 × 3.0)
				.ultimate("tenshi_hisouten", new SkillStats(1.0, 3.0, 0.0), HISOUTEN)
				.build();
	}
}
