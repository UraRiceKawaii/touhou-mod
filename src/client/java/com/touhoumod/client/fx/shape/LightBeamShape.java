package com.touhoumod.client.fx.shape;

import com.touhoumod.client.render.FxCanvas;
import net.minecraft.world.phys.Vec3;

/**
 * 하늘로 뻗는 얇은 빛기둥 (신호기 빛줄기 느낌, {@link com.touhoumod.client.render.FxLayer#GLOW}로 그릴 것).
 * 세로축을 중심으로 항상 보는 사람 쪽을 향하는 띠다. 가운데는 밝고 진하며, 바깥 빛은 양옆으로 부드럽게 투명해진다.
 */
public final class LightBeamShape {
	private LightBeamShape() {
	}

	/**
	 * @param bottom    빛기둥 아래 끝 (카메라 기준 좌표)
	 * @param height    높이 (블록)
	 * @param coreWidth 가운데 굵기 (블록)
	 * @param glowWidth 바깥 빛까지 포함한 전체 굵기 (블록)
	 * @param coreArgb  가운데 색 (0xAARRGGBB)
	 * @param glowArgb  바깥 빛 안쪽 색 (0xAARRGGBB). 바깥 끝은 투명해진다
	 */
	public static void draw(FxCanvas canvas, Vec3 bottom, double height, double coreWidth, double glowWidth,
			int coreArgb, int glowArgb) {
		double hx = bottom.x;
		double hz = bottom.z;
		double len = Math.sqrt(hx * hx + hz * hz);
		// 카메라에서 본 수평 오른쪽 방향 (바로 위나 아래에서 보면 아무 방향)
		Vec3 right = len < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(-hz / len, 0.0, hx / len);
		Vec3 top = bottom.add(0.0, height, 0.0);
		double c = coreWidth / 2.0;
		double g = glowWidth / 2.0;
		int clear = glowArgb & 0x00FFFFFF;

		// 바깥 빛: 가운데 → 양옆으로 투명해짐
		Vec3 cl = right.scale(-c);
		Vec3 cr = right.scale(c);
		Vec3 gl = right.scale(-g);
		Vec3 gr = right.scale(g);
		canvas.quad(bottom.add(gl), bottom.add(cl), top.add(cl), top.add(gl), clear, glowArgb, glowArgb, clear);
		canvas.quad(bottom.add(cr), bottom.add(gr), top.add(gr), top.add(cr), glowArgb, clear, clear, glowArgb);
		canvas.quad(bottom.add(cl), bottom.add(cr), top.add(cr), top.add(cl), glowArgb);
		// 가운데
		canvas.quad(bottom.add(cl), bottom.add(cr), top.add(cr), top.add(cl), coreArgb);
	}
}
