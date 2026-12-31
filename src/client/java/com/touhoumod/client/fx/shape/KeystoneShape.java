package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import java.util.ArrayList;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 금줄을 두른 바위와 둘레의 작은 바위들 (텐시 "요석", {@link com.touhoumod.client.render.FxLayer#OPAQUE}로 그릴 것). 궁극기가 아니라 물체라 주변 밝기를 따른다.
 *
 * <p>바위는 여러 평면으로 깎아 낸 덩어리에 닳은 모서리, 금, 이끼를 더하고, 블록 텍스처처럼 1/16블록 크기의 칸마다 색을 준 것이다.
 * 모양은 {@link #VARIANTS}가지이고 처음 쓸 때 한 번만 만든다. 그릴 때는 카메라를 향한 면만 그린다.
 */
public final class KeystoneShape {
	private static final int VARIANTS = 4;
	/** 색 한 칸의 크기 (블록). */
	private static final double PIXEL = 1.0 / 16.0;
	/** 비탈에서도 밑이 뜨지 않게 땅속으로 이어지는 깊이 (블록). */
	private static final double ROOT = 0.2;

	/** 돌 색: 어두운 것부터 밝은 것까지 (아이콘과 같은 푸른 회색). */
	private static final int[] STONE = {0x2B2F3A, 0x454A58, 0x636979, 0x8E95A3, 0xB6BDC9, 0xDDE1EA};
	private static final int MOSS = 0x5F7A45;
	private static final int DIRT = 0x6B4A2E;
	static final Vec3 SUN = new Vec3(0.45, 0.75, 0.48).normalize();

	private static final double ROPE_AT = 0.6;
	private static final double ROPE_THICK = 0.085;
	private static final int ROPE_AROUND = 72;
	private static final int ROPE_SIDES = 8;
	private static final int[] ROPE = {0x8A6230, 0xB98A45, 0xE3C27C, 0xF6E6B4};
	private static final int PAPERS = 6;

	/** 가운데 큰 바위의 폭 (전체 지름에 대한 비율)과 둘레의 작은 바위 수. */
	private static final double MAIN_WIDTH = 0.88;
	private static final int SMALL = 8;

	/** 무너질 때: 큰 바위가 갈라지는 덩어리 수, 금줄이 끊어지는 수, 떨어지는 잔돌 수, 떨어지는 빠르기. */
	private static final int MAIN_PIECES = 13;
	private static final int ROPE_PIECES = 5;
	private static final int PEBBLES = 26;
	private static final double GRAVITY = 11.0;
	private static final int CRACK = 0x1E2129;
	private static final int INSIDE = 0x5A6070;
	private static final int PAPER = 0xF6F8FF;
	private static final int PAPER_SHADE = 0xC9D3EC;

	/**
	 * 바위 가운데 바닥을 원점으로 하는 면 하나와, 바깥쪽 방향, 미리 계산한 색.
	 *
	 * @param crackAt 무너지기 전 금이 이 면까지 번지는 때 (0~1, 금이 가지 않는 면은 2)
	 */
	private record Face(Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 middle, Vec3 normal, int color, double crackAt) {
		Face(Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 middle, Vec3 normal, int color) {
			this(a, b, c, d, middle, normal, color, 2.0);
		}

		Face cracked(double at) {
			return new Face(a, b, c, d, middle, normal, color, at);
		}
	}

	/** 땅에서 솟는 바위 하나 (가운데 큰 바위 또는 둘레의 작은 바위). depth = 완전히 묻히는 깊이 */
	private record Stone(List<Face> faces, double depth) {
	}

	/** 무너질 때 함께 떨어지는 덩어리. 잘린 면(inside)까지 있어 속이 찬 돌로 보인다. */
	private record Piece(Vec3 middle, List<Face> faces, List<Vec3[]> inside, Vec3 velocity, Vec3 axis, double spin,
			double delay) {
	}

	private record Model(List<Stone> stones, List<Face> trim, List<Piece> pieces) {
	}

	private record Key(int variant, double diameter, double height) {
	}

	private static final Map<Key, Model> MODELS = new ConcurrentHashMap<>();

	private KeystoneShape() {
	}

	/**
	 * @param base   바닥 가운데 (카메라 기준 좌표)
	 * @param rise   솟은 정도 (0~1). 덜 솟은 만큼 땅속에 잠겨 있다
	 * @param cracks 겉면에 금이 번진 정도 (0~1). 무너질 때 갈라지는 자리와 같다
	 * @param light  밝기 (0~1)
	 * @param seed   바위 모양을 고르는 수
	 */
	public static void draw(FxCanvas canvas, Vec3 base, double diameter, double height, double rise, double cracks,
			float light, int seed) {
		Model model = model(diameter, height, seed);
		for (Stone stone : model.stones) {
			draw(canvas, stone.faces, base.add(0.0, stone.depth * (rise - 1.0), 0.0), cracks, light);
		}
		draw(canvas, model.trim, base.add(0.0, height * (rise - 1.0), 0.0), 0.0, light);
	}

	private static Model model(double diameter, double height, int seed) {
		return MODELS.computeIfAbsent(new Key(Math.floorMod(seed, VARIANTS), diameter, height), KeystoneShape::build);
	}

	private static void draw(FxCanvas canvas, List<Face> faces, Vec3 bottom, double cracks, float light) {
		for (Face face : faces) {
			if (face.middle.add(bottom).dot(face.normal) < 0.0) {
				canvas.quad(face.a.add(bottom), face.b.add(bottom), face.c.add(bottom), face.d.add(bottom),
						shade(face.crackAt < cracks ? CRACK : face.color, light));
			}
		}
	}

	/**
	 * 금이 간 자리를 따라 갈라져 제자리에서 무너져 내리는 모습. 덩어리들은 조금 기울며 떨어져 돌무더기가 되고, 땅에 묻히며 사라진다.
	 *
	 * @param seconds 무너지기 시작한 뒤 지난 시간
	 * @param left    남은 정도 (1 → 0)
	 */
	public static void collapse(FxCanvas canvas, Vec3 base, double diameter, double height, double seconds, double left,
			float light, int seed) {
		Vec3 ground = base.add(0.0, -0.75 * Math.max(0.0, 1.0 - left / 0.4), 0.0);
		int inner = shade(INSIDE, light);

		for (Piece piece : model(diameter, height, seed).pieces) {
			double fallen = Math.min(Math.max(0.0, seconds - piece.delay), landing(piece.middle.y, piece.velocity.y));
			Vec3 at = ground.add(fall(piece.middle, piece.velocity, fallen));
			double angle = piece.spin * fallen;
			for (Face face : piece.faces) {
				canvas.quad(moved(face.a, piece, at, angle), moved(face.b, piece, at, angle), moved(face.c, piece, at, angle),
						moved(face.d, piece, at, angle), shade(face.crackAt < 1.0 ? CRACK : face.color, light));
			}
			for (Vec3[] cut : piece.inside) {
				Vec3 tip = moved(cut[2], piece, at, angle);
				canvas.quad(moved(cut[0], piece, at, angle), moved(cut[1], piece, at, angle), tip, tip, inner);
			}
		}
		for (int i = 0; i < PEBBLES; i++) {
			double angle = Math.PI * 2.0 * RubbleShape.random(seed, i);
			Vec3 out = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
			Vec3 from = out.scale(diameter * (0.2 + 0.2 * RubbleShape.random(seed, i + 40)))
					.add(0.0, height * (0.1 + 0.7 * RubbleShape.random(seed, i + 80)), 0.0);
			Vec3 velocity = out.scale(0.3 + 1.1 * RubbleShape.random(seed, i + 120));
			double fallen = Math.min(seconds, landing(from.y, 0.0));
			RubbleShape.chunk(canvas, ground.add(fall(from, velocity, fallen)), 0.025 + 0.045 * RubbleShape.random(seed, i + 200),
					1.0, new Vec3(out.z, 0.0, -out.x), fallen * 6.0, seed + i, light);
		}
	}

	/** 이 높이에서 떨어져 땅에 닿을 때까지의 시간. */
	private static double landing(double y, double up) {
		return (up + Math.sqrt(up * up + 2.0 * GRAVITY * Math.max(0.0, y - 0.12))) / GRAVITY;
	}

	private static Vec3 fall(Vec3 from, Vec3 velocity, double seconds) {
		return from.add(velocity.scale(seconds)).add(0.0, -GRAVITY * seconds * seconds / 2.0, 0.0);
	}

	private static Vec3 moved(Vec3 p, Piece piece, Vec3 at, double angle) {
		return at.add(RubbleShape.turn(p.subtract(piece.middle), piece.axis, angle));
	}

	// ===================== 모양 만들기 =====================

	/** 바위를 깎는 평면: normal 방향으로 distance만큼 떨어진 곳 바깥을 잘라 낸다. */
	private record Cut(Vec3 normal, double distance) {
	}

	private static Model build(Key key) {
		Random random = new Random(7919L * (key.variant + 3));
		double radius = key.diameter / 2.0 * MAIN_WIDTH;
		double height = key.height;
		double offset = key.variant * 17.3;
		Vec3 heart = new Vec3(0.0, height * 0.45, 0.0);
		List<Cut> cuts = cuts(random, radius, height);
		List<Stone> stones = new ArrayList<>();
		List<Piece> pieces = new ArrayList<>();
		add(stones, pieces, mesh(cuts, heart, Vec3.ZERO, radius, height, offset), height, MAIN_PIECES, random);

		// 둘레에 기대어 선 크고 작은 바위들
		double turn = Math.PI * 2.0 * random.nextDouble();
		for (int i = 0; i < SMALL; i++) {
			double angle = turn + Math.PI * 2.0 * (i + 0.7 * (random.nextDouble() - 0.5)) / SMALL;
			boolean big = i % 3 == 0;
			double r = big ? 0.27 + 0.08 * random.nextDouble() : 0.13 + 0.09 * random.nextDouble();
			double h = r * (big ? 2.3 + 0.7 * random.nextDouble() : 1.3 + 0.9 * random.nextDouble());
			Vec3 place = new Vec3(Math.cos(angle), 0.0, Math.sin(angle)).scale(radius + r * (0.25 + 0.5 * random.nextDouble()));
			Vec3 middle = new Vec3(0.0, h * 0.45, 0.0);
			add(stones, pieces, mesh(cuts(random, r, h), middle, place, r, h, offset + 3.1 * (i + 1)), h + 0.1, big ? 3 : 1, random);
		}

		double ropeY = height * ROPE_AT;
		List<Face> rope = rope(cuts, heart, radius, ropeY, offset);
		List<Face> papers = papers(cuts, heart, radius, ropeY, offset);
		List<Face> trim = new ArrayList<>(rope);
		trim.addAll(papers);
		for (int i = 0; i < ROPE_PIECES; i++) {
			pieces.add(piece(rope.subList(rope.size() * i / ROPE_PIECES, rope.size() * (i + 1) / ROPE_PIECES), List.of(), random));
		}
		for (int i = 0; i < PAPERS; i++) {
			pieces.add(piece(papers.subList(papers.size() * i / PAPERS, papers.size() * (i + 1) / PAPERS), List.of(), random));
		}
		return new Model(stones, trim, pieces);
	}

	/** 바위 하나의 겉면. 옆면은 아래에서 위로, 이어서 윗면은 가장자리에서 가운데로 따라가는 격자다. place = 놓이는 자리 */
	private static List<Face> mesh(List<Cut> cuts, Vec3 heart, Vec3 place, double radius, double height, double offset) {
		int around = Math.max(10, (int) Math.round(Math.PI * 2.0 * radius / PIXEL));
		int side = (int) Math.round((height + ROOT) / PIXEL);
		int top = Math.max(2, (int) Math.round(radius / PIXEL));
		Vec3[][] grid = new Vec3[side + top + 1][around];
		for (int j = 0; j <= side + top; j++) {
			double r = j <= side ? radius : radius * (side + top - j) / top;
			double y = j <= side ? -ROOT + (height + ROOT) * j / side : height;
			for (int i = 0; i < around; i++) {
				double angle = Math.PI * 2.0 * i / around;
				grid[j][i] = carve(cuts, heart, new Vec3(Math.cos(angle) * r, y, Math.sin(angle) * r), offset);
			}
		}
		List<Face> faces = new ArrayList<>();
		for (int j = 0; j < side + top; j++) {
			for (int i = 0; i < around; i++) {
				int next = (i + 1) % around;
				Vec3 a = grid[j][i];
				Vec3 b = grid[j][next];
				Vec3 c = grid[j + 1][next];
				Vec3 d = grid[j + 1][i];
				Vec3 middle = a.add(b).add(c).add(d).scale(0.25);
				Vec3 normal = c.subtract(a).cross(b.subtract(d));
				if (normal.lengthSqr() < 1.0E-12) {
					continue;
				}
				normal = normal.normalize();
				if (normal.dot(middle.subtract(heart)) < 0.0) {
					normal = normal.reverse();
				}
				faces.add(new Face(a.add(place), b.add(place), c.add(place), d.add(place), middle.add(place), normal,
						stone(cuts, middle, normal, height, offset)));
			}
		}
		return faces;
	}

	/** 바위를 count덩어리로 나눈다. 가장 가까운 씨앗끼리 묶고, 덩어리의 경계가 곧 금이 가는 자리다. */
	private static void add(List<Stone> stones, List<Piece> pieces, List<Face> faces, double depth, int count, Random random) {
		List<Vec3> seeds = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			seeds.add(faces.get(random.nextInt(faces.size())).middle);
		}
		int[] group = new int[faces.size()];
		Map<Set<Vec3>, List<Integer>> edges = new HashMap<>();
		Vec3 inner = Vec3.ZERO;
		for (int f = 0; f < group.length; f++) {
			Face face = faces.get(f);
			double best = Double.POSITIVE_INFINITY;
			for (int i = 0; i < count; i++) { // 경계가 반듯하지 않게 거리를 조금 흔든다
				double distance = seeds.get(i).distanceTo(face.middle) + 0.09 * noise(face.middle, 3.0, i * 9.0);
				if (distance < best) {
					best = distance;
					group[f] = i;
				}
			}
			inner = inner.add(face.middle.scale(1.0 / group.length));
			for (Vec3[] edge : edges(face)) {
				edges.computeIfAbsent(Set.copyOf(List.of(edge)), k -> new ArrayList<>()).add(f);
			}
		}
		List<Face> marked = new ArrayList<>();
		for (int f = 0; f < group.length; f++) {
			Face face = faces.get(f);
			for (Vec3[] edge : edges(face)) {
				for (int other : edges.get(Set.copyOf(List.of(edge)))) {
					if (group[other] > group[f]) {
						face = face.cracked(noise(face.middle, 2.5, 33.0) * 0.95);
					}
				}
			}
			marked.add(face);
		}
		stones.add(new Stone(marked, depth));
		for (int i = 0; i < count; i++) {
			List<Face> own = new ArrayList<>();
			List<Vec3[]> inside = new ArrayList<>();
			for (int f = 0; f < group.length; f++) {
				if (group[f] != i) {
					continue;
				}
				own.add(marked.get(f));
				for (Vec3[] edge : edges(marked.get(f))) {
					for (int other : edges.get(Set.copyOf(List.of(edge)))) {
						if (group[other] != i) { // 잘린 가장자리에서 바위 속까지 이어지는 면
							Vec3 middle = edge[0].add(edge[1]).scale(0.5);
							inside.add(new Vec3[] {edge[0], edge[1],
									new Vec3(inner.x, Mth.lerp(0.35, middle.y, inner.y), inner.z)});
						}
					}
				}
			}
			if (!own.isEmpty()) {
				pieces.add(piece(own, inside, random));
			}
		}
	}

	private static List<Vec3[]> edges(Face face) {
		List<Vec3[]> edges = new ArrayList<>();
		Vec3[] p = {face.a, face.b, face.c, face.d};
		for (int i = 0; i < 4; i++) {
			if (!p[i].equals(p[(i + 1) % 4])) {
				edges.add(new Vec3[] {p[i], p[(i + 1) % 4]});
			}
		}
		return edges;
	}

	/** 덩어리의 움직임: 거의 제자리에서, 바깥으로 조금 기울며 떨어진다. */
	private static Piece piece(List<Face> faces, List<Vec3[]> inside, Random random) {
		Vec3 middle = Vec3.ZERO;
		for (Face face : faces) {
			middle = middle.add(face.middle.scale(1.0 / faces.size()));
		}
		Vec3 out = new Vec3(middle.x, 0.0, middle.z);
		out = out.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : out.normalize();
		return new Piece(middle, List.copyOf(faces), inside, out.scale(0.15 + 0.45 * random.nextDouble()),
				new Vec3(out.z, 0.0, -out.x), 0.1 + 0.6 * random.nextDouble(), 0.1 * random.nextDouble());
	}

	/** 옆을 깎는 큰 면들, 어깨를 비스듬히 쳐 낸 면들, 살짝 기운 윗면. */
	private static List<Cut> cuts(Random random, double radius, double height) {
		List<Cut> cuts = new ArrayList<>();
		int sides = 7;
		for (int i = 0; i < sides; i++) {
			double angle = Math.PI * 2.0 * (i + 0.7 * random.nextDouble()) / sides;
			double tilt = 0.15 + 0.11 * random.nextDouble(); // 위로 갈수록 좁아진다
			Vec3 normal = new Vec3(Math.cos(angle), tilt, Math.sin(angle)).normalize();
			cuts.add(new Cut(normal, normal.dot(new Vec3(Math.cos(angle) * radius * (0.84 + 0.12 * random.nextDouble()),
					0.1 * height, Math.sin(angle) * radius * (0.84 + 0.12 * random.nextDouble())))));
		}
		int shoulders = 6;
		for (int i = 0; i < shoulders; i++) {
			double angle = Math.PI * 2.0 * (i + 0.8 * random.nextDouble()) / shoulders;
			double steep = 0.7 + 1.1 * random.nextDouble();
			Vec3 normal = new Vec3(Math.cos(angle), steep, Math.sin(angle)).normalize();
			cuts.add(new Cut(normal, normal.dot(new Vec3(Math.cos(angle) * radius * 0.45,
					height * (0.78 + 0.16 * random.nextDouble()), Math.sin(angle) * radius * 0.45))));
		}
		double lean = Math.PI * 2.0 * random.nextDouble();
		Vec3 up = new Vec3(Math.cos(lean) * 0.12, 1.0, Math.sin(lean) * 0.12).normalize();
		cuts.add(new Cut(up, up.y * height * 0.985));
		return cuts;
	}

	/** heart에서 target 쪽으로 나아가 바위 겉면에 닿는 점. 겉면은 울퉁불퉁하고 금이 간 곳은 파여 있다. */
	private static Vec3 carve(List<Cut> cuts, Vec3 heart, Vec3 target, double offset) {
		Vec3 way = target.subtract(heart);
		double reach = 1.0;
		for (Cut cut : cuts) {
			double toward = cut.normal.dot(way);
			if (toward > 1.0E-6) {
				reach = Math.min(reach, (cut.distance - cut.normal.dot(heart)) / toward);
			}
		}
		Vec3 p = heart.add(way.scale(reach));
		double bump = 0.02 * (noise(p, 3.0, offset) - 0.5) + 0.028 * (noise(p, 9.0, offset + 5.0) - 0.5);
		double depth = 0.035 * crack(p, offset) + 0.02 * worn(cuts, p) * noise(p, 6.0, offset + 70.0);
		return p.add(way.normalize().scale(bump - 0.02 - depth));
	}

	/** 점 p가 놓인 깎인 면의 방향 (p에 가장 가까운 평면). */
	private static Vec3 facet(List<Cut> cuts, Vec3 p) {
		Cut nearest = cuts.getFirst();
		for (Cut cut : cuts) {
			if (cut.normal.dot(p) - cut.distance > nearest.normal.dot(p) - nearest.distance) {
				nearest = cut;
			}
		}
		return nearest.normal;
	}

	/** 깎인 면끼리 만나는 모서리에 가까운 정도 (0~1). */
	private static double worn(List<Cut> cuts, Vec3 p) {
		double first = Double.NEGATIVE_INFINITY;
		double second = Double.NEGATIVE_INFINITY;
		for (Cut cut : cuts) {
			double depth = cut.normal.dot(p) - cut.distance;
			if (depth > first) {
				second = first;
				first = depth;
			} else if (depth > second) {
				second = depth;
			}
		}
		return Mth.clamp(1.0 - (first - second) / 0.035, 0.0, 1.0);
	}

	/** 금이 간 정도 (0~1): 울퉁불퉁한 값의 가운데 등고선을 따라 가느다란 선이 생긴다. */
	private static double crack(Vec3 p, double offset) {
		double wide = Math.abs(noise(p, 1.7, offset + 40.0) + 0.25 * noise(p, 6.0, offset + 60.0) - 0.62);
		return Mth.clamp(1.0 - wide / 0.022, 0.0, 1.0);
	}

	/** 칸 하나의 색: 깎인 면의 명암, 밝게 닳은 모서리, 얼룩, 금, 위쪽의 이끼, 밑동의 흙. */
	private static int stone(List<Cut> cuts, Vec3 middle, Vec3 normal, double height, double offset) {
		// 색은 1/16블록 격자에 맞춘 자리로 정한다: 칸이 좁아지는 꼭대기에서도 무늬가 늘어나 보이지 않는다
		Vec3 p = new Vec3(snap(middle.x), snap(middle.y), snap(middle.z));
		double grain = hash((int) Math.round(p.x * 32.0) + key(offset), (int) Math.round(p.y * 32.0), (int) Math.round(p.z * 32.0)) - 0.5;
		double lit = 0.5 + 0.5 * (0.8 * facet(cuts, middle).dot(SUN) + 0.2 * normal.dot(SUN));
		double level = 0.5 + 3.7 * lit;
		level += 0.9 * (noise(p, 4.0, offset + 20.0) - 0.5);
		level += 0.8 * grain;
		level += 0.9 * worn(cuts, middle) * noise(p, 5.0, offset + 50.0) * 1.4;
		level -= 0.7 * Mth.clamp(1.0 - p.y / 0.4, 0.0, 1.0); // 밑동은 어둡다
		level -= 2.2 * crack(p, offset);
		double step = Math.round(Mth.clamp(level, 0.0, STONE.length - 1.0) * 2.0) / 2.0; // 도트처럼 몇 단계로 끊는다
		int low = Math.min((int) step, STONE.length - 2);
		int color = ARGB.linearLerp((float) (step - low), STONE[low], STONE[low + 1]);
		double moss = noise(p, 2.6, offset + 80.0) + 0.4 * normal.y + 0.25 * (p.y / height) + 0.25 * grain;
		if (moss > 1.2) {
			color = ARGB.linearLerp(0.65f, color, shade(MOSS, (float) (0.55 + 0.6 * lit)));
		}
		if (p.y < 0.05 + 0.16 * noise(p, 5.0, offset + 90.0)) {
			color = ARGB.linearLerp(0.7f, color, shade(DIRT, (float) (0.6 + 0.5 * lit)));
		}
		return color;
	}

	/** 바위 둘레를 따라 감긴, 꼬인 가닥이 보이는 굵은 밧줄. */
	private static List<Face> rope(List<Cut> cuts, Vec3 heart, double radius, double y, double offset) {
		Vec3[][] rings = new Vec3[ROPE_AROUND][ROPE_SIDES];
		Vec3[] centers = new Vec3[ROPE_AROUND];
		for (int i = 0; i < ROPE_AROUND; i++) {
			double angle = Math.PI * 2.0 * i / ROPE_AROUND;
			Vec3 out = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
			double sag = 0.02 * Math.sin(angle * 3.0 + offset);
			centers[i] = out.scale(ropeRadius(cuts, heart, radius, y, angle, offset)).add(0.0, y + sag, 0.0);
			for (int k = 0; k < ROPE_SIDES; k++) {
				double turn = Math.PI * 2.0 * k / ROPE_SIDES;
				double thick = ROPE_THICK * (1.0 + 0.12 * Math.cos(2.0 * (turn - strand(i))));
				rings[i][k] = centers[i].add(out.scale(Math.cos(turn) * thick)).add(0.0, Math.sin(turn) * thick, 0.0);
			}
		}
		List<Face> faces = new ArrayList<>();
		for (int i = 0; i < ROPE_AROUND; i++) {
			int next = (i + 1) % ROPE_AROUND;
			Vec3 center = centers[i].add(centers[next]).scale(0.5);
			for (int k = 0; k < ROPE_SIDES; k++) {
				int up = (k + 1) % ROPE_SIDES;
				Vec3 middle = rings[i][k].add(rings[next][k]).add(rings[next][up]).add(rings[i][up]).scale(0.25);
				Vec3 normal = middle.subtract(center).normalize();
				if (normal.dot(new Vec3(middle.x, 0.0, middle.z)) < -0.02) {
					continue; // 바위에 닿는 안쪽은 보이지 않는다
				}
				double wave = Math.cos(2.0 * (Math.PI * 2.0 * (k + 0.5) / ROPE_SIDES - strand(i + 0.5)));
				double level = 1.4 + 1.1 * wave + 0.8 * normal.dot(SUN);
				faces.add(new Face(rings[i][k], rings[next][k], rings[next][up], rings[i][up], middle, normal,
						ROPE[Mth.clamp((int) Math.round(level), 0, ROPE.length - 1)]));
			}
		}
		return faces;
	}

	/** 가닥이 꼬여 돌아간 각도. 한 바퀴 돌아오면 이어진다. */
	private static double strand(double step) {
		return Math.PI * 2.0 * 9.0 * step / ROPE_AROUND;
	}

	private static double ropeRadius(List<Cut> cuts, Vec3 heart, double radius, double y, double angle, double offset) {
		double widest = 0.0;
		for (int i = -2; i <= 2; i++) { // 옆 자리까지 보아 모서리에 파묻히지 않게 한다
			double a = angle + i * 0.06;
			Vec3 p = carve(cuts, heart, new Vec3(Math.cos(a) * radius, y, Math.sin(a) * radius), offset);
			widest += Math.sqrt(p.x * p.x + p.z * p.z) / 5.0;
		}
		return widest + ROPE_THICK * 0.05;
	}

	/** 금줄에 늘어진 지그재그 종이. 접힌 칸마다 밝기가 다르다. */
	private static List<Face> papers(List<Cut> cuts, Vec3 heart, double radius, double y, double offset) {
		List<Face> faces = new ArrayList<>();
		for (int i = 0; i < PAPERS; i++) {
			double angle = Math.PI * 2.0 * (i + 0.5) / PAPERS;
			Vec3 out = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
			Vec3 along = new Vec3(-out.z, 0.0, out.x);
			Vec3 hang = out.scale(ropeRadius(cuts, heart, radius, y, angle, offset) + ROPE_THICK * 0.9);
			for (int k = 0; k < 4; k++) {
				double shift = k % 2 == 0 ? -0.045 : 0.045;
				double top = y - ROPE_THICK * 0.6 - 0.125 * k;
				double lowOut = 0.012 * (k + 1);
				Vec3 a = hang.add(along.scale(shift - 0.075)).add(out.scale(lowOut)).add(0.0, top - 0.135, 0.0);
				Vec3 b = hang.add(along.scale(shift + 0.075)).add(out.scale(lowOut)).add(0.0, top - 0.135, 0.0);
				Vec3 c = hang.add(along.scale(shift + 0.075)).add(0.0, top, 0.0);
				Vec3 d = hang.add(along.scale(shift - 0.075)).add(0.0, top, 0.0);
				Vec3 middle = a.add(c).scale(0.5);
				faces.add(new Face(a, b, c, d, middle, out, k % 2 == 0 ? PAPER : PAPER_SHADE));
			}
		}
		return faces;
	}

	// ===================== 도구 =====================

	static int shade(int rgb, float light) {
		int r = Math.min(255, (int) ((rgb >> 16 & 255) * light));
		int g = Math.min(255, (int) ((rgb >> 8 & 255) * light));
		int b = Math.min(255, (int) ((rgb & 255) * light));
		return 0xFF000000 | r << 16 | g << 8 | b;
	}

	/** 부드럽게 이어지는 무작위 값 (0~1). scale이 클수록 잘다. */
	private static double noise(Vec3 p, double scale, double offset) {
		double x = p.x * scale + offset;
		double y = p.y * scale + offset * 1.7;
		double z = p.z * scale - offset;
		int x0 = Mth.floor(x);
		int y0 = Mth.floor(y);
		int z0 = Mth.floor(z);
		double fx = smooth(x - x0);
		double fy = smooth(y - y0);
		double fz = smooth(z - z0);
		return Mth.lerp3(fx, fy, fz, hash(x0, y0, z0), hash(x0 + 1, y0, z0), hash(x0, y0 + 1, z0), hash(x0 + 1, y0 + 1, z0),
				hash(x0, y0, z0 + 1), hash(x0 + 1, y0, z0 + 1), hash(x0, y0 + 1, z0 + 1), hash(x0 + 1, y0 + 1, z0 + 1));
	}

	private static double snap(double value) {
		return (Math.floor(value / PIXEL) + 0.5) * PIXEL;
	}

	private static int key(double offset) {
		return (int) (offset * 100.0);
	}

	private static double smooth(double k) {
		return k * k * (3.0 - 2.0 * k);
	}

	private static double hash(int x, int y, int z) {
		int h = x * 374761393 + y * 668265263 + z * 1274126177;
		h = (h ^ h >>> 13) * 1274126177;
		return ((h ^ h >>> 16) & 0xFFFFFF) / (double) 0x1000000;
	}
}
