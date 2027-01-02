package com.touhoumod.zone;

import com.touhoumod.effect.HiddenBodies;
import com.touhoumod.team.Teams;
import com.touhoumod.team.ZoneTeam;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 점령지 목록 조회와 설치, 삭제, 초기화.
 *
 * <p>다른 코드(점령전 규칙 등)는 {@link #all}, {@link #in}, {@link #byId}로 점령지를 가져와
 * {@link CaptureZone#owner()}, {@link CaptureZone#claimedRings()}를 읽으면 된다.
 */
public final class Zones {
	private Zones() {
	}

	/** 설치 결과. */
	public enum CreateResult {
		SUCCESS, PILLAR_BLOCKED, OVERLAP, OUT_OF_WORLD
	}

	static ZoneData data(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(ZoneData.TYPE);
	}

	/** 모든 차원의 점령지 (수정 불가 목록). */
	public static List<CaptureZone> all(MinecraftServer server) {
		return List.copyOf(data(server).zones);
	}

	/** 이 블록이 점령지(바닥, 기둥)에 속하는지. 다른 기능이 점령지 블록을 덮어쓰지 않게 확인하는 데 쓴다. */
	public static boolean isZoneBlock(ServerLevel level, BlockPos pos) {
		return in(level).stream().anyMatch(zone -> zone.originals.containsKey(pos));
	}

	/** 이 차원의 점령지. */
	public static List<CaptureZone> in(ServerLevel level) {
		return data(level.getServer()).zones.stream().filter(z -> z.dimension() == level.dimension()).toList();
	}

	public static Optional<CaptureZone> byId(MinecraftServer server, int id) {
		return data(server).zones.stream().filter(z -> z.id() == id).findFirst();
	}

	/** pos에서 가장 가까운 이 차원의 점령지. */
	public static Optional<CaptureZone> nearest(ServerLevel level, Vec3 pos) {
		return in(level).stream().min(Comparator.comparingDouble(z -> z.pillarBase().distanceToSqr(pos)));
	}

	/**
	 * 플레이어가 우리 팀이 소유한 점령지의 바닥 원 안에 서 있는지 (팀 있음, 살아 있음, 관전 아님).
	 * 바닥이 얼마나 칠해졌는지는 상관없다. 궁극기 게이지 충전, 서 있기 경험치에 쓴다.
	 */
	public static boolean standingInOwnedZone(ServerPlayer player) {
		ZoneTeam team = Teams.get(player);
		if (team == null || !player.isAlive() || player.isSpectator() || HiddenBodies.untargetable(player)) {
			return false;
		}
		Vec3 feet = player.position();
		for (CaptureZone zone : in(player.level())) {
			if (zone.owner() == team && zone.contains(feet)) {
				return true;
			}
		}
		return false;
	}

	/** team이 소유한 점령지 수 (모든 차원). */
	public static long ownedBy(MinecraftServer server, ZoneTeam team) {
		return data(server).zones.stream().filter(z -> z.owner() == team).count();
	}

	/**
	 * center 블록을 중심으로 type 종류(반지름, 기본 점령 시간)의 점령지를 설치한다. 바닥 원(center와 같은 높이)은 회색 콘크리트로 바뀌고, 위에 기둥이 선다.
	 * 기둥 자리에 블록이 있거나 다른 점령지와 원이 겹치면(높이 무관) 설치하지 않는다.
	 */
	public static CreateResult create(ServerLevel level, BlockPos center, ZoneType type) {
		CaptureZone zone = new CaptureZone(0, level.dimension(), center, type);
		for (BlockPos pos : zone.pillarCells()) {
			if (level.isOutsideBuildHeight(pos)) {
				return CreateResult.OUT_OF_WORLD;
			}
		}
		if (level.isOutsideBuildHeight(center)) {
			return CreateResult.OUT_OF_WORLD;
		}
		for (BlockPos pos : zone.pillarCells()) {
			BlockState state = level.getBlockState(pos);
			if (!state.isAir() && !state.canBeReplaced()) {
				return CreateResult.PILLAR_BLOCKED;
			}
		}
		Set<Long> cells = new HashSet<>();
		for (BlockPos pos : zone.floorCells()) {
			cells.add(columnKey(pos));
		}
		for (CaptureZone other : in(level)) {
			for (BlockPos pos : other.floorCells()) {
				if (cells.contains(columnKey(pos))) {
					return CreateResult.OVERLAP;
				}
			}
		}

		ZoneData data = data(level.getServer());
		CaptureZone placed = new CaptureZone(data.takeId(), level.dimension(), center, type);
		for (BlockPos pos : placed.floorCells()) {
			placed.originals.put(pos, level.getBlockState(pos));
		}
		for (BlockPos pos : placed.pillarCells()) {
			placed.originals.put(pos, level.getBlockState(pos));
		}
		placed.setName(nextName(data));
		placed.shapeChecked = true;
		data.zones.add(placed);
		data.setDirty();
		paintFloor(level, placed.floorCells(), ZoneConfig.NEUTRAL_BLOCK);
		paintFloor(level, placed.pillarCells(), ZoneConfig.NEUTRAL_BLOCK);
		ZoneCapture.markDirty(level);
		return CreateResult.SUCCESS;
	}

	/** 아직 안 쓴 이름 중 가장 앞 글자 (A, B, C ... 설치한 순서대로). */
	private static String nextName(ZoneData data) {
		for (int i = 0; ; i++) {
			String name = CaptureZone.label(i);
			if (data.zones.stream().noneMatch(z -> z.name().equalsIgnoreCase(name))) {
				return name;
			}
		}
	}

	/** 이름으로 점령지 찾기 (대소문자 무시, 모든 차원). */
	public static Optional<CaptureZone> byName(MinecraftServer server, String name) {
		return data(server).zones.stream().filter(z -> z.name().equalsIgnoreCase(name)).findFirst();
	}

	/** 이름 바꾸기 결과. */
	public enum RenameResult {
		SUCCESS, NOT_FOUND, DUPLICATE, INVALID
	}

	/** 점령지 이름을 바꾼다. 이름은 1~{@link ZoneConfig#MAX_NAME_LENGTH}글자, 다른 점령지와 겹치면 안 된다. */
	public static RenameResult rename(MinecraftServer server, String from, String to) {
		String name = to.trim();
		if (name.isEmpty() || name.codePointCount(0, name.length()) > ZoneConfig.MAX_NAME_LENGTH) {
			return RenameResult.INVALID;
		}
		Optional<CaptureZone> zone = byName(server, from);
		if (zone.isEmpty()) {
			return RenameResult.NOT_FOUND;
		}
		Optional<CaptureZone> other = byName(server, name);
		if (other.isPresent() && other.get() != zone.get()) {
			return RenameResult.DUPLICATE;
		}
		zone.get().setName(name);
		data(server).setDirty();
		ServerLevel level = server.getLevel(zone.get().dimension());
		if (level != null) {
			ZoneCapture.markDirty(level);
		}
		return RenameResult.SUCCESS;
	}

	/**
	 * 저장된 점령지가 지금 설정(반지름)보다 작게 설치되어 있으면 새로 포함된 바닥을 채운다.
	 * 새 바닥 블록의 원래 블록도 저장해서, 삭제하면 되돌아간다.
	 */
	static void ensureShape(ServerLevel level, CaptureZone zone) {
		zone.shapeChecked = true;
		boolean changed = false;
		for (BlockPos pos : zone.floorCells()) {
			if (zone.originals.containsKey(pos)) {
				continue;
			}
			zone.originals.put(pos, level.getBlockState(pos));
			int ring = CaptureZone.ringOf(pos.getX() - zone.center().getX(), pos.getZ() - zone.center().getZ());
			BlockState state = zone.owner() != null && ring < zone.claimedRings()
					? zone.owner().concrete() : ZoneConfig.NEUTRAL_BLOCK;
			level.setBlock(pos, state, Block.UPDATE_ALL);
			changed = true;
		}
		if (changed) {
			data(level.getServer()).setDirty();
		}
	}

	/** 점령지를 지우고 원래 블록으로 되돌린다. */
	public static void remove(ServerLevel level, CaptureZone zone) {
		ZoneData data = data(level.getServer());
		if (!data.zones.remove(zone)) {
			return;
		}
		data.setDirty();
		ZoneCapture.onRemoved(level, zone);
		zone.originals.forEach((pos, state) -> level.setBlock(pos, state, Block.UPDATE_ALL));
		ZoneCapture.markDirty(level);
	}

	/** 모든 점령지를 중립(회색)으로 되돌린다. 점령 시도도 모두 멈춘다. */
	public static int resetAll(MinecraftServer server) {
		ZoneData data = data(server);
		for (CaptureZone zone : data.zones) {
			ServerLevel level = server.getLevel(zone.dimension());
			ZoneCapture.onRemoved(level, zone);
			zone.setOwner(null);
			zone.setClaimedRings(0);
			zone.clearRuntime();
			zone.excluded.clear();
			if (level != null) {
				paintFloor(level, zone.floorCells(), ZoneConfig.NEUTRAL_BLOCK);
				paintFloor(level, zone.pillarCells(), ZoneConfig.NEUTRAL_BLOCK);
				ZoneCapture.markDirty(level);
			}
		}
		data.setDirty();
		return data.zones.size();
	}

	static void paintFloor(ServerLevel level, List<BlockPos> cells, BlockState state) {
		for (BlockPos pos : cells) {
			if (level.getBlockState(pos) != state) {
				level.setBlock(pos, state, Block.UPDATE_ALL);
			}
		}
	}

	private static long columnKey(BlockPos pos) {
		return ((long) pos.getX() << 32) ^ (pos.getZ() & 0xFFFFFFFFL);
	}
}
