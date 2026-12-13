package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.skill.fx.FxShapes;
import net.minecraft.world.phys.Vec3;

/**
 * 빛나는 구체를 그린다 ({@link com.touhoumod.client.render.FxLayer#GLOW}로 그릴 것).
 * 항상 카메라를 향하는 둥근 판으로, 가운데는 꽉 찬 색이고 바깥 테두리는 바깥으로 갈수록 부드럽게 투명해진다.
 * 어느 방향에서 봐도 동그란 빛 덩어리로 보인다.
 */
public final class GlowOrbShape {
	private static final int SEGMENTS = 40;

	private GlowOrbShape() {
	}

	/**
	 * @param center     구체 중심 (카메라 기준 좌표)
	 * @param coreRadius 가운데(꽉 찬 부분) 반경
	 * @param haloRadius 테두리 빛 바깥 반경 (coreRadius보다 커야 보인다)
	 * @param coreColor  가운데 색 (0xRRGGBB)
	 * @param haloColor  테두리 빛 색 (0xRRGGBB)
	 * @param alpha      불투명도 (0~1)
	 */
	public static void draw(FxCanvas canvas, Vec3 center, double coreRadius, double haloRadius, int coreColor,
			int haloColor, float alpha) {
		double distance = center.length();
		if (coreRadius <= 0.0 || alpha <= 0f || distance < 1.0E-4) {
			return;
		}
		// 카메라(원점)를 바라보게 세운 판
		Vec3[] basis = FxShapes.perpendicularBasis(center.scale(1.0 / distance));
		Vec3 right = basis[0];
		Vec3 up = basis[1];
		int core = FxCanvas.argb(coreColor, alpha);
		int haloInner = FxCanvas.argb(haloColor, alpha);
		int haloOuter = FxCanvas.argb(haloColor, 0f);
		for (int k = 0; k < SEGMENTS; k++) {
			double a0 = Math.PI * 2.0 * k / SEGMENTS;
			double a1 = Math.PI * 2.0 * (k + 1) / SEGMENTS;
			Vec3 d0 = right.scale(Math.cos(a0)).add(up.scale(Math.sin(a0)));
			Vec3 d1 = right.scale(Math.cos(a1)).add(up.scale(Math.sin(a1)));
			Vec3 c0 = center.add(d0.scale(coreRadius));
			Vec3 c1 = center.add(d1.scale(coreRadius));
			canvas.quad(center, c0, c1, center, core);
			if (haloRadius > coreRadius) {
				canvas.quad(c0, center.add(d0.scale(haloRadius)), center.add(d1.scale(haloRadius)), c1,
						haloInner, haloOuter, haloOuter, haloInner);
			}
		}
	}
}
