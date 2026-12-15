package com.touhoumod.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.touhoumod.respawn.SpawnPoint;
import com.touhoumod.respawn.SpawnPoints;
import com.touhoumod.team.ZoneTeam;
import com.touhoumod.util.SafeSpots;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;

/**
 * /touhou spawn (관리자)
 * <ul>
 *   <li>set blue|red : 발밑 블록 기준으로 부활 구역(발코니)과 부활 포인트 설치 (기존 포인트는 바뀜).
 *       23×23 바닥이 발밑 블록보다 6칸 위에 깔리고, 바라보는 방향 한 면만 열린 채 세 면에 높이 6 벽이 선다.</li>
 *   <li>remove blue|red : 그 팀의 부활 포인트 삭제</li>
 *   <li>list : 팀별 부활 포인트 위치</li>
 *   <li>clear : 모든 부활 포인트 삭제</li>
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
				.then(Commands.literal("clear").executes(SpawnCommand::clear));
	}

	private static int set(CommandContext<CommandSourceStack> ctx, ZoneTeam team) throws CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		SpawnPoint point = SpawnPoint.balcony(player.level().dimension(), player.getOnPos(), player.getYRot());
		SpawnPoints.set(ctx.getSource().getServer(), team, point);
		SafeSpots.moveTo(player, player.level(), point.pos());
		BlockPos at = BlockPos.containing(point.pos());
		ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.spawn.set", team.displayName(),
				at.getX(), at.getY(), at.getZ()), true);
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
