package com.touhoumod.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.touhoumod.respawn.RespawnConfig;
import com.touhoumod.respawn.SpawnPoint;
import com.touhoumod.respawn.SpawnPoints;
import com.touhoumod.team.ZoneTeam;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;

/**
 * /touhou spawn (관리자)
 * <ul>
 *   <li>set blue|red : 내가 서 있는 위치와 바라보는 방향으로 부활 포인트 설치 (기존 포인트는 바뀜)</li>
 *   <li>remove blue|red : 그 팀의 부활 포인트 삭제</li>
 *   <li>list : 팀별 부활 포인트 위치</li>
 *   <li>clear : 모든 부활 포인트 삭제</li>
 *   <li>size [숫자] : 부활 지역(= 바닥 표시) 한 변의 블록 수 보기 / 바꾸기 (홀수만, 기본 7)</li>
 * </ul>
 */
final class SpawnCommand {
	private SpawnCommand() {
	}

	static LiteralArgumentBuilder<CommandSourceStack> node() {
		LiteralArgumentBuilder<CommandSourceStack> set = Commands.literal("set");
		LiteralArgumentBuilder<CommandSourceStack> remove = Commands.literal("remove");
		for (ZoneTeam team : ZoneTeam.values()) {
			set.then(Commands.literal(team.id()).executes(ctx -> set(ctx, team)));
			remove.then(Commands.literal(team.id()).executes(ctx -> remove(ctx, team)));
		}
		return Commands.literal("spawn")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(set)
				.then(remove)
				.then(Commands.literal("list").executes(SpawnCommand::list))
				.then(Commands.literal("clear").executes(SpawnCommand::clear))
				.then(Commands.literal("size")
						.executes(SpawnCommand::showSize)
						.then(Commands.argument("size", IntegerArgumentType.integer(
										RespawnConfig.MIN_ZONE_SIZE, RespawnConfig.MAX_ZONE_SIZE))
								.executes(ctx -> setSize(ctx, IntegerArgumentType.getInteger(ctx, "size")))));
	}

	private static int showSize(CommandContext<CommandSourceStack> ctx) {
		int size = SpawnPoints.size(ctx.getSource().getServer());
		ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.spawn.size", size, size), false);
		return size;
	}

	private static int setSize(CommandContext<CommandSourceStack> ctx, int size) {
		if (!SpawnPoints.setSize(ctx.getSource().getServer(), size)) {
			ctx.getSource().sendFailure(Component.translatable("message.touhoumod.spawn.size_odd"));
			return 0;
		}
		ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.spawn.size_set", size, size), true);
		return size;
	}

	private static int set(CommandContext<CommandSourceStack> ctx, ZoneTeam team) throws CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		SpawnPoints.set(ctx.getSource().getServer(), team,
				new SpawnPoint(player.level().dimension(), player.position(), player.getYRot()));
		ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.spawn.set", team.displayName(),
				player.getBlockX(), player.getBlockY(), player.getBlockZ()), true);
		return 1;
	}

	private static int remove(CommandContext<CommandSourceStack> ctx, ZoneTeam team) {
		if (!SpawnPoints.remove(ctx.getSource().getServer(), team)) {
			ctx.getSource().sendFailure(Component.translatable("message.touhoumod.spawn.none", team.displayName()));
			return 0;
		}
		ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.spawn.removed", team.displayName()), true);
		return 1;
	}

	private static int list(CommandContext<CommandSourceStack> ctx) {
		Map<ZoneTeam, SpawnPoint> points = SpawnPoints.all(ctx.getSource().getServer());
		ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.spawn.list_header"), false);
		for (ZoneTeam team : ZoneTeam.values()) {
			SpawnPoint point = points.get(team);
			Component line = point == null
					? Component.translatable("message.touhoumod.spawn.list_none", team.displayName())
					: Component.translatable("message.touhoumod.spawn.list_line", team.displayName(),
							(int) Math.floor(point.pos().x), (int) Math.floor(point.pos().y), (int) Math.floor(point.pos().z),
							point.dimension().identifier().toString());
			ctx.getSource().sendSuccess(() -> line, false);
		}
		return points.size();
	}

	private static int clear(CommandContext<CommandSourceStack> ctx) {
		int count = SpawnPoints.clear(ctx.getSource().getServer());
		ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.spawn.cleared", count), true);
		return count;
	}
}
