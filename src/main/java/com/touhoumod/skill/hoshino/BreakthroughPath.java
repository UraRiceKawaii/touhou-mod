package com.touhoumod.skill.hoshino;

import com.touhoumod.ffa.FfaWalls;
import com.touhoumod.respawn.SpawnArea;
import com.touhoumod.respawn.SpawnAreas;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 집중 돌파의 착륙 지점이 지형을 따라 움직이는 규칙과 착륙 판정. 서버(실제 위치)와 호시노의 클라이언트(미리 보기)가 같은 계산을 쓴다.
 *
 * <ul>
 *   <li>선 자세의 몸이 지금 높이 그대로 들어갈 수 있으면 들어가고, 발밑이 비었으면 바로 아래 바닥으로 내려간다.</li>
 *   <li>막혔으면 그 위에서 처음 설 수 있는 높이로 바로 올라간다. 올라가는 길(지금 서 있는 칸의 위쪽)이 천장으로 막혔으면 못 간다.
 *       그래서 천장과 지붕을 뚫지 못하고, 지붕 위에서는 가장자리까지 가야 내려온다.</li>
 *   <li>부활 지역(양 팀 모두), 개인전 경계 밖, 월드 경계 밖, 맵 바깥 담장(위로 배리어가 이어진 벽), 바닥이 없는 곳은 못 들어간다.</li>
 *   <li>비스듬히 막히면 막히지 않은 축으로 미끄러진다.</li>
 * </ul>
 */
public final class BreakthroughPath {
	public static final int FORWARD = 1;
	public static final int BACK = 2;
	public static final int LEFT = 4;
	public static final int RIGHT = 8;

	private static final double HALF_WIDTH = 0.3;
	private static final double HEIGHT = 1.8;
	private static final double EPSILON = 1.0E-4;
	/** 한 번에 옮겨 보는 거리 (블록). 얇은 벽을 건너뛰지 않게 짧게. */
	private static final double SUBSTEP = 0.1;
	/** 맵 바깥 담장의 배리어를 찾는 높이 (블록). */
	private static final int BARRIER_SEARCH = 48;

	private record Solid(AABB box, boolean barrier) {
	}

	private BreakthroughPath() {
	}

	/** 한 틱 움직인 위치. keys = 누른 방향 키, yaw = 화면 방향 (도), distance = 한 틱에 가는 거리. */
	public static Vec3 step(Level level, Player who, Vec3 from, int keys, float yaw, double distance) {
		int forward = ((keys & FORWARD) != 0 ? 1 : 0) - ((keys & BACK) != 0 ? 1 : 0);
		int left = ((keys & LEFT) != 0 ? 1 : 0) - ((keys & RIGHT) != 0 ? 1 : 0);
		if (forward == 0 && left == 0) {
			return from;
		}
		double scale = distance / Math.sqrt(forward * forward + left * left);
		double rad = Math.toRadians(yaw);
		double dx = (left * Math.cos(rad) - forward * Math.sin(rad)) * scale;
		double dz = (forward * Math.cos(rad) + left * Math.sin(rad)) * scale;

		List<SpawnArea> areas = SpawnAreas.all(level);
		int steps = Math.max(1, Mth.ceil(distance / SUBSTEP));
		Vec3 at = from;
		for (int i = 0; i < steps; i++) {
			Vec3 next = enter(level, who, areas, at, at.x + dx / steps, at.z + dz / steps);
			if (next == null && Math.abs(dx) > EPSILON) {
				next = enter(level, who, areas, at, at.x + dx / steps, at.z);
			}
			if (next == null && Math.abs(dz) > EPSILON) {
				next = enter(level, who, areas, at, at.x, at.z + dz / steps);
			}
			if (next == null) {
				return at;
			}
			at = next;
		}
		return at;
	}

	/** from에서 바로 옆 (x, z)로 들어간 위치. 들어갈 수 없으면 null. */
	private static Vec3 enter(Level level, Player who, List<SpawnArea> areas, Vec3 from, double x, double z) {
		double y = from.y;
		while (true) {
			double top = y;
			for (Solid solid : solids(level, body(x, y, z, HEIGHT))) {
				if (solid.barrier()) {
					return null;
				}
				top = Math.max(top, solid.box().maxY);
			}
			if (top <= y) {
				break;
			}
			if (top > level.getMaxY()) {
				return null;
			}
			y = top;
		}
		if (y > from.y) {
			if (!solids(level, body(from.x, from.y, from.z, y - from.y + HEIGHT)).isEmpty()) {
				return null; // 올라가는 길이 천장으로 막혔다: 벽 앞에서 멈춘다
			}
		} else {
			y = floorBelow(level, x, y, z);
			if (Double.isNaN(y)) {
				return null;
			}
		}
		Vec3 to = new Vec3(x, y, z);
		return allowed(level, who, areas, from, to) ? to : null;
	}

	private static boolean allowed(Level level, Player who, List<SpawnArea> areas, Vec3 from, Vec3 to) {
		AABB body = body(to.x, to.y, to.z, HEIGHT);
		if (!level.getWorldBorder().isWithinBounds(body) || FfaWalls.blocks(who, body)) {
			return false;
		}
		AABB before = body(from.x, from.y, from.z, HEIGHT);
		for (SpawnArea area : areas) {
			if (area.dimension() == level.dimension() && area.overlaps(body) && !area.overlaps(before)) {
				return false; // 이미 안에 있으면 나갈 수는 있다
			}
		}
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(Mth.floor(to.x), 0, Mth.floor(to.z));
		int bottom = Mth.floor(to.y);
		for (int y = bottom; y <= Math.min(level.getMaxY(), bottom + BARRIER_SEARCH); y++) {
			if (level.getBlockState(cursor.setY(y)).is(Blocks.BARRIER)) {
				return false;
			}
		}
		return true;
	}

	/** 몸이 (x, y, z)에서 떨어지면 처음 닿는 바닥의 높이. 바닥이 없거나 배리어면 NaN. */
	private static double floorBelow(Level level, double x, double y, double z) {
		for (int blockY = Mth.floor(y); blockY >= level.getMinY() - 1; blockY--) {
			// 울타리처럼 한 칸보다 높은 블록이 있으므로 한 칸 아래까지 같이 본다
			double best = Double.NaN;
			boolean barrier = false;
			for (Solid solid : solids(level, new AABB(x - HALF_WIDTH + EPSILON, blockY - 1.0, z - HALF_WIDTH + EPSILON,
					x + HALF_WIDTH - EPSILON, blockY + 1.0, z + HALF_WIDTH - EPSILON))) {
				double top = solid.box().maxY;
				if (top <= y + EPSILON && (Double.isNaN(best) || top > best)) {
					best = top;
					barrier = solid.barrier();
				}
			}
			if (!Double.isNaN(best)) {
				return barrier ? Double.NaN : best;
			}
		}
		return Double.NaN;
	}

	/** 선 자세로 feet에 들어갈 수 있는지 (블록만 본다). */
	public static boolean fits(Level level, Vec3 feet) {
		return solids(level, body(feet.x, feet.y, feet.z, HEIGHT)).isEmpty();
	}

	/** feet 바로 위로 천장까지의 높이 (블록). limit 안에 천장이 없으면 limit. */
	public static double headroom(Level level, Vec3 feet, double limit) {
		double lowest = limit;
		for (Solid solid : solids(level, column(feet.x, feet.z, feet.y + EPSILON, feet.y + limit))) {
			if (!solid.barrier()) {
				lowest = Math.min(lowest, Math.max(0.0, solid.box().minY - feet.y));
			}
		}
		return lowest;
	}

	/**
	 * 착륙 지점과 대상 사이에 바닥이나 천장이 없는지. 범위 높이 안이어도 위층, 아래층에 있는 적은 false.
	 * 계단, 상자처럼 그냥 올라선 것은 밑에 사람이 설 공간이 없으므로 같은 층으로 친다.
	 */
	public static boolean sameFloor(Level level, Vec3 landing, AABB target) {
		Vec3 center = target.getCenter();
		if (target.maxY <= landing.y) { // 아래쪽: 머리와 착륙 바닥 사이에 막힌 것이 있으면 아래층
			return solids(level, column(center.x, center.z, target.maxY, landing.y)).isEmpty();
		}
		double rise = target.minY - landing.y;
		if (rise <= EPSILON) {
			return true;
		}
		if (headroom(level, landing, HEIGHT + rise) <= rise) {
			return false; // 착륙 지점의 천장보다 위에 있다
		}
		List<Solid> below = new ArrayList<>(solids(level, column(center.x, center.z, landing.y, target.minY)));
		below.sort((a, b) -> Double.compare(a.box().minY, b.box().minY));
		double open = landing.y;
		for (Solid solid : below) {
			if (solid.box().minY - open >= HEIGHT - EPSILON) {
				return false; // 밑에 사람이 설 수 있는 바닥 위: 위층
			}
			open = Math.max(open, solid.box().maxY);
		}
		return true;
	}

	private static AABB body(double x, double y, double z, double height) {
		return new AABB(x - HALF_WIDTH + EPSILON, y + EPSILON, z - HALF_WIDTH + EPSILON, x + HALF_WIDTH - EPSILON,
				y + height - EPSILON, z + HALF_WIDTH - EPSILON);
	}

	private static AABB column(double x, double z, double minY, double maxY) {
		return new AABB(x - 0.02, minY, z - 0.02, x + 0.02, maxY, z + 0.02);
	}

	/** box와 겹치는 블록 충돌 모양. */
	private static List<Solid> solids(Level level, AABB box) {
		List<Solid> found = new ArrayList<>();
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		for (int y = Mth.floor(box.minY) - 1; y <= Mth.floor(box.maxY); y++) {
			for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++) {
				for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++) {
					BlockState state = level.getBlockState(cursor.set(x, y, z));
					if (state.isAir()) {
						continue;
					}
					for (AABB part : state.getCollisionShape(level, cursor).toAabbs()) {
						AABB solid = part.move(x, y, z);
						if (solid.intersects(box)) {
							found.add(new Solid(solid, state.is(Blocks.BARRIER)));
						}
					}
				}
			}
		}
		return found;
	}
}
