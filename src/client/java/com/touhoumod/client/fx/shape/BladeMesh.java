package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.skill.fx.BladeShape;
import com.touhoumod.skill.fx.BladeVisual;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 빛나는 초승달 칼날을 그린다 ({@link com.touhoumod.client.render.FxLayer#GLOW}로 그릴 것).
 *
 * <ul>
 *   <li>몸통: 칼날 모양({@link BladeShape})을 높이 방향으로 잘게 나누고, 높이마다 타원 단면(좌우 폭 x 두께)을 이어 붙인
 *       매끈한 관이다. 위로 갈수록 단면이 작아져 꼭대기는 뾰족하게 닫힌다. 같은 관을 단면 크기만 줄여 여러 겹(껍질)
 *       반투명하게 겹치므로, 시선이 지나가는 껍질이 많은 중심은 진하고 가장자리는 부드럽게 흐려진다.</li>
 *   <li>결: 몸통 표면에서 단면 바깥쪽으로 뻗는 가는 줄무늬. 줄무늬마다 항상 카메라를 향하게 세운 가는 삼각형이며,
 *       뿌리는 진하고 끝은 투명하다. 길이는 고정된 난수로 제각각이라 그릴 때마다 모양이 같다 (흔들리지 않음).</li>
 * </ul>
 * 결을 먼저, 몸통 껍질을 나중에 그려서 몸통이 결 위에 덮인다.
 */
public final class BladeMesh {
	/** 몸통 높이 방향 조각 수. */
	private static final int HEIGHT_STEPS = 28;
	/** 몸통 단면 둘레 조각 수. */
	private static final int AROUND = 20;

	private BladeMesh() {
	}

	/**
	 * @param origin   칼날 중심선 바닥 (카메라 기준 좌표)
	 * @param forward  진행 방향 (수평 단위 벡터). 볼록한 쪽이 이 방향을 향한다
	 * @param reveal   바닥에서부터 보이는 높이 비율 (0~1). 1이면 전체 (지금은 검기가 한 번에 나타나 항상 1)
	 * @param alphaMul 모든 불투명도에 곱하는 값 (시전자 화면 반투명 등)
	 */
	public static void draw(FxCanvas canvas, Vec3 origin, Vec3 forward, BladeVisual visual, double reveal,
			float alphaMul) {
		if (reveal <= 0.0 || alphaMul <= 0f) {
			return;
		}
		Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
		BladeShape shape = visual.shape();
		for (int i = 0; i < visual.fringes().size(); i++) {
			drawFringe(canvas, origin, right, forward, shape, visual.fringes().get(i), i, reveal, alphaMul);
		}
		for (BladeVisual.Shell shell : visual.shells()) {
			drawShell(canvas, origin, right, forward, shape, shell, reveal, alphaMul);
		}
	}

	private static void drawShell(FxCanvas canvas, Vec3 origin, Vec3 right, Vec3 forward, BladeShape shape,
			BladeVisual.Shell shell, double reveal, float alphaMul) {
		int color = FxCanvas.argb(shell.color(), shell.alpha() * alphaMul);
		Vec3[][] rings = new Vec3[HEIGHT_STEPS + 1][AROUND + 1];
		for (int i = 0; i <= HEIGHT_STEPS; i++) {
			double s = reveal * i / HEIGHT_STEPS;
			double[] arc = shape.arc(s);
			double halfWidth = shape.widthAt(s) / 2.0 * shell.scale();
			double halfThick = shape.thicknessAt(s) / 2.0 * shell.scale();
			for (int j = 0; j <= AROUND; j++) {
				double phi = Math.PI * 2.0 * j / AROUND;
				double u = Math.cos(phi) * halfWidth;
				double offset = Math.sin(phi) * halfThick; // 두께 방향 (+ 앞쪽)
				rings[i][j] = local(origin, right, forward, u, arc[0] + arc[2] * offset, arc[1] + arc[3] * offset);
			}
		}
		for (int i = 0; i < HEIGHT_STEPS; i++) {
			for (int j = 0; j < AROUND; j++) {
				canvas.quad(rings[i][j], rings[i][j + 1], rings[i + 1][j + 1], rings[i + 1][j], color);
			}
		}
		// 바닥면, 그리고 솟아오르는 중이면 잘린 윗면을 막는다.
		cap(canvas, rings[0], local(origin, right, forward, 0.0, 0.0, 0.0), color);
		if (reveal < 1.0) {
			double[] top = shape.arc(reveal);
			cap(canvas, rings[HEIGHT_STEPS], local(origin, right, forward, 0.0, top[0], top[1]), color);
		}
	}

	/**
	 * 결: 바깥 테두리(단면 크기 1) 위의 점마다 단면 바깥쪽으로 뻗는 가는 줄무늬를 그린다.
	 * 줄무늬는 카메라를 향하게 세운 삼각형 (뿌리 두 점 + 끝 한 점, 사각형의 두 꼭짓점을 끝에 겹쳐 그림).
	 */
	private static void drawFringe(FxCanvas canvas, Vec3 origin, Vec3 right, Vec3 forward, BladeShape shape,
			BladeVisual.Fringe fringe, int fringeIndex, double reveal, float alphaMul) {
		int rows = Math.max(1, fringe.heightRows());
		int perRing = Math.max(1, fringe.perRing());
		int root = FxCanvas.argb(fringe.color(), fringe.alpha() * alphaMul);
		int tip = FxCanvas.argb(fringe.color(), 0f);
		for (int i = 0; i < rows; i++) {
			// 줄마다 높이를 조금씩 흩뜨려 격자처럼 보이지 않게 (고정 난수)
			double s = reveal * (i + 0.5 + (hash(fringeIndex, i, -1) - 0.5) * 0.8) / rows;
			double halfWidth = shape.widthAt(s) / 2.0;
			double halfThick = shape.thicknessAt(s) / 2.0;
			if (halfWidth < 1.0E-3 || halfThick < 1.0E-3) {
				continue;
			}
			double[] arc = shape.arc(s);
			Vec3 normalDir = new Vec3(0.0, arc[2], 0.0).add(forward.scale(arc[3])); // 두께(앞쪽) 방향
			for (int j = 0; j < perRing; j++) {
				double phi = Math.PI * 2.0 * (j + hash(fringeIndex, i, j)) / perRing;
				double cos = Math.cos(phi);
				double sin = Math.sin(phi);
				double u = cos * halfWidth;
				double offset = sin * halfThick;
				Vec3 base = local(origin, right, forward, u, arc[0] + arc[2] * offset, arc[1] + arc[3] * offset);
				// 타원 바깥 방향 (단면 평면 안에서)
				double nu = cos / halfWidth;
				double nt = sin / halfThick;
				double nLen = Math.sqrt(nu * nu + nt * nt);
				Vec3 dir = right.scale(nu / nLen).add(normalDir.scale(nt / nLen));
				double localRadius = Math.sqrt(u * u + offset * offset);
				double length = fringe.length() * localRadius
						* (1.0 - fringe.randomness() * hash(fringeIndex + 17, i, j));
				if (length <= 1.0E-3) {
					continue;
				}
				Vec3 end = base.add(dir.scale(length));
				// 카메라를 향하게 세운 가는 삼각형
				Vec3 side = dir.cross(base);
				double sideLen = side.length();
				if (sideLen < 1.0E-6) {
					continue;
				}
				side = side.scale(fringe.width() / 2.0 / sideLen);
				canvas.quad(base.add(side), base.subtract(side), end, end, root, root, tip, tip);
			}
		}
	}

	/** (a, b, c)에 대해 항상 같은 0~1 값 (결 모양을 고정하는 난수). */
	private static double hash(int a, int b, int c) {
		long h = a * 0x9E3779B97F4A7C15L + b * 0xC2B2AE3D27D4EB4FL + c * 0x165667B19E3779F9L;
		h ^= h >>> 33;
		h *= 0xFF51AFD7ED558CCDL;
		h ^= h >>> 33;
		return (h >>> 11) * 0x1.0p-53;
	}

	private static void cap(FxCanvas canvas, Vec3[] ring, Vec3 center, int color) {
		for (int j = 0; j < AROUND; j++) {
			canvas.quad(center, ring[j], ring[j + 1], center, color);
		}
	}

	private static Vec3 local(Vec3 origin, Vec3 right, Vec3 forward, double r, double up, double ahead) {
		return origin.add(right.scale(r)).add(0.0, up, 0.0).add(forward.scale(ahead));
	}
}
