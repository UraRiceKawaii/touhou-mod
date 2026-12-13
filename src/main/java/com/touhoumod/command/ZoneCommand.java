package com.touhoumod.command;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.touhoumod.team.Teams;
import com.touhoumod.team.ZoneTeam;
import com.touhoumod.zone.CaptureZone;
import com.touhoumod.zone.ZoneConfig;
import com.touhoumod.zone.ZoneMessages;
import com.touhoumod.zone.Zones;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * /touhou 아래의 점령전 명령어 ({@link TouhouCommand}가 등록).
 * <ul>
 *   <li>/touhou team blue | red | leave : 팀 들어가기 / 나오기 (누구나)</li>
 *   <li>/touhou zone create : 발밑 블록을 중심으로 점령지 설치 (관리자)</li>
 *   <li>/touhou zone remove : 가장 가까운 점령지 삭제, 원래 블록으로 되돌림 (관리자)</li>
 *   <li>/touhou zone reset  : 모든 점령지를 중립(회색)으로 초기화 (관리자)</li>
 *   <li>/touhou zone list   : 점령지 목록, 위치, 소유 팀 (관리자)</li>
 *   <li>/touhou zone rename &lt;이름&gt; &lt;새 이름&gt; : 점령지 이름 바꾸기 (관리자)</li>
 * </ul>
 */
public final class ZoneCommand {
	private ZoneCommand() {
	}

	/** /touhou team ... (누구나) */
	static LiteralArgumentBuilder<CommandSourceStack> teamNode() {
		return Commands.literal("team")
				.then(Commands.literal("blue").executes(ctx -> join(ctx, ZoneTeam.BLUE)))
				.then(Commands.literal("red").executes(ctx -> join(ctx, ZoneTeam.RED)))
				.then(Commands.literal("leave").executes(ZoneCommand::leave));
	}

	/** /touhou zone ... (관리자) */
	static LiteralArgumentBuilder<CommandSourceStack> zoneNode() {
		return Commands.literal("zone")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("create").executes(ZoneCommand::create))
				.then(Commands.literal("remove").executes(ZoneCommand::remove))
				.then(Commands.literal("reset").executes(ZoneCommand::reset))
				.then(Commands.literal("list").executes(ZoneCommand::list))
				// 지금 이름은 Tab으로 자동 완성된다 (한글 이름은 따옴표로 감싸서).
				// 새 이름은 마지막 인자라 한글도 따옴표 없이 쓸 수 있다.
				.then(Commands.literal("rename")
						.then(Commands.argument("zone", StringArgumentType.string())
								.suggests(ZoneCommand::suggestZoneNames)
								.then(Commands.argument("name", StringArgumentType.greedyString())
										.executes(ZoneCommand::rename))));
	}

	private static CompletableFuture<Suggestions> suggestZoneNames(CommandContext<CommandSourceStack> ctx,
			SuggestionsBuilder builder) {
		for (CaptureZone zone : Zones.all(ctx.getSource().getServer())) {
			String name = zone.name();
			boolean plain = name.chars().allMatch(c -> StringReader.isAllowedInUnquotedString((char) c));
			builder.suggest(plain ? name : "\"" + name + "\"");
		}
		return builder.buildFuture();
	}

	private static int join(CommandContext<CommandSourceStack> ctx, ZoneTeam team) throws CommandSyntaxException {
		Teams.join(ctx.getSource().getPlayerOrException(), team);
		return 1;
	}

	private static int leave(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		Teams.leave(ctx.getSource().getPlayerOrException());
		return 1;
	}

	private static int create(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		ServerLevel level = ctx.getSource().getLevel();
		// 발밑 블록: 발 바로 아래 (블록 가장자리에 걸쳐 있어도 서 있는 블록을 찾도록 getOnPos 사용)
		BlockPos below = player.getOnPos();
		if (level.getBlockState(below).isAir()) {
			ctx.getSource().sendFailure(Component.translatable("message.touhoumod.zone.no_ground"));
			return 0;
		}
		Zones.CreateResult result = Zones.create(level, below);
		Component message = ZoneMessages.createResult(result, below);
		if (result == Zones.CreateResult.SUCCESS) {
			ctx.getSource().sendSuccess(() -> message, true);
			return 1;
		}
		ctx.getSource().sendFailure(message);
		return 0;
	}

	private static int remove(CommandContext<CommandSourceStack> ctx) {
		ServerLevel level = ctx.getSource().getLevel();
		Optional<CaptureZone> nearest = Zones.nearest(level, ctx.getSource().getPosition());
		if (nearest.isEmpty()) {
			ctx.getSource().sendFailure(Component.translatable("message.touhoumod.zone.none_here"));
			return 0;
		}
		CaptureZone zone = nearest.get();
		Zones.remove(level, zone);
		ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.zone.removed", zone.name()), true);
		return 1;
	}

	private static int reset(CommandContext<CommandSourceStack> ctx) {
		int count = Zones.resetAll(ctx.getSource().getServer());
		ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.zone.reset", count), true);
		return count;
	}

	private static int rename(CommandContext<CommandSourceStack> ctx) {
		String from = StringArgumentType.getString(ctx, "zone");
		String to = StringArgumentType.getString(ctx, "name");
		Zones.RenameResult result = Zones.rename(ctx.getSource().getServer(), from, to);
		switch (result) {
			case SUCCESS -> ctx.getSource().sendSuccess(
					() -> Component.translatable("message.touhoumod.zone.renamed", from, to), true);
			case NOT_FOUND -> ctx.getSource().sendFailure(Component.translatable("message.touhoumod.zone.not_found", from));
			case DUPLICATE -> ctx.getSource().sendFailure(Component.translatable("message.touhoumod.zone.name_taken", to));
			case INVALID -> ctx.getSource().sendFailure(
					Component.translatable("message.touhoumod.zone.name_invalid", ZoneConfig.MAX_NAME_LENGTH));
		}
		return result == Zones.RenameResult.SUCCESS ? 1 : 0;
	}

	private static int list(CommandContext<CommandSourceStack> ctx) {
		List<CaptureZone> zones = Zones.all(ctx.getSource().getServer());
		if (zones.isEmpty()) {
			ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.zone.list_empty"), false);
			return 0;
		}
		ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.zone.list_header", zones.size()),
				false);
		for (CaptureZone zone : zones) {
			ctx.getSource().sendSuccess(() -> ZoneMessages.listLine(zone), false);
		}
		return zones.size();
	}
}
