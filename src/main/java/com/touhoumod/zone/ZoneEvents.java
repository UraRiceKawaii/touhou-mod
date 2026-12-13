package com.touhoumod.zone;

import com.touhoumod.team.ZoneTeam;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerLevel;

/**
 * 점령지 변화 알림. 점령전 규칙(제한 시간, 승패, 궁극기 게이지 충전 등)은 여기에 리스너를 붙이면 된다.
 * 예: {@code ZoneEvents.CAPTURED.register((level, zone, previous, team) -> ...)}
 * 서버 스레드에서 불린다.
 */
public final class ZoneEvents {
	private ZoneEvents() {
	}

	/** 점령 성공. previous = 이전 소유 팀 (중립이었으면 null). */
	public static final Event<Captured> CAPTURED = EventFactory.createArrayBacked(Captured.class,
			listeners -> (level, zone, previous, team) -> {
				for (Captured listener : listeners) {
					listener.onCaptured(level, zone, previous, team);
				}
			});

	/** 바닥 한 겹이 소유 팀 색으로 바뀜. claimedRings = 바뀐 뒤 겹 수 (1~9). */
	public static final Event<RingClaimed> RING_CLAIMED = EventFactory.createArrayBacked(RingClaimed.class,
			listeners -> (level, zone, team, claimedRings) -> {
				for (RingClaimed listener : listeners) {
					listener.onRingClaimed(level, zone, team, claimedRings);
				}
			});

	@FunctionalInterface
	public interface Captured {
		void onCaptured(ServerLevel level, CaptureZone zone, ZoneTeam previous, ZoneTeam team);
	}

	@FunctionalInterface
	public interface RingClaimed {
		void onRingClaimed(ServerLevel level, CaptureZone zone, ZoneTeam team, int claimedRings);
	}
}
