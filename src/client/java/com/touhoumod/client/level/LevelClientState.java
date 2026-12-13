package com.touhoumod.client.level;

import com.touhoumod.level.XpSource;
import com.touhoumod.network.LevelSyncPayload;
import com.touhoumod.network.PlayerStatusPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 서버가 보낸 레벨 정보 (클라이언트, 렌더 스레드에서만 접근).
 * 내 레벨/경험치와 경험치 알림, 레벨 업 시각, 그리고 탭 목록용 모든 플레이어 상태.
 */
public final class LevelClientState {
	/** 경험치 알림 하나 ("+30 킬"). */
	public static final class Popup {
		public int amount;
		public final XpSource source;
		public long startTick;

		Popup(int amount, XpSource source, long startTick) {
			this.amount = amount;
			this.source = source;
			this.startTick = startTick;
		}
	}

	/** 같은 종류 알림이 이 틱 안에 또 오면 새 줄 대신 숫자를 더한다 (점령지 서 있기 등). */
	private static final int MERGE_TICKS = 30;
	/** 알림이 최대 몇 줄까지 쌓이는지. */
	private static final int MAX_POPUPS = 4;

	private static boolean received;
	private static int level = 1;
	private static int xp;
	private static int needed;
	private static final List<Popup> POPUPS = new ArrayList<>();
	private static long levelUpTick = Long.MIN_VALUE;
	private static final Map<UUID, PlayerStatusPayload.Entry> STATUS = new HashMap<>();

	private LevelClientState() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(LevelSyncPayload.TYPE, (payload, context) -> {
			received = true;
			level = payload.level();
			xp = payload.xp();
			needed = payload.needed();
			long now = now();
			XpSource source = XpSource.byOrdinal(payload.source());
			if (payload.gain() > 0 && source != null) {
				addPopup(payload.gain(), source, now);
			}
			if (payload.levelUp()) {
				levelUpTick = now;
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(PlayerStatusPayload.TYPE, (payload, context) -> {
			STATUS.clear();
			for (PlayerStatusPayload.Entry entry : payload.players()) {
				STATUS.put(entry.id(), entry);
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			received = false;
			level = 1;
			xp = 0;
			needed = 0;
			POPUPS.clear();
			levelUpTick = Long.MIN_VALUE;
			STATUS.clear();
		}));
	}

	private static void addPopup(int amount, XpSource source, long now) {
		if (!POPUPS.isEmpty()) {
			Popup last = POPUPS.get(POPUPS.size() - 1);
			if (last.source == source && now - last.startTick <= MERGE_TICKS) {
				last.amount += amount;
				last.startTick = now;
				return;
			}
		}
		POPUPS.add(new Popup(amount, source, now));
		while (POPUPS.size() > MAX_POPUPS) {
			POPUPS.remove(0);
		}
	}

	static long now() {
		Minecraft mc = Minecraft.getInstance();
		return mc.level == null ? 0L : mc.level.getGameTime();
	}

	public static boolean received() {
		return received;
	}

	public static int level() {
		return level;
	}

	/** 현재 레벨에서 모은 경험치. */
	public static int xp() {
		return xp;
	}

	/** 다음 레벨까지 필요한 경험치 (0 = 만렙). */
	public static int needed() {
		return needed;
	}

	public static boolean isMax() {
		return needed <= 0;
	}

	/** 오래된 알림을 지우고 남은 알림 (오래된 것부터). */
	public static List<Popup> popups(long now, int lifeTicks) {
		POPUPS.removeIf(p -> now - p.startTick > lifeTicks || now < p.startTick);
		return POPUPS;
	}

	public static long levelUpTick() {
		return levelUpTick;
	}

	/** 탭 목록용 플레이어 상태 (서버가 아직 보내지 않았으면 null). */
	public static PlayerStatusPayload.Entry status(UUID id) {
		return STATUS.get(id);
	}
}
