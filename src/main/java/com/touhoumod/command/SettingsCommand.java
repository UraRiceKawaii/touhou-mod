package com.touhoumod.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.touhoumod.settings.TouhouSettings;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * /touhou settings ... : 서버 전체 설정 켜고 끄기 (관리자, {@link TouhouCommand}가 등록).
 * <ul>
 *   <li>/touhou settings              : 모든 설정 보기</li>
 *   <li>/touhou settings &lt;설정&gt;       : 설정 하나 보기</li>
 *   <li>/touhou settings &lt;설정&gt; on|off : 켜기 / 끄기</li>
 * </ul>
 * 설정: mobspawn (몹 자연 스폰), weather (맑음 고정), daytime (낮 고정), nocooldown (쿨타임 0 모드).
 */
public final class SettingsCommand {
	private SettingsCommand() {
	}

	static LiteralArgumentBuilder<CommandSourceStack> node() {
		LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("settings")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(SettingsCommand::showAll);
		for (TouhouSettings.Key key : TouhouSettings.Key.values()) {
			root.then(Commands.literal(key.id())
					.executes(ctx -> show(ctx, key))
					.then(Commands.literal("on").executes(ctx -> set(ctx, key, true)))
					.then(Commands.literal("off").executes(ctx -> set(ctx, key, false))));
		}
		return root;
	}

	private static int set(CommandContext<CommandSourceStack> ctx, TouhouSettings.Key key, boolean value) {
		TouhouSettings.set(ctx.getSource().getServer(), key, value);
		ctx.getSource().sendSuccess(() -> line(key), true);
		return 1;
	}

	private static int show(CommandContext<CommandSourceStack> ctx, TouhouSettings.Key key) {
		ctx.getSource().sendSuccess(() -> line(key), false);
		return TouhouSettings.get(key) ? 1 : 0;
	}

	private static int showAll(CommandContext<CommandSourceStack> ctx) {
		ctx.getSource().sendSuccess(() -> Component.translatable("command.touhoumod.settings.header")
				.withStyle(ChatFormatting.GOLD), false);
		for (TouhouSettings.Key key : TouhouSettings.Key.values()) {
			ctx.getSource().sendSuccess(() -> line(key), false);
		}
		return 1;
	}

	/** "몹 자연 스폰 (mobspawn): 꺼짐" */
	private static Component line(TouhouSettings.Key key) {
		boolean on = TouhouSettings.get(key);
		return Component.translatable("command.touhoumod.settings.line",
				Component.translatable("command.touhoumod.settings." + key.id()), key.id(),
				Component.translatable(on ? "command.touhoumod.settings.on" : "command.touhoumod.settings.off")
						.withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED));
	}
}
