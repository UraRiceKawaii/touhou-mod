package com.touhoumod.character.roster;

import com.touhoumod.TouhouMod;
import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.PlayerCharacterData;
import com.touhoumod.respawn.SpawnZones;
import com.touhoumod.skill.SkillStats;
import com.touhoumod.skill.SkillTiming;
import com.touhoumod.skill.fx.Cutscene;
import com.touhoumod.skill.fx.ShardWingVisual;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.skill.gun.GunCrosshair;
import com.touhoumod.skill.gun.GunHold;
import com.touhoumod.skill.gun.GunSkill;
import com.touhoumod.skill.gun.GunSpec;
import com.touhoumod.skill.gun.GunVisual;
import com.touhoumod.skill.lemuen.DriveSkill;
import com.touhoumod.skill.lemuen.MemorialSkill;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/**
 * 르무엔. 늘 휠체어에 앉아 있다. 저격총으로 짧게 쏘거나 조준해서 쏘고(르무엔의 수호총), 휠체어를 몰고(무인 조종 휠체어),
 * 모든 적의 머리 위로 탄을 떨어뜨린다(강제적인 추모).
 *
 * <p>휠체어와 앉은 자세는 캐릭터를 고른 동안 항상 보인다 (클라이언트 {@code wheelchair/}). 피격 판정과 눈높이는 서 있는 플레이어와 같다.
 */
public final class Lemuen {
	/** 캐릭터 id. */
	public static final String ID = "lemuen";

	private Lemuen() {
	}

	/** 르무엔을 고른 플레이어인지. 서버와 클라이언트 어디서나 쓸 수 있다. */
	public static boolean is(Player player) {
		CharacterDefinition definition = PlayerCharacterData.get(player);
		return definition != null && definition.id().equals(TouhouMod.id(ID));
	}

	// ===================== 이펙트 (모습, 효과음은 여기서 바꾼다) =====================

	/**
	 * 수호총 이펙트: 분홍 레이저 궤적이 0.5초 동안 남는다. 항목은 {@code Exia.SKY_SWEEP_FX}, {@code Exia.FRENZY_BULLET_FX}와 같고
	 * 마지막 trail = 지나간 길이 남는 시간(초).
	 */
	static final GunVisual RIFLE_FX = new GunVisual(TouhouMod.id("lemuen_guardian_rifle"), 0.7f,
			0xFF8FC8, 0.07, 10.0, 0xFFB4DC, 0.8,
			SoundFx.of(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.3f, 0.75f), 1,
			SoundFx.of(SoundEvents.CROSSBOW_LOADING_START, 0.9f, 0.8f),
			SoundFx.of(SoundEvents.CROSSBOW_LOADING_END, 0.9f, 0.9f),
			new GunVisual.Extras(3.5, 0xFF5FB0, 2.5, 6, 1.8, 1.2, 1.0, 0, 0.0, 0.0, 0)).trail(0.5);

	/** 무인 조종 휠체어 소리: Effects(주행 시작, 끝, 적과 부딪힘). 타이어와 순간부스트 소리는 클라이언트가 낸다. */
	static final DriveSkill.Effects DRIVE_FX = new DriveSkill.Effects(
			SoundLayers.of(SoundFx.of(SoundEvents.PISTON_EXTEND, 0.5f, 1.5f),
					SoundFx.of(SoundEvents.BEACON_ACTIVATE, 0.6f, 1.9f)),
			SoundLayers.of(SoundFx.of(SoundEvents.PISTON_CONTRACT, 0.5f, 1.3f),
					SoundFx.of(SoundEvents.BEACON_DEACTIVATE, 0.5f, 1.8f)),
			SoundLayers.of(SoundFx.of(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 1.0f),
					SoundFx.of(SoundEvents.ANVIL_LAND, 0.25f, 1.7f)));

	/**
	 * 강제적인 추모 날개: 엑시아 발포 중독증 날개와 같은 구조의 하얀 깨진 조각. 각 항목 설명은 {@code Exia.FRENZY_WINGS}와
	 * {@link ShardWingVisual}.
	 */
	static final ShardWingVisual MEMORIAL_WINGS = new ShardWingVisual(TouhouMod.id("lemuen_memorial_wings"),
			new ShardWingVisual.Layout(9.0, 4.3, 2.6, 0.62, 0.55, 16.0, 0.16, true, 0x1E3E7L),
			new ShardWingVisual.Shards(11, -38.0, 62.0, 3.0, 1.05, 1.6, 0.7, 0.97, 0.18, 0.5, 3, 0.3, 1.2, 0.8),
			// 불꽃이 아니라 깨진 유리처럼: 거의 갈라지거나 휘지 않는다
			new ShardWingVisual.Split(0.25, 2, 2, 0.5, 0.7, 10.0, 1, 0.14, 3.0, 0.02),
			new ShardWingVisual.Palette(0xFFD3EA, 0xF6F4FF, 0xFFFFFF, 0xFFFFFF, 0.92f, 0.35f, 0.9f, 0.25f, 0.25f),
			new ShardWingVisual.Flecks(12, 0.35, 1.0, 0.25, 0.8, 0.07, 0.16),
			new ShardWingVisual.Ghosts(2, 0.3, 4.0, 1.05, 0xFFC4E4, 0.2f),
			new ShardWingVisual.Lightning(0, 0.0, 0.0, 0.5, 0.8, 0.3, 30.0, 0, 0.03, 0xFFFFFF, 0xFFD0EA, 0.0f, 3),
			new ShardWingVisual.Arc(2.1, 60.0, -24.0, 0.05, 4, 0.5, 0xFFC0E0, 0xFFFFFF, 0.7f),
			new ShardWingVisual.Ring(0.8, 0.05, 0xFFE6F4, 0xFFFFFF, 0.8f, 0.16),
			new ShardWingVisual.Sun(1.4, 0xFFFFFF, 0xFFDDF0, 0xFFB8DC, 0.55f, 0.05, 1.8),
			new ShardWingVisual.Motion(0.25, 0.45, 0.05, 3.2, 0.0f));

	/**
	 * 강제적인 추모 컷신 (1초): 르무엔이 하늘을 겨누는 모습을 아래에서 올려다본 뒤, 원이 모두 보이는 약간 비스듬한 높은 시점에서
	 * 탄이 떨어지는 모습. 앞부분 좌표는 시전자 기준, {@link Cutscene.Scene} 좌표는 원들의 가운데 기준
	 * (흩어진 만큼 자동으로 멀어진다).
	 */
	static final Cutscene MEMORIAL_CUTSCENE = new Cutscene(TouhouMod.id("lemuen_forced_memorial"),
			List.of(
					Cutscene.Shot.at(0.0, 1.7, 1.0, 2.5, 0.0, 1.5, 0.0, 65.0),
					Cutscene.Shot.at(0.5, 1.2, 0.5, 2.1, 0.0, 2.3, 0.0, 60.0),
					Cutscene.Shot.at(1.0, 1.2, 0.5, 2.1, 0.0, 2.3, 0.0, 60.0)),
			List.of(new Cutscene.Shake(1.0, 0.35, 2.5)), null,
			new Cutscene.Scene(0.48, List.of(
					Cutscene.Shot.at(0.48, 7.0, 3.5, -14.0, 0.0, 10.5, 0.0, 84.0),
					Cutscene.Shot.at(1.0, 6.5, 4.0, -13.0, 0.0, 3.5, 0.0, 78.0))));

	/** 조준경을 쓰지 않을 때의 조준점: 조준경 그림과 같은 하얀 수정 조각과 분홍 고리. 안쪽 간격 = 실제 탄퍼짐. */
	public static final GunCrosshair CROSSHAIR = new GunCrosshair(
			new GunCrosshair.Normal(0xFFFFFF, 0x3A1030, 1.0f, 0.5, 1.0, 3.5, 1.0, 4.0, 3.0, 1.0, 2.0),
			new GunCrosshair.Hit(0xFFD0EA, 0xFF2A5E, 5.0, 3.5, 1.0, 0.25, 0.5),
			new GunCrosshair.Reload(0xFFFFFF, 0xFFC0E4, 0.3f, 6.0, 1.0), null)
			// Crystal(색, 둘레 빛 색, 가운데 점, 조각 길이, 조각 굵기, 고리 굵기, 고리 조각 길이(도), 고리 불투명도, 쏠 때 벌어지는 거리)
			.crystal(new GunCrosshair.Crystal(0xFFFFFF, 0xFF7CC0, 1.2, 8.0, 1.7, 0.7, 44.0, 0.85f, 4.0));

	// ===================== 스킬 =====================

	/**
	 * 르무엔의 수호총.
	 * GunSpec(발사 간격(초), 사거리, 총알 속도(초당 블록), 사거리 끝 탄퍼짐 가로, 세로(블록, 조준하지 않을 때만), 총알 판정 크기,
	 *         탄창, 장전 시간(초), 쏘지 않고 들고 있으면 자동 장전되는 시간(초))
	 * Scope(이보다 오래 누르면 조준(초), 확대 배율, 쏠 수 없는 곳)
	 */
	public static final GunSkill GUARDIAN_RIFLE = new GunSkill(
			new GunSpec(1.5, 100.0, 200.0, 6.0, 6.0, 0.2, 5, 3.0, 10.0), RIFLE_FX)
			.scoped(new GunSkill.Scope(0.2, 4.0, SpawnZones::inOwnArea))
			.hold(new GunHold(30.5f, 0.5f, false)); // 손에 드는 그림의 총구 끝

	/**
	 * 무인 조종 휠체어. 가속, 감속, 회전, 드리프트 느낌은 {@code DriveTuning}(설정 파일)에 있다.
	 * Stats(주행 시간(초), 최고 속도(이동속도 계수), 순간부스트 배율, 원래 속도로 돌아오는 시간(초), 순간부스트를 쓸 수 있는 시간(초),
	 *       부딪힌 적이 밀려나는 거리, 떠오르는 속도(틱당 블록), 같은 적을 다시 미는 간격(초))
	 */
	public static final DriveSkill DRIVE = new DriveSkill(
			new DriveSkill.Stats(10.0, 2.5, 1.2, 0.7, 1.0, 1.0, 0.25, 1.0), DRIVE_FX);

	/** 강제적인 추모. Stats(탄이 떨어질 때까지(초), 원 반지름, 맞는 높이), Effects(날개, 시전, 조준점, 떨어지는 소리). */
	public static final MemorialSkill FORCED_MEMORIAL = new MemorialSkill(
			new MemorialSkill.Stats(1.0, 2.5, 3.0),
			new MemorialSkill.Effects(MEMORIAL_WINGS,
					SoundLayers.of(SoundFx.of(SoundEvents.AMETHYST_BLOCK_CHIME, 1.4f, 0.8f),
							SoundFx.of(SoundEvents.BEACON_ACTIVATE, 1.0f, 1.6f)),
					SoundLayers.of(SoundFx.of(SoundEvents.BEACON_POWER_SELECT, 0.9f, 1.7f)),
					SoundLayers.of(SoundFx.of(SoundEvents.GENERIC_EXPLODE, 1.2f, 1.2f),
							SoundFx.of(SoundEvents.AMETHYST_CLUSTER_BREAK, 1.2f, 0.7f))),
			MEMORIAL_CUTSCENE);

	// ===================== 캐릭터 정의 =====================

	// 수치 순서: SkillStats(평타 배율, 스킬 배율, 고정 데미지)
	public static CharacterDefinition create() {
		return CharacterDefinition.builder(ID)
				.maxHealth(16)
				.attack(8)
				.speedMultiplier(0.6)
				.attackSpeed(1.2)
				.ultimateGauge(80)

				// 르무엔의 수호총 (유지형, 이동 가능): 짧게 누르면 퍼지는 한 발, 오래 누르면 조준 (좌클릭 발사). 공격력 × 1.0
				.skill("lemuen_guardian_rifle", new SkillStats(1.0, 1.0, 0.0),
						SkillTiming.channel().movable().internalCooldown(0.0), GUARDIAN_RIFLE)

				// 무인 조종 휠체어 (이동 스킬: 속박 중에는 못 씀): 10초 동안 주행. 내부 쿨타임 20초 (발동한 순간부터)
				.skill("lemuen_auto_wheelchair", new SkillStats(1.0, 0.0, 0.0),
						SkillTiming.normal().movement().internalCooldown(20.0), DRIVE)

				// 강제적인 추모 (궁극기, 게이지 80, 컷신 있음): 1초 뒤 모든 적의 발밑 원에 공격력 × 1.5
				.ultimate("lemuen_forced_memorial", new SkillStats(1.0, 1.5, 0.0), FORCED_MEMORIAL)
				.build();
	}
}
