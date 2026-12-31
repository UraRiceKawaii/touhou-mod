package com.touhoumod.skill;

import com.touhoumod.character.PlayerCharacterData;
import com.touhoumod.item.SkillItem;
import com.touhoumod.level.LevelConfig;
import com.touhoumod.skill.gun.GunSkill;
import com.touhoumod.ultimate.ModComponents;
import com.touhoumod.ultimate.UltCharge;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * 스킬 아이템에 마우스를 올리면 나오는 설명 (이름 아래 줄들: 종류, 설명, 데미지, 쿨타임 / 필요 게이지).
 * 문구는 언어 파일의 {@code tooltip.touhoumod.skill.<아이템 id>}에 있고, 숫자는 스킬이 {@link Skill#describe}에서 실제 수치를
 * 넘긴다. 새 스킬은 언어 파일에 문구만 넣으면 되고, 문구에 숫자가 필요할 때만 describe를 구현한다.
 * 줄바꿈과 화면 표시는 클라이언트 {@code SkillTooltips}가 한다.
 */
public final class SkillDescription {
	private static final String KEY = "tooltip.touhoumod.skill.";

	private final SkillItem item;
	private final ItemStack stack;
	private final Player viewer;
	private final double attack;
	private String id;
	private final List<Component> lines = new ArrayList<>();

	private SkillDescription(SkillItem item, ItemStack stack, Player viewer, int level) {
		this.item = item;
		this.stack = stack;
		this.viewer = viewer;
		this.id = BuiltInRegistries.ITEM.getKey(item).getPath();
		double attack = item.character().attack();
		if (viewer != null && PlayerCharacterData.get(viewer) == item.character()) {
			attack *= LevelConfig.attackMultiplier(level) * HungerPassiveSkill.rageMultiplier(viewer);
		}
		this.attack = attack;
	}

	/**
	 * 이름 아래에 들어갈 줄들.
	 *
	 * @param viewer 보는 플레이어 (게임 밖이면 null). 이 캐릭터를 고르지 않았으면 기본 공격력으로 계산한다
	 * @param level  보는 플레이어의 레벨
	 */
	public static List<Component> of(SkillItem item, ItemStack stack, Player viewer, int level) {
		SkillDescription description = new SkillDescription(item, stack, viewer, level);
		description.add(Component.translatable("tooltip.touhoumod.kind." + kind(item)), ChatFormatting.GRAY);
		item.skill().describe(description);
		description.cost();
		return description.lines;
	}

	private static String kind(SkillItem item) {
		if (item.isUltimate()) {
			return "ultimate";
		}
		if (item.skill().isPassive()) {
			return "passive";
		}
		if (item.skill() instanceof GunSkill) {
			return "gun";
		}
		return item.timing().isCharge() ? "charge" : item.timing().isChannel() ? "channel" : "normal";
	}

	// ---------- 스킬이 쓰는 것 ----------

	/** 보는 플레이어. 없으면 null. */
	public Player viewer() {
		return viewer;
	}

	public ItemStack stack() {
		return stack;
	}

	/** 이 스킬의 내부 쿨타임 (초). 궁극기는 0. */
	public double cooldownSeconds() {
		return item.isUltimate() ? 0.0 : item.timing().internalCooldownSeconds();
	}

	/** 상태에 따라 달라지는 스킬: 이 뒤로는 다른 id의 문구를 쓴다. */
	public SkillDescription as(String id) {
		this.id = id;
		return this;
	}

	/** 설명 문구. 숫자는 문구의 %1$s, %2$s ... 자리에 차례로 들어간다. */
	public void text(double... numbers) {
		variant("", numbers);
	}

	/** 설명 문구가 여러 가지일 때: 키 뒤에 suffix가 붙은 문구. */
	public void variant(String suffix, double... numbers) {
		Object[] args = new Object[numbers.length];
		for (int i = 0; i < numbers.length; i++) {
			args[i] = number(numbers[i]);
		}
		add(Component.translatable(KEY + id + suffix, args), ChatFormatting.WHITE);
	}

	/** 데미지 줄. 데미지가 없는 스킬이면 아무것도 넣지 않는다. */
	public void damage() {
		damage("tooltip.touhoumod.damage");
	}

	/** 충전할수록 강해지는 스킬: 최대 충전일 때의 데미지. */
	public void chargedDamage() {
		damage("tooltip.touhoumod.damage.charged");
	}

	/** 총: 한 발의 데미지. pellets = 한 번에 나가는 총알 수. */
	public void bulletDamage(int pellets) {
		damage(pellets > 1 ? "tooltip.touhoumod.damage.pellets" : "tooltip.touhoumod.damage.bullet", number(pellets));
	}

	private void damage(String key, Object... more) {
		SkillStats stats = item.stats();
		double damage = stats.flatDamage() + attack * stats.skillMultiplier();
		if (damage <= 0.0) {
			return;
		}
		String ratio = number(stats.skillMultiplier() * 100.0);
		Component amount = stats.flatDamage() > 0.0
				? Component.translatable("tooltip.touhoumod.damage.flat", number(stats.flatDamage()), ratio, number(damage))
				: Component.translatable("tooltip.touhoumod.damage.ratio", ratio, number(damage));
		Object[] args = new Object[more.length + 1];
		args[0] = amount;
		System.arraycopy(more, 0, args, 1, more.length);
		add(Component.translatable(key, args), ChatFormatting.WHITE);
	}

	/** 색을 정한 줄 하나. */
	public void add(Component line, ChatFormatting color) {
		lines.add(line.copy().withStyle(color));
	}

	/** 소수점 둘째 자리까지, 뒤의 0은 뺀 숫자. */
	public static String number(double value) {
		return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
	}

	// ---------- 마지막 줄 ----------

	private void cost() {
		if (item.isUltimate()) {
			UltCharge charge = stack.get(ModComponents.ULT_CHARGE);
			add(Component.translatable("tooltip.touhoumod.gauge",
					charge == null ? item.character().ultimateGauge() : charge.max()), ChatFormatting.YELLOW);
		} else if (cooldownSeconds() >= SkillTiming.COOLDOWN_DISPLAY_SECONDS) {
			add(Component.translatable("tooltip.touhoumod.cooldown", number(cooldownSeconds())), ChatFormatting.YELLOW);
		}
	}
}
