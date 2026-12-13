package com.touhoumod.match;

import com.touhoumod.team.ZoneTeam;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.MinecraftServer;

/**
 * 게임 시작 / 끝 알림. 점수, 궁극기 게이지 등 게임 규칙은 여기에 리스너를 붙이면 된다. 서버 스레드에서 불린다.
 */
public final class MatchEvents {
	private MatchEvents() {
	}

	public static final Event<Started> STARTED = EventFactory.createArrayBacked(Started.class,
			listeners -> server -> {
				for (Started listener : listeners) {
					listener.onStarted(server);
				}
			});

	/** 게임 끝. winner = 이긴 팀 (무승부거나 강제 종료면 null), forced = /touhou match stop으로 멈춤. */
	public static final Event<Ended> ENDED = EventFactory.createArrayBacked(Ended.class,
			listeners -> (server, winner, forced) -> {
				for (Ended listener : listeners) {
					listener.onEnded(server, winner, forced);
				}
			});

	@FunctionalInterface
	public interface Started {
		void onStarted(MinecraftServer server);
	}

	@FunctionalInterface
	public interface Ended {
		void onEnded(MinecraftServer server, ZoneTeam winner, boolean forced);
	}
}
