package com.touhoumod.skill.tenshi;

import com.touhoumod.ffa.FfaArena;
import com.touhoumod.ffa.FfaArenas;
import com.touhoumod.map.GameMaps;
import com.touhoumod.match.Match;
import com.touhoumod.match.MatchModes;
import com.touhoumod.network.FieldWeatherPayload;
import com.touhoumod.respawn.SpawnPoint;
import com.touhoumod.respawn.SpawnPoints;
import com.touhoumod.team.Teams;
import com.touhoumod.zone.CaptureZone;
import com.touhoumod.zone.Zones;
import java.util.Optional;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * 게임 필드에 텐시의 날씨가 보이게 한다 (모든 플레이어에게). 보이기만 하고 월드의 진짜 날씨는 바꾸지 않는다.
 * 그리는 것은 클라이언트의 {@code FieldWeatherView}.
 *
 * <ul>
 *   <li>날씨가 정해져 있고 게임에 참가한 텐시가 있는 동안만 보인다. 게임이 끝나거나 텐시가 없어지면 사라진다.</li>
 *   <li>필드 범위: 개인전은 정해 둔 범위, 팀전은 지어 둔 맵. 지어 둔 맵이 없으면 점령지와 부활 구역을 모두 담는 범위.</li>
 * </ul>
 */
final class FieldWeather {
	/** 지어 둔 맵이 없을 때 점령지, 부활 구역 바깥으로 더 넓히는 거리 (블록). */
	private static final double MARGIN = 12.0;

	/** 필드 하나: 차원과 범위. */
	private record Field(ResourceKey<Level> dimension, AABB area) {
	}

	private static FieldWeatherPayload shown = FieldWeatherPayload.NONE;

	private FieldWeather() {
	}

	/** 매 틱: 보여야 하는 날씨가 바뀌었으면 모두에게 알린다. */
	static void tick(MinecraftServer server, Weather weather) {
		boolean wanted = weather != null && tenshiInGame(server);
		if (wanted && shown.weather().equals(weather.id())) {
			return; // 필드 범위는 날씨가 보이기 시작할 때 정한다
		}
		FieldWeatherPayload next = wanted ? payload(server, weather) : FieldWeatherPayload.NONE;
		if (next.equals(shown)) {
			return;
		}
		shown = next;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			syncTo(player);
		}
	}

	static void syncTo(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, FieldWeatherPayload.TYPE)) {
			ServerPlayNetworking.send(player, shown);
		}
	}

	static void reset() {
		shown = FieldWeatherPayload.NONE;
	}

	/** 참가한 텐시가 있는지 (죽어 있어도 있는 것). 게임 중이 아니면(확인용 명령어) 텐시이기만 하면 된다. */
	private static boolean tenshiInGame(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (TenshiWeather.isTenshi(player) && (!Match.isRunning() || (MatchModes.isFfa()
					? MatchModes.participants().contains(player.getUUID()) : Teams.get(player) != null))) {
				return true;
			}
		}
		return false;
	}

	private static FieldWeatherPayload payload(MinecraftServer server, Weather weather) {
		return field(server).map(field -> {
			AABB a = field.area();
			return new FieldWeatherPayload(weather.id(), field.dimension().identifier().toString(),
					(int) Math.floor(a.minX), (int) Math.floor(a.minY), (int) Math.floor(a.minZ),
					(int) Math.ceil(a.maxX), (int) Math.ceil(a.maxY), (int) Math.ceil(a.maxZ));
		}).orElse(FieldWeatherPayload.NONE);
	}

	private static Optional<Field> field(MinecraftServer server) {
		if (MatchModes.isFfa()) {
			return FfaArenas.arena(server).map(FieldWeather::arena);
		}
		Optional<Field> map = GameMaps.builtArea(server).map(built -> new Field(built.dimension(), built.area()));
		return map.isPresent() ? map : aroundZones(server);
	}

	private static Field arena(FfaArena arena) {
		return new Field(arena.dimension(), new AABB(arena.minX(), arena.floorY(), arena.minZ(),
				arena.maxX() + 1, arena.floorY() + 1, arena.maxZ() + 1));
	}

	/** 점령지와 부활 구역을 모두 담는 범위. 첫 점령지와 차원이 다른 것은 뺀다. */
	private static Optional<Field> aroundZones(MinecraftServer server) {
		ResourceKey<Level> dimension = null;
		AABB area = null;
		for (CaptureZone zone : Zones.all(server)) {
			if (dimension == null) {
				dimension = zone.dimension();
			}
			if (zone.dimension().equals(dimension)) {
				BlockPos center = zone.center();
				AABB one = new AABB(center).inflate(zone.radius(), 0.0, zone.radius());
				area = area == null ? one : area.minmax(one);
			}
		}
		for (SpawnPoint point : SpawnPoints.all(server).values()) {
			if (dimension == null) {
				dimension = point.dimension();
			}
			if (point.dimension().equals(dimension)) {
				AABB one = SpawnPoints.area(point);
				area = area == null ? one : area.minmax(one);
			}
		}
		return area == null ? Optional.empty() : Optional.of(new Field(dimension, area.inflate(MARGIN, 0.0, MARGIN)));
	}
}
