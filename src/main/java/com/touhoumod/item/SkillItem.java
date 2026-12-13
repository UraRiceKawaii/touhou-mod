package com.touhoumod.item;

import com.touhoumod.settings.TouhouSettings;
import com.touhoumod.zone.ZoneCapture;
import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.skill.Skill;
import com.touhoumod.skill.SkillContext;
import com.touhoumod.skill.SkillStats;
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
 */
public class SkillItem extends Item {
	private final CharacterDefinition character;
	private final SkillStats stats;
	private final Skill skill;

	public SkillItem(Properties properties, CharacterDefinition character, SkillStats stats, Skill skill) {
		super(properties);
		this.character = character;
		this.stats = stats;
		this.skill = skill;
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

	/** 평타 데미지 = 캐릭터 공격력 × 평타 배율 */
	public double basicAttackDamage() {
		return character.attack() * stats.attackMultiplier();
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		boolean free = TouhouSettings.noCooldown(); // 쿨타임 0 모드: 쿨타임, 궁극기 게이지 등 사용 조건 무시
		if (!canUseSkill(player) || (!free && (player.getCooldowns().isOnCooldown(stack) || !hasSkillResource(player)))) {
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
	 * 스킬을 쓰는 데 필요한 자원이 있는지 (궁극기 게이지 등). 지금은 항상 true.
	 * 궁극기를 게이지 방식으로 바꿀 때 여기에 조건을 넣으면 된다. 쿨타임 0 모드에서는 이 검사를 건너뛴다.
	 */
	protected boolean hasSkillResource(Player player) {
		return true;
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
		tooltip.accept(Component.translatable("tooltip.touhoumod.cooldown", format(stats.cooldownSeconds()))
				.withStyle(ChatFormatting.GRAY));
	}

	static String format(double value) {
		return ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT.format(value);
	}
}
