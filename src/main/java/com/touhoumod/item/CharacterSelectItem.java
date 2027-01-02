package com.touhoumod.item;

import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.CharacterManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/** 우클릭하면 해당 캐릭터를 선택하는 아이템. */
public class CharacterSelectItem extends Item {
	private final CharacterDefinition character;

	public CharacterSelectItem(Properties properties, CharacterDefinition character) {
		super(properties);
		this.character = character;
	}

	public CharacterDefinition character() {
		return character;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(player instanceof ServerPlayer serverPlayer)) {
			return InteractionResult.SUCCESS;
		}
		return CharacterManager.select(serverPlayer, character) ? InteractionResult.SUCCESS : InteractionResult.FAIL;
	}

	@Override
	@SuppressWarnings("deprecation") // 바닐라도 아직 쓰는 메서드라 정상 동작함
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
			Consumer<Component> tooltip, TooltipFlag flag) {
		tooltip.accept(Component.translatable("tooltip.touhoumod.origin", character.origin().displayName())
				.withStyle(ChatFormatting.GRAY));
		tooltip.accept(Component.translatable("tooltip.touhoumod.max_health",
				SkillItem.format(character.maxHealth()), SkillItem.format(character.maxHealth() / 2.0))
				.withStyle(ChatFormatting.GRAY));
		tooltip.accept(Component.translatable("tooltip.touhoumod.attack", SkillItem.format(character.attack()))
				.withStyle(ChatFormatting.GRAY));
		tooltip.accept(Component.translatable("tooltip.touhoumod.speed", SkillItem.format(character.speedMultiplier()))
				.withStyle(ChatFormatting.GRAY));
		tooltip.accept(Component.translatable("tooltip.touhoumod.attack_speed", SkillItem.format(character.attackSpeed()))
				.withStyle(ChatFormatting.GRAY));
		tooltip.accept(Component.translatable("tooltip.touhoumod.select_hint").withStyle(ChatFormatting.YELLOW));
	}
}
