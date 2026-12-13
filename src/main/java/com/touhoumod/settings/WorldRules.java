package com.touhoumod.settings;

import com.touhoumod.item.ModItems;
import com.touhoumod.item.SkillItem;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.clock.ClockTimeMarkers;
import net.minecraft.world.clock.ServerClockManager;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;

import java.util.Optional;

/**
 * {@link TouhouSettings}를 월드에 적용한다. 서버가 켜질 때(새 월드 포함) 자동으로 적용되고,
 * 설정을 바꾸면 바로 적용되며, 고정 설정은 1초마다 다시 맞춘다 (잠자기, 명령어 등으로 바뀌어도 되돌림).
 *
 * <ul>
 *   <li>날씨 고정: 날씨 변화 게임 규칙을 끄고 맑음으로. 끄면 날씨 변화 규칙을 다시 켠다.</li>
 *   <li>낮 고정: 오버월드 시계를 정오로 옮기고 멈춘다. 끄면 시계를 다시 흐르게 한다.</li>
 *   <li>몹 스폰: 자연 스폰 자체를 막는 것은 믹스인({@code NaturalSpawnerMixin}, {@code ServerLevelMixin})이 한다.</li>
 *   <li>쿨타임 0: 켤 때 모든 플레이어의 스킬 쿨타임을 지운다. 쿨타임 무시는 {@code SkillItem}이 한다.</li>
 * </ul>
 */
public final class WorldRules {
	private static final int ENFORCE_INTERVAL_TICKS = 20;

	private WorldRules() {
	}

	public static void register() {
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			TouhouSettings.load(server);
			for (TouhouSettings.Key key : TouhouSettings.Key.values()) {
				apply(server, key);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> TouhouSettings.unload());
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % ENFORCE_INTERVAL_TICKS == 0) {
				enforce(server);
			}
		});
	}

	/** 설정 하나를 지금 적용한다. */
	static void apply(MinecraftServer server, TouhouSettings.Key key) {
		boolean on = TouhouSettings.get(key);
		switch (key) {
			case WEATHER -> {
				server.getGameRules().set(GameRules.ADVANCE_WEATHER, !on, server);
				if (on) {
					clearWeather(server);
				}
			}
			case DAYTIME -> overworldClock(server).ifPresent(clock -> {
				ServerClockManager clocks = server.clockManager();
				if (on) {
					clocks.moveToTimeMarker(clock, ClockTimeMarkers.NOON);
				}
				clocks.setPaused(clock, on);
			});
			case NO_COOLDOWN -> {
				if (on) {
					for (ServerPlayer player : server.getPlayerList().getPlayers()) {
						clearSkillCooldowns(player);
					}
				}
			}
			case MOB_SPAWN, XP_LOG -> {
				// 쓰는 곳에서 매번 설정을 확인하므로 따로 할 일 없음
			}
		}
	}

	private static void enforce(MinecraftServer server) {
		if (TouhouSettings.get(TouhouSettings.Key.WEATHER)) {
			ServerLevel overworld = server.overworld();
			if (overworld.isRaining() || overworld.isThundering()) {
				clearWeather(server);
			}
		}
		if (TouhouSettings.get(TouhouSettings.Key.DAYTIME)) {
			overworldClock(server).ifPresent(clock -> {
				ServerClockManager clocks = server.clockManager();
				if (!clocks.isAtTimeMarker(clock, ClockTimeMarkers.NOON)) {
					clocks.moveToTimeMarker(clock, ClockTimeMarkers.NOON);
				}
				clocks.setPaused(clock, true);
			});
		}
	}

	private static void clearWeather(MinecraftServer server) {
		// (맑음 유지 시간, 비 시간, 비, 천둥): /weather clear와 같은 방식
		server.setWeatherParameters(1_000_000, 0, false, false);
	}

	private static Optional<Holder<WorldClock>> overworldClock(MinecraftServer server) {
		return server.overworld().dimensionTypeRegistration().value().defaultClock();
	}

	/** 플레이어의 모든 스킬 아이템 쿨타임을 지운다. */
	public static void clearSkillCooldowns(ServerPlayer player) {
		ItemCooldowns cooldowns = player.getCooldowns();
		for (SkillItem item : ModItems.allSkillItems()) {
			cooldowns.removeCooldown(cooldowns.getCooldownGroup(new ItemStack(item)));
		}
	}
}
