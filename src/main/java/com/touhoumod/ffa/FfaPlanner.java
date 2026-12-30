package com.touhoumod.ffa;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 개인전 배치 계산 (마인크래프트와 무관한 순수 계산: 월드에서 읽어 온 "디딜 수 있는 칸" 목록만 쓴다).
 * 칸 = 플레이어 발이 들어가는 블록 위치. 월드에서 칸을 찾는 일은 {@link FfaGenerator}가 한다.
 *
 * <ul>
 *   <li>{@link #mainArea}: 걸어서 서로 오갈 수 있는 칸끼리 묶어, 가장 큰 묶음(맵의 주요 공간)만 남긴다.
 *       옆 칸으로 1칸 올라가거나 {@link #MAX_DROP}칸까지 내려갈 수 있으면 이어진 것으로 본다.
 *       막힌 동굴, 갇힌 방, 못 올라가는 지붕은 주요 공간과 이어지지 않아 빠진다.</li>
 *   <li>{@link #coverage}: 거점 원 안에서 가운데와 비슷한 높이(위아래 band칸)로 걸을 수 있는 칸의 비율.</li>
 *   <li>{@link #pickZones}, {@link #pickSpawns}: 이미 있는 것(직접 설치)과 겹치지 않게 골고루 고른다.</li>
 * </ul>
 */
public final class FfaPlanner {
	/** 옆 칸으로 내려갈 수 있는 최대 높이 (이보다 높은 곳은 떨어지면 다치므로 길로 치지 않는다). */
	public static final int MAX_DROP = 3;
	/** 옆 칸으로 올라갈 수 있는 최대 높이 (점프). */
	public static final int MAX_STEP_UP = 1;

	private FfaPlanner() {
	}

	/** 칸 위치. */
	public record Pt(int x, int y, int z) {
		public double horizontalDistance(Pt o) {
			double dx = x - o.x;
			double dz = z - o.z;
			return Math.sqrt(dx * dx + dz * dz);
		}

		public double distance(Pt o) {
			double dx = x - o.x;
			double dy = y - o.y;
			double dz = z - o.z;
			return Math.sqrt(dx * dx + dy * dy + dz * dz);
		}
	}

	/** 칸 위치 → 하나의 수 (x, z는 ±3천만, y는 -2048~2047). */
	public static long key(int x, int y, int z) {
		return ((long) (x + 33_554_432) & 0x3FFFFFFL) << 38 | ((long) (z + 33_554_432) & 0x3FFFFFFL) << 12
				| ((long) (y + 2048) & 0xFFFL);
	}

	public static Pt pt(long key) {
		int y = (int) (key & 0xFFFL) - 2048;
		int z = (int) ((key >>> 12) & 0x3FFFFFFL) - 33_554_432;
		int x = (int) ((key >>> 38) & 0x3FFFFFFL) - 33_554_432;
		return new Pt(x, y, z);
	}

	// ===================== 주요 공간 =====================

	/**
	 * 걸어서 이어진 칸끼리 묶어 가장 큰 묶음만 돌려준다. 이어짐은 양쪽으로 다 갈 수 있어야 하는 게 아니라
	 * "한쪽으로라도 갈 수 있으면" 같은 묶음으로 본다 (내려가기만 되는 곳도 결국 걸어서 닿을 수 있으므로).
	 * 단, 주요 공간에서 내려가기만 되고 돌아올 수 없는 구덩이도 포함된다 (부활 지점이 되어도 나갈 수 없는 곳은
	 * 아니도록 {@link #escapable}로 한 번 더 거른다).
	 */
	public static Set<Long> mainArea(Set<Long> cells) {
		Set<Long> seen = new HashSet<>(cells.size() * 2);
		Set<Long> best = Set.of();
		for (long start : cells) {
			if (seen.contains(start)) {
				continue;
			}
			Set<Long> group = new HashSet<>();
			ArrayDeque<Long> queue = new ArrayDeque<>();
			queue.add(start);
			seen.add(start);
			while (!queue.isEmpty()) {
				long cur = queue.poll();
				group.add(cur);
				Pt p = pt(cur);
				forEachNeighbor(cells, p, (n, up) -> {
					if (seen.add(n)) {
						queue.add(n);
					}
				});
				// 거꾸로: 이 칸으로 올 수 있는 칸 (위에서 떨어져 내려오는 경우 포함)
				for (int[] d : DIRS) {
					for (int dy = -MAX_STEP_UP; dy <= MAX_DROP; dy++) {
						long n = key(p.x + d[0], p.y + dy, p.z + d[1]);
						if (cells.contains(n) && seen.add(n)) {
							queue.add(n);
						}
					}
				}
			}
			if (group.size() > best.size()) {
				best = group;
			}
		}
		return escapable(best);
	}

	/**
	 * 묶음 안에서 "가장 넓은 높이대"로 다시 걸어 돌아올 수 있는 칸만 남긴다 (떨어지면 못 나오는 구덩이 제외).
	 * 묶음에서 가장 많은 칸이 서로 오갈 수 있는 부분(강하게 이어진 부분) 하나를 고른다.
	 */
	static Set<Long> escapable(Set<Long> group) {
		if (group.isEmpty()) {
			return group;
		}
		// 시작점: 가장 많은 칸이 있는 높이의 아무 칸 (보통 바닥)
		long start = group.iterator().next();
		// 정방향으로 갈 수 있는 칸 ∩ 역방향(그 칸에서 시작점으로 올 수 있는 칸)
		Set<Long> forward = reach(group, start, false);
		Set<Long> backward = reach(group, start, true);
		Set<Long> core = new HashSet<>(forward);
		core.retainAll(backward);
		// 시작점이 우연히 작은 구덩이 안이면 다른 시작점으로 다시
		if (core.size() * 2 < group.size()) {
			for (int tries = 0; tries < 6; tries++) {
				long other = pickRandom(group, new Random(start + tries));
				Set<Long> f = reach(group, other, false);
				Set<Long> b = reach(group, other, true);
				f.retainAll(b);
				if (f.size() > core.size()) {
					core = f;
				}
				if (core.size() * 2 >= group.size()) {
					break;
				}
			}
		}
		return core;
	}

	private static Set<Long> reach(Set<Long> cells, long start, boolean reverse) {
		Set<Long> seen = new HashSet<>();
		ArrayDeque<Long> queue = new ArrayDeque<>();
		queue.add(start);
		seen.add(start);
		while (!queue.isEmpty()) {
			Pt p = pt(queue.poll());
			for (int[] d : DIRS) {
				for (int dy = -MAX_DROP; dy <= MAX_STEP_UP; dy++) {
					// 정방향: 옆 칸으로 dy만큼 (올라가기 1, 내려가기 MAX_DROP). 역방향은 반대 (올라가기 MAX_DROP, 내려가기 1).
					int step = reverse ? -dy : dy;
					long n = key(p.x + d[0], p.y + step, p.z + d[1]);
					if (cells.contains(n) && seen.add(n)) {
						queue.add(n);
					}
				}
			}
		}
		return seen;
	}

	private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

	private interface NeighborVisitor {
		void visit(long neighbor, boolean up);
	}

	private static void forEachNeighbor(Set<Long> cells, Pt p, NeighborVisitor visitor) {
		for (int[] d : DIRS) {
			for (int dy = -MAX_DROP; dy <= MAX_STEP_UP; dy++) {
				long n = key(p.x + d[0], p.y + dy, p.z + d[1]);
				if (cells.contains(n)) {
					visitor.visit(n, dy > 0);
				}
			}
		}
	}

	// ===================== 거점 =====================

	/** 거점 원(반지름 radius) 안에서 가운데 높이 ±band칸에 걸을 수 있는 칸이 있는 자리의 비율 (0~1). */
	public static double coverage(Set<Long> area, Pt center, int radius, int band) {
		int total = 0;
		int ok = 0;
		int r2 = radius * radius;
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				if (dx * dx + dz * dz > r2) {
					continue;
				}
				total++;
				for (int dy = -band; dy <= band; dy++) {
					if (area.contains(key(center.x + dx, center.y + dy, center.z + dz))) {
						ok++;
						break;
					}
				}
			}
		}
		return total == 0 ? 0.0 : ok / (double) total;
	}

	/** 범위 가장자리까지의 가로 거리 (안쪽이면 +). */
	public static double edgeDistance(Pt p, int minX, int maxX, int minZ, int maxZ) {
		return Math.min(Math.min(p.x - minX, maxX - p.x), Math.min(p.z - minZ, maxZ - p.z));
	}

	/**
	 * 거점을 count개 더 고른다. candidates는 이미 넓이 조건({@link #coverage})을 통과한 자리.
	 * 이미 있는 거점(fixed)과 서로 minDistance 이상 떨어지게, 그중에서도 서로 멀고 범위 가장자리에서 먼 자리를
	 * 우선하되 상위 몇 곳 중에서 무작위로 골라 매번 조금씩 다르게 나온다.
	 *
	 * @return 고른 자리 (조건에 맞는 자리가 모자라면 count보다 적다)
	 */
	public static List<Pt> pickZones(Collection<Pt> candidates, Collection<Pt> fixed, int count, double minDistance,
			int minX, int maxX, int minZ, int maxZ, Random random) {
		List<Pt> chosen = new ArrayList<>();
		List<Pt> all = new ArrayList<>(fixed);
		List<Pt> pool = new ArrayList<>(candidates);
		for (int n = 0; n < count; n++) {
			List<Scored> scored = new ArrayList<>();
			for (Pt c : pool) {
				double near = nearest(c, all);
				if (near < minDistance) {
					continue;
				}
				double edge = edgeDistance(c, minX, maxX, minZ, maxZ);
				// 서로 멀수록(어느 정도까지만), 가장자리에서 멀수록 좋음
				double score = Math.min(near, minDistance * 2.0) + Math.min(edge, 40.0) * 0.8;
				scored.add(new Scored(c, score));
			}
			if (scored.isEmpty()) {
				break;
			}
			Pt pick = pickTop(scored, random, 0.15);
			chosen.add(pick);
			all.add(pick);
		}
		return chosen;
	}

	/**
	 * 부활 지점을 count개 더 고른다. candidates는 거점 밖의 디딜 수 있는 자리. 이미 있는 부활 지점(fixed)과
	 * 새로 고른 것 모두 서로 최대한 떨어지게 (가장 가까운 부활 지점까지 거리가 가장 먼 자리부터, 상위 몇 곳 중 무작위).
	 */
	public static List<Pt> pickSpawns(Collection<Pt> candidates, Collection<Pt> fixed, int count, Random random) {
		List<Pt> chosen = new ArrayList<>();
		List<Pt> all = new ArrayList<>(fixed);
		List<Pt> pool = new ArrayList<>(candidates);
		if (all.isEmpty() && !pool.isEmpty() && count > 0) {
			Pt first = pool.get(random.nextInt(pool.size()));
			chosen.add(first);
			all.add(first);
			count--;
		}
		for (int n = 0; n < count; n++) {
			List<Scored> scored = new ArrayList<>();
			for (Pt c : pool) {
				double near = nearest(c, all);
				if (near < 2.0) {
					continue; // 같은 자리 두 번 안 됨
				}
				scored.add(new Scored(c, near));
			}
			if (scored.isEmpty()) {
				break;
			}
			Pt pick = pickTop(scored, random, 0.03);
			chosen.add(pick);
			all.add(pick);
		}
		return chosen;
	}

	/** 가장 가까운 점까지의 거리 (높이 포함, 높이는 절반만 침). 점이 없으면 아주 큰 값. */
	public static double nearest(Pt p, Collection<Pt> points) {
		double best = Double.MAX_VALUE;
		for (Pt o : points) {
			double dx = p.x - o.x;
			double dy = (p.y - o.y) * 0.5;
			double dz = p.z - o.z;
			best = Math.min(best, Math.sqrt(dx * dx + dy * dy + dz * dz));
		}
		return best;
	}

	private record Scored(Pt pt, double score) {
	}

	/** 점수 상위 fraction(최소 1곳, 최대 12곳) 중 무작위. */
	private static Pt pickTop(List<Scored> scored, Random random, double fraction) {
		scored.sort((a, b) -> Double.compare(b.score, a.score));
		int top = Math.max(1, Math.min(12, (int) Math.ceil(scored.size() * fraction)));
		return scored.get(random.nextInt(top)).pt;
	}

	/** 무작위 한 칸. */
	public static long pickRandom(Set<Long> cells, Random random) {
		int skip = random.nextInt(cells.size());
		for (long c : cells) {
			if (skip-- == 0) {
				return c;
			}
		}
		return cells.iterator().next();
	}

	/** 최대 limit개를 고르게 무작위로 뽑는다. */
	public static List<Pt> sample(Set<Long> cells, int limit, Random random) {
		List<Long> all = new ArrayList<>(cells);
		java.util.Collections.shuffle(all, random);
		List<Pt> out = new ArrayList<>(Math.min(limit, all.size()));
		for (int i = 0; i < Math.min(limit, all.size()); i++) {
			out.add(pt(all.get(i)));
		}
		return out;
	}
}
