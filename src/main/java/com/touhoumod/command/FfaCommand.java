package com.touhoumod.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.touhoumod.ffa.FfaAdminItems;
import com.touhoumod.ffa.FfaArenas;
import com.touhoumod.ffa.FfaConfig;
import com.touhoumod.ffa.FfaGenerator;
import com.touhoumod.ffa.FfaParticipants;
import com.touhoumod.ffa.FfaPoint;
import com.touhoumod.ffa.FfaReview;
import com.touhoumod.ffa.FfaScores;
import com.touhoumod.ffa.FfaSpots;
import com.touhoumod.ffa.FfaTools;
import com.touhoumod.match.MatchModes;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * /touhou ffa : 개인전 ({@link TouhouCommand}가 등록).
 * <ul>
 *   <li>/touhou ffa join | leave | players : 참가, 나가기, 참가자와 점수 (누구나)</li>
 *   <li>/touhou ffa setup : 범위 지정 아이템을 손에 든다 (관리자)</li>
 *   <li>/touhou ffa pos1 | pos2 : 발밑 블록을 첫 번째 / 두 번째 꼭짓점으로 (관리자)</li>
 *   <li>/touhou ffa generate : 거점과 부활 지점 자동 배치 → 검토 (관리자)</li>
 *   <li>/touhou ffa list | tp &lt;번호&gt; | next : 위치 목록 (눌러서 이동), 이동, 차례로 이동 (관리자)</li>
 *   <li>/touhou ffa reroll &lt;번호&gt;|all : 자동 위치 다시 고르기 (관리자)</li>
 *   <li>/touhou ffa move &lt;번호&gt; : 내 위치로 옮기기 (관리자)</li>
 *   <li>/touhou ffa approve | cancel : 승인 (카운트다운 후 시작), 취소 (관리자)</li>
 *   <li>/touhou ffa save | load &lt;이름&gt; : 배치를 이름 붙여 저장, 불러오기 (관리자)</li>
 * </ul>
 */
public final class FfaCommand {
	private static final SuggestionProvider<CommandSourceStack> POINT_IDS = (ctx, builder) -> {
		MinecraftServer server = ctx.getSource().getServer();
		List<String> ids = new ArrayList<>();
		FfaArenas.allPoints(server).forEach(p -> ids.add(FfaArenas.label(server, p)));
		return SharedSuggestionProvider.suggest(ids, builder);
	};
	private static final SuggestionProvider<CommandSourceStack> REROLL_IDS = (ctx, builder) -> {
		MinecraftServer server = ctx.getSource().getServer();
		List<String> ids = new ArrayList<>();
		ids.add("all");
		FfaArenas.allPoints(server).stream().filter(p -> !p.manual())
				.forEach(p -> ids.add(FfaArenas.label(server, p)));
		return SharedSuggestionProvider.suggest(ids, builder);
	};
	private static final SuggestionProvider<CommandSourceStack> LAYOUTS = (ctx, builder) ->
			SharedSuggestionProvider.suggest(FfaArenas.layoutNames(ctx.getSource().getServer()), builder);

	private FfaCommand() {
	}

	static LiteralArgumentBuilder<CommandSourceStack> node() {
		return Commands.literal("ffa")
				.then(Commands.literal("join").executes(ctx -> FfaParticipants.join(player(ctx)) ? 1 : 0))
				.then(Commands.literal("leave").executes(ctx -> FfaParticipants.leave(player(ctx)) ? 1 : 0))
				.then(Commands.literal("players").executes(FfaCommand::players))
				.then(admin("setup").executes(FfaCommand::setup))
				.then(admin("pos1").executes(ctx -> corner(ctx, 1)))
				.then(admin("pos2").executes(ctx -> corner(ctx, 2)))
				.then(admin("generate").executes(FfaCommand::generate))
				.then(admin("list").executes(FfaCommand::list))
				.then(admin("tp").then(Commands.argument("id", StringArgumentType.word()).suggests(POINT_IDS)
						.executes(FfaCommand::tp)))
				.then(admin("next").executes(ctx -> {
					FfaTools.next(player(ctx));
					return 1;
				}))
				.then(admin("reroll").then(Commands.argument("id", StringArgumentType.word()).suggests(REROLL_IDS)
						.executes(FfaCommand::reroll)))
				.then(admin("move").then(Commands.argument("id", StringArgumentType.word()).suggests(POINT_IDS)
						.executes(FfaCommand::move)))
				.then(admin("approve").executes(ctx -> FfaReview.approve(player(ctx)) ? 1 : 0))
				.then(admin("cancel").executes(ctx -> {
					FfaReview.cancel(player(ctx));
					return 1;
				}))
				.then(admin("save").then(Commands.argument("name", StringArgumentType.word()).suggests(LAYOUTS)
						.executes(FfaCommand::save)))
				.then(admin("load").then(Commands.argument("name", StringArgumentType.word()).suggests(LAYOUTS)
						.executes(FfaCommand::load)));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> admin(String name) {
		return Commands.literal(name).requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
	}

	private static ServerPlayer player(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		return ctx.getSource().getPlayerOrException();
	}

	private static void fail(CommandSourceStack source, Component message) {
		source.sendFailure(message);
	}

	// ===================== 범위, 생성 =====================

	private static int setup(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		ServerPlayer player = player(ctx);
		if (!FfaTools.requireEditable(player)) {
			return 0;
		}
		FfaAdminItems.giveSetupItem(player);
		player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.next.setup")
				.withStyle(ChatFormatting.AQUA));
		return 1;
	}

	private static int corner(CommandContext<CommandSourceStack> ctx, int which) throws CommandSyntaxException {
		ServerPlayer player = player(ctx);
		FfaTools.setCorner(player, player.blockPosition().below(), which);
		return 1;
	}

	private static int generate(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		ServerPlayer player = player(ctx);
		if (!FfaTools.requireEditable(player)) {
			return 0;
		}
		Component problem = FfaGenerator.start(player);
		if (problem != null) {
			fail(ctx.getSource(), problem);
			return 0;
		}
		int players = FfaArenas.plannedPlayers(ctx.getSource().getServer());
		ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.ffa.gen.started", players,
				FfaArenas.requiredZones(players), FfaArenas.requiredSpawns(players)).withStyle(ChatFormatting.YELLOW),
				false);
		return 1;
	}

	// ===================== 검토 =====================

	/** 모든 위치 목록. 줄을 누르면 그 위치로 간다. */
	private static int list(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		MinecraftServer server = source.getServer();
		List<FfaPoint> all = FfaArenas.allPoints(server);
		if (all.isEmpty()) {
			fail(source, Component.translatable("message.touhoumod.ffa.list_empty"));
			return 0;
		}
		source.sendSuccess(() -> Component.translatable("message.touhoumod.ffa.list_header",
				Component.translatable("message.touhoumod.ffa.stage." + FfaArenas.stage(server).name().toLowerCase()),
				FfaArenas.points(server, FfaPoint.Kind.ZONE).size(),
				FfaArenas.points(server, FfaPoint.Kind.SPAWN).size()).withStyle(ChatFormatting.GOLD), false);
		for (FfaPoint p : all) {
			String label = FfaArenas.label(server, p);
			MutableComponent line = Component.translatable("message.touhoumod.ffa.list_line", p.kind().displayName(),
					label, p.pos().getX(), p.pos().getY(), p.pos().getZ(),
					Component.translatable(p.manual() ? "message.touhoumod.ffa.manual" : "message.touhoumod.ffa.auto"));
			String command = "/touhou ffa tp " + label;
			line.withStyle(style -> style.withColor(p.kind() == FfaPoint.Kind.ZONE ? ChatFormatting.YELLOW
							: ChatFormatting.AQUA)
					.withClickEvent(new ClickEvent.RunCommand(command))
					.withHoverEvent(new HoverEvent.ShowText(Component.literal(command))));
			source.sendSuccess(() -> line, false);
		}
		return all.size();
	}

	private static FfaPoint point(CommandContext<CommandSourceStack> ctx) {
		String id = StringArgumentType.getString(ctx, "id");
		FfaPoint point = FfaArenas.find(ctx.getSource().getServer(), id);
		if (point == null) {
			ctx.getSource().sendFailure(Component.translatable("message.touhoumod.ffa.unknown_id", id));
		}
		return point;
	}

	private static int tp(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		ServerPlayer player = player(ctx);
		FfaPoint point = point(ctx);
		if (point == null) {
			return 0;
		}
		FfaTools.teleport(player, point);
		return 1;
	}

	private static int reroll(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		ServerPlayer player = player(ctx);
		MinecraftServer server = ctx.getSource().getServer();
		if (FfaArenas.stage(server) != FfaArenas.Stage.REVIEW) {
			fail(ctx.getSource(), Component.translatable("message.touhoumod.ffa.approve.not_review"));
			return 0;
		}
		String id = StringArgumentType.getString(ctx, "id");
		FfaPoint point = null;
		if (!id.equalsIgnoreCase("all")) {
			point = point(ctx);
			if (point == null) {
				return 0;
			}
		}
		Component problem = FfaGenerator.reroll(player, point);
		if (problem != null) {
			fail(ctx.getSource(), problem);
			return 0;
		}
		if (point != null) {
			ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.ffa.rerolled", id)
					.withStyle(ChatFormatting.GREEN), false);
		}
		return 1;
	}

	private static int move(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		ServerPlayer player = player(ctx);
		if (!FfaTools.requireEditable(player)) {
			return 0;
		}
		FfaPoint point = point(ctx);
		if (point == null) {
			return 0;
		}
		MinecraftServer server = ctx.getSource().getServer();
		String label = FfaArenas.label(server, point);
		BlockPos feet = player.blockPosition();
		List<Component> problems = FfaSpots.problems(server, player.level(), point.kind(), feet, point);
		FfaArenas.replace(server, point, feet, true);
		ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.ffa.moved",
				point.kind().displayName(), label, feet.getX(), feet.getY(), feet.getZ())
				.withStyle(ChatFormatting.GREEN), false);
		FfaTools.warn(player, problems);
		return 1;
	}

	private static int save(CommandContext<CommandSourceStack> ctx) {
		String name = StringArgumentType.getString(ctx, "name");
		MinecraftServer server = ctx.getSource().getServer();
		if (FfaArenas.arena(server).isEmpty() && FfaArenas.allPoints(server).isEmpty()) {
			fail(ctx.getSource(), Component.translatable("message.touhoumod.ffa.list_empty"));
			return 0;
		}
		FfaArenas.saveLayout(server, name);
		ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.ffa.saved", name,
				FfaArenas.allPoints(server).size()).withStyle(ChatFormatting.GREEN), false);
		return 1;
	}

	private static int load(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		ServerPlayer player = player(ctx);
		if (!FfaTools.requireEditable(player)) {
			return 0;
		}
		String name = StringArgumentType.getString(ctx, "name");
		MinecraftServer server = ctx.getSource().getServer();
		if (!FfaArenas.loadLayout(server, name)) {
			fail(ctx.getSource(), Component.translatable("message.touhoumod.ffa.layout_missing", name));
			return 0;
		}
		ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.ffa.loaded", name,
				FfaArenas.allPoints(server).size()).withStyle(ChatFormatting.GREEN), false);
		if (FfaArenas.stage(server) == FfaArenas.Stage.REVIEW) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.next.review")
					.withStyle(ChatFormatting.AQUA));
		}
		return 1;
	}

	// ===================== 참가자 =====================

	/** 참가자 목록 (접속 여부, 게임 중이면 점수와 킬/데스). */
	private static int players(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		MinecraftServer server = source.getServer();
		source.sendSuccess(() -> Component.translatable("message.touhoumod.ffa.players_header",
				MatchModes.mode().displayName(), MatchModes.participants().size(), FfaConfig.MAX_PLAYERS)
				.withStyle(ChatFormatting.GOLD), false);
		for (UUID id : MatchModes.participants()) {
			ServerPlayer online = server.getPlayerList().getPlayer(id);
			FfaScores.Stats stats = FfaScores.get(id);
			String name = online != null ? online.getScoreboardName() : stats != null ? stats.name() : id.toString();
			Component line = stats == null
					? Component.translatable("message.touhoumod.ffa.players_line", name)
					: Component.translatable("message.touhoumod.ffa.players_line_score", name, stats.score(),
							stats.kills(), stats.deaths());
			source.sendSuccess(() -> line.copy().withStyle(online != null ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY),
					false);
		}
		return MatchModes.participants().size();
	}
}
