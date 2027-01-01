package com.touhoumod.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.touhoumod.skill.lemuen.DriveSkill;
import com.touhoumod.skill.lemuen.DriveTuning;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.util.List;

/**
 * /touhou drive reload : 르무엔 휠체어의 주행 수치 파일({@link DriveTuning#file()})을 다시 읽어 바로 적용한다
 * (관리자, {@link TouhouCommand}가 등록).
 */
public final class DriveCommand {
	private DriveCommand() {
	}

	static LiteralArgumentBuilder<CommandSourceStack> node() {
		return Commands.literal("drive")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("reload").executes(DriveCommand::reload));
	}

	private static int reload(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		String file = DriveTuning.file().getFileName().toString();
		try {
			List<String> wrong = DriveTuning.load();
			DriveSkill.broadcastTuning(source.getServer());
			source.sendSuccess(() -> Component.translatable("message.touhoumod.drive.reloaded", file), true);
			if (!wrong.isEmpty()) {
				source.sendFailure(Component.translatable("message.touhoumod.drive.wrong", String.join(", ", wrong)));
			}
			return 1;
		} catch (IOException e) {
			source.sendFailure(Component.translatable("message.touhoumod.drive.failed", file));
			return 0;
		}
	}
}
