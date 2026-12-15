package com.touhoumod.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.touhoumod.map.GameMaps;
import com.touhoumod.map.MapRequests;
import com.touhoumod.match.Match;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;

/**
 * /touhou map build &lt;번호&gt; (관리자): 맵을 짓는다. x, z는 맵에 정해진 절대 좌표 그대로, 1층 바닥은 내 발밑 블록 높이.
 * 처음 입력하면 확인 메시지가 뜨고, 10초 안에 한 번 더 입력하면 진행한다 ({@link MapRequests}).
 * 기존 점령지와 부활 포인트는 모두 지우고 맵의 것으로 새로 설치한다. 게임 중에는 쓸 수 없다.
 * 클릭한 블록을 중심으로 지으려면 맵 설치 아이템을 쓴다.
 * 월드에는 맵이 하나만 있다: 새로 지으면 전에 지은 맵이 원래 블록으로 되돌아간다.
 * /touhou map reset (관리자): 지어 둔 맵을 같은 자리에 지금 설정으로 다시 짓는다 (예전 크기 맵이면 예전 범위도 되돌린 뒤).
 * 맵 짓기와 같이 한 번 더 입력해 확인한다.
 * /touhou map remove (관리자): 지어 둔 맵을 지우고 원래 블록으로 되돌린다 (점령지, 부활 포인트도 지움).
 */
final class MapCommand {
	private MapCommand() {
	}

	static LiteralArgumentBuilder<CommandSourceStack> node() {
		return Commands.literal("map")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("build")
						.then(Commands.argument("map", IntegerArgumentType.integer(1))
								.suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
										GameMaps.ids().stream().map(String::valueOf), builder))
								.executes(ctx -> build(ctx, IntegerArgumentType.getInteger(ctx, "map")))))
				.then(Commands.literal("reset").executes(ctx -> MapRequests.requestReset(
						ctx.getSource().getPlayerOrException(), "message.touhoumod.map.confirm_command") ? 1 : 0))
				.then(Commands.literal("remove").executes(MapCommand::remove));
	}

	private static int remove(CommandContext<CommandSourceStack> ctx) {
		if (Match.isRunning()) {
			ctx.getSource().sendFailure(Component.translatable("message.touhoumod.map.match_running"));
			return 0;
		}
		Optional<Integer> removed = GameMaps.remove(ctx.getSource().getServer());
		if (removed.isEmpty()) {
			ctx.getSource().sendFailure(Component.translatable("message.touhoumod.map.none"));
			return 0;
		}
		ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.map.removed", removed.get()), true);
		return 1;
	}

	private static int build(CommandContext<CommandSourceStack> ctx, int id) throws CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		boolean built = MapRequests.request(player, id, 0, player.getOnPos().getY(), 0,
				"message.touhoumod.map.confirm_command");
		return built ? 1 : 0;
	}
}
