package com.touhoumod.map;

import com.touhoumod.respawn.SpawnPoint;
import com.touhoumod.respawn.SpawnPoints;
import com.touhoumod.team.ZoneTeam;
import com.touhoumod.zone.ZoneType;
import com.touhoumod.zone.Zones;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 맵을 짓는 도구. 맵 코드는 맵 좌표로 적고, 실제 위치는 origin만큼 옮겨진다 (명령어는 (0, 0), 아이템은 클릭한 블록).
 * 블록 놓기, 부활 포인트(발코니), 점령지 설치를 맵 코드({@link MapOne} 등)가 같은 방식으로 쓴다.
 * 블록은 {@link #PLACE_FLAGS}로 놓는다 (이웃 갱신 없음, 아이템 떨어짐 없음). 처음 바꾸는 칸의 원래 블록은 기억해 두었다가
 * {@link GameMaps}가 저장한다 (새 맵을 짓거나 맵을 지울 때 되돌림).
 */
public final class MapBuilder {
	static final BlockState AIR = Blocks.AIR.defaultBlockState();
	static final BlockState BARRIER = Blocks.BARRIER.defaultBlockState();

	/**
	 * 맵 블록을 놓거나 되돌릴 때 쓰는 플래그: 클라이언트에만 알리고, 이웃 블록 갱신(물 흐름, 모래 떨어짐)과
	 * 모양 갱신(받침을 잃은 풀, 꽃, 등불, 화분 등이 부서져 아이템으로 떨어짐), 아이템 떨어짐, 상자 내용물 쏟아짐을 모두 막는다.
	 */
	public static final int PLACE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE
			| Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;

	/**
	 * 맵을 짓거나 되돌리는 동안 생긴 아이템을 치운다 (area 안, 이번 틱에 생긴 것만: 나이 0).
	 * {@link #PLACE_FLAGS}로 거의 생기지 않지만, 다른 경로로 떨어진 것까지 막는 안전장치.
	 */
	static void clearFreshDrops(ServerLevel level, AABB area) {
		for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, area.inflate(2), e -> e.getAge() == 0)) {
			item.discard();
		}
	}

	private final ServerLevel level;
	/** 맵 좌표 (0, 0)이 놓이는 월드 x, z. 맵 코드는 맵 좌표로 적고, 놓을 때 이만큼 옮긴다. */
	private final int originX;
	private final int originZ;
	private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
	private final List<String> problems = new ArrayList<>();
	private int changed;
	/** 처음 바꾼 칸의 원래 블록 (위치 long → 상태). 바꾼 순서대로. */
	private final Map<Long, BlockState> originals = new LinkedHashMap<>();
	/** 바뀐 블록이 차지하는 범위 (월드 좌표). 짓고 나면 이 안에서 끼인 플레이어를 옮긴다. */
	private int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
	private int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
	/** 맵을 지은 플레이어가 옮겨질 곳 (월드 좌표). 맵이 정하지 않으면 null. 시야 방향은 바꾸지 않는다. */
	private Vec3 arrival;

	MapBuilder(ServerLevel level, int originX, int originZ) {
		this.level = level;
		this.originX = originX;
		this.originZ = originZ;
	}

	/** 맵 좌표 → 월드 블록 위치. */
	BlockPos pos(int x, int y, int z) {
		return new BlockPos(x + originX, y, z + originZ);
	}

	ServerLevel level() {
		return level;
	}

	/** 바뀐 블록 수. */
	int changed() {
		return changed;
	}

	/** 처음 바꾼 칸의 원래 블록. */
	Map<Long, BlockState> originals() {
		return originals;
	}

	/** 점령지 설치 실패 등 문제 목록 (비어 있으면 모두 성공). */
	List<String> problems() {
		return problems;
	}

	/** 맵 좌표 (x, z)의 y에 블록을 놓는다. */
	void set(int x, int y, int z, BlockState state) {
		cursor.set(x + originX, y, z + originZ);
		if (!level.isInWorldBounds(cursor) || level.getBlockState(cursor) == state) {
			return;
		}
		originals.putIfAbsent(cursor.asLong(), level.getBlockState(cursor));
		level.setBlock(cursor, state, PLACE_FLAGS);
		changed++;
		minX = Math.min(minX, cursor.getX());
		minY = Math.min(minY, cursor.getY());
		minZ = Math.min(minZ, cursor.getZ());
		maxX = Math.max(maxX, cursor.getX());
		maxY = Math.max(maxY, cursor.getY());
		maxZ = Math.max(maxZ, cursor.getZ());
	}

	/** 맵 좌표 (x, z)의 y에 지금 있는 블록. */
	BlockState get(int x, int y, int z) {
		return level.getBlockState(pos(x, y, z));
	}

	/** (x, z) 칸의 y1 ~ y2 (포함)를 채운다. y2 &lt; y1이면 아무것도 안 함. */
	void column(int x, int z, int y1, int y2, BlockState state) {
		for (int y = y1; y <= y2; y++) {
			set(x, y, z, state);
		}
	}

	/** 문제 하나를 기록한다 (지은 뒤 명령어를 쓴 사람에게 알림). */
	void problem(String message) {
		problems.add(message);
	}

	void spawn(ZoneTeam team, SpawnPoint point) {
		SpawnPoints.set(level.getServer(), team, point);
	}

	void zone(BlockPos center, ZoneType type) {
		Zones.CreateResult result = Zones.create(level, center, type);
		if (result != Zones.CreateResult.SUCCESS) {
			problems.add(center.getX() + ", " + center.getY() + ", " + center.getZ() + ": " + result);
		}
	}

	/** 바뀐 블록이 차지하는 범위. 바뀐 블록이 없으면 null. */
	AABB changedArea() {
		if (changed == 0) {
			return null;
		}
		return new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1);
	}

	/** 맵을 지은 플레이어가 옮겨질 곳 (맵 좌표 x, z는 블록 가운데로, y는 발 높이). */
	void arrival(int x, int feetY, int z) {
		BlockPos pos = pos(x, feetY, z);
		this.arrival = new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
	}

	Vec3 arrival() {
		return arrival;
	}
}
