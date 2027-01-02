package com.touhoumod.character.roster;

import com.touhoumod.TouhouMod;
import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.Origin;
import com.touhoumod.skill.GazeCurseSkill;
import com.touhoumod.skill.ProjectileSpec;
import com.touhoumod.skill.RopePullSkill;
import com.touhoumod.skill.SkillStats;
import com.touhoumod.skill.SkillTiming;
import com.touhoumod.skill.StalkSkill;
import com.touhoumod.skill.fx.GazeEyeVisual;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.RopeVisual;
import com.touhoumod.skill.fx.SlashVisual;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.skill.fx.SoundLayers;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

/** 코메이지 코이시. 투명해져 다가가 기습하고(당신의 뒤에 있어요), 밧줄로 끌어오고(캐치 앤드 로즈), 무의식의 시선으로 묶는다. */
public final class Koishi {
	private Koishi() {
	}

	// ===================== 이펙트 (파티클, 효과음, 모습은 여기서 바꾼다) =====================

	/**
	 * 기습할 때 대상 앞에 번쩍이는 보라색 베기 (클라이언트가 그림).
	 * SlashVisual(id, 시전자 화면 불투명도 비율, 가운데 색, 바깥 빛 색, 반지름, 두께, 그어지는 각도(도), 기운 각도(도), 보이는 시간(틱))
	 */
	static final SlashVisual AMBUSH_SLASH = new SlashVisual(TouhouMod.id("koishi_ambush_slash"), 0.5f,
			0xF3E6FF, 0x9B4DE0, 1.1, 0.22, 150.0, 35.0, 7);

	/**
	 * 당신의 뒤에 있어요 이펙트.
	 * Effects(발밑 파티클 (density = 한 번에 개수), 간격(틱), 퍼지는 범위, 투명화 순간 소리(본인만),
	 *         베기 모습, 기습 파티클 (density = 개수), 기습 소리)
	 */
	static final StalkSkill.Effects STALK_FX = new StalkSkill.Effects(
			ParticleFx.of(new DustParticleOptions(0xC9A6F0, 0.7f), 2), 2, 0.25,
			SoundLayers.of(SoundFx.of(SoundEvents.ILLUSIONER_MIRROR_MOVE, 0.7f, 1.4f),
					SoundFx.of(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 1.6f)),
			AMBUSH_SLASH,
			List.of(ParticleFx.of(new DustParticleOptions(0x9B4DE0, 1.2f), 18),
					ParticleFx.of(ParticleTypes.WITCH, 10)),
			SoundLayers.of(SoundFx.of(SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.8f),
					SoundFx.of(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.8f, 1.3f),
					SoundFx.of(SoundEvents.ILLUSIONER_CAST_SPELL, 0.5f, 1.6f)));

	/**
	 * 캐치 앤드 로즈: 보라색 밧줄과 밧줄 끝의 동그란 보라색 눈 (클라이언트가 그림).
	 * 날아가는 동안 눈꺼풀이 감겨 있고, 맞는 순간 번쩍 떠지며 빛난 뒤 끌어당기는 동안 대상을 바라본다.
	 * RopeVisual(id, 시전자 화면 불투명도 비율, 밧줄 색, 밧줄 빛 색, 밧줄 굵기, 빛 굵기, 날아갈 때 출렁임,
	 *            눈알 지름, 눈알 색, 눈알 테두리 색, 눈꺼풀 선 색, 흰자 색, 눈동자 색, 눈 뜨는 시간(틱),
	 *            번쩍임 색, 번쩍임 시간(틱), 번쩍임 크기(눈알 대비), 끝난 뒤 사라지는 시간(틱))
	 */
	static final RopeVisual ROSE_ROPE = new RopeVisual(TouhouMod.id("koishi_rose_rope"), 0.6f,
			0x8A3FD1, 0xC79BFF, 0.06, 0.16, 0.12,
			0.42, 0x9C5BE0, 0x4A1F78, 0x2A0C45, 0xF6EEFF, 0x1A0526, 3,
			0xF1DCFF, 6, 3.0, 5);

	/**
	 * 캐치 앤드 로즈 이펙트.
	 * Effects(밧줄 모습, 던지는 소리, 맞는 순간 휘감기는 소리, 벽에 맞아 사라지는 소리)
	 */
	static final RopePullSkill.Effects ROSE_FX = new RopePullSkill.Effects(ROSE_ROPE,
			SoundFx.of(SoundEvents.FISHING_BOBBER_THROW, 0.8f, 0.8f),
			SoundLayers.of(SoundFx.of(SoundEvents.LEAD_TIED, 1.0f, 0.9f),
					SoundFx.of(SoundEvents.WEEPING_VINES_PLACE, 1.0f, 0.8f),
					SoundFx.of(SoundEvents.FISHING_BOBBER_RETRIEVE, 0.8f, 1.2f)),
			SoundFx.of(SoundEvents.LEAD_BREAK, 0.6f, 1.2f));

	/**
	 * 지금 당신의 곁으로 갈게: 대상 머리 위에 천천히 떠지는 큰 검은 눈, 당한 본인 화면 연출 (클라이언트가 그림).
	 * GazeEyeVisual(id, 당한 본인 1인칭 불투명도 비율, 테두리 색, 눈 안쪽 색, 눈동자 둘레 색, 눈동자 색, 빛 색,
	 *               너비, 높이, 머리 위 높이, 내려다보는 각도(도), 떠지는 시간(초), 감기는 시간(초),
	 *               화면 가운데 눈 시간(초), 화면 눈 너비(화면 너비 비율), 화면 가장자리 색, 가장자리 불투명도,
	 *               가장자리 폭(화면 짧은 변 비율))
	 */
	static final GazeEyeVisual GAZE_EYE = new GazeEyeVisual(TouhouMod.id("koishi_gaze_eye"), 0.25f,
			0x9B4DE0, 0x050008, 0x2B0B45, 0x000000, 0x7A2CC8,
			1.8, 0.85, 1.1, 30.0, 1.2, 0.5,
			0.5, 0.55, 0x2A0A40, 0.55f, 0.22);

	/**
	 * 지금 당신의 곁으로 갈게 이펙트.
	 * Effects(눈 모습, 시전자 위치 소리, 대상 위치 소리, 실 파티클 (density = 가닥마다 한 번에 찍는 점 수),
	 *         실 가닥 수, 간격(틱), 몸 둘레 거리, 초당 감기는 바퀴)
	 */
	static final GazeCurseSkill.Effects GAZE_FX = new GazeCurseSkill.Effects(GAZE_EYE,
			SoundLayers.of(SoundFx.of(SoundEvents.ILLUSIONER_CAST_SPELL, 1.0f, 0.7f),
					SoundFx.of(SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 0.6f)),
			SoundLayers.of(SoundFx.of(SoundEvents.ELDER_GUARDIAN_CURSE, 0.6f, 1.3f),
					SoundFx.of(SoundEvents.WARDEN_HEARTBEAT, 1.2f, 0.8f)),
			List.of(ParticleFx.of(new DustParticleOptions(0x9B4DE0, 0.6f), 4),
					ParticleFx.of(new DustParticleOptions(0xD7B8FF, 0.45f), 2)),
			3, 1, 0.55, 0.6);

	// ===================== 스킬 (CC 사망 테스트도 쓴다) =====================

	/**
	 * 캐치 앤드 로즈 스킬 ({@code /touhou cctest rose_pull}도 쓴다).
	 * 밧줄 투사체: ProjectileSpec(속도 초당 10, 사거리 10, 판정 가로, 세로, 높이, 첫 대상에서 멈춤),
	 * 끌어당기는 속도 초당 10블록, 코이시 앞 1블록까지.
	 */
	public static final RopePullSkill CATCH_AND_ROSE = new RopePullSkill(
			new ProjectileSpec(10.0, 10.0, 0.5, 0.5, 0.5, true), 10.0, 1.0, ROSE_FX);

	// ===================== 캐릭터 정의 =====================

	/** 궁극기 게이지 최대치. 이만큼 차야 "지금 당신의 곁으로 갈게"를 쓸 수 있다. */
	static final int ULTIMATE_GAUGE = 80;

	// 수치 순서: SkillStats(평타 배율, 스킬 배율, 고정 데미지)
	// 사용 방식: SkillTiming.normal() = 우클릭하면 바로 발동 / SkillTiming.channel() = 누르고 있는 동안 계속, 떼면 끝 (유지형)
	// .movable() = 유지 중에도 이동, 점프 가능. .internalCooldown(초) = 내부 쿨타임 (1초 이상이면 핫바에 표시)
	public static CharacterDefinition create() {
		return CharacterDefinition.builder("koishi", Origin.TOUHOU)
				.maxHealth(14)
				.attack(4)
				.speedMultiplier(1.2)
				.attackSpeed(1.6)
				.ultimateGauge(ULTIMATE_GAUGE)

				// 당신의 뒤에 있어요 (유지형, 유지 중 이동 가능): 누르고 있는 동안 이동속도 1.4배.
				// 2초 이상 유지하면 투명화. 투명화 상태에서 떼면 2블록 안 가장 가까운 상대 한 명에게 공격력 x 2.0 + 0.5초 기절.
				// 유지 중 상대에게 맞거나 CC(속박 포함)에 걸리거나 점령 시도를 시작하면 바로 끊김 (투명화 풀림, 기습 없음). 내부 쿨타임 0.3초
				.skill("koishi_behind_you", new SkillStats(1.0, 2.0, 0.0),
						SkillTiming.channel().movable().internalCooldown(0.3),
						new StalkSkill(2.0, 2.0, 0.5, STALK_FX)) // 투명화까지(초), 기습 범위(블록), 기절(초)

				// 캐치 앤드 로즈 (일반): 밧줄(초당 10블록)을 던져 처음 맞은 상대에게 공격력 x 1.0, 기절시켜 코이시 앞 1블록까지 초당 10블록으로 끌어당김.
				// 도착하거나 벽에 막히면 기절이 풀림. 내부 쿨타임 5초
				.skill("koishi_catch_and_rose", new SkillStats(1.0, 1.0, 0.0), SkillTiming.normal().internalCooldown(5.0),
						CATCH_AND_ROSE)

				// 지금 당신의 곁으로 갈게 (궁극기, 게이지 80): 커서로 가리킨 상대 한 명 (사거리 30, 벽 너머 불가, 커서 근처 여유 0.8블록).
				// 5초 동안 걷기 이동속도 0.1배, 공격속도 0.1, 침묵. 대상이 없으면 발동하지 않고 게이지도 그대로
				.ultimate("koishi_by_your_side", new SkillStats(1.0, 0.0, 0.0),
						new GazeCurseSkill(30.0, 0.8, 5.0, GAZE_FX))
				.build();
	}
}
