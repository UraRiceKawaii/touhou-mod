package com.touhoumod.effect;

import com.touhoumod.TouhouMod;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 모드 상태 효과의 표시 규칙: 버프창(내 화면)과 탭 목록(같은 팀) 아이콘, 그리고 CC(행동 방해) 여부.
 * 서버와 클라이언트가 같이 쓴다. 규칙은 {@link ModEffects}에서 효과를 등록할 때 정한다.
 *
 * <ul>
 *   <li>좋은 / 나쁜 효과: 효과의 종류(BENEFICIAL / HARMFUL)로 정해진다. 버프창 테두리가 초록 / 빨강.</li>
 *   <li>아이콘: {@code assets/touhoumod/textures/gui/sprites/buff/<효과 이름>.png} (16×16). 그림만 바꾸면 된다.</li>
 *   <li>CC: 나쁜 효과는 따로 빼지 않으면 모두 CC다. CC에 걸리면 유지형 스킬이 끊기고 시작할 수도 없다.</li>
 *   <li>마크 기본 효과 표시(오른쪽 위 아이콘, 인벤토리 목록)에는 나오지 않는다 (아이콘을 숨긴 채로 건다).</li>
 * </ul>
 */
public final class StatusDisplay {
	/**
	 * 효과 하나의 표시 규칙.
	 *
	 * @param shown         버프창, 탭 목록에 보이는지 (false = 내부용: 충전 중 행동 제한, 스킬 봉인 등)
	 * @param showsDuration 남은 시간 숫자를 보이는지 (범위 안에 있는 동안만 걸리는 효과는 false)
	 * @param crowdControl  CC인지 (유지형 스킬을 끊는다)
	 * @param hiddenWhile   이 효과가 같이 걸려 있으면 숨긴다 (예: 방어 자세 중 스스로 거는 고정됨). 없으면 null
	 */
	public record Rule(boolean shown, boolean showsDuration, boolean crowdControl,
			Supplier<Holder<MobEffect>> hiddenWhile) {
		/** 보통 효과: 보이고, 남은 시간 표시, 나쁜 효과면 CC. */
		public static Rule normal(MobEffectCategory category) {
			return new Rule(true, true, category == MobEffectCategory.HARMFUL, null);
		}

		/** 내부용: 보이지 않고 CC도 아니다. */
		public static Rule internal() {
			return new Rule(false, false, false, null);
		}

		/** 나쁜 효과지만 CC로 치지 않는다 (유지형 스킬을 끊지 않음. 예: 속박). */
		public Rule notCrowdControl() {
			return new Rule(shown, showsDuration, false, hiddenWhile);
		}

		/** 남은 시간 숫자를 숨긴다. */
		public Rule noTimer() {
			return new Rule(shown, false, crowdControl, hiddenWhile);
		}

		/** other가 같이 걸려 있으면 숨긴다. */
		public Rule hiddenWhile(Supplier<Holder<MobEffect>> other) {
			return new Rule(shown, showsDuration, crowdControl, other);
		}
	}

	private static final Map<MobEffect, Rule> RULES = new IdentityHashMap<>();

	private StatusDisplay() {
	}

	static void define(Holder<MobEffect> effect, Rule rule) {
		RULES.put(effect.value(), rule);
	}

	/** 표시 규칙. 모드 효과가 아니면 null (버프창에 나오지 않음). */
	public static Rule rule(Holder<MobEffect> effect) {
		return RULES.get(effect.value());
	}

	/** 좋은 효과인지 (나쁜 효과가 아니면 좋은 효과로 본다). */
	public static boolean isGood(Holder<MobEffect> effect) {
		return effect.value().getCategory() != MobEffectCategory.HARMFUL;
	}

	/** CC(행동 방해)인지. */
	public static boolean isCrowdControl(Holder<MobEffect> effect) {
		Rule rule = rule(effect);
		return rule != null && rule.crowdControl();
	}

	/** 지금 CC에 걸려 있는지. */
	public static boolean hasCrowdControl(LivingEntity entity) {
		for (MobEffectInstance instance : entity.getActiveEffects()) {
			if (isCrowdControl(instance.getEffect())) {
				return true;
			}
		}
		return false;
	}

	/** 남은 시간 숫자를 보이는지 (지속 시간이 없는 효과는 항상 숨긴다). */
	public static boolean showsDuration(MobEffectInstance instance) {
		Rule rule = rule(instance.getEffect());
		return rule != null && rule.showsDuration() && !instance.isInfiniteDuration();
	}

	/** 아이콘 그림 id (GUI 그림 모음 안의 buff/&lt;효과 이름&gt;). */
	public static Identifier icon(Holder<MobEffect> effect) {
		String path = effect.unwrapKey().map(key -> key.identifier().getPath()).orElse("unknown");
		return TouhouMod.id("buff/" + path);
	}

	/** 효과 이름 번역 키. */
	public static String translationKey(Holder<MobEffect> effect) {
		return effect.value().getDescriptionId();
	}

	/** 버프창에 보일 효과 (좋은 효과 먼저, 그다음 나쁜 효과. 같은 종류는 등록 순서). */
	public static List<MobEffectInstance> visible(LivingEntity entity) {
		List<MobEffectInstance> list = new ArrayList<>();
		for (MobEffectInstance instance : entity.getActiveEffects()) {
			Rule rule = rule(instance.getEffect());
			if (rule == null || !rule.shown()) {
				continue;
			}
			if (rule.hiddenWhile() != null && entity.hasEffect(rule.hiddenWhile().get())) {
				continue;
			}
			list.add(instance);
		}
		list.sort(Comparator.<MobEffectInstance>comparingInt(i -> isGood(i.getEffect()) ? 0 : 1)
				.thenComparingInt(i -> order(i.getEffect())));
		return list;
	}

	private static final Map<MobEffect, Integer> ORDER = new IdentityHashMap<>();

	static void order(Holder<MobEffect> effect, int index) {
		ORDER.put(effect.value(), index);
	}

	private static int order(Holder<MobEffect> effect) {
		return ORDER.getOrDefault(effect.value(), Integer.MAX_VALUE);
	}
}
