package com.touhoumod.character.roster;

import com.touhoumod.TouhouMod;
import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.Origin;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.skill.BuffSkill;
import com.touhoumod.skill.FiringFrenzySkill;
import com.touhoumod.skill.SkillStats;
import com.touhoumod.skill.SkillTiming;
import com.touhoumod.skill.fx.BurstVisual;
import com.touhoumod.skill.fx.ShardWingVisual;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.skill.gun.GunCrosshair;
import com.touhoumod.skill.gun.GunSkill;
import com.touhoumod.skill.gun.GunSpec;
import com.touhoumod.skill.gun.GunVisual;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

/** 엑시아 더 뉴 커버넌트. 총을 연사하고(하늘 대청소), 파이로 빨라지고(차슈 애플 파이), 날개를 펼쳐 난사한다(발포 중독증). */
public final class Exia {
	/** 캐릭터 id. */
	public static final String ID = "exia";

	private Exia() {
	}

	// ===================== 이펙트 (모습, 효과음은 여기서 바꾼다) =====================

	/**
	 * 하늘 대청소 총 이펙트 (클라이언트가 그림, 모두에게 보임). 총구 화염과 얇은 노란 궤적, 짧은 발사음.
	 * GunVisual(id, 1인칭 화면 궤적 불투명도 비율, 궤적 색, 궤적 굵기, 궤적 길이, 총구 화염 색, 총구 화염 크기,
	 *           발사음, 발사음 최소 간격(틱, 연사가 빨라도 이보다 자주 안 남), 장전 시작 소리, 장전 끝 소리)
	 */
	static final GunVisual SKY_SWEEP_FX = new GunVisual(TouhouMod.id("exia_sky_sweep"), 0.6f,
			0xFFE14A, 0.035, 2.5, 0xFFD27A, 0.35,
			SoundFx.of(SoundEvents.FIREWORK_ROCKET_BLAST, 0.25f, 1.9f), 1,
			SoundFx.of(SoundEvents.CROSSBOW_LOADING_START, 0.8f, 1.3f),
			SoundFx.of(SoundEvents.CROSSBOW_LOADING_END, 0.8f, 1.4f));

	/**
	 * 발포 중독증 중 총알 (기본 총알과 쉽게 구분되게): 진하고 굵은 붉은 궤적과 둘레의 붉은 빛, 크고 화려한 총구 화염
	 * (별처럼 뻗는 빛줄기, 퍼지는 빛 고리, 앞으로 뿜어지는 불꽃, 튀는 불티), 불꽃이 터지는 듯한 다른 발사음.
	 * 항목은 위 SKY_SWEEP_FX와 같고 마지막에 추가 이펙트가 붙는다 (보이는 모습만 바뀌고 판정 크기는 그대로).
	 * Extras(궤적 둘레 빛 굵기(궤적 굵기 배율), 둘레 빛 색, 총구 화염 시간(틱), 빛줄기 수, 빛줄기 길이(화염 크기 배율),
	 *        빛 고리 지름, 불꽃 길이, 불티 수, 불티 속도(틱당 블록), 불티 퍼짐, 불티 색)
	 */
	static final GunVisual FRENZY_BULLET_FX = new GunVisual(TouhouMod.id("exia_frenzy_bullet"), 0.6f,
			0xFF2A1A, 0.16, 4.5, 0xFF4A24, 1.0,
			SoundFx.of(SoundEvents.BLAZE_SHOOT, 0.22f, 1.75f), 1,
			SoundFx.of(SoundEvents.CROSSBOW_LOADING_START, 0.8f, 1.3f),
			SoundFx.of(SoundEvents.CROSSBOW_LOADING_END, 0.8f, 1.4f),
			new GunVisual.Extras(4.0, 0xFF3A1E, 3.0, 8, 2.2, 1.6, 1.4, 6, 0.7, 0.35, 0xFFB050));

	/** 차슈 애플 파이: 먹는 소리와 반짝이는 노란 가루. Effects(소리, 파티클 (density = 개수), 퍼지는 범위) */
	static final BuffSkill.Effects APPLE_PIE_FX = new BuffSkill.Effects(
			SoundLayers.of(SoundFx.of(SoundEvents.GENERIC_EAT, 0.8f, 1.1f),
					SoundFx.of(SoundEvents.PLAYER_BURP, 0.5f, 1.3f)),
			List.of(ParticleFx.of(new DustParticleOptions(0xE8B04A, 1.0f), 16),
					ParticleFx.of(ParticleTypes.HAPPY_VILLAGER, 6)),
			0.45);

	/**
	 * 발포 중독증 날개 (엑시아 일러스트의 "등 뒤 붉은 파편 폭발"): 등 뒤 0.3블록에 떠서 양옆으로 펼쳐진다
	 * (클라이언트가 그림, 모두에게 보임, 본인 1인칭에서는 안 그림, 판정 없음). 각 항목 설명은 {@link ShardWingVisual}.
	 */
	static final ShardWingVisual FRENZY_WINGS = new ShardWingVisual(TouhouMod.id("exia_frenzy_wings"),
			// 크기와 위치: Layout(전체 폭, 위로 높이, 아래로 높이, 중심 높이(키 비율), 등 뒤 거리, 뒤로 젖혀진 각도(도),
			//                    앞뒤로 흩어진 거리, 좌우 대칭, 모양 번호)  → 높이 8 (4.35 + 3.65), 폭 10
			new ShardWingVisual.Layout(10.0, 4.35, 3.65, 0.6, 0.3, 14.0, 0.14, true, 0x5EA1L),
			// 큰 파편: Shards(개수, 아래 각도, 위 각도, 각도 흔들림, 시작 거리 최소/최대, 끝 위치 최소/최대(날개 크기 비율),
			//                 폭 최소/최대, 몇 개마다 긴 파편, 시작점 엇갈림, 옆으로 몰리는 정도,
			//                 간격이 들쭉날쭉한 정도(0~1)) — 시작 거리는 주황 고리보다 안쪽이면 고리 바깥으로 밀림
			new ShardWingVisual.Shards(9, -62.0, 52.0, 3.0, 1.15, 1.7, 0.75, 0.97, 0.14, 0.45, 3, 0.28, 1.4, 0.75),
			// 불꽃처럼 갈라짐: Split(갈라질 확률, 갈래 수 최소/최대, 갈라지는 위치 최소/최대(파편 길이 비율), 갈래 벌어지는 각도(도),
			//                       불꽃 가시 수 최대, 가시 길이(파편 길이 비율), 휘는 정도(도), 일렁이는 정도)
			new ShardWingVisual.Split(0.85, 2, 3, 0.35, 0.6, 16.0, 3, 0.2, 14.0, 0.07),
			// 파편 색: Palette(가장자리, 몸, 가운데 뜨거운 줄, 끝, 뿌리 불투명도, 끝 불투명도, 가운데 줄 불투명도, 번지는 빛 불투명도,
			//                 파편마다 색 차이)
			new ShardWingVisual.Palette(0xC8101C, 0xFF4A1E, 0xFFE3A6, 0xFF8C7A, 0.9f, 0.18f, 0.9f, 0.28f, 0.7f),
			// 잔파편: Flecks(개수, 거리 최소/최대(날개 크기 비율), 길이 최소/최대, 폭 최소/최대)
			new ShardWingVisual.Flecks(6, 0.4, 0.85, 0.5, 1.2, 0.06, 0.12),
			// 분홍 잔상: Ghosts(개수, 바깥으로 밀린 거리, 돌아간 각도(도), 길이 배율, 색, 불투명도)
			new ShardWingVisual.Ghosts(3, 0.28, 4.0, 1.06, 0xFF9AA6, 0.24f),
			// 금빛 번개: Lightning(줄기 수, 아래 각도, 위 각도, 길이 최소/최대(비율), 마디 길이, 꺾이는 각도(도), 가지 수,
			//                      굵기, 가운데 색, 둘레 빛 색, 불투명도, 바뀌는 간격(틱))
			new ShardWingVisual.Lightning(2, -30.0, 12.0, 0.5, 0.8, 0.3, 30.0, 1, 0.032, 0xFFF6D6, 0xFFC45A, 0.9f,
					3),
			// 붉은 호: Arc(반지름, 시작 각도, 끝 각도(도), 굵기, 가시 수, 가시 길이, 색, 가운데 줄 색, 불투명도)
			new ShardWingVisual.Arc(2.25, 58.0, -30.0, 0.06, 5, 0.6, 0xFF2A18, 0xFFD6B4, 0.85f),
			// 주황 고리: Ring(반지름, 굵기, 색, 가운데 줄 색, 불투명도, 고리 바깥 비워 두는 거리) — 고리 안쪽에는 파편·번개 없음
			new ShardWingVisual.Ring(0.9, 0.07, 0xFF8A1E, 0xFFD890, 0.85f, 0.18),
			// 등 뒤 광원: Sun(반지름, 가운데 색, 중간 색, 바깥 색, 불투명도, 숨 쉬는 정도, 숨 쉬는 시간(초))
			new ShardWingVisual.Sun(1.7, 0xFFFBE8, 0xFFC24A, 0xFF9440, 0.75f, 0.06, 1.8),
			// 움직임: Motion(펼쳐지는 시간(초), 부서지는 시간(초), 떠다니는 높이, 떠다니는 주기(초), 총 쏠 때 밝아지는 정도)
			new ShardWingVisual.Motion(0.3, 0.3, 0.08, 3.2, 0.6f));

	/** 발포 중독증 발동 순간 몸 주변으로 퍼지는 붉은 빛 (BurstVisual 설명은 모미지 광폭화 참고). */
	static final BurstVisual FRENZY_BURST = new BurstVisual(TouhouMod.id("exia_frenzy_burst"), 0.35f,
			0xFF3A24, 0xFFB347, 5.0, 0.7, 2, 4, 1.2, 4.0, 1.2, 18);

	/**
	 * 발포 중독증 이펙트: Effects(날개, 퍼지는 빛, 발동 소리 (맑은 소리 포함), 날개가 펼쳐질 때 빛 가루 (density = 개수),
	 *                         빛 가루가 퍼지는 범위)
	 */
	static final FiringFrenzySkill.Effects FRENZY_FX = new FiringFrenzySkill.Effects(FRENZY_WINGS, FRENZY_BURST,
			SoundLayers.of(SoundFx.of(SoundEvents.BEACON_ACTIVATE, 1.0f, 1.4f),
					SoundFx.of(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, 1.6f),     // 날개가 펼쳐지는 맑은 소리
					SoundFx.of(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.8f, 1.8f),
					SoundFx.of(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 0.6f, 1.2f)),
			List.of(ParticleFx.of(new DustParticleOptions(0xFF2A1E, 1.1f), 50),
					ParticleFx.of(new DustParticleOptions(0xFFB347, 0.9f), 25),
					ParticleFx.of(ParticleTypes.END_ROD, 12)),
			1.4, FRENZY_BULLET_FX);

	/**
	 * 엑시아 조준점 (엑시아를 고른 플레이어 본인 화면에만, 클라이언트 {@code GunCrosshairHud}가 그림). 크기는 GUI 픽셀.
	 * 선 안쪽 간격과 궁극기 원 크기는 하늘 대청소의 실제 탄퍼짐으로 자동 계산된다 (아래 값은 최솟값).
	 */
	public static final GunCrosshair CROSSHAIR = new GunCrosshair(
			// Normal(색, 테두리 색, 불투명도, 테두리 두께, 가운데 점 크기, 선 길이, 선 굵기, 선 안쪽 간격 최솟값,
			//        쏠 때 벌어지는 최대 거리, 한 발마다 벌어지는 비율, 멈추면 초당 돌아오는 비율)
			new GunCrosshair.Normal(0xFFFFFF, 0x000000, 1.0f, 0.5, 1.0, 3.5, 1.0, 2.0, 2.5, 0.3, 2.5),
			// Hit(맞힘 색, 처치 색, X자 시작 거리, X자 선 길이, 굵기, 맞힘 표시 시간(초), 처치 표시 시간(초))
			new GunCrosshair.Hit(0xFFFFFF, 0xFF2A2A, 4.0, 3.0, 1.0, 0.2, 0.45),
			// Reload(차오른 색, 빈 부분 색, 빈 부분 불투명도, 반지름, 굵기)
			new GunCrosshair.Reload(0xFFFFFF, 0xFFFFFF, 0.25f, 5.0, 1.2),
			// Ultimate(색, 둘레 빛 색, 적중 시 반짝이는 색, 바뀌는 시간(초), 원 반지름 최솟값, 원 굵기, 둘레 빛 굵기,
			//          가운데 점 크기, 고리, 날개, 남은 탄 게이지, 적중 반짝임 시간(초), 날개 포함 최대 폭(화면 폭 비율))
			new GunCrosshair.Ultimate(0xFFFFFF, 0xFF6A5A, 0xFF2A2A, 0.3, 7.5, 1.0, 3.0, 1.3,
					// Halo(원 꼭대기에서 고리까지 높이, 가로 반지름(원 반지름 배율), 세로/가로 비율, 굵기, 불투명도)
					new GunCrosshair.Halo(4.0, 0.75, 0.28, 0.8, 0.9f),
					// Wings(한쪽 조각 수, 가장 아래 각도, 가장 위 각도(도, 0 = 수평), 원에서 떨어진 거리, 가장 짧은 길이,
					//       가장 긴 길이, 가장 굵은 곳 굵기, 불투명도, 둘레 빛 불투명도, 쏠 때 반짝이는 시간(초), 떨림(픽셀),
					//       파닥이는 각도(도), 한 번 파닥이는 시간(초))
					new GunCrosshair.Wings(5, -28.0, 40.0, 2.0, 11.0, 23.0, 2.3, 0.8f, 0.22f, 0.12, 0.0, 9.0, 1.6),
					// Ammo(게이지 색, 적을 때 색, 이 발 수 이하면 적을 때 색, 빈 부분 불투명도, 원에서 떨어진 거리, 굵기)
					new GunCrosshair.Ammo(0xFFE8C0, 0xFF3030, 20, 0.22f, 1.6, 1.3),
					0.18, 0.16));

	// ===================== 스킬 =====================

	/**
	 * 하늘 대청소 총.
	 * GunSpec(발사 간격(초), 사거리, 총알 속도(초당 블록), 사거리 끝 탄퍼짐 가로, 세로(블록), 총알 판정 크기,
	 *         탄창, 장전 시간(초), 쏘지 않고 들고 있으면 자동 장전되는 시간(초))
	 */
	public static final GunSkill SKY_SWEEP = new GunSkill(
			new GunSpec(0.1, 35.0, 100.0, 2.0, 2.0, 0.2, 35, 0.5, 5.0), SKY_SWEEP_FX);

	/**
	 * 발포 중독증.
	 * Stats(최대 지속 시간(초), 탄창, 기본 발사 속도 배율, 적 한 명당 더해지는 배율, 적을 세는 범위(블록), 맞힐 때마다 회복)
	 */
	public static final FiringFrenzySkill FIRING_FRENZY = new FiringFrenzySkill(SKY_SWEEP,
			new FiringFrenzySkill.Stats(10.0, 100, 1.5, 0.05, 20.0, 0.2f), FRENZY_FX);

	static {
		// 차슈 애플 파이: 총 발사 속도와 장전 속도도 같은 배율로 (이동, 공격 속도는 효과의 속성 수정치)
		GunSkill.addFireRateModifier(p -> p.hasEffect(ModEffects.CHASHU_APPLE_PIE) ? ModEffects.APPLE_PIE_MULTIPLIER : 1.0);
		GunSkill.addReloadSpeedModifier(p -> p.hasEffect(ModEffects.CHASHU_APPLE_PIE) ? ModEffects.APPLE_PIE_MULTIPLIER : 1.0);
	}

	// ===================== 캐릭터 정의 =====================

	/** 궁극기 게이지 최대치. */
	static final int ULTIMATE_GAUGE = 100;

	// 수치 순서: SkillStats(평타 배율, 스킬 배율, 고정 데미지). 모든 아이템의 좌클릭은 공통 평타 (공격력 × 1.0)
	public static CharacterDefinition create() {
		return CharacterDefinition.builder(ID, Origin.ARKNIGHTS)
				.maxHealth(20)
				.attack(5)
				.speedMultiplier(1.0)
				.attackSpeed(1.6)
				.ultimateGauge(ULTIMATE_GAUGE)

				// 하늘 대청소 (유지형, 이동 가능): 누르고 있으면 0.1초마다 한 발 (사거리 35, 초당 100블록, 공격력 × 0.15).
				// 탄창 35발, 다 쓰면 0.5초 장전 (발사, 아이템 변경 불가). 손을 떼면 0.2초 뒤부터 다시 쏠 수 있다 (내부 쿨타임)
				.skill("exia_sky_sweep", new SkillStats(1.0, 0.15, 0.0),
						SkillTiming.channel().movable().internalCooldown(0.2), SKY_SWEEP)

				// 차슈 애플 파이 (일반): 3초 동안 이동 속도, 공격 속도, 장전 속도, 발사 속도 1.2배. 내부 쿨타임 10초
				.skill("exia_chashu_apple_pie", new SkillStats(1.0, 0.0, 0.0), SkillTiming.normal().internalCooldown(10.0),
						new BuffSkill(ModEffects.CHASHU_APPLE_PIE, 3.0, ModEffects.APPLE_PIE_MULTIPLIER, APPLE_PIE_FX))

				// 발포 중독증 (궁극기, 게이지 100, 컷신 없음): 총으로 바꾸고 100발, 최대 10초, 발사 속도 1.5 + 적 × 0.05, 맞힐 때마다 회복
				.ultimate("exia_firing_frenzy", new SkillStats(1.0, 0.0, 0.0), FIRING_FRENZY)
				.build();
	}
}
