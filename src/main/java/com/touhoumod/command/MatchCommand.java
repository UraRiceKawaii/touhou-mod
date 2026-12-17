package com.touhoumod.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.touhoumod.match.Match;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * /touhou 아래의 점령전 게임 명령어 (관리자, {@link TouhouCommand}가 등록).
 * <ul>
 *   <li>/touhou match start  : 게임 시작 (점령지 초기화 후 3분)</li>
 *   <li>/touhou match stop   : 게임 강제 종료 (승패 없음)</li>
 *   <li>/touhou match status : 게임 중인지, 남은 시간</li>
 * </ul>
 */
public final class MatchCommand {
	private MatchCommand() {
	}

	/** /touhou match ... (관리자) */
	static LiteralArgumentBuilder<CommandSourceStack> node() {
		return Commands.literal("match")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("start").executes(MatchCommand::start))
				.then(Commands.literal("stop").executes(MatchCommand::stop))
				.then(Commands.literal("status").executes(MatchCommand::status));
	}

	private static int start(CommandContext<CommandSourceStack> ctx) {
		java.util.List<Component> problems = Match.start(ctx.getSource().getServer());
		if (!problems.isEmpty()) {
			problems.forEach(ctx.getSource()::sendFailure); // 이미 게임 중, 부활 포인트가 없는 팀 등
			return 0;
		}
		return 1;
	}

	private static int stop(CommandContext<CommandSourceStack> ctx) {
		if (!Match.stop(ctx.getSource().getServer())) {
			ctx.getSource().sendFailure(Component.translatable("message.touhoumod.match.not_running"));
			return 0;
		}
		return 1;
	}

	private static int status(CommandContext<CommandSourceStack> ctx) {
		Component message = Match.isRunning()
				? Component.translatable("message.touhoumod.match.status_running", Match.format(Match.remainingTicks()))
				: Component.translatable("message.touhoumod.match.not_running");
		ctx.getSource().sendSuccess(() -> message, false);
		return Match.isRunning() ? 1 : 0;
	}
}
