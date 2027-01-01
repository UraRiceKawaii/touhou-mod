package com.touhoumod.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.touhoumod.map.RaceMaps;
import com.touhoumod.race.Race;
import com.touhoumod.race.RaceRecords;
import com.touhoumod.util.SafeSpots;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.function.ToIntFunction;

/**
 * /touhou race ... : 르무엔 레이싱 ({@link Race}, {@link TouhouCommand}가 등록).
 * <ul>
 *   <li>join, leave, record: 누구나</li>
 *   <li>start, stop: 관리자</li>
 *   <li>map create: 내가 선 곳이 출발선이 되게 트랙을 짓는다 (관리자). map reset: 같은 자리에 다시 짓기,
 *       map remove: 지우고 원래 지형으로</li>
 * </ul>
 */
final class RaceCommand {
	private RaceCommand() {
	}

	static LiteralArgumentBuilder<CommandSourceStack> node() {
		return Commands.literal("race")
				.then(Commands.literal("join").executes(ctx -> answer(ctx,
						Race.join(ctx.getSource().getPlayerOrException()))))
				.then(Commands.literal("leave").executes(ctx -> answer(ctx,
						Race.leave(ctx.getSource().getPlayerOrException()))))
				.then(Commands.literal("record").executes(RaceCommand::record))
				.then(Commands.literal("start").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.executes(ctx -> answer(ctx, Race.start(ctx.getSource().getServer()))))
				.then(Commands.literal("stop").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.executes(ctx -> answer(ctx, Race.stop() ? null
								: Component.translatable("message.touhoumod.race.not_running"))))
				.then(Commands.literal("map").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.then(Commands.literal("create").executes(ctx -> built(ctx,
								RaceMaps.create(ctx.getSource().getPlayerOrException()))))
						.then(Commands.literal("reset").executes(ctx -> built(ctx,
								RaceMaps.reset(ctx.getSource().getServer()))))
						.then(Commands.literal("remove").executes(RaceCommand::remove)));
	}

	/** problem이 null이면 성공. */
	private static int answer(CommandContext<CommandSourceStack> ctx, Component problem) {
		if (problem != null) {
			ctx.getSource().sendFailure(problem);
			return 0;
		}
		return 1;
	}

	private static int built(CommandContext<CommandSourceStack> ctx, RaceMaps.Result result) {
		if (result.problem() != null) {
			return answer(ctx, result.problem());
		}
		ServerPlayer player = ctx.getSource().getPlayer();
		if (player != null) {
			SafeSpots.moveTo(player, result.level(), result.arrival());
		}
		ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.race.map_built",
				result.changedBlocks()).withStyle(ChatFormatting.GREEN), true);
		return 1;
	}

	private static int remove(CommandContext<CommandSourceStack> ctx) {
		Component problem = RaceMaps.remove(ctx.getSource().getServer());
		if (problem == null) {
			ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.race.map_removed"), true);
		}
		return answer(ctx, problem);
	}

	private static int record(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		MinecraftServer server = ctx.getSource().getServer();
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		RaceRecords.Entry mine = RaceRecords.get(server, player.getUUID());
		player.sendSystemMessage(Component.translatable("message.touhoumod.race.record_mine",
				RaceRecords.format(mine.lap()), RaceRecords.format(mine.race())).withStyle(ChatFormatting.GOLD));
		top(player, "message.touhoumod.race.record_top_race", RaceRecords.Entry::race);
		top(player, "message.touhoumod.race.record_top_lap", RaceRecords.Entry::lap);
		return 1;
	}

	private static void top(ServerPlayer player, String titleKey, ToIntFunction<RaceRecords.Entry> time) {
		List<RaceRecords.Entry> entries = RaceRecords.top(player.level().getServer(), time);
		player.sendSystemMessage(Component.translatable(titleKey).withStyle(ChatFormatting.YELLOW));
		if (entries.isEmpty()) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.race.record_none")
					.withStyle(ChatFormatting.GRAY));
		}
		for (int i = 0; i < entries.size(); i++) {
			RaceRecords.Entry entry = entries.get(i);
			player.sendSystemMessage(Component.literal(" " + (i + 1) + ". " + entry.name() + "  "
					+ RaceRecords.format(time.applyAsInt(entry))).withStyle(entry.id().equals(player.getUUID())
					? ChatFormatting.WHITE : ChatFormatting.GRAY));
		}
	}
}
