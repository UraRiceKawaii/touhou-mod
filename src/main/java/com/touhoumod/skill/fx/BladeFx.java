package com.touhoumod.skill.fx;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 파티클로 그리는 빛나는 초승달 칼날 (검기). 세로로 긴 초승달 ")"의 위쪽 절반 모양.
 *
 * <ul>
 *   <li>옆에서 보면: 땅에서 솟아올라 위로 갈수록 뒤로 휘어진다. 볼록한 쪽이 앞(진행 방향)을 향한다.
 *       호의 가운데가 가장 두껍고 위쪽 끝으로 갈수록 얇아져 뾰족하다 (초승달).</li>
 *   <li>바닥: 좌우 bottomWidth x 앞뒤 bottomDepth로 입체적으로 두껍고, 위로 갈수록 자연스럽게 얇아져 칼날로 이어진다.</li>
 *   <li>앞이나 뒤에서 보면: 바닥 폭이 가장 넓고 위로 갈수록 좁아진다.</li>
 *   <li>빛: 칼날 단면의 중심이 가장 촘촘하고 밝으며, 바깥 끝으로 갈수록 점의 밀도가 일정한 비율로(선형으로)
 *       줄어들고 색도 옅어져, 경계가 부드럽게 퍼진다. 칼날 두께 방향과 입체 바닥에 똑같이 적용된다.</li>
 * </ul>
 * 점은 바닐라 TRAIL 파티클이라 수명(틱)과 이동 목표를 정확히 정할 수 있다.
 * 점마다 "다음에 다시 그릴 때까지 칼날과 같이 이동"하게 보내면 적은 패킷으로도 끊김 없이 날아가는 칼날로 보인다.
 */
public final class BladeFx {
	/**
	 * 칼날 설정.
	 *
	 * @param bottomWidth 바닥 폭(블록, 좌우). 위로 갈수록 좁아진다
	 * @param bottomDepth 바닥 앞뒤 길이(블록). 바닥은 입체적으로 두껍고, 위로 갈수록 얇아져 칼날로 이어진다
	 * @param height      높이(블록)
	 * @param sweepBack   꼭대기 끝이 바닥보다 뒤로 휘어진 거리(블록)
	 * @param thickness   호 가운데의 가장 두꺼운 곳 두께(블록, 옆에서 본 초승달 두께)
	 * @param baseRise    바닥 두께가 사라지는 높이 비율 (0~1). 이 높이 위로는 초승달 칼날 두께만 남는다
	 * @param centerColor 중심 색 (0xRRGGBB). 가장 밝게
	 * @param edgeColor   바깥 끝 색 (0xRRGGBB). 중심에서 바깥으로 갈수록 이 색으로 바뀐다
	 * @param points      한 번 그릴 때 점 개수 (기본 분포). 많을수록 꽉 차 보이지만 파티클이 늘어난다
	 * @param centerBoost 중심 강조용으로 더 넣는 점 비율 (0.25 = points의 25%만큼 추가)
	 * @param centerReach 중심 강조 점이 퍼지는 범위 (단면 반경 대비 0~1). 이 안에서도 밀도가 선형으로 줄어 끊김이 없다
	 * @param edgeFalloff 기본 분포가 바깥으로 줄어드는 정도. 밀도 = (1 - 거리 비율)^edgeFalloff.
	 *                    1 = 선형, 2 = 중심은 같고 바깥 끝은 훨씬 듬성듬성 (점 수가 같으면 중심 밀도가 올라가므로 points로 조절)
	 */
	public record Settings(double bottomWidth, double bottomDepth, double height, double sweepBack,
			double thickness, double baseRise, int centerColor, int edgeColor, int points,
			double centerBoost, double centerReach, double edgeFalloff) {
	}

	/**
	 * 검기 뒤쪽에 짧게 남는 직선 속도선.
	 *
	 * @param lines     한 번에 그리는 줄 수
	 * @param length    한 줄 길이(블록)
	 * @param spacing   줄을 이루는 점 간격(블록)
	 * @param lifetime  속도선이 남아 있는 시간(틱)
	 * @param headColor 칼날 쪽 끝 색 (0xRRGGBB)
	 * @param tailColor 꼬리 쪽 끝 색 (0xRRGGBB). 옅게 하면 사라지듯 보인다
	 */
	public record SpeedLines(int lines, double length, double spacing, int lifetime, int headColor, int tailColor) {
		public static final SpeedLines NONE = new SpeedLines(0, 0.0, 1.0, 0, 0, 0);
	}

	/** 칼날 위의 점 하나 (로컬 좌표: 오른쪽, 위, 앞). s = 바닥 0 ~ 꼭대기 1 */
	private record Point(double right, double up, double forward, double s, int color) {
	}

	/** 점 배치를 매번 같게 하는 고정 시드 (그릴 때마다 모양이 흔들리지 않게). */
	private static final long LAYOUT_SEED = 0x70A0FFL;
	/** 높이별 점 수를 단면 넓이의 몇 제곱에 비례시킬지. 1 = 부피 기준 균일, 작을수록 위쪽 칼날에 점이 더 남는다. */
	private static final double ALONG_WEIGHT = 0.75;

	private final Settings settings;
	private final double radius;
	private final double sweepAngle;
	private final List<Point> points;

	public BladeFx(Settings settings) {
		this.settings = settings;
		double h = settings.height();
		double b = settings.sweepBack();
		// 높이 h, 뒤로 물러남 b인 원호의 반지름 (칼날 중심선)
		this.radius = (h * h + b * b) / (2.0 * b);
		this.sweepAngle = Math.asin(Math.min(1.0, h / radius));
		this.points = buildPoints();
	}

	public Settings settings() {
		return settings;
	}

	/** 한 번 그릴 때 보내는 파티클 수. */
	public int particleCount() {
		return points.size();
	}

	/** s 높이(0~1)에서의 좌우 폭. 위로 갈수록 좁아진다. */
	public double widthAt(double s) {
		return settings.bottomWidth() * Math.pow(Math.max(0.0, 1.0 - s), 0.8);
	}

	/**
	 * s 높이(0~1)에서의 앞뒤 두께 = 초승달 칼날 두께 + 바닥 두께.
	 * <ul>
	 *   <li>초승달 칼날: 호 가운데가 가장 두껍고 양 끝에서 0 (뾰족)</li>
	 *   <li>바닥: 바닥에서 bottomDepth로 시작해 baseRise 높이까지 부드럽게 0으로 얇아진다 (끝에서 기울기 0이라 이음새가 매끈)</li>
	 * </ul>
	 */
	public double thicknessAt(double s) {
		double crescent = settings.thickness() * Math.pow(Math.max(0.0, Math.sin(Math.PI * s)), 0.8);
		double base = 0.0;
		if (settings.baseRise() > 0.0 && s < settings.baseRise()) {
			double k = 1.0 - s / settings.baseRise();
			base = settings.bottomDepth() * k * k;
		}
		return crescent + base;
	}

	/** 중심선 위의 점과 바깥(앞쪽) 법선: [위, 앞, 법선의 위 성분, 법선의 앞 성분]. 바닥 중심선이 원점. */
	private double[] arc(double s) {
		double theta = s * sweepAngle;
		return new double[]{radius * Math.sin(theta), -radius * (1.0 - Math.cos(theta)),
				Math.sin(theta), Math.cos(theta)};
	}

	/** 곡선 위 s, 좌우 u, 두께 방향 offset(+ 앞쪽, - 뒤쪽) 위치의 점. */
	private Point point(double s, double u, double offset, int color) {
		double[] a = arc(s);
		return new Point(u, a[0] + a[2] * offset, a[1] + a[3] * offset, s, color);
	}

	private List<Point> buildPoints() {
		List<Point> list = new ArrayList<>();
		Random random = new Random(LAYOUT_SEED);

		// 높이(s)별 점 수: 단면 넓이^ALONG_WEIGHT에 비례. 넓적한 바닥에 너무 몰리지 않고 위쪽 칼날에도 충분히 남게 한다.
		double maxWeight = 0.0;
		for (int i = 0; i <= 200; i++) {
			maxWeight = Math.max(maxWeight, crossSectionWeight(i / 200.0));
		}

		// 1) 기본 분포: 단면 전체에서 밀도가 중심 100% → 바깥 끝 0%로 매끄럽게 줄어든다 ((1 - r)^edgeFalloff).
		scatter(list, random, maxWeight, settings.points(), 1.0, settings.edgeFalloff());
		// 2) 중심 강조: 단면 안쪽(centerReach)에만 조금 더. 이 안에서도 바깥쪽으로 선형으로 줄어 0이 되므로
		//    기본 분포와 매끄럽게 이어지고, 선처럼 한 줄로 몰리지 않는다.
		scatter(list, random, maxWeight, (int) Math.round(settings.points() * settings.centerBoost()),
				settings.centerReach(), 1.0);
		return List.copyOf(list);
	}

	/**
	 * 단면(타원)의 reach 반경 안에 count개의 점을 뿌린다. 밀도는 중심에서 가장 높고 reach 끝에서 0까지
	 * (1 - 거리 비율)^falloff로 줄어든다 (falloff 1 = 선형).
	 * 넓이 기준으로 고르게 뽑은 뒤(r = √난수), (1 - r)^falloff 확률로 남기는 방식.
	 */
	private void scatter(List<Point> list, Random random, double maxWeight, int count, double reach,
			double falloff) {
		int placed = 0;
		int attempts = 0;
		while (placed < count && attempts++ < count * 200) {
			double s = random.nextDouble();
			if (random.nextDouble() * maxWeight > crossSectionWeight(s)) {
				continue;
			}
			double k = Math.sqrt(random.nextDouble()); // reach 안에서의 거리 비율 (0~1)
			if (random.nextDouble() > Math.pow(1.0 - k, falloff)) {
				continue;
			}
			double r = k * reach; // 단면 전체 기준 거리 비율
			double angle = random.nextDouble() * Math.PI * 2.0;
			double u = Math.cos(angle) * r * widthAt(s) / 2.0;
			double offset = Math.sin(angle) * r * thicknessAt(s) / 2.0;
			// 색도 거리에 비례: 중심 centerColor → 바깥 edgeColor
			list.add(point(s, u, offset, lerpColor(settings.centerColor(), settings.edgeColor(), r)));
			placed++;
		}
	}

	private double crossSectionWeight(double s) {
		return Math.pow(widthAt(s) * thicknessAt(s), ALONG_WEIGHT);
	}

	private static int lerpColor(int from, int to, double t) {
		t = Math.max(0.0, Math.min(1.0, t));
		int r = (int) Math.round(((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * t);
		int g = (int) Math.round(((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * t);
		int b = (int) Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * t);
		return (r << 16) | (g << 8) | b;
	}

	private static Vec3 toWorld(Vec3 origin, Vec3 forward, double right, double up, double ahead) {
		Vec3 rightDir = new Vec3(-forward.z, 0.0, forward.x);
		return origin.add(rightDir.scale(right)).add(0.0, up, 0.0).add(forward.scale(ahead));
	}

	/**
	 * 칼날을 한 번 그린다.
	 *
	 * @param origin   칼날 중심선 바닥의 월드 위치
	 * @param forward  진행 방향 (수평 단위 벡터). 볼록한 쪽이 이 방향을 향한다
	 * @param fromS    이 높이 비율보다 위인 점부터 (바닥 포함하려면 음수)
	 * @param toS      이 높이 비율까지의 점만 그린다 (전체 = 1.0). 솟아오르는 연출에서 새로 드러난 부분만 보낼 때 쓴다
	 * @param motion   점들이 수명 동안 함께 움직일 거리 (Vec3.ZERO면 제자리)
	 * @param duration 점의 수명(틱)
	 */
	public void draw(ServerLevel level, Vec3 origin, Vec3 forward, double fromS, double toS, Vec3 motion,
			int duration) {
		for (Point p : points) {
			if (p.s() <= fromS || p.s() > toS + 1.0E-6) {
				continue;
			}
			Vec3 pos = toWorld(origin, forward, p.right(), p.up(), p.forward());
			FxShapes.glow(level, pos, pos.add(motion), p.color(), duration, true);
		}
	}

	/** 칼날 뒤쪽에서 진행 반대 방향으로 뻗는 짧은 직선 속도선을 그린다. 선은 제자리에 잠깐 남았다 사라진다. */
	public void drawSpeedLines(ServerLevel level, RandomSource random, Vec3 origin, Vec3 forward, SpeedLines lines) {
		if (lines.lines() <= 0 || lines.lifetime() <= 0) {
			return;
		}
		int steps = Math.max(1, (int) Math.round(lines.length() / lines.spacing()));
		for (int i = 0; i < lines.lines(); i++) {
			double s = 0.05 + random.nextDouble() * 0.85;
			double u = (random.nextDouble() - 0.5) * widthAt(s) * 0.9;
			Point back = point(s, u, -thicknessAt(s) / 2.0 - 0.2, 0);
			Vec3 head = toWorld(origin, forward, back.right(), back.up(), back.forward());
			for (int k = 0; k <= steps; k++) {
				double t = (double) k / steps;
				Vec3 pos = head.subtract(forward.scale(lines.length() * t));
				FxShapes.glow(level, pos, pos, lerpColor(lines.headColor(), lines.tailColor(), t), lines.lifetime(), true);
			}
		}
	}
}
