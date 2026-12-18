package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import net.minecraft.world.phys.Vec3;

/**
 * 눈 모양 그리기 도구 (코이시 밧줄 끝의 눈, 무의식의 시선의 큰 눈).
 *
 * <p>좌표: 눈 평면 위의 (x, y)를 center + right·x + up·y 로 놓는다 (카메라 기준 좌표). 여러 겹을 겹쳐 그릴 때는
 * 겹마다 front 방향으로 조금씩 띄워서(lift) 앞 겹이 뒤 겹을 확실히 덮게 한다.
 *
 * <p>아몬드(눈꺼풀 사이 틈): 너비 2·halfW, 가운데 높이 위아래 각각 halfH·open. open = 0이면 감긴 눈 (선).
 * 눈동자처럼 아몬드 안에만 보여야 하는 원은 {@link #clippedDisk}로 아몬드 밖으로 나가는 부분을 눈꺼풀에 맞춰 자른다.
 */
public final class EyeShape {
	private static final int ARC_SEGMENTS = 20;
	private static final int DISK_SEGMENTS = 24;

	/** 눈 평면 (center, 오른쪽, 위쪽, 앞쪽 = 보는 사람 쪽). 모두 카메라 기준 좌표, 방향은 단위 벡터. */
	public record Frame(Vec3 center, Vec3 right, Vec3 up, Vec3 front) {
		/** 평면 위 (x, y)를 lift만큼 앞으로 띄운 점. */
		public Vec3 at(double x, double y, double lift) {
			return center.add(right.scale(x)).add(up.scale(y)).add(front.scale(lift));
		}
	}

	private EyeShape() {
	}

	/** 아몬드 가장자리 높이 (가운데 x에서 위쪽 눈꺼풀까지). x가 아몬드 밖이면 0. */
	public static double lidHeight(double x, double halfW, double halfH, double open) {
		if (halfW <= 0.0 || Math.abs(x) >= halfW) {
			return 0.0;
		}
		double t = (x / halfW + 1.0) * 0.5;
		return halfH * open * Math.sin(Math.PI * t);
	}

	/** 아몬드 (눈꺼풀 사이 틈) 하나를 채운다. minHalfH = 감겨도 남는 두께 (눈꺼풀 선). */
	public static void almond(FxCanvas canvas, Frame f, double lift, double halfW, double halfH, double open,
			double minHalfH, int argb) {
		Vec3 prevTop = null;
		Vec3 prevBottom = null;
		for (int i = 0; i <= ARC_SEGMENTS; i++) {
			double t = (double) i / ARC_SEGMENTS;
			double x = (t * 2.0 - 1.0) * halfW;
			double h = Math.max(lidHeight(x, halfW, halfH, open), minHalfH * Math.sin(Math.PI * t));
			Vec3 top = f.at(x, h, lift);
			Vec3 bottom = f.at(x, -h, lift);
			if (prevTop != null) {
				canvas.quad(prevBottom, bottom, top, prevTop, argb);
			}
			prevTop = top;
			prevBottom = bottom;
		}
	}

	/** 원 (가운데 (cx, cy), 반지름 r). */
	public static void disk(FxCanvas canvas, Frame f, double lift, double cx, double cy, double r, int argb) {
		Vec3 middle = f.at(cx, cy, lift);
		for (int i = 0; i < DISK_SEGMENTS; i++) {
			double a0 = Math.PI * 2.0 * i / DISK_SEGMENTS;
			double a1 = Math.PI * 2.0 * (i + 1) / DISK_SEGMENTS;
			Vec3 p0 = f.at(cx + Math.cos(a0) * r, cy + Math.sin(a0) * r, lift);
			Vec3 p1 = f.at(cx + Math.cos(a1) * r, cy + Math.sin(a1) * r, lift);
			canvas.quad(middle, p0, p1, p1, argb);
		}
	}

	/** 가운데가 진하고 가장자리로 갈수록 투명해지는 빛 원 (번쩍임, 은은한 빛). */
	public static void glow(FxCanvas canvas, Frame f, double lift, double r, int argbCenter, int argbEdge) {
		Vec3 middle = f.at(0.0, 0.0, lift);
		for (int i = 0; i < DISK_SEGMENTS; i++) {
			double a0 = Math.PI * 2.0 * i / DISK_SEGMENTS;
			double a1 = Math.PI * 2.0 * (i + 1) / DISK_SEGMENTS;
			Vec3 p0 = f.at(Math.cos(a0) * r, Math.sin(a0) * r, lift);
			Vec3 p1 = f.at(Math.cos(a1) * r, Math.sin(a1) * r, lift);
			canvas.quad(middle, p0, p1, p1, argbCenter, argbEdge, argbEdge, argbEdge);
		}
	}

	/**
	 * 아몬드 안에만 보이는 원 (눈동자). 원의 점을 눈꺼풀 높이로 잘라서, 눈이 덜 떠졌으면 눈동자도 그만큼 가려진다.
	 * 완전히 감겼으면 그리지 않는다.
	 */
	public static void clippedDisk(FxCanvas canvas, Frame f, double lift, double cx, double cy, double r,
			double halfW, double halfH, double open, int argb) {
		if (open <= 0.01) {
			return;
		}
		double midX = Math.max(-halfW, Math.min(halfW, cx));
		double midLimit = lidHeight(midX, halfW, halfH, open);
		Vec3 middle = f.at(midX, Math.max(-midLimit, Math.min(midLimit, cy)), lift);
		Vec3 prev = null;
		for (int i = 0; i <= DISK_SEGMENTS; i++) {
			double a = Math.PI * 2.0 * i / DISK_SEGMENTS;
			double x = Math.max(-halfW, Math.min(halfW, cx + Math.cos(a) * r));
			double limit = lidHeight(x, halfW, halfH, open);
			double y = Math.max(-limit, Math.min(limit, cy + Math.sin(a) * r));
			Vec3 p = f.at(x, y, lift);
			if (prev != null) {
				canvas.quad(middle, prev, p, p, argb);
			}
			prev = p;
		}
	}

	/**
	 * 감긴 눈꺼풀 선: 아래로 살짝 처진 곡선 (‿ 모양) + 짧은 속눈썹. 너비 2·halfW, 처지는 깊이 sag, 선 두께 thickness.
	 */
	public static void closedLid(FxCanvas canvas, Frame f, double lift, double halfW, double sag, double thickness,
			int lashes, double lashLength, int argb) {
		double half = thickness * 0.5;
		Vec3 prevA = null;
		Vec3 prevB = null;
		for (int i = 0; i <= ARC_SEGMENTS; i++) {
			double t = (double) i / ARC_SEGMENTS;
			double x = (t * 2.0 - 1.0) * halfW;
			double y = -sag * Math.sin(Math.PI * t);
			Vec3 a = f.at(x, y + half, lift);
			Vec3 b = f.at(x, y - half, lift);
			if (prevA != null) {
				canvas.quad(prevB, b, a, prevA, argb);
			}
			prevA = a;
			prevB = b;
		}
		for (int i = 1; i <= lashes; i++) {
			double t = (double) i / (lashes + 1);
			double x = (t * 2.0 - 1.0) * halfW;
			double y = -sag * Math.sin(Math.PI * t);
			// 속눈썹은 곡선 아래쪽으로, 가운데에서 바깥으로 벌어지게
			double dx = (t - 0.5) * lashLength;
			Vec3 root0 = f.at(x - half, y, lift);
			Vec3 root1 = f.at(x + half, y, lift);
			Vec3 tip = f.at(x + dx, y - lashLength, lift);
			canvas.quad(root0, root1, tip, tip, argb);
		}
	}
}
