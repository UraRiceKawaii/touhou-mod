package com.touhoumod.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.touhoumod.character.CharacterRules;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * /touhou lock on   : 캐릭터 변경 금지
 * /touhou lock off  : 캐릭터 변경 허용
 * /touhou lock      : 현재 상태 확인
 * 관리자(OP 2) 이상만 사용 가능.
 */
public final class TouhouCommand {
	private TouhouCommand() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> register(dispatcher));
	}

	private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("touhou")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("lock")
						.executes(TouhouCommand::showLock)
						.then(Commands.literal("on").executes(ctx -> setLock(ctx, true)))
						.then(Commands.literal("off").executes(ctx -> setLock(ctx, false)))));
	}

	private static int setLock(CommandContext<CommandSourceStack> ctx, boolean locked) {
		CharacterRules.setChangeAllowed(!locked);
		return showLock(ctx);
	}

	private static int showLock(CommandContext<CommandSourceStack> ctx) {
		boolean locked = !CharacterRules.isChangeAllowed();
		ctx.getSource().sendSuccess(() -> Component.translatable(
				locked ? "command.touhoumod.lock.on" : "command.touhoumod.lock.off"), true);
		return locked ? 1 : 0;
	}
}
