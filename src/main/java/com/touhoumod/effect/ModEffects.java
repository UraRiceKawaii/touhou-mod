package com.touhoumod.effect;

import com.touhoumod.TouhouMod;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.util.Ticks;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * 여러 캐릭터가 같이 쓰는 상태 효과.
 * 스킬에서는 {@link #apply(LivingEntity, Holder, double)}로 건다. 초로 받아 틱(1초 = 20틱)으로 바꿔 적용한다.
 */
public final class ModEffects {
	/**
	 * 고정됨: 이동, 점프 불가 + 넉백 무시 + 시야 고정.
	 * 클라이언트: 이동 입력 차단(KeyboardInputMixin), 시야 회전 차단(EntityTurnMixin).
	 * 서버: 고정 위치와 시선을 벗어나면 되돌림(RootedEnforcer).
	 */
	public static final Holder<MobEffect> ROOTED = register("rooted",
			new ModMobEffect(MobEffectCategory.HARMFUL, 0x8A8A8A)
					.addAttributeModifier(Attributes.MOVEMENT_SPEED, TouhouMod.id("effect.rooted.speed"),
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(Attributes.JUMP_STRENGTH, TouhouMod.id("effect.rooted.jump"),
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(Attributes.KNOCKBACK_RESISTANCE, TouhouMod.id("effect.rooted.knockback"),
							1.0, AttributeModifier.Operation.ADD_VALUE));

	/** 피해 상한: 받는 데미지가 GUARD_DAMAGE_CAP을 넘으면 그 값으로 줄어든다 (GuardDamageMixin). */
	public static final Holder<MobEffect> GUARD = register("guard",
			new ModMobEffect(MobEffectCategory.BENEFICIAL, 0xC0D8FF));

	/**
	 * 행동 불가: 스킬 선딜(충전 포함), 발동 중, 후딜 동안 걸린다 ({@link com.touhoumod.skill.SkillCasts}).
	 * 이동, 점프, 평타, 스킬 사용 불가. 시야는 돌릴 수 있다 (고정됨과 다름).
	 * 클라이언트: 이동 입력 차단(KeyboardInputMixin). 평타는 ModEvents, 스킬은 SkillItem이 막는다.
	 * 지속 시간 없이 걸고, 스킬이 끝나면 SkillCasts가 지운다.
	 */
	public static final Holder<MobEffect> ACTION_LOCK = register("action_lock",
			new ModMobEffect(MobEffectCategory.HARMFUL, 0x6A6A80)
					.addAttributeModifier(Attributes.MOVEMENT_SPEED, TouhouMod.id("effect.action_lock.speed"),
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
					.addAttributeModifier(Attributes.JUMP_STRENGTH, TouhouMod.id("effect.action_lock.jump"),
							-1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

	/** 스킬 봉인: 스킬 아이템 우클릭 사용 불가 (SkillItem.use). */
	public static final Holder<MobEffect> SKILL_LOCK = register("skill_lock",
			new ModMobEffect(MobEffectCategory.HARMFUL, 0x553366));

	/** 피해 상한 효과 중 받는 데미지의 최댓값. */
	public static final float GUARD_DAMAGE_CAP = 1.0f;
	/** 피해 상한 효과가 데미지를 줄일 때 나는 소리. */
	public static final SoundFx GUARD_BLOCK_SOUND = SoundFx.of(SoundEvents.SHIELD_BLOCK, 1.0f, 1.2f);

	private ModEffects() {
	}

	public static void register() {
		// 클래스 로딩으로 위의 효과들이 등록된다.
	}

	private static Holder<MobEffect> register(String name, MobEffect effect) {
		return Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, TouhouMod.id(name), effect);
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

	/** 모드 상태 효과를 모두 제거한다 (캐릭터 변경 시 등). */
	public static void clearAll(LivingEntity target) {
		target.removeEffect(ROOTED);
		target.removeEffect(GUARD);
		target.removeEffect(SKILL_LOCK);
		target.removeEffect(ACTION_LOCK);
	}
}
