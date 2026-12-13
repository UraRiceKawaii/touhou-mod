package com.touhoumod.respawn;

import com.touhoumod.team.Teams;
import com.touhoumod.team.ZoneTeam;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 부활 지역 목록을 서버, 클라이언트 어디서든 같은 방법으로 읽는다.
 * 서버는 {@link SpawnPoints}에서 바로 만들고, 클라이언트는 서버가 보낸 목록({@link #setClient})을 쓴다.
 * (한 컴퓨터에서 서버와 클라이언트가 같이 도는 싱글플레이에서도 섞이지 않게 쪽마다 따로 둔다.)
 *
 * <p>보이지 않는 벽: 플레이어가 움직일 때 충돌 계산에 상대 팀 부활 지역을 단단한 기둥으로 끼워 넣는다
 * ({@code SpawnAreaWallMixin}, 서버와 클라이언트 양쪽). 블록 벽과 똑같이 부딪혀 멈추고 벽을 따라 미끄러진다.
 */
public final class SpawnAreas {
	private static volatile List<SpawnArea> clientAreas = List.of();

	private SpawnAreas() {
	}

	/** 클라이언트: 서버가 보낸 목록으로 바꾼다. */
	public static void setClient(List<SpawnArea> areas) {
		clientAreas = List.copyOf(areas);
	}

	/** 이 월드 쪽(서버 / 클라이언트)의 모든 부활 지역. */
	public static List<SpawnArea> all(Level level) {
		if (level.isClientSide()) {
			return clientAreas;
		}
		MinecraftServer server = level.getServer();
		return server == null ? List.of() : fromServer(server);
	}

	static List<SpawnArea> fromServer(MinecraftServer server) {
		int size = SpawnPoints.size(server);
		List<SpawnArea> areas = new ArrayList<>();
		Map<ZoneTeam, SpawnPoint> points = SpawnPoints.all(server);
		for (ZoneTeam team : ZoneTeam.values()) { // 순서를 고정해 바뀌었는지 비교할 수 있게
			SpawnPoint point = points.get(team);
			if (point != null) {
				areas.add(SpawnArea.of(team, point, size));
			}
		}
		return areas;
	}

	/** 이 엔티티가 들어갈 수 없는 부활 지역인지 (팀이 있는 플레이어, 관전자 아님, 상대 팀 지역, 같은 차원). */
	public static boolean isBlockedFor(Entity entity, SpawnArea area) {
		if (!(entity instanceof Player player) || player.isSpectator()) {
			return false;
		}
		ZoneTeam team = Teams.get(player);
		return team != null && area.team() != team && area.dimension() == player.level().dimension();
	}

	/**
	 * 움직임 충돌 계산에 넣을 보이지 않는 벽. searchBox(이번 움직임이 지나갈 범위)에 걸치는 상대 팀 부활 지역마다
	 * 그 높이 범위의 단단한 기둥 하나. 이미 안에 들어와 있는 지역은 벽을 만들지 않는다 (빠져나갈 수 있게,
	 * 밀어내기는 서버가 한다).
	 */
	public static List<VoxelShape> walls(Entity entity, AABB searchBox) {
		List<SpawnArea> areas = all(entity.level());
		if (areas.isEmpty()) {
			return List.of();
		}
		AABB box = entity.getBoundingBox();
		List<VoxelShape> walls = null;
		for (SpawnArea area : areas) {
			if (!isBlockedFor(entity, area) || area.overlaps(box)) {
				continue;
			}
			if (searchBox.maxX < area.minX() || searchBox.minX > area.maxX()
					|| searchBox.maxZ < area.minZ() || searchBox.minZ > area.maxZ()) {
				continue;
			}
			if (walls == null) {
				walls = new ArrayList<>();
			}
			walls.add(Shapes.create(area.minX(), searchBox.minY - 1.0, area.minZ(),
					area.maxX(), searchBox.maxY + 1.0, area.maxZ()));
		}
		return walls == null ? List.of() : walls;
	}
}
