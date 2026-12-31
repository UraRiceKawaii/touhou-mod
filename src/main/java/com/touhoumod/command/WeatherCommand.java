package com.touhoumod.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.touhoumod.skill.tenshi.TenshiWeather;
import com.touhoumod.skill.tenshi.Weather;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * /touhou weather : 텐시의 날씨 확인용 (관리자, {@link TouhouCommand}가 등록).
 * <ul>
 *   <li>/touhou weather : 지금 날씨</li>
 *   <li>/touhou weather clear|dust|snow|rain|aurora : 바꾸기 (게임 중이 아니어도 된다)</li>
 *   <li>/touhou weather off : 없애기</li>
 * </ul>
 * 게임을 시작하면 새로 뽑고, 게임이 끝나면 없어진다. 실제 월드 날씨는 {@code /touhou settings weather}.
 */
public final class WeatherCommand {
	private WeatherCommand() {
	}

	static LiteralArgumentBuilder<CommandSourceStack> node() {
		LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal("weather")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(WeatherCommand::show)
				.then(Commands.literal("off").executes(ctx -> set(ctx, null)));
		for (Weather weather : Weather.values()) {
			node.then(Commands.literal(weather.id()).executes(ctx -> set(ctx, weather)));
		}
		return node;
	}

	private static int set(CommandContext<CommandSourceStack> ctx, Weather weather) {
		TenshiWeather.set(weather);
		return show(ctx);
	}

	private static int show(CommandContext<CommandSourceStack> ctx) {
		Weather weather = TenshiWeather.current();
		Component name = weather == null ? Component.translatable("message.touhoumod.weather.none") : weather.displayName();
		ctx.getSource().sendSuccess(() -> Component.translatable("message.touhoumod.weather.current", name), false);
		return 1;
	}
}
