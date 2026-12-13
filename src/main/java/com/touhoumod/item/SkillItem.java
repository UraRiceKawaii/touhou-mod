package com.touhoumod.item;

import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.respawn.Respawns;
import com.touhoumod.settings.TouhouSettings;
import com.touhoumod.skill.Skill;
import com.touhoumod.skill.SkillContext;
import com.touhoumod.skill.SkillStats;
import com.touhoumod.ultimate.ModComponents;
import com.touhoumod.ultimate.UltCharge;
import com.touhoumod.ultimate.UltimateConfig;
import com.touhoumod.ultimate.UltimateGauge;
import com.touhoumod.zone.ZoneCapture;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * 캐릭터 스킬 아이템. 좌클릭 평타 + 우클릭 스킬.
 * 평타 데미지는 등록 시 아이템 공격력 속성으로 들어가 바닐라 공격 판정을 그대로 쓴다 ({@link ModItems}).
 * 궁극기 아이템({@link #isUltimate()})은 쿨타임 대신 궁극기 게이지({@link UltimateGauge})가 다 차야 쓸 수 있다.
 */
public class SkillItem extends Item {
	/** 아이템 내구도 바의 최대 너비 (바닐라 13픽셀). */
	private static final int BAR_WIDTH = 13;

	private final CharacterDefinition character;
	private final SkillStats stats;
	private final Skill skill;
	private final boolean ultimate;

	public SkillItem(Properties properties, CharacterDefinition character, SkillStats stats, Skill skill, boolean ultimate) {
		super(properties);
		this.character = character;
		this.stats = stats;
		this.skill = skill;
		this.ultimate = ultimate;
	}

	public static boolean isSkillItem(ItemStack stack) {
		return stack.getItem() instanceof SkillItem;
	}

	public CharacterDefinition character() {
		return character;
	}

	public SkillStats stats() {
		return stats;
	}

	/** 궁극기인지 (쿨타임 대신 게이지 사용). */
	public boolean isUltimate() {
		return ultimate;
	}

	/** 평타 데미지 = 캐릭터 공격력 × 평타 배율 */
	public double basicAttackDamage() {
		return character.attack() * stats.attackMultiplier();
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		boolean free = TouhouSettings.noCooldown(); // 쿨타임 0 모드: 쿨타임, 궁극기 게이지 등 사용 조건 무시
		if (!canUseSkill(player) || (!free && player.getCooldowns().isOnCooldown(stack))) {
			return InteractionResult.FAIL;
		}
		if (!hasSkillResource(player, stack)) {
			if (player instanceof ServerPlayer serverPlayer) {
				UltCharge charge = UltimateGauge.state(serverPlayer, false);
				serverPlayer.sendOverlayMessage(Component.translatable("message.touhoumod.ultimate_not_ready",
						charge.value(), charge.max()));
			}
			return InteractionResult.FAIL;
		}
		if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
			return InteractionResult.SUCCESS; // 클라이언트: 팔 휘두르기만. 실제 판정은 서버.
		}

		boolean activated = skill.use(new SkillContext(serverPlayer, serverLevel, stack, character, stats));
		if (!activated) {
			return InteractionResult.FAIL;
		}
		ZoneCapture.interrupt(serverPlayer); // 스킬, 궁극기를 쓰면 점령 시도에서 빠진다
		Respawns.endProtection(serverPlayer); // 부활 무적 중에 스킬을 쓰면 무적이 풀린다
		if (ultimate) {
			UltimateGauge.consume(serverPlayer); // 쿨타임 0 모드면 줄지 않음
			return InteractionResult.SUCCESS;
		}
		int ticks = free ? 0 : stats.cooldownTicks();
		if (ticks > 0) {
			// 쿨타임은 아이템 종류 단위라 핫바 칸을 옮겨도 유지되고, 아이템 위에 자동 표시된다.
			player.getCooldowns().addCooldown(stack, ticks);
		}
		return InteractionResult.SUCCESS;
	}

	/**
	 * 스킬을 쓸 수 있는 상태인지. 스킬 봉인 상태(시전 중 등)면 불가. 쿨타임 0 모드에서도 적용된다.
	 */
	protected boolean canUseSkill(Player player) {
		return !player.hasEffect(ModEffects.SKILL_LOCK);
	}

	/**
	 * 스킬을 쓰는 데 필요한 자원이 있는지. 궁극기는 게이지가 가득 차 있어야 한다 (쿨타임 0 모드면 항상 가능).
	 * 서버는 실제 게이지를, 클라이언트는 아이템에 붙은 게이지 상태를 본다.
	 */
	protected boolean hasSkillResource(Player player, ItemStack stack) {
		if (!ultimate) {
			return true;
		}
		if (player instanceof ServerPlayer serverPlayer) {
			return UltimateGauge.state(serverPlayer, false).ready();
		}
		UltCharge charge = stack.get(ModComponents.ULT_CHARGE);
		return charge != null && charge.ready();
	}

	// ---------- 궁극기 게이지 표시 (내구도 바 자리, 반짝임) ----------

	@Override
	public boolean isBarVisible(ItemStack stack) {
		UltCharge charge = stack.get(ModComponents.ULT_CHARGE);
		return ultimate && charge != null && charge.max() > 0 && !charge.full();
	}

	@Override
	public int getBarWidth(ItemStack stack) {
		UltCharge charge = stack.get(ModComponents.ULT_CHARGE);
		return charge == null ? 0 : Math.round(BAR_WIDTH * charge.fraction());
	}

	@Override
	public int getBarColor(ItemStack stack) {
		UltCharge charge = stack.get(ModComponents.ULT_CHARGE);
		return charge != null && charge.full() ? UltimateConfig.ITEM_BAR_READY_COLOR : UltimateConfig.ITEM_BAR_COLOR;
	}

	/** 게이지가 가득 차면 인챈트처럼 빛난다. */
	@Override
	public boolean isFoil(ItemStack stack) {
		UltCharge charge = stack.get(ModComponents.ULT_CHARGE);
		return ultimate && charge != null && charge.full();
	}

	/** 번들, 셜커 상자 등 아이템 보관 아이템에 넣을 수 없게 한다. */
	@Override
	public boolean canFitInsideContainerItems() {
		return false;
	}

	@Override
	@SuppressWarnings("deprecation") // 바닐라도 아직 쓰는 메서드라 정상 동작함
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
			Consumer<Component> tooltip, TooltipFlag flag) {
		if (stats.canBasicAttack()) {
			tooltip.accept(Component.translatable("tooltip.touhoumod.basic_attack", format(basicAttackDamage()))
					.withStyle(ChatFormatting.GRAY));
		} else {
			tooltip.accept(Component.translatable("tooltip.touhoumod.basic_attack_none").withStyle(ChatFormatting.DARK_GRAY));
		}
		double skillDamage = stats.flatDamage() + character.attack() * stats.skillMultiplier();
		if (skillDamage > 0) {
			tooltip.accept(Component.translatable("tooltip.touhoumod.skill_damage", format(skillDamage))
					.withStyle(ChatFormatting.GRAY));
		}
		if (ultimate) {
			UltCharge charge = stack.get(ModComponents.ULT_CHARGE);
			int max = charge == null ? character.ultimateGauge() : charge.max();
			int value = charge == null ? 0 : charge.value();
			tooltip.accept(Component.translatable("tooltip.touhoumod.ultimate_gauge", value, max)
					.withStyle(charge != null && charge.full() ? ChatFormatting.GOLD : ChatFormatting.AQUA));
		} else {
			tooltip.accept(Component.translatable("tooltip.touhoumod.cooldown", format(stats.cooldownSeconds()))
					.withStyle(ChatFormatting.GRAY));
		}
	}

	static String format(double value) {
		return ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT.format(value);
	}
}
