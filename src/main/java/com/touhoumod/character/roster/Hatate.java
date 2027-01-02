package com.touhoumod.character.roster;

import com.touhoumod.TouhouMod;
import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.Origin;
import com.touhoumod.skill.PanoramaShotSkill;
import com.touhoumod.skill.PhotoShotSkill;
import com.touhoumod.skill.SkillStats;
import com.touhoumod.skill.SkillTiming;
import com.touhoumod.skill.Viewfinder;
import com.touhoumod.skill.fx.BurstVisual;
import com.touhoumod.skill.fx.FocusVisual;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.skill.fx.SoundLayers;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.sounds.SoundEvents;

/**
 * 히메카이도 하타테. 바닥을 찍어 공격하고(포커스 샷), 묶고(캡처 샷), 카메라로 상대를 찍어 기절시킨다(풀 파노라마 샷).
 * 패시브: 하타테 화면의 조준선이 카메라 초점 모양으로 바뀐다 (클라이언트, {@code HatateCrosshair}).
 */
public final class Hatate {
	private Hatate() {
	}

	/** 캐릭터 id (조준선을 바꿀 때 클라이언트도 쓴다). */
	public static final String ID = "hatate";

	// ===================== 이펙트 (파티클, 효과음은 여기서 바꾼다) =====================

	/** 짧은 셔터 소리 (임시: 바닐라 소리 겹치기). */
	static final SoundLayers SHUTTER = SoundLayers.of(
			SoundFx.of(SoundEvents.UI_BUTTON_CLICK, 0.6f, 2.0f),
			SoundFx.of(SoundEvents.LEVER_CLICK, 0.7f, 1.8f),
			SoundFx.of(SoundEvents.ITEM_FRAME_ROTATE_ITEM, 0.8f, 1.6f));

	/** 초점 맞추는 짧은 소리 (조준 순간). */
	static final SoundLayers FOCUS_BEEP = SoundLayers.of(
			SoundFx.of(SoundEvents.SPYGLASS_USE, 0.5f, 1.8f));

	/**
	 * 바닥의 카메라 초점 표시 (꺾쇠 4개, 클라이언트가 그림).
	 * FocusVisual(id, 시전자 화면 불투명도 비율, 색, 사각형 한 변(판정 크기와 같게), 꺾쇠 팔 길이(한 변 비율),
	 *             꺾쇠 굵기, 나타날 때 크기 배율, 판정 뒤 사라지는 시간(틱))
	 */
	static final FocusVisual FOCUS_MARK = new FocusVisual(TouhouMod.id("hatate_focus_mark"), 0.8f,
			0xFFFFFF, 1.0, 0.3, 0.07, 1.8, 6);
	static final FocusVisual CAPTURE_MARK = new FocusVisual(TouhouMod.id("hatate_capture_mark"), 0.8f,
			0xFF5FA8, 2.0, 0.28, 0.09, 1.6, 8);

	/**
	 * 포커스 샷 판정 순간 기둥 모양으로 번쩍이는 흰 빛 (클라이언트가 그림).
	 * BurstVisual(id, 시전자 화면 불투명도 비율, 가운데 색, 바깥 빛 색, 고리 반경, 고리 폭, 고리 수, 고리 간격,
	 *             몸 빛 덩어리 반경, 빛기둥 높이, 빛기둥 굵기, 시간(틱)) — 여기서는 빛기둥만 쓴다
	 */
	static final BurstVisual FOCUS_FLASH = new BurstVisual(TouhouMod.id("hatate_focus_flash"), 0.6f,
			0xFFFFFF, 0xE8F4FF, 0.0, 0.0, 0, 0, 0.0, 30.0, 1.6, 6);

	/** 캡처 샷 속박 순간 범위(2×2) 위로 솟는 빛기둥 (흰 가운데, 분홍빛 바깥). 굵기는 범위에 맞춤. */
	static final BurstVisual CAPTURE_FLASH = new BurstVisual(TouhouMod.id("hatate_capture_flash"), 0.6f,
			0xFFFFFF, 0xFFB8DC, 0.0, 0.0, 0, 0, 0.0, 30.0, 2.6, 8);

	/**
	 * 포커스 샷 이펙트: Effects(초점 표시, 번쩍이는 빛, 셔터 소리, 조준 소리, 사진 테두리 파티클(없음), 테두리 크기, 1블록당 수)
	 */
	static final PhotoShotSkill.Effects FOCUS_SHOT_FX = new PhotoShotSkill.Effects(FOCUS_MARK, FOCUS_FLASH,
			SHUTTER, FOCUS_BEEP, null, 0.0, 0.0);

	/** 캡처 샷 이펙트: 더 큰 초점 표시, 속박 순간 범위 위로 솟는 빛기둥, 셔터 소리, 속박된 상대 발밑에 흰 사진 테두리 사각형. */
	static final PhotoShotSkill.Effects CAPTURE_SHOT_FX = new PhotoShotSkill.Effects(CAPTURE_MARK, CAPTURE_FLASH,
			SHUTTER, FOCUS_BEEP, new DustParticleOptions(0xFFFFFF, 0.9f), 1.3, 5.0);

	/** 풀 파노라마 샷: Effects(카메라 모드 준비음, 촬영 큰 셔터 소리, 취소 소리). */
	static final PanoramaShotSkill.Effects PANORAMA_FX = new PanoramaShotSkill.Effects(
			SoundLayers.of(
					SoundFx.of(SoundEvents.SPYGLASS_USE, 1.0f, 1.2f),             // 렌즈를 드는 소리
					SoundFx.of(SoundEvents.LODESTONE_COMPASS_LOCK, 0.9f, 1.8f),   // 초점 맞는 "찰칵"
					SoundFx.of(SoundEvents.UI_BUTTON_CLICK, 0.5f, 1.6f)),
			SoundLayers.of(
					SoundFx.of(SoundEvents.FIREWORK_ROCKET_BLAST, 1.2f, 1.6f),    // 플래시 터지는 소리
					SoundFx.of(SoundEvents.IRON_TRAPDOOR_CLOSE, 1.0f, 1.8f),      // 큰 셔터
					SoundFx.of(SoundEvents.LEVER_CLICK, 1.0f, 1.4f),
					SoundFx.of(SoundEvents.UI_BUTTON_CLICK, 0.8f, 1.2f)),
			SoundLayers.of(SoundFx.of(SoundEvents.SPYGLASS_USE, 0.6f, 0.8f)));

	// ===================== 캐릭터 정의 =====================

	/** 궁극기 게이지 최대치. 이만큼 차야 풀 파노라마 샷을 쓸 수 있다. */
	static final int ULTIMATE_GAUGE = 100;

	// 수치 순서: SkillStats(평타 배율, 스킬 배율, 고정 데미지)
	// 사용 방식: SkillTiming.normal() = 우클릭하면 바로 발동. .internalCooldown(초) = 내부 쿨타임 (1초 이상이면 핫바에 표시)
	// .movement() = 이동 스킬 (속박 중 사용 불가)
	public static CharacterDefinition create() {
		return CharacterDefinition.builder(ID, Origin.TOUHOU)
				.maxHealth(18)
				.attack(5)
				.speedMultiplier(1.0)
				.attackSpeed(1.6)
				.ultimateGauge(ULTIMATE_GAUGE)

				// 포커스 샷 (일반): 커서로 조준한 바닥(블록 윗면)에 초점 표시 → 0.3초 뒤 그 블록 칸 위 1×1, 높이 30블록 기둥 안의 상대에게
				// 데미지 0 + 공격력 × 1.2. 사거리 30블록, 플레이어와 몹은 무시하고 뒤의 블록을 찍음.
				// 벽이나 천장을 조준했거나 사거리 안에 블록이 없으면 발동 안 함 (내부 쿨타임도 없음). 내부 쿨타임 0.6초
				// Shape(사거리, 판정까지 초, 가로=세로, 높이, 블록 한가운데에 맞춤, 효과, 속박 초)
				.skill("hatate_focus_shot", new SkillStats(1.0, 1.2, 0.0), SkillTiming.normal().internalCooldown(0.6),
						new PhotoShotSkill(new PhotoShotSkill.Shape(30.0, 0.3, 1.0, 30.0, true,
								PhotoShotSkill.Mode.DAMAGE, 0.0), FOCUS_SHOT_FX))

				// 캡처 샷 (일반): 조준 규칙은 포커스 샷과 같음. 0.2초 뒤 조준한 점을 중심으로 2×2, 높이 30블록 안의 상대를 0.8초 속박
				// (데미지 없음). 내부 쿨타임 2초 (핫바에 표시)
				.skill("hatate_capture_shot", new SkillStats(1.0, 0.0, 0.0), SkillTiming.normal().internalCooldown(2.0),
						new PhotoShotSkill(new PhotoShotSkill.Shape(30.0, 0.2, 2.0, 30.0, false,
								PhotoShotSkill.Mode.BIND, 0.8), CAPTURE_SHOT_FX))

				// 풀 파노라마 샷 (궁극기, 게이지 100): 첫 우클릭 = 카메라 모드 (최대 5초, 이동속도 50%, 평타, 다른 스킬 불가).
				// 두 번째 우클릭 = 촬영: 뷰파인더(가로 ±33도, 세로 ±21.2도: 처음 크기 ±18도, ±11도의 화면상 2배.
				// 화면 밖으로 넘어가면 화면에 맞게 줄어들고 판정도 같이 줄어듦) 안에 보이고 100블록 안이며 가려지지 않은 모든 상대에게
				// 데미지 0 + 공격력 × 1.5, 3초 기절. 5초가 지나거나 다른 칸으로 바꾸면 취소 (게이지 그대로)
				// 찍힌 상대는 기절 3초 동안 사진 속처럼 그 자리에 완전히 멈춤 (공중이면 떠 있음, 밀려나지 않음, 넉백 없음).
				// 풀리면 떨어지는 속도 0부터 다시 시작. 다른 기절은 중력 그대로
				// PanoramaShotSkill(Viewfinder(좌우 각도, 위아래 각도, 거리), 카메라 모드 최대 초, 기절 초, 그 자리에 멈춤, 이펙트)
				.ultimate("hatate_panorama_shot", new SkillStats(1.0, 1.5, 0.0),
						new PanoramaShotSkill(new Viewfinder(33.0, 21.2, 100.0), 5.0, 3.0, true, PANORAMA_FX))
				.build();
	}
}
