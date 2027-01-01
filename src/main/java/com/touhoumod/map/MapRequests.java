package com.touhoumod.map;

import com.touhoumod.match.Match;
import com.touhoumod.settings.TouhouSettings;
import com.touhoumod.util.SafeSpots;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * 맵 짓기 요청과 확인 (/touhou map build, /touhou map reset, 맵 설치 아이템이 같이 쓴다).
 * 아이템은 처음 요청하면 무엇이 바뀌는지 경고를 띄우고, {@link #CONFIRM_TICKS} 안에 같은 요청을 한 번 더 하면 짓는다.
 * 명령어(build, reset)는 확인 없이 바로 짓고, 맵 설치 아이템만 두 번 우클릭해 확인한다.
 * 월드에는 맵이 하나만 있어서, 새로 지으면 전에 지은 맵은 원래 블록으로 되돌아간다 ({@link GameMaps}).
 * 지은 뒤 요청한 플레이어는 맵이 정한 곳(1번 맵은 C 옆 성벽 위, 2번 맵은 신당 앞 큰 계단 위, 3번 맵은 C 광장)으로 옮겨지고,
 * 게임용 서버 설정(몹 스폰 끔, 맑음 고정, 낮 고정)을 확인해 다른 것은 바꾼다.
 */
public final class MapRequests {
	/** 확인을 기다리는 시간 (틱). */
	public static final int CONFIRM_TICKS = 200;

	/** 확인을 기다리는 요청: 맵 번호, 맵 (0, 0)이 놓일 월드 x, z, 1층 바닥 높이, 끝나는 게임 시간. */
	private record Pending(int mapId, int originX, int floorY, int originZ, long expires) {
		boolean sameAs(int mapId, int originX, int floorY, int originZ) {
			return this.mapId == mapId && this.originX == originX && this.floorY == floorY && this.originZ == originZ;
		}
	}

	private static final Map<UUID, Pending> PENDING = new HashMap<>();

	private MapRequests() {
	}

	/**
	 * 지어 둔 맵을 같은 자리에 지금 설정으로 바로 다시 짓는다 (/touhou map reset, 확인 없음).
	 * 예전 크기 맵이면 예전 범위도 되돌린 뒤 새 크기로 짓는다.
	 */
	public static boolean requestReset(ServerPlayer player) {
		Optional<GameMaps.Placement> placement = GameMaps.current(player.level().getServer());
		if (placement.isEmpty()) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.map.none").withStyle(ChatFormatting.RED));
			return false;
		}
		GameMaps.Placement p = placement.get();
		ServerLevel level = player.level().getServer().getLevel(p.dimension());
		if (level == null) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.map.none").withStyle(ChatFormatting.RED));
			return false;
		}
		return request(player, level, p.mapId(), p.originX(), p.floorY(), p.originZ(), null);
	}

	/** 플레이어가 있는 차원에 맵 짓기를 요청한다. */
	public static boolean request(ServerPlayer player, int mapId, int originX, int floorY, int originZ,
			String retryHint) {
		return request(player, player.level(), mapId, originX, floorY, originZ, retryHint);
	}

	/**
	 * 맵 짓기를 요청한다. 확인 전이면 경고만 띄우고, 확인된 요청이면 짓는다.
	 *
	 * @param retryHint 확인 방법 안내 번역 키 (아이템: 한 번 더 우클릭).
	 *                  null이면 확인 없이 바로 짓는다 (다시 짓기)
	 * @return 지었으면 true
	 */
	private static boolean request(ServerPlayer player, ServerLevel level, int mapId, int originX, int floorY,
			int originZ, String retryHint) {
		if (Match.isRunning()) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.map.match_running")
					.withStyle(ChatFormatting.RED));
			return false;
		}
		if (!GameMaps.ids().contains(mapId)) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.map.unknown", mapId)
					.withStyle(ChatFormatting.RED));
			return false;
		}
		if (RaceMaps.overlaps(level, GameMaps.possibleArea(level, mapId, originX, originZ))) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.race.map_overlap_battle")
					.withStyle(ChatFormatting.RED));
			return false;
		}
		long now = level.getGameTime();
		Pending pending = PENDING.get(player.getUUID());
		boolean confirmed = retryHint == null || (pending != null && now <= pending.expires()
				&& pending.sameAs(mapId, originX, floorY, originZ));
		if (!confirmed) {
			PENDING.put(player.getUUID(), new Pending(mapId, originX, floorY, originZ, now + CONFIRM_TICKS));
			player.sendSystemMessage(Component.translatable("message.touhoumod.map.confirm", mapId,
					originX, floorY, originZ, GameMaps.size(mapId)).withStyle(ChatFormatting.GOLD));
			GameMaps.current(level.getServer()).ifPresent(old -> player.sendSystemMessage(
					Component.translatable("message.touhoumod.map.confirm_replace", old.mapId(), old.originX(),
							old.floorY(), old.originZ()).withStyle(ChatFormatting.GOLD)));
			player.sendSystemMessage(Component.translatable(retryHint, CONFIRM_TICKS / 20)
					.withStyle(ChatFormatting.YELLOW));
			return false;
		}
		PENDING.remove(player.getUUID());
		GameMaps.Result result = GameMaps.build(level, mapId, originX, floorY, originZ);
		if (result.removedMap() != null) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.map.replaced", result.removedMap())
					.withStyle(ChatFormatting.GRAY));
		}
		if (result.arrival() != null) {
			SafeSpots.moveTo(player, level, result.arrival()); // 다른 차원이어도 그 맵으로 옮긴다
		}
		player.sendSystemMessage(Component.translatable("message.touhoumod.map.built", mapId, floorY,
				result.changedBlocks()).withStyle(ChatFormatting.GREEN));
		if (!result.problems().isEmpty()) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.map.problems",
					String.join(" / ", result.problems())).withStyle(ChatFormatting.RED));
		}
		reportSettings(player, GameMaps.applyMatchSettings(level.getServer()));
		return true;
	}

	/** 맵을 지은 뒤 맞춘 게임용 서버 설정을 알린다 (바꾼 것이 없으면 이미 맞다고 알림). */
	private static void reportSettings(ServerPlayer player, Map<TouhouSettings.Key, Boolean> changed) {
		if (changed.isEmpty()) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.map.settings_ok")
					.withStyle(ChatFormatting.GRAY));
			return;
		}
		MutableComponent list = Component.empty();
		boolean first = true;
		for (Map.Entry<TouhouSettings.Key, Boolean> entry : changed.entrySet()) {
			if (!first) {
				list.append(", ");
			}
			first = false;
			list.append(Component.translatable("command.touhoumod.settings." + entry.getKey().id()))
					.append(" ")
					.append(Component.translatable(entry.getValue()
							? "command.touhoumod.settings.on" : "command.touhoumod.settings.off"));
		}
		player.sendSystemMessage(Component.translatable("message.touhoumod.map.settings_changed", list)
				.withStyle(ChatFormatting.YELLOW));
	}
}
