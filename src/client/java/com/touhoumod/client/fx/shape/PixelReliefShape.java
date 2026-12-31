package com.touhoumod.client.fx.shape;

import com.mojang.blaze3d.platform.NativeImage;
import com.touhoumod.client.render.FxCanvas;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 픽셀 그림을 앞뒤로 두께가 있는 입체로 만든 것 (호시노 "방어태세 강화"의 가운데 접이식 방패). 어두운 테두리와 이음매는 얇고 밝은 판은
 * 두꺼워서 판이 앞뒤로 튀어나와 보인다. {@link com.touhoumod.client.render.FxLayer#SOLID_LATE}로 그릴 것.
 *
 * <p>그림에서 푸른빛 픽셀이 있는 가운데 세로 구간만 쓴다. 양옆의 분홍 판은 크기 기준으로만 쓰고 그리지 않는다.
 */
public final class PixelReliefShape {
	/** 어두운 테두리, 그 밖의 판이 가운데 면에서 앞(뒤)으로 나온 두께 (블록). */
	private static final double FRAME_DEPTH = 0.14;
	private static final double PLATE_DEPTH = 0.32;
	/** 이보다 어두운 색(0~255)은 테두리로 본다. */
	private static final int FRAME_BRIGHTNESS = 0x24;
	/** 윗면, 옆면, 아랫면 밝기. */
	private static final float TOP_LIGHT = 1.35f;
	private static final float SIDE_LIGHT = 0.7f;
	private static final float BOTTOM_LIGHT = 0.45f;

	/** 네모 하나. x는 -0.5~0.5 (전체 가로 비율), y는 0부터 (판 세로 비율), z는 앞으로 나온 거리 (블록). normal은 (x, y, z) 방향. */
	private record Face(double[][] corners, int nx, int ny, int nz, int rgb) {
	}

	/** 가운데 방패가 양옆 판보다 튀어나온 바깥 윤곽의 한 변 (x0, y0) → (x1, y1). (nx, ny) = 바깥쪽. */
	public record Edge(double x0, double y0, double x1, double y1, int nx, int ny) {
	}

	private final List<Face> faces = new ArrayList<>();
	private final List<Edge> outline = new ArrayList<>();
	private double half;

	/** 가운데 방패의 반폭 (전체 가로 비율). */
	public double half() {
		return half;
	}

	public List<Edge> outline() {
		return outline;
	}

	public static PixelReliefShape of(NativeImage image) {
		PixelReliefShape shape = new PixelReliefShape();
		int w = image.getWidth();
		int h = image.getHeight();
		int left = w;
		int end = 0;
		int from = w;
		int to = 0;
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int c = image.getPixel(x, y);
				if (c >>> 24 != 0) {
					left = Math.min(left, x);
					end = Math.max(end, x + 1);
					if ((c & 0xFF) > (c >> 16 & 0xFF)) { // 푸른빛 = 금속
						from = Math.min(from, x);
						to = Math.max(to, x + 1);
					}
				}
			}
		}
		// 양옆 판의 위아래 끝이 방패 높이
		int top = h;
		int bottom = 0;
		for (int y = 0; y < h; y++) {
			for (int x = left; x < end; x++) {
				if ((x < from || x >= to) && image.getPixel(x, y) >>> 24 != 0) {
					top = Math.min(top, y);
					bottom = Math.max(bottom, y + 1);
				}
			}
		}
		if (to <= from || bottom <= top) {
			return shape;
		}
		double sx = 1.0 / (end - left);
		double sy = 1.0 / (bottom - top);
		shape.half = Math.max(0.5 - (from - left) * sx, (to - left) * sx - 0.5);
		double[][] depth = new double[h + 2][w + 2]; // 둘레에 한 칸 여유
		for (int y = 0; y < bottom; y++) { // 판 아래로 튀어나온 줄은 땅속이라 뺀다
			for (int x = from; x < to; x++) {
				int c = image.getPixel(x, y);
				if (c >>> 24 != 0) {
					int bright = Math.max(c >> 16 & 0xFF, Math.max(c >> 8 & 0xFF, c & 0xFF));
					depth[y + 1][x + 1] = bright < FRAME_BRIGHTNESS ? FRAME_DEPTH : PLATE_DEPTH;
				}
			}
		}
		for (int y = 0; y < bottom; y++) {
			for (int x = from; x < to; x++) {
				double d = depth[y + 1][x + 1];
				if (d <= 0.0) {
					continue;
				}
				int rgb = image.getPixel(x, y) & 0xFFFFFF;
				double x0 = (x - left) * sx - 0.5;
				double x1 = x0 + sx;
				double y0 = (bottom - y - 1) * sy;
				double y1 = y0 + sy;
				shape.faces.add(new Face(new double[][] {{x0, y0, d}, {x1, y0, d}, {x1, y1, d}, {x0, y1, d}}, 0, 0, 1, rgb));
				shape.faces.add(new Face(new double[][] {{x0, y0, -d}, {x1, y0, -d}, {x1, y1, -d}, {x0, y1, -d}}, 0, 0, -1, rgb));
				shape.walls(x0, y0, x0, y1, d, depth[y + 1][x], -1, 0, shade(rgb, SIDE_LIGHT));
				shape.walls(x1, y0, x1, y1, d, depth[y + 1][x + 2], 1, 0, shade(rgb, SIDE_LIGHT));
				shape.walls(x0, y1, x1, y1, d, depth[y][x + 1], 0, 1, shade(rgb, TOP_LIGHT));
				shape.walls(x0, y0, x1, y0, d, depth[y + 2][x + 1], 0, -1, shade(rgb, BOTTOM_LIGHT));
				if (y == 0 || image.getPixel(x, y - 1) >>> 24 == 0) {
					shape.outline.add(new Edge(x0, y1, x1, y1, 0, 1));
				}
				if (x == 0 || image.getPixel(x - 1, y) >>> 24 == 0) {
					shape.outline.add(new Edge(x0, y0, x0, y1, -1, 0));
				}
				if (x == w - 1 || image.getPixel(x + 1, y) >>> 24 == 0) {
					shape.outline.add(new Edge(x1, y0, x1, y1, 1, 0));
				}
			}
		}
		return shape;
	}

	/** 옆 칸보다 두꺼운 만큼의 옆면 (앞쪽과 뒤쪽). */
	private void walls(double x0, double y0, double x1, double y1, double d, double next, int nx, int ny, int rgb) {
		if (d <= next) {
			return;
		}
		for (int side = -1; side <= 1; side += 2) {
			faces.add(new Face(new double[][] {{x0, y0, side * next}, {x1, y1, side * next}, {x1, y1, side * d},
					{x0, y0, side * d}}, nx, ny, 0, rgb));
		}
	}

	private static int shade(int rgb, float light) {
		int r = Math.min(255, Math.round((rgb >> 16 & 0xFF) * light));
		int g = Math.min(255, Math.round((rgb >> 8 & 0xFF) * light));
		int b = Math.min(255, Math.round((rgb & 0xFF) * light));
		return ARGB.color(0, r, g, b);
	}

	/**
	 * @param bottom 아래쪽 변의 가운데 (카메라 기준 좌표)
	 * @param right  오른쪽 (단위 벡터), forward 앞쪽 (단위 벡터)
	 * @param width  그림 전체의 가로 (블록), height 판의 세로 (블록)
	 */
	public void draw(FxCanvas canvas, Vec3 bottom, Vec3 right, Vec3 forward, double width, double height, float alpha) {
		record Quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int argb, double distance) {
		}
		List<Quad> quads = new ArrayList<>();
		for (Face f : faces) {
			Vec3[] p = new Vec3[4];
			for (int i = 0; i < 4; i++) {
				double[] c = f.corners[i];
				p[i] = bottom.add(right.scale(c[0] * width)).add(forward.scale(c[2])).add(0.0, c[1] * height, 0.0);
			}
			Vec3 center = p[0].add(p[2]).scale(0.5);
			Vec3 normal = right.scale(f.nx).add(forward.scale(f.nz)).add(0.0, f.ny, 0.0);
			if (normal.dot(center) < 0.0) { // 카메라를 향한 면만
				quads.add(new Quad(p[0], p[1], p[2], p[3], FxCanvas.argb(f.rgb, alpha), center.lengthSqr()));
			}
		}
		// 가까운 면부터: 반투명일 때 뒤쪽 면이 겹쳐 비치지 않는다
		quads.sort(Comparator.comparingDouble(Quad::distance));
		for (Quad q : quads) {
			canvas.quad(q.a, q.b, q.c, q.d, q.argb);
		}
	}
}
