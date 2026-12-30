package com.touhoumod.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.touhoumod.match.MatchMode;
import com.touhoumod.match.MatchModes;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * /touhou mode : 게임 방식 (관리자, {@link TouhouCommand}가 등록).
 * <ul>
 *   <li>/touhou mode      : 지금 방식</li>
 *   <li>/touhou mode team : 팀 점령전</li>
 *   <li>/touhou mode ffa  : 개인전</li>
 * </ul>
 * 게임 중에는 바꿀 수 없다 ({@link MatchModes#setMode}).
 */
public final class ModeCommand {
	private ModeCommand() {
	}

	static LiteralArgumentBuilder<CommandSourceStack> node() {
		LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal("mode")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(ModeCommand::show);
		for (MatchMode mode : MatchMode.values()) {
			node.then(Commands.literal(mode.id()).executes(ctx -> set(ctx, mode)));
		}
		return node;
	}

	private static int show(CommandContext<CommandSourceStack> ctx) {
		MatchMode mode = MatchModes.mode();
		ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.mode.current", mode.displayName()), false);
		return 1;
	}

	private static int set(CommandContext<CommandSourceStack> ctx, MatchMode mode) {
		Component problem = MatchModes.setMode(ctx.getSource().getServer(), mode);
		if (problem != null) {
			ctx.getSource().sendFailure(problem);
			return 0;
		}
		return 1;
	}
}
