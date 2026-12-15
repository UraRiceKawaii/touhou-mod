package com.touhoumod.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.touhoumod.settings.TouhouSettings;
import com.touhoumod.skill.fx.Cutscenes;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * /touhou settings ... : 설정 켜고 끄기 ({@link TouhouCommand}가 등록).
 * <ul>
 *   <li>/touhou settings              : 모든 설정 보기 (관리자는 서버 설정 + 내 설정, 그 외는 내 설정만)</li>
 *   <li>/touhou settings &lt;설정&gt;       : 설정 하나 보기</li>
 *   <li>/touhou settings &lt;설정&gt; on|off : 켜기 / 끄기</li>
 * </ul>
 * 서버 설정 (관리자): mobspawn (몹 자연 스폰), weather (맑음 고정), daytime (낮 고정), nocooldown (쿨타임 0 모드: 궁극기 게이지 무시), xplog.
 * 내 설정 (누구나, 플레이어마다 따로 저장): cutscene (궁극기 카메라 연출, 기본 켜짐).
 */
public final class SettingsCommand {
	private static final String CUTSCENE = "cutscene";

	private SettingsCommand() {
	}

	static LiteralArgumentBuilder<CommandSourceStack> node() {
		LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("settings")
				.executes(SettingsCommand::showAll);
		for (TouhouSettings.Key key : TouhouSettings.Key.values()) {
			root.then(Commands.literal(key.id())
					.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
					.executes(ctx -> show(ctx, key))
					.then(Commands.literal("on").executes(ctx -> set(ctx, key, true)))
					.then(Commands.literal("off").executes(ctx -> set(ctx, key, false))));
		}
		root.then(Commands.literal(CUTSCENE)
				.requires(CommandSourceStack::isPlayer)
				.executes(SettingsCommand::showCutscene)
				.then(Commands.literal("on").executes(ctx -> setCutscene(ctx, true)))
				.then(Commands.literal("off").executes(ctx -> setCutscene(ctx, false))));
		return root;
	}

	private static int set(CommandContext<CommandSourceStack> ctx, TouhouSettings.Key key, boolean value) {
		TouhouSettings.set(ctx.getSource().getServer(), key, value);
		ctx.getSource().sendSuccess(() -> line(key.id(), TouhouSettings.get(key)), true);
		return 1;
	}

	private static int show(CommandContext<CommandSourceStack> ctx, TouhouSettings.Key key) {
		ctx.getSource().sendSuccess(() -> line(key.id(), TouhouSettings.get(key)), false);
		return TouhouSettings.get(key) ? 1 : 0;
	}

	private static int setCutscene(CommandContext<CommandSourceStack> ctx, boolean value)
			throws CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		Cutscenes.setEnabled(player, value);
		ctx.getSource().sendSuccess(() -> line(CUTSCENE, value), false);
		return 1;
	}

	private static int showCutscene(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		boolean on = Cutscenes.enabled(ctx.getSource().getPlayerOrException());
		ctx.getSource().sendSuccess(() -> line(CUTSCENE, on), false);
		return on ? 1 : 0;
	}

	private static int showAll(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		if (Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(source)) {
			source.sendSuccess(() -> Component.translatable("command.touhoumod.settings.header")
					.withStyle(ChatFormatting.GOLD), false);
			for (TouhouSettings.Key key : TouhouSettings.Key.values()) {
				source.sendSuccess(() -> line(key.id(), TouhouSettings.get(key)), false);
			}
		}
		ServerPlayer player = source.getPlayer();
		if (player != null) {
			boolean on = Cutscenes.enabled(player);
			source.sendSuccess(() -> Component.translatable("command.touhoumod.settings.personal_header")
					.withStyle(ChatFormatting.GOLD), false);
			source.sendSuccess(() -> line(CUTSCENE, on), false);
		}
		return 1;
	}

	/** "몹 자연 스폰 (mobspawn): 꺼짐" */
	private static Component line(String id, boolean on) {
		return Component.translatable("command.touhoumod.settings.line",
				Component.translatable("command.touhoumod.settings." + id), id,
				Component.translatable(on ? "command.touhoumod.settings.on" : "command.touhoumod.settings.off")
						.withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED));
	}
}
