package com.touhoumod.effect;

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

	/** 이동, 점프 입력을 막는 효과가 걸려 있는지 (고정됨, 충전 / 유지 중, 행동 불가, 부활 대기). 클라이언트도 쓴다. */
	public static boolean blocksMovement(LivingEntity entity) {
		return entity.hasEffect(ROOTED) || entity.hasEffect(ACTION_LOCK) || entity.hasEffect(STUNNED)
				|| entity.hasEffect(REVIVING);
	}

	/** 평타, 스킬, 궁극기를 막는 효과가 걸려 있는지 (충전 / 유지 중, 행동 불가, 부활 대기). 스킬 봉인은 스킬만 막는다. */
	public static boolean blocksActions(LivingEntity entity) {
		return entity.hasEffect(ACTION_LOCK) || entity.hasEffect(STUNNED) || entity.hasEffect(REVIVING);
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
		if (!speed.hasModifier(ROOTED_SPEED_ID) && !speed.hasModifier(ACTION_LOCK_SPEED_ID)
				&& !speed.hasModifier(STUNNED_SPEED_ID) && !speed.hasModifier(REVIVING_SPEED_ID)) {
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
		return !modifier.is(ROOTED_SPEED_ID) && !modifier.is(ACTION_LOCK_SPEED_ID) && !modifier.is(STUNNED_SPEED_ID)
				&& !modifier.is(REVIVING_SPEED_ID);
	}

	/** 모드 상태 효과를 모두 제거한다 (캐릭터 변경 시 등). */
	public static void clearAll(LivingEntity target) {
		target.removeEffect(ROOTED);
		target.removeEffect(GUARD);
		target.removeEffect(SKILL_LOCK);
		target.removeEffect(ACTION_LOCK);
		target.removeEffect(STUNNED);
		target.removeEffect(HEALING);
		target.removeEffect(REVIVE_GUARD);
		target.removeEffect(REVIVING);
	}
}
