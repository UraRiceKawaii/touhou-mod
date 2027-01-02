package com.touhoumod.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.touhoumod.tuning.TuningFile;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.util.List;

/**
 * 수치 파일({@link TuningFile})을 다시 읽어 접속한 모두에게 바로 적용한다 (관리자, {@link TouhouCommand}가 등록).
 *
 * <ul>
 *   <li>/touhou drive reload : 르무엔 휠체어 주행</li>
 *   <li>/touhou keystone reload : 텐시 요석</li>
 * </ul>
 */
public final class TuningCommand {
	private TuningCommand() {
	}

	static LiteralArgumentBuilder<CommandSourceStack> node(TuningFile file) {
		return Commands.literal(file.id())
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("reload").executes(ctx -> reload(ctx, file)));
	}

	private static int reload(CommandContext<CommandSourceStack> ctx, TuningFile file) {
		CommandSourceStack source = ctx.getSource();
		String name = file.path().getFileName().toString();
		try {
			List<String> wrong = file.load();
			file.broadcast(source.getServer());
			source.sendSuccess(() -> Component.translatable("message.touhoumod.tuning.reloaded", name), true);
			if (!wrong.isEmpty()) {
				source.sendFailure(Component.translatable("message.touhoumod.tuning.wrong", String.join(", ", wrong)));
			}
			return 1;
		} catch (IOException e) {
			source.sendFailure(Component.translatable("message.touhoumod.tuning.failed", name));
			return 0;
		}
	}
}
