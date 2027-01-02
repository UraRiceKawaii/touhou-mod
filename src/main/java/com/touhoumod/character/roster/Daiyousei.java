package com.touhoumod.character.roster;

import com.touhoumod.TouhouMod;
import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.Origin;
import com.touhoumod.skill.AllyBlinkSkill;
import com.touhoumod.skill.HealAuraSkill;
import com.touhoumod.skill.ReviveGuardSkill;
import com.touhoumod.skill.SkillStats;
import com.touhoumod.skill.SkillTiming;
import com.touhoumod.skill.fx.BurstVisual;
import com.touhoumod.skill.fx.Cutscene;
import com.touhoumod.skill.fx.Cutscene.Shot;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.skill.fx.WingVisual;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

/** 대요정. 아군 회복, 아군에게 순간이동, 팀 전체 부활 보호 (대요정의 축복). */
public final class Daiyousei {
	private Daiyousei() {
	}

	// ===================== 이펙트 (파티클, 효과음은 여기서 바꾼다) =====================

	/**
	 * 광역 치유: 범위 원 테두리(연한 초록), 회복받는 아군 몸의 초록 반짝임, 시작 소리, 유지하는 동안 잔잔한 반복 소리.
	 * Effects(원 파티클, 원 1블록당 개수, 원 간격(틱), 반짝이 파티클, 반짝이 수, 반짝이 간격(틱),
	 *         시작 소리, 반복 소리, 반복 간격(틱))
	 */
	static final HealAuraSkill.Effects AREA_HEAL_FX = new HealAuraSkill.Effects(
			new DustParticleOptions(0xB8F5B0, 1.0f), 1.2, 4,
			ParticleTypes.HAPPY_VILLAGER, 2, 6,
			SoundFx.of(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 1.5f),
			SoundFx.of(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.35f, 1.6f), 20);

	/**
	 * 천무이행: 출발, 도착 위치에 안개처럼 흩어지는 흰색, 연두색 파티클과 짧은 소리.
	 * Effects(파티클 목록 (density = 개수), 퍼지는 범위, 출발 소리, 도착 소리)
	 */
	static final AllyBlinkSkill.Effects TENBU_FX = new AllyBlinkSkill.Effects(
			List.of(ParticleFx.of(ParticleTypes.CLOUD, 14),
					ParticleFx.of(new DustParticleOptions(0xFFFFFF, 1.4f), 18),
					ParticleFx.of(new DustParticleOptions(0xB6FF6A, 1.4f), 18)),
			0.45,
			SoundLayers.of(SoundFx.of(SoundEvents.CHORUS_FRUIT_TELEPORT, 0.5f, 1.5f)),
			SoundLayers.of(SoundFx.of(SoundEvents.CHORUS_FRUIT_TELEPORT, 0.6f, 1.7f),
					SoundFx.of(SoundEvents.AMETHYST_BLOCK_CHIME, 0.7f, 1.8f)));

	/**
	 * 대요정의 축복: 시전하는 동안 등에 나타나는 반투명 요정 날개 (클라이언트가 그림, 모두에게 보임).
	 * WingVisual(id, 시전자 1인칭 화면 불투명도 비율, 안쪽 색, 바깥쪽 색, 테두리 빛 색, 불투명도, 크기 배율,
	 *            펼쳐짐이 끝나는 시점(시전 시간 비율), 뒤로 젖히기가 끝나는 시점(이때부터 시전 끝까지 크게 파닥임),
	 *            파닥인 뒤 사라지는 시간(초))
	 */
	static final WingVisual BLESSING_WINGS = new WingVisual(TouhouMod.id("daiyousei_blessing_wings"), 0.35f,
			0xE8FFC8, 0x5FE05A, 0xD8FF9A, 0.55f, 2.0, 0.55, 0.8, 0.45);

	/**
	 * 대요정의 축복: 대요정 화면에서만 보이는 카메라 연출. 좌표는 (오른쪽, 위, 앞) 블록, 시간은 초.
	 * 뒤쪽 대각선 위로 올라가 등과 날개를 함께 비추고, 파닥이는 순간(1초) 살짝 줌인한 뒤 부드럽게 1인칭으로 돌아온다.
	 */
	static final Cutscene BLESSING_CUTSCENE = new Cutscene(TouhouMod.id("daiyousei_blessing_cutscene"),
			List.of(
					Shot.firstPerson(0.0),
					// 날개가 펼쳐지는 동안 뒤쪽 대각선 위로 빠져, 등과 양쪽 날개(크기 2배, 양옆 약 3블록, 높이 약 4블록)가 잘리지 않고 한 화면에 들어오게
					Shot.at(0.4, 2.6, 3.6, -6.8, 0.0, 1.9, 0.3, 80.0),
					// 뒤로 젖히는 동안 천천히 다가감
					Shot.at(0.8, 2.4, 3.4, -6.3, 0.0, 1.9, 0.3, 78.0),
					// 크게 파닥이는 순간 살짝 줌인
					Shot.at(1.0, 2.2, 3.2, -5.6, 0.0, 1.9, 0.3, 70.0),
					// 시전이 끝나면 부드럽게 1인칭으로
					Shot.firstPerson(1.45)),
			List.of(new Cutscene.Shake(1.0, 0.2, 0.8)));  // 파닥이는 순간 아주 작은 흔들림

	/**
	 * 대요정의 축복: 파닥이는 순간 대요정 주변에 크게 퍼지는 연두색 빛 (클라이언트가 그림).
	 * BurstVisual(id, 시전자 화면 불투명도 비율, 가운데 색, 바깥 빛 색, 고리 최대 반경, 고리 폭, 고리 수,
	 *             고리 간격(틱), 몸 빛 덩어리 반경, 빛기둥 높이, 빛기둥 굵기, 고리 하나가 퍼지는 시간(틱))
	 */
	static final BurstVisual BLESSING_BURST = new BurstVisual(TouhouMod.id("daiyousei_blessing"), 0.35f,
			0xF2FFD8, 0x9CFF5A, 14.0, 0.9, 3, 6, 1.6, 12.0, 1.6, 30);

	/** 대요정의 축복: 부활 보호를 받은 아군 한 명 한 명의 몸에서 위로 솟는 연두색 빛 (받은 사람 화면에서는 반투명). */
	static final BurstVisual BLESSING_GRANT = new BurstVisual(TouhouMod.id("daiyousei_blessing_grant"), 0.3f,
			0xF2FFD8, 0x9CFF5A, 1.3, 0.35, 1, 0, 0.55, 4.5, 1.6, 18);

	/**
	 * 대요정의 축복 이펙트.
	 * Effects(시전 시간(초), 날개, 카메라 연출, 카메라 연출 길이(초), 시전 소리, 파닥이는 순간 소리,
	 *         퍼지는 빛, 퍼지는 파티클 (density = 개수), 파티클 범위, 아군 몸에서 솟는 빛, 솟는 파티클 (density = 개수),
	 *         아군 위치 소리)
	 */
	static final ReviveGuardSkill.Effects BLESSING_FX = new ReviveGuardSkill.Effects(1.0, BLESSING_WINGS,
			BLESSING_CUTSCENE, 1.45,
			SoundLayers.of(
					SoundFx.of(SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 1.2f),      // 날개가 나타나는 맑은 소리
					SoundFx.of(SoundEvents.BEACON_ACTIVATE, 0.6f, 1.8f)),          // 빛이 차오름
			SoundLayers.of(
					SoundFx.of(SoundEvents.ELYTRA_FLYING, 0.5f, 1.8f),             // 크게 파닥이는 바람
					SoundFx.of(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2f, 1.0f),   // 넓게 울림
					SoundFx.of(SoundEvents.PLAYER_LEVELUP, 0.6f, 1.3f)),           // 밝은 마무리
			BLESSING_BURST,
			List.of(ParticleFx.of(new DustParticleOptions(0xB6FF6A, 2.0f), 80),
					ParticleFx.of(ParticleTypes.HAPPY_VILLAGER, 40),
					ParticleFx.of(ParticleTypes.END_ROD, 30)),
			2.5,
			BLESSING_GRANT,
			List.of(ParticleFx.of(ParticleTypes.END_ROD, 10),
					ParticleFx.of(ParticleTypes.HAPPY_VILLAGER, 8)),
			SoundLayers.of(SoundFx.of(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 1.6f)));

	// ===================== 캐릭터 정의 =====================

	/** 궁극기 게이지 최대치. 이만큼 차야 대요정의 축복을 쓸 수 있다. */
	static final int ULTIMATE_GAUGE = 120;

	// 수치 순서: SkillStats(평타 배율, 스킬 배율, 고정 데미지)
	// 사용 방식: SkillTiming.normal() = 우클릭하면 바로 발동 / SkillTiming.channel() = 누르고 있는 동안 계속, 떼면 끝 (유지형)
	// .internalCooldown(초) = 내부 쿨타임. 유지형은 유지가 끝난 순간부터 센다
	public static CharacterDefinition create() {
		return CharacterDefinition.builder("daiyousei", Origin.TOUHOU)
				.maxHealth(24)
				.attack(4)
				.speedMultiplier(1.0)
				.attackSpeed(1.6)
				.ultimateGauge(ULTIMATE_GAUGE)
				.teamOnly() // 아군 치유, 보호 스킬 위주: 개인전에서는 고를 수 없음

				// 광역 치유 (유지형): 누르고 있는 동안 대요정 주변 반경 5블록 안의 같은 팀(자신 포함) 체력을 0.5초마다 2씩 회복 (초당 4).
				// 최대 체력을 넘지 않고, 자연 회복 차단에 막히지 않는다. 회복받는 동안 "회복 중" 표시.
				// 유지 중 이동, 점프 불가 (시야는 자유). 데미지로는 끊기지 않고 CC에 걸리면 끊김. 끝난 뒤 내부 쿨타임 0.3초
				.skill("daiyousei_area_heal", new SkillStats(1.0, 0.0, 0.0), SkillTiming.channel().internalCooldown(0.3),
						new HealAuraSkill(5.0, 2.0, 0.5, AREA_HEAL_FX)) // 반경, 한 번 회복량, 회복 간격(초)

				// 천무이행 (일반): 커서로 가리킨 같은 팀 플레이어 바로 뒤 1블록으로 순간이동. 사거리 15블록, 가려진 아군 불가.
				// 조준 여유 0.6블록 (아군 몸 판정을 사방으로 넓힘). 아군을 못 가리키면 아무 일도 없고 쿨타임도 없음.
				// 도착 위치가 블록 안이면 가장 가까운 안전한 위치로. 상대 팀 부활 지역 안으로는 못 감. 내부 쿨타임 0.3초
				.skill("daiyousei_tenbu", new SkillStats(1.0, 0.0, 0.0), SkillTiming.normal().internalCooldown(0.3).movement(),
						new AllyBlinkSkill(15.0, 0.6, 1.0, TENBU_FX))

				// 대요정의 축복 (궁극기): 1초 시전 (고정됨, 스킬 봉인, 데미지로 안 끊김) 뒤 같은 팀 전원(자신 포함, 거리 상관없음)에게
				// 부활 보호 (1회용, 겹치지 않음).
				// 부활 보호가 있는 플레이어가 죽으면 그 자리에서 0.5초 뒤 최대 체력으로 부활 (킬, 데스로 치지 않음)
				.ultimate("daiyousei_blessing", new SkillStats(1.0, 0.0, 0.0), new ReviveGuardSkill(BLESSING_FX))
				.build();
	}
}
