package com.touhoumod.zone;

import com.touhoumod.team.ZoneTeam;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * 점령지 변화 알림. 점령전 규칙(제한 시간, 승패, 궁극기 게이지 충전 등)은 여기에 리스너를 붙이면 된다.
 * 예: {@code ZoneEvents.CAPTURED.register((level, zone, previous, team) -> ...)}
 * 서버 스레드에서 불린다.
 */
public final class ZoneEvents {
	private ZoneEvents() {
	}

	/** 점령 성공. previous = 이전 소유 팀 (중립이었으면 null), capturers = 점령에 참여한 (접속 중인) 플레이어. */
	public static final Event<Captured> CAPTURED = EventFactory.createArrayBacked(Captured.class,
			listeners -> (level, zone, previous, team, capturers) -> {
				for (Captured listener : listeners) {
					listener.onCaptured(level, zone, previous, team, capturers);
				}
			});

	/** 바닥 한 겹이 소유 팀 색으로 바뀜. claimedRings = 바뀐 뒤 겹 수 (1~9). */
	public static final Event<RingClaimed> RING_CLAIMED = EventFactory.createArrayBacked(RingClaimed.class,
			listeners -> (level, zone, team, claimedRings) -> {
				for (RingClaimed listener : listeners) {
					listener.onRingClaimed(level, zone, team, claimedRings);
				}
			});

	/**
	 * 상대 팀 점령지를 뺏는 중 바닥 겹이 회색으로 돌아감. owner = 겹을 잃은 소유 팀, team = 뺏는 팀,
	 * rings = 이번에 줄어든 겹 수, attackers = 그때 점령을 시도 중이던 (접속 중인) 플레이어.
	 */
	public static final Event<RingsReleased> RINGS_RELEASED = EventFactory.createArrayBacked(RingsReleased.class,
			listeners -> (level, zone, owner, team, rings, attackers) -> {
				for (RingsReleased listener : listeners) {
					listener.onRingsReleased(level, zone, owner, team, rings, attackers);
				}
			});

	/** 점령을 시도 중이던 victim이 적 attacker에게 맞아서(죽어서 포함) 시도에서 빠짐. */
	public static final Event<AttemptBroken> ATTEMPT_BROKEN = EventFactory.createArrayBacked(AttemptBroken.class,
			listeners -> (level, zone, victim, attacker) -> {
				for (AttemptBroken listener : listeners) {
					listener.onAttemptBroken(level, zone, victim, attacker);
				}
			});

	@FunctionalInterface
	public interface Captured {
		void onCaptured(ServerLevel level, CaptureZone zone, ZoneTeam previous, ZoneTeam team,
				List<ServerPlayer> capturers);
	}

	@FunctionalInterface
	public interface RingClaimed {
		void onRingClaimed(ServerLevel level, CaptureZone zone, ZoneTeam team, int claimedRings);
	}

	@FunctionalInterface
	public interface RingsReleased {
		void onRingsReleased(ServerLevel level, CaptureZone zone, ZoneTeam owner, ZoneTeam team, int rings,
				List<ServerPlayer> attackers);
	}

	@FunctionalInterface
	public interface AttemptBroken {
		void onAttemptBroken(ServerLevel level, CaptureZone zone, ServerPlayer victim, ServerPlayer attacker);
	}
}
