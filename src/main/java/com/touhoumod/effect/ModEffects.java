package com.touhoumod.effect;

import com.touhoumod.character.roster.Hoshino;
import com.touhoumod.TouhouMod;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.util.Ticks;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.List;
import java.util.function.UnaryOperator;

/**
 * 여러 캐릭터가 같이 쓰는 상태 효과.
 * 스킬에서는 {@link #apply(LivingEntity, Holder, double)}로 건다. 초로 받아 틱(1초 = 20틱)으로 바꿔 적용한다.
 */
public final class ModEffects {
	/** 고정됨, 충전 중, 행동 불가가 거는 이동 속도 감소(-100%)의 id. 시야각 계산에서는 빼고 센다 ({@link #movementSpeedForFov}). */
	private static final Identifier ROOTED_SPEED_ID = TouhouMod.id("effect.rooted.speed");
	private static final Identifier ACTION_LOCK_SPEED_ID = TouhouMod.id("effect.action_lock.speed");
	private static final Identifier STUNNED_SPEED_ID = TouhouMod.id("effect.stunned.speed");
	private static final Identifier REVIVING_SPEED_ID = TouhouMod.id("effect.reviving.speed");
	private static final Identifier BOUND_SPEED_ID = TouhouMod.id("effect.bound.speed");
	private static final Identifier DAZED_SPEED_ID = TouhouMod.id("effect.dazed.speed");
	private static final Identifier CAMERA_MODE_SPEED_ID = TouhouMod.id("effect.camera_mode.speed");
	/** 광폭화의 공격력 증가 수정자 id. */
	private static final Identifier BERSERK_ATTACK_ID = TouhouMod.id("effect.berserk.attack");
	/** 광폭화가 올리는 공격력 비율 (0.5 = +50%). 레벨 배율까지 곱해진 현재 공격력에 곱해진다. */
	public static final double BERSERK_ATTACK_BONUS = 0.5;
	/** 무의식의 시선이 거는 걷기 이동 속도 감소 id. 시야각 계산에서는 뺀다. */
	private static final Identifier GAZED_SPEED_ID = TouhouMod.id("effect.unconscious_gaze.speed");
	/** 무의식의 시선 중 걷기 이동 속도 배율 (0.1 = 원래의 0.1배). */
	public static final double GAZED_SPEED_MULTIPLIER = 0.1;
	/** 숨어 다가가기(코이시 "당신의 뒤에 있어요" 유지 중)의 이동 속도 증가 id와 비율 (0.4 = 1.4배). 시야각에 반영된다. */
	private static final Identifier STALKING_SPEED_ID = TouhouMod.id("effect.stalking.speed");
	public static final double STALKING_SPEED_BONUS = 0.4;
	/** 이동 속도를 줄이지만 시야각(화면 확대)에는 반영하지 않는 수정자들. */
	private static final Identifier SHIELD_WALL_SPEED_ID = TouhouMod.id("effect.shield_wall.speed");
	private static final Identifier BREAKTHROUGH_SPEED_ID = TouhouMod.id("effect.breakthrough.speed");
	private static final Identifier SNOW_SLOW_SPEED_ID = TouhouMod.id("effect.snow_slow.speed");
	/** 눈(텐시의 날씨)에 맞은 동안 이동 속도 배율 (0.01 = 99% 감소). 공중 이동에도 똑같이 적용된다. */
	public static final double SNOW_SLOW_MULTIPLIER = 0.01;
	/** 띄워짐 중 공중 이동 속도 배율. */
	public static final double LAUNCHED_AIR_SPEED = 0.5;
	private static final Identifier SCOPED_SPEED_ID = TouhouMod.id("effect.scoped.speed");
	/** 조준경으로 조준하는 동안 이동 속도 배율 (공중 포함). */
	public static final double SCOPED_SPEED_MULTIPLIER = 0.5;
	private static final List<Identifier> NO_FOV_SPEED_IDS = List.of(ROOTED_SPEED_ID, ACTION_LOCK_SPEED_ID,
			STUNNED_SPEED_ID, REVIVING_SPEED_ID, BOUND_SPEED_ID, DAZED_SPEED_ID, CAMERA_MODE_SPEED_ID, GAZED_SPEED_ID,
			SHIELD_WALL_SPEED_ID, BREAKTHROUGH_SPEED_ID, SNOW_SLOW_SPEED_ID, SCOPED_SPEED_ID);

	/**
	 * 고정됨: 이동, 점프 불가 + 넉백 무시 + 시야 고정.
	 * 클라이언트: 이동 입력 차단(KeyboardInputMixin), 시야 회전 차단(EntityTurnMixin).
	 * 서버: 고정 위치와 시선을 벗어나면 되돌림(RootedEnforcer).
	 */
	public static final Holder<MobEffect> ROOTED = register("rooted", rule -> rule.hiddenWhile(() -> ModEffects.GUARD),
			new ModMobEffect(MobEffectCategory.HARMFUL, 0x8A8A8A)
					.addAttributeModifier(Attributes.MOVEMENT_SPEED, ROOTED_SPEED_ID,
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(Attributes.JUMP_STRENGTH, TouhouMod.id("effect.rooted.jump"),
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(Attributes.KNOCKBACK_RESISTANCE, TouhouMod.id("effect.rooted.knockback"),
							1.0, AttributeModifier.Operation.ADD_VALUE));

	/** 피해 상한: 받는 데미지가 GUARD_DAMAGE_CAP을 넘으면 그 값으로 줄어든다 (GuardDamageMixin). */
	public static final Holder<MobEffect> GUARD = register("guard", rule -> rule,
			new ModMobEffect(MobEffectCategory.BENEFICIAL, 0xC0D8FF));

	/**
	 * 충전 중 행동 제한: 충전 스킬을 충전하는 동안 걸린다 ({@link com.touhoumod.skill.SkillCasts}).
	 * 이동, 점프, 평타, 스킬 사용 불가. 시야는 돌릴 수 있다 (고정됨과 다름).
	 * (여러 캐릭터가 상대에게 거는 "행동 불가"는 {@link #STUNNED}. 이것은 충전 진행 전용이다.)
	 * 클라이언트: 이동 입력 차단(KeyboardInputMixin). 평타는 ModEvents, 스킬은 SkillItem이 막는다.
	 * 지속 시간 없이 걸고, 충전이 끝나면(발동, 취소) SkillCasts가 지운다.
	 */
	public static final Holder<MobEffect> ACTION_LOCK = register("action_lock", rule -> StatusDisplay.Rule.internal(),
			new ModMobEffect(MobEffectCategory.HARMFUL, 0x6A6A80)
					.addAttributeModifier(Attributes.MOVEMENT_SPEED, ACTION_LOCK_SPEED_ID,
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(Attributes.JUMP_STRENGTH, TouhouMod.id("effect.action_lock.jump"),
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

	/**
	 * 유지 중 걷기 (내부용, {@link com.touhoumod.skill.SkillTiming#walkable}): 유지형 스킬을 누르고 있는 동안 느리게 걸을 수만 있다.
	 * 점프, 달리기, 평타, 다른 스킬 불가. 걷는 속도는 아이템의 사용 중 감속(UseEffects)으로 줄인다 ({@code ModItems}).
	 * 클라이언트: 점프, 달리기 입력 차단(KeyboardInputMixin). 유지가 끝나면 SkillCasts가 지운다.
	 */
	public static final Holder<MobEffect> HELD_WALK = register("held_walk", rule -> StatusDisplay.Rule.internal(),
			new ModMobEffect(MobEffectCategory.NEUTRAL, 0x6A6A80)
					.addAttributeModifier(Attributes.JUMP_STRENGTH, TouhouMod.id("effect.held_walk.jump"),
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

	/**
	 * 행동 불가 (여러 캐릭터 공용): 이동, 점프, 평타, 스킬, 궁극기 모두 불가. 시야는 돌릴 수 있다.
	 * 걸 때와 풀 때는 {@link Stuns}를 쓴다 (걸리는 순간 쓰던 충전, 돌진, 방어 자세를 취소한다).
	 * 플레이어 클라이언트: 이동 입력 차단(KeyboardInputMixin). 평타는 ModEvents, 스킬과 궁극기는 SkillItem이 막는다.
	 * 몹: 인공지능(이동, 공격)이 멈춘다(MobStunMixin).
	 */
	public static final Holder<MobEffect> STUNNED = register("stunned", rule -> rule,
			new ModMobEffect(MobEffectCategory.HARMFUL, 0xC8A040)
					.addAttributeModifier(Attributes.MOVEMENT_SPEED, STUNNED_SPEED_ID,
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(Attributes.JUMP_STRENGTH, TouhouMod.id("effect.stunned.jump"),
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

	/** 스킬 봉인: 스킬 아이템 우클릭 사용 불가 (SkillItem.use). */
	public static final Holder<MobEffect> SKILL_LOCK = register("skill_lock", rule -> StatusDisplay.Rule.internal(),
			new ModMobEffect(MobEffectCategory.HARMFUL, 0x553366));

	/**
	 * 회복 중: 광역 치유 범위 안에서 회복받는 동안 (표시용). 아주 짧게 걸고 회복할 때마다 다시 걸어서,
	 * 범위를 벗어나거나 유지가 끝나면 바로 사라진다. 남은 시간 숫자는 보이지 않는다.
	 */
	public static final Holder<MobEffect> HEALING = register("healing", rule -> rule.noTimer(),
			new ModMobEffect(MobEffectCategory.BENEFICIAL, 0x7CE07C));

	/**
	 * 부활 보호 (대요정 "대요정의 축복"): 시간 제한 없이 유지되다가, 한 번 죽으면 그 자리에서 부활하고 사라지는 1회용 효과.
	 * 처리는 {@link com.touhoumod.respawn.ReviveGuards}.
	 */
	public static final Holder<MobEffect> REVIVE_GUARD = register("revive_guard", rule -> rule,
			new ModMobEffect(MobEffectCategory.BENEFICIAL, 0xB6FF6A));

	/**
	 * 부활 대기 (내부용): 부활 보호가 발동해 다시 일어나기를 기다리는 동안. 이동, 점프, 평타, 스킬, 궁극기 불가,
	 * 데미지를 받지 않는다. 버프창에 보이지 않고 CC도 아니다.
	 */
	public static final Holder<MobEffect> REVIVING = register("reviving", rule -> StatusDisplay.Rule.internal(),
			new ModMobEffect(MobEffectCategory.NEUTRAL, 0xB6FF6A)
					.addAttributeModifier(Attributes.MOVEMENT_SPEED, REVIVING_SPEED_ID,
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(Attributes.JUMP_STRENGTH, TouhouMod.id("effect.reviving.jump"),
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

	/**
	 * 속박 (여러 캐릭터 공용, 나쁜 효과): 이동, 점프, 이동 스킬(스킬 사용 방식에 {@code .movement()}가 붙은 스킬) 불가.
	 * 평타, 이동이 아닌 스킬, 궁극기는 쓸 수 있고 시야도 돌릴 수 있다. 유지형 스킬을 끊지 않는다 (CC로 치지 않음).
	 * 걸 때는 {@link Binds}를 쓴다 (걸리는 순간 진행 중인 이동 스킬을 멈춘다).
	 */
	public static final Holder<MobEffect> BOUND = register("bound", rule -> rule.notCrowdControl(),
			new ModMobEffect(MobEffectCategory.HARMFUL, 0x6FA8DC)
					.addAttributeModifier(Attributes.MOVEMENT_SPEED, BOUND_SPEED_ID,
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(Attributes.JUMP_STRENGTH, TouhouMod.id("effect.bound.jump"),
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

	/**
	 * 기절 (여러 캐릭터 공용, 나쁜 효과, CC): 이동, 점프, 평타, 스킬, 궁극기 모두 불가, 시야도 돌릴 수 없다.
	 * 걸 때는 {@link Dazes}를 쓴다 (걸리는 순간 유지형 스킬, 충전, 돌진, 방어 자세 등을 끊는다).
	 * 머리 위에 별이 돈다 (클라이언트가 그림, {@link StatusMarkers}). 몹은 인공지능이 멈춘다 (MobStunMixin).
	 * (마리사 그라운드 윙에 잡힌 상대에게 거는 "행동 불가" {@link #STUNNED}와는 다른 효과다.)
	 */
	public static final Holder<MobEffect> DAZED = register("dazed", rule -> rule,
			new ModMobEffect(MobEffectCategory.HARMFUL, 0xFFD34A)
					.addAttributeModifier(Attributes.MOVEMENT_SPEED, DAZED_SPEED_ID,
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(Attributes.JUMP_STRENGTH, TouhouMod.id("effect.dazed.jump"),
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

	/**
	 * 사진 속 멈춤 (내부용, 하타테 "풀 파노라마 샷"에 찍힌 기절에만 같이 걸린다): 그 자리에 완전히 멈춘다.
	 * 중력 없음(공중이면 그 높이에 떠 있음), 속도 0, 넉백 없음. 처리와 풀림은 {@link PhotoFreezes}.
	 */
	public static final Holder<MobEffect> PHOTO_FREEZE = register("photo_freeze", rule -> StatusDisplay.Rule.internal(),
			new ModMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF)
					.addAttributeModifier(Attributes.KNOCKBACK_RESISTANCE, TouhouMod.id("effect.photo_freeze.knockback"),
							1.0, AttributeModifier.Operation.ADD_VALUE));

	/**
	 * 카메라 모드 (내부용, 하타테 "풀 파노라마 샷"): 이동 속도 50%, 평타와 궁극기가 아닌 스킬 불가.
	 * 걸려 있는 동안 하타테 화면이 카메라 화면(뷰파인더)으로 바뀐다. 처리는 {@code PanoramaShotSkill}.
	 */
	public static final Holder<MobEffect> CAMERA_MODE = register("camera_mode", rule -> StatusDisplay.Rule.internal(),
			new ModMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF)
					.addAttributeModifier(Attributes.MOVEMENT_SPEED, CAMERA_MODE_SPEED_ID,
							-0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

	/**
	 * 방어 태세 (모미지 "익스펠리즈 가나안"): 유지하는 동안 받는 모든 데미지가 줄어든다 (GuardDamageMixin).
	 * 줄어드는 비율과 막는 소리는 {@code DefenseStanceSkill}. 유지하는 동안만 걸려 있으므로 남은 시간 숫자는 보이지 않는다.
	 */
	public static final Holder<MobEffect> DEFENSE_STANCE = register("defense_stance", rule -> rule.noTimer(),
			new ModMobEffect(MobEffectCategory.BENEFICIAL, 0xF0F0F0));

	/**
	 * 광폭화 (모미지 궁극기): 공격력 +{@link #BERSERK_ATTACK_BONUS} (곱하기). 레벨 배율과 같은 방식(공격력 속성 전체에 곱함)이라
	 * 레벨 보너스를 포함한 현재 공격력 기준으로 오른다.
	 */
	public static final Holder<MobEffect> BERSERK = register("berserk", rule -> rule,
			new ModMobEffect(MobEffectCategory.BENEFICIAL, 0xD82020)
					.addAttributeModifier(Attributes.ATTACK_DAMAGE, BERSERK_ATTACK_ID,
							BERSERK_ATTACK_BONUS, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

	/**
	 * 투명화 (여러 캐릭터 공용, 좋은 효과): 상대 팀 화면에서 몸, 들고 있는 아이템, 이름표, 몸 주변 표시, 질주 파티클이 보이지 않고,
	 * 발소리도 상대에게 들리지 않으며 위치 표시 바에도 나오지 않는다. 같은 팀에게는 반투명하게 보인다.
	 * 상대가 가까이(클라이언트 {@code InvisibleHaze}) 오면 그 상대 화면에만 희미한 아지랑이가 보인다.
	 * 걸 때와 풀 때는 {@link Invisibility}를 쓴다. 누가 투명화 중인지는 {@link StatusMarkers}가 모든 클라이언트에 알린다.
	 */
	public static final Holder<MobEffect> INVISIBLE = register("invisible", rule -> rule.noTimer(),
			new ModMobEffect(MobEffectCategory.BENEFICIAL, 0xB9A3E3));

	/**
	 * 침묵 (여러 캐릭터 공용, 나쁜 효과, CC): 스킬과 궁극기를 쓸 수 없다 (SkillItem). 이동, 점프, 평타, 시야 전환은 가능.
	 * 걸 때는 {@link Silences}를 쓴다 (걸리는 순간 유지 중, 충전 중인 스킬을 끊는다).
	 */
	public static final Holder<MobEffect> SILENCED = register("silenced", rule -> rule,
			new ModMobEffect(MobEffectCategory.HARMFUL, 0x8A5FC0));

	/**
	 * 무의식의 시선 (코이시 궁극기, 나쁜 효과, CC): 걷기 이동 속도 ×{@link #GAZED_SPEED_MULTIPLIER},
	 * 공격 속도는 정확히 {@link UnconsciousGazes#ATTACK_SPEED}로 고정 (UnconsciousGazes가 매 틱 맞춘다).
	 * 같이 침묵이 걸린다. 머리 위의 큰 눈은 클라이언트가 그린다 ({@link StatusMarkers}).
	 */
	public static final Holder<MobEffect> UNCONSCIOUS_GAZE = register("unconscious_gaze", rule -> rule,
			new ModMobEffect(MobEffectCategory.HARMFUL, 0x3A1850)
					.addAttributeModifier(Attributes.MOVEMENT_SPEED, GAZED_SPEED_ID,
							GAZED_SPEED_MULTIPLIER - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

	/** 숨어 다가가기 (내부용, 코이시 "당신의 뒤에 있어요" 유지 중): 이동 속도 +{@link #STALKING_SPEED_BONUS} (곱하기). */
	public static final Holder<MobEffect> STALKING = register("stalking", rule -> StatusDisplay.Rule.internal(),
			new ModMobEffect(MobEffectCategory.BENEFICIAL, 0xB9A3E3)
					.addAttributeModifier(Attributes.MOVEMENT_SPEED, STALKING_SPEED_ID,
							STALKING_SPEED_BONUS, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

	/**
	 * 아이템 잠금 (내부용, 여러 캐릭터 공용): 손에 든 아이템을 바꿀 수 없다 (핫바 칸 변경, 손 바꾸기, 인벤토리 클릭).
	 * 이동, 점프, 스킬 사용은 그대로. 걸고 풀 때는 이유별로 관리하는 {@link ItemLocks}를 쓴다. 예: 총 장전, 발포 중독증.
	 */
	public static final Holder<MobEffect> ITEM_LOCK = register("item_lock", rule -> StatusDisplay.Rule.internal(),
			new ModMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF));

	/**
	 * 차슈 애플 파이 (엑시아): 이동 속도, 공격 속도 ×{@link #APPLE_PIE_MULTIPLIER}.
	 * 총 장전 속도와 발사 속도도 같은 배율로 빨라진다 ({@code GunSkill}이 이 효과를 보고 곱한다).
	 */
	public static final double APPLE_PIE_MULTIPLIER = 1.2;
	private static final Identifier APPLE_PIE_SPEED_ID = TouhouMod.id("effect.chashu_apple_pie.speed");
	private static final Identifier APPLE_PIE_ATTACK_SPEED_ID = TouhouMod.id("effect.chashu_apple_pie.attack_speed");
	public static final Holder<MobEffect> CHASHU_APPLE_PIE = register("chashu_apple_pie", rule -> rule,
			new ModMobEffect(MobEffectCategory.BENEFICIAL, 0xE8B04A)
					.addAttributeModifier(Attributes.MOVEMENT_SPEED, APPLE_PIE_SPEED_ID,
							APPLE_PIE_MULTIPLIER - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(Attributes.ATTACK_SPEED, APPLE_PIE_ATTACK_SPEED_ID,
							APPLE_PIE_MULTIPLIER - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

	/**
	 * 발포 중독증 (엑시아 궁극기): 총 발사 속도 증가, 맞힐 때마다 회복, 등 뒤의 흰 날개 (모두에게 보임, {@link StatusMarkers}).
	 * 처리는 {@code FiringFrenzySkill}. 효과가 사라지면(시간 끝, 사망) 궁극기도 끝난다.
	 */
	public static final Holder<MobEffect> FIRING_FRENZY = register("firing_frenzy", rule -> rule,
			new ModMobEffect(MobEffectCategory.BENEFICIAL, 0xFFF3B0));

	/**
	 * 불사 (준코 패시브): 체력이 1 아래로 내려가지 않는다 (/kill, 허공은 예외). 몸 전체가 붉게 빛나 모두에게 보인다
	 * ({@link StatusMarkers}). 처리는 {@code HungerPassiveSkill}.
	 */
	public static final Holder<MobEffect> UNDYING = register("undying", rule -> rule,
			new ModMobEffect(MobEffectCategory.BENEFICIAL, 0xF01020));

	/**
	 * 방어모드 / 공격모드 (호시노): 지금 모드를 버프창에 보여 준다. 본인 클라이언트도 이것으로 모드를 안다.
	 * 이동속도, 왼손 아이템, 데미지 감소는 {@code HoshinoModes}가 처리한다.
	 */
	public static final Holder<MobEffect> DEFENSE_MODE = register("defense_mode", rule -> rule.noTimer(),
			new ModMobEffect(MobEffectCategory.BENEFICIAL, 0x7FB2E5));
	public static final Holder<MobEffect> ATTACK_MODE = register("attack_mode", rule -> rule.noTimer(),
			new ModMobEffect(MobEffectCategory.BENEFICIAL, 0xF08A9C));

	/** 슈퍼아머 (여러 캐릭터 공용): 데미지는 받지만 모든 CC와 강제 이동, 넉백에 면역 ({@link MotionGuard#isImmune}). */
	public static final Holder<MobEffect> SUPER_ARMOR = register("super_armor", rule -> rule,
			new ModMobEffect(MobEffectCategory.BENEFICIAL, 0xFFC24A)
					.addAttributeModifier(Attributes.KNOCKBACK_RESISTANCE, TouhouMod.id("effect.super_armor.knockback"),
							1.0, AttributeModifier.Operation.ADD_VALUE));

	/** 방패를 세우는 중 (내부용, 호시노 "방어태세 강화"): 느리게 걷기만 되고 달리기, 점프, 시야 전환, 평타, 다른 스킬 불가. 처리는 {@code ShieldWallSkill}. */
	public static final Holder<MobEffect> SHIELD_WALL = register("shield_wall", rule -> StatusDisplay.Rule.internal(),
			new ModMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF)
					.addAttributeModifier(Attributes.MOVEMENT_SPEED, SHIELD_WALL_SPEED_ID,
							Hoshino.SHIELD_WALL_SPEED / Hoshino.DEFENSE_MODE_SPEED - 1.0,
							AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(Attributes.JUMP_STRENGTH, TouhouMod.id("effect.shield_wall.jump"),
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

	/**
	 * 띄워짐 (여러 캐릭터 공용, 나쁜 효과, CC): 땅에 닿을 때까지 스킬과 궁극기 불가, 공중 이동 속도 ×{@link #LAUNCHED_AIR_SPEED}.
	 * 평타와 시야 전환은 가능. 걸 때는 {@link Launches}를 쓴다 (띄우고, 땅에 닿으면 푼다).
	 */
	public static final Holder<MobEffect> LAUNCHED = register("launched", rule -> rule.noTimer(),
			new ModMobEffect(MobEffectCategory.HARMFUL, 0x4FBFF5));

	/** 황사에 맞음 (텐시): 시야가 가까이만 보인다 (클라이언트 {@code DustBlindView}). 유지형 스킬을 끊지 않는다. */
	public static final Holder<MobEffect> DUST_BLIND = register("dust_blind", rule -> rule.notCrowdControl(),
			new ModMobEffect(MobEffectCategory.HARMFUL, 0xD9B36A));

	/** 눈에 맞음 (텐시): 이동 속도 ×{@link #SNOW_SLOW_MULTIPLIER} (공중 포함). 점프와 이동 스킬은 된다. 유지형 스킬을 끊지 않는다. */
	public static final Holder<MobEffect> SNOW_SLOW = register("snow_slow", rule -> rule.notCrowdControl(),
			new ModMobEffect(MobEffectCategory.HARMFUL, 0x9FD8FF)
					.addAttributeModifier(Attributes.MOVEMENT_SPEED, SNOW_SLOW_SPEED_ID,
							SNOW_SLOW_MULTIPLIER - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

	/** 텐시의 지금 날씨 (표시용, 텐시 본인에게만). 효과는 {@code TenshiWeather}가 처리한다. */
	public static final Holder<MobEffect> WEATHER_CLEAR = weather("weather_clear", 0xFFD84A);
	public static final Holder<MobEffect> WEATHER_DUST = weather("weather_dust", 0xD9B36A);
	public static final Holder<MobEffect> WEATHER_SNOW = weather("weather_snow", 0xCFEFFF);
	public static final Holder<MobEffect> WEATHER_RAIN = weather("weather_rain", 0x5AA0E8);
	public static final Holder<MobEffect> WEATHER_AURORA = weather("weather_aurora", 0x4DF0B0);

	/**
	 * 돌파 중 (내부용, 호시노 "집중 돌파"의 준비부터 착륙까지, 텐시 "전 인류의 비상천" 시전): 무적, CC와 강제 이동 면역, 모든 행동 불가.
	 * 처리는 {@code BreakthroughSkill}(무적 포함), {@code RiftBeamSkill}.
	 */
	public static final Holder<MobEffect> BREAKTHROUGH = register("breakthrough", rule -> StatusDisplay.Rule.internal(),
			new ModMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF)
					.addAttributeModifier(Attributes.MOVEMENT_SPEED, BREAKTHROUGH_SPEED_ID,
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(Attributes.JUMP_STRENGTH, TouhouMod.id("effect.breakthrough.jump"),
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(Attributes.KNOCKBACK_RESISTANCE, TouhouMod.id("effect.breakthrough.knockback"),
							1.0, AttributeModifier.Operation.ADD_VALUE));

	/**
	 * 대상으로 잡히지 않음 (내부용, 호시노 "집중 돌파"의 준비부터 착륙까지): 적의 스킬과 궁극기 대상에서 빠지고, 거점 위에 있는 것으로
	 * 치지 않는다. 판정은 {@link HiddenBodies}.
	 */
	public static final Holder<MobEffect> UNTARGETABLE = register("untargetable", rule -> StatusDisplay.Rule.internal(),
			new ModMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF));

	/** 몸이 사라짐 (내부용, 호시노 "집중 돌파"에서 하늘에 떠 있는 동안): 모두에게 보이지 않고 부딪히지 않는다. 판정은 {@link HiddenBodies}. */
	public static final Holder<MobEffect> HIDDEN_BODY = register("hidden_body", rule -> StatusDisplay.Rule.internal(),
			new ModMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF));

	/**
	 * 조준경으로 조준 중 (내부용, 여러 캐릭터 공용, {@code GunSkill.scoped}): 이동 속도 ×{@link #SCOPED_SPEED_MULTIPLIER},
	 * 점프와 달리기 불가. 좌클릭은 평타 대신 발사다. 확대 화면은 본인 클라이언트가 그린다.
	 */
	public static final Holder<MobEffect> SCOPED = register("scoped", rule -> StatusDisplay.Rule.internal(),
			new ModMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF)
					.addAttributeModifier(Attributes.MOVEMENT_SPEED, SCOPED_SPEED_ID,
							SCOPED_SPEED_MULTIPLIER - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(Attributes.JUMP_STRENGTH, TouhouMod.id("effect.scoped.jump"),
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

	/**
	 * 휠체어 주행 중 (내부용, 르무엔 "무인 조종 휠체어"): 이동은 클라이언트의 주행 물리가 대신 계산하고, 점프, 평타, 스킬, 궁극기,
	 * 웅크리기, 점령 시도는 할 수 없다. 1블록 턱을 타고 넘는다. 처리는 {@code DriveSkill}.
	 */
	public static final Holder<MobEffect> DRIVING = register("driving", rule -> StatusDisplay.Rule.internal(),
			new ModMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF)
					.addAttributeModifier(Attributes.STEP_HEIGHT, TouhouMod.id("effect.driving.step"),
							0.5, AttributeModifier.Operation.ADD_VALUE)
					.addAttributeModifier(Attributes.JUMP_STRENGTH, TouhouMod.id("effect.driving.jump"),
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

	/** 추모의 날개 (내부용, 르무엔 "강제적인 추모" 시전 중): 등 뒤의 하얀 깨진 조각 날개 (모두에게 보임, {@link StatusMarkers}). */
	public static final Holder<MobEffect> MEMORIAL_WINGS = register("memorial_wings", rule -> StatusDisplay.Rule.internal(),
			new ModMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF));

	/** 피해 상한 효과 중 받는 데미지의 최댓값. */
	public static final float GUARD_DAMAGE_CAP = 1.0f;
	/** 피해 상한 효과가 데미지를 줄일 때 나는 소리. */
	public static final SoundFx GUARD_BLOCK_SOUND = SoundFx.of(SoundEvents.SHIELD_BLOCK, 1.0f, 1.2f);

	private ModEffects() {
	}

	public static void register() {
		// 클래스 로딩으로 위의 효과들이 등록된다.
	}

	private static int registered;

	/**
	 * 효과를 등록하고 버프창 표시 규칙을 정한다. rule은 기본 규칙(보임, 남은 시간 표시, 나쁜 효과면 CC)을 받아 바꾼다.
	 * 새 효과는 여기서 등록하고 아이콘 그림({@code textures/gui/sprites/buff/<name>.png})만 넣으면 버프창에 자동으로 뜬다.
	 */
	private static Holder<MobEffect> register(String name, UnaryOperator<StatusDisplay.Rule> rule, MobEffect effect) {
		Holder<MobEffect> holder = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, TouhouMod.id(name), effect);
		StatusDisplay.define(holder, rule.apply(StatusDisplay.Rule.normal(effect.getCategory())));
		StatusDisplay.order(holder, registered++);
		return holder;
	}

	private static Holder<MobEffect> weather(String name, int color) {
		return register(name, rule -> rule.noTimer(), new ModMobEffect(MobEffectCategory.BENEFICIAL, color));
	}

	/** 공중 이동에 곱하는 배율 (띄워짐, 눈, 조준경). 이동 속도 속성은 땅 위에서만 적용되므로 따로 곱한다. 클라이언트도 쓴다. */
	public static double airSpeedMultiplier(LivingEntity entity) {
		return (entity.hasEffect(LAUNCHED) ? LAUNCHED_AIR_SPEED : 1.0)
				* (entity.hasEffect(SCOPED) ? SCOPED_SPEED_MULTIPLIER : 1.0)
				* (entity.hasEffect(SNOW_SLOW) ? SNOW_SLOW_MULTIPLIER : 1.0);
	}

	/** 이동, 점프 입력을 막는 효과가 걸려 있는지 (고정됨, 충전 / 유지 중, 행동 불가, 부활 대기, 속박, 기절). 클라이언트도 쓴다. */
	public static boolean blocksMovement(LivingEntity entity) {
		return entity.hasEffect(ROOTED) || entity.hasEffect(ACTION_LOCK) || entity.hasEffect(STUNNED)
				|| entity.hasEffect(REVIVING) || entity.hasEffect(BOUND) || entity.hasEffect(DAZED)
				|| entity.hasEffect(BREAKTHROUGH);
	}

	/** 점프, 달리기만 막는 효과가 걸려 있는지 (유지 중 걷기, 방패를 세우는 중, 조준경, 휠체어 주행). 걷기는 된다. 클라이언트가 쓴다. */
	public static boolean blocksJumpAndSprint(LivingEntity entity) {
		return entity.hasEffect(HELD_WALK) || entity.hasEffect(SHIELD_WALL) || entity.hasEffect(SCOPED)
				|| entity.hasEffect(DRIVING);
	}

	/** 평타, 스킬, 궁극기를 막는 효과가 걸려 있는지 (충전 / 유지 중, 행동 불가, 부활 대기, 기절). 스킬 봉인은 스킬만 막는다. */
	public static boolean blocksActions(LivingEntity entity) {
		return entity.hasEffect(ACTION_LOCK) || entity.hasEffect(STUNNED) || entity.hasEffect(REVIVING)
				|| entity.hasEffect(DAZED) || entity.hasEffect(HELD_WALK) || entity.hasEffect(BREAKTHROUGH)
				|| entity.hasEffect(DRIVING);
	}

	/**
	 * 모든 스킬과 궁극기를 막는 효과가 걸려 있는지 ({@link #blocksActions} + 스킬 봉인, 침묵, 띄워짐).
	 * 누른 뒤 잠깐 기다렸다 나가는 스킬이 그 사이 CC에 취소되는지도 이것으로 본다.
	 */
	public static boolean blocksSkills(LivingEntity entity) {
		return blocksActions(entity) || entity.hasEffect(SKILL_LOCK) || entity.hasEffect(SILENCED)
				|| entity.hasEffect(LAUNCHED);
	}

	/** 평타를 막는 효과가 걸려 있는지 ({@link #blocksActions} + 카메라 모드, 방패를 세우는 중, 조준경). */
	public static boolean blocksAttack(LivingEntity entity) {
		return blocksActions(entity) || entity.hasEffect(CAMERA_MODE) || entity.hasEffect(SHIELD_WALL)
				|| entity.hasEffect(SCOPED);
	}

	/** 시야 회전을 막는 효과가 걸려 있는지 (고정됨, 기절, 방패를 세우는 중). 클라이언트가 쓴다. */
	public static boolean blocksTurning(LivingEntity entity) {
		return entity.hasEffect(ROOTED) || entity.hasEffect(DAZED) || entity.hasEffect(SHIELD_WALL);
	}

	/**
	 * 상태 효과를 초 단위로 건다. 파티클과 화면 아이콘은 숨긴다 (아이콘 텍스처가 생기면 showIcon을 true로).
	 */
	public static void apply(LivingEntity target, Holder<MobEffect> effect, double seconds) {
		int ticks = Ticks.fromSecondsAtLeastOne(seconds);
		target.addEffect(new MobEffectInstance(effect, ticks, 0, false, false, false));
	}

	/** 상태 효과를 지속 시간 없이 건다 (직접 지울 때까지). 파티클과 아이콘은 숨긴다. */
	public static void applyUntilRemoved(LivingEntity target, Holder<MobEffect> effect) {
		target.addEffect(new MobEffectInstance(effect, MobEffectInstance.INFINITE_DURATION, 0, false, false, false));
	}

	/**
	 * 시야각 계산용 이동 속도: 고정됨, 행동 불가의 이동 속도 감소만 빼고 바닐라와 같은 식으로 계산한다.
	 * 바닐라는 이동 속도가 줄면 시야각을 좁히므로(화면 확대), 충전, 방어 자세 동안
	 * 화면이 확대되지 않게 클라이언트가 이 값을 대신 쓴다 (AbstractClientPlayerMixin).
	 * 달리기, 신속 효과 등 다른 속도 변화는 그대로 반영된다. 궁극기 카메라 연출의 시야각은 따로 정해진다.
	 */
	public static double movementSpeedForFov(LivingEntity entity) {
		AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed == null) {
			return entity.getAttributeValue(Attributes.MOVEMENT_SPEED);
		}
		if (NO_FOV_SPEED_IDS.stream().noneMatch(speed::hasModifier)) {
			return speed.getValue();
		}
		// AttributeInstance의 계산 순서와 같다: 더하기 → 기본값 비율 → 전체 비율
		double base = speed.getBaseValue();
		for (AttributeModifier m : speed.getModifiers()) {
			if (m.operation() == AttributeModifier.Operation.ADD_VALUE && countsForFov(m)) {
				base += m.amount();
			}
		}
		double value = base;
		for (AttributeModifier m : speed.getModifiers()) {
			if (m.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_BASE && countsForFov(m)) {
				value += base * m.amount();
			}
		}
		for (AttributeModifier m : speed.getModifiers()) {
			if (m.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL && countsForFov(m)) {
				value *= 1.0 + m.amount();
			}
		}
		return speed.getAttribute().value().sanitizeValue(value);
	}

	private static boolean countsForFov(AttributeModifier modifier) {
		return NO_FOV_SPEED_IDS.stream().noneMatch(modifier::is);
	}

	/**
	 * 모드 상태 효과를 모두 제거한다 (캐릭터 변경 시 등).
	 * 아이템 잠금은 {@link ItemLocks}가, 텐시의 날씨 표시는 {@code TenshiWeather}가 따로 관리하므로 여기서 지우지 않는다.
	 */
	public static void clearAll(LivingEntity target) {
		target.removeEffect(ROOTED);
		target.removeEffect(GUARD);
		target.removeEffect(SKILL_LOCK);
		target.removeEffect(ACTION_LOCK);
		target.removeEffect(HELD_WALK);
		target.removeEffect(STUNNED);
		target.removeEffect(HEALING);
		target.removeEffect(REVIVE_GUARD);
		target.removeEffect(REVIVING);
		target.removeEffect(BOUND);
		target.removeEffect(DAZED);
		target.removeEffect(CAMERA_MODE);
		target.removeEffect(PHOTO_FREEZE);
		target.removeEffect(DEFENSE_STANCE);
		target.removeEffect(BERSERK);
		target.removeEffect(INVISIBLE);
		target.removeEffect(SILENCED);
		target.removeEffect(UNCONSCIOUS_GAZE);
		target.removeEffect(STALKING);
		target.removeEffect(CHASHU_APPLE_PIE);
		target.removeEffect(FIRING_FRENZY);
		target.removeEffect(UNDYING);
		target.removeEffect(DEFENSE_MODE); // 아직 호시노면 다음 틱에 다시 걸린다 (HoshinoModes)
		target.removeEffect(ATTACK_MODE);
		target.removeEffect(SUPER_ARMOR);
		target.removeEffect(SHIELD_WALL);
		target.removeEffect(BREAKTHROUGH);
		target.removeEffect(UNTARGETABLE);
		target.removeEffect(HIDDEN_BODY);
		target.removeEffect(LAUNCHED);
		target.removeEffect(SCOPED);
		target.removeEffect(DRIVING);
		target.removeEffect(MEMORIAL_WINGS);
		target.removeEffect(DUST_BLIND);
		target.removeEffect(SNOW_SLOW);
	}
}
