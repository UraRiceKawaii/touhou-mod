package com.touhoumod.client.fx;

import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.network.FocusMarkPayload;
import com.touhoumod.skill.fx.FocusVisual;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 바닥의 카메라 초점 표시 ({@link FocusVisual}): 사각형 네 모서리의 꺾쇠 4개가 크게 나타나 판정 순간 판정 크기로
 * 좁혀 들어오고, 그 순간 밝게 번쩍인 뒤 옅어지며 사라진다.
 */
final class FocusMarkEffect extends ClientEffect {
	/** 바닥에서 살짝 띄우는 높이 (블록, 바닥과 겹쳐 깜빡이지 않게). */
	private static final double LIFT = 0.03;

	private final FocusVisual visual;
	private final Vec3 center;
	private final int delayTicks;

	FocusMarkEffect(FocusMarkPayload payload, FocusVisual visual, boolean viewedByCaster) {
		super(payload.castId(), viewedByCaster);
		this.visual = visual;
		this.center = payload.center();
		this.delayTicks = Math.max(1, payload.delayTicks());
	}

	@Override
	public int durationTicks() {
		return delayTicks + visual.fadeTicks();
	}

	@Override
	public void render(FxFrame frame, double age) {
		double scale;
		float alpha;
		if (age < delayTicks) {
			double t = age / delayTicks;
			double eased = 1.0 - (1.0 - t) * (1.0 - t);
			scale = Mth.lerp(eased, visual.startScale(), 1.0);
			alpha = (float) (0.55 + 0.35 * t);
		} else {
			double t = Math.min(1.0, (age - delayTicks) / Math.max(1, visual.fadeTicks()));
			scale = 1.0;
			alpha = (float) (1.0 - t);
		}
		if (viewedByCaster()) {
			alpha *= visual.casterAlpha();
		}
		float a = alpha;
		Vec3 c = center.add(0.0, LIFT, 0.0).subtract(frame.camera());
		double half = visual.size() * scale / 2.0;
		double arm = visual.size() * scale * visual.armLength();
		double th = visual.thickness();
		int color = FxCanvas.argb(visual.color(), a);
		int glow = FxCanvas.argb(visual.color(), a * 0.35f);
		frame.draw(FxLayer.GLOW, canvas -> {
			for (int sx = -1; sx <= 1; sx += 2) {
				for (int sz = -1; sz <= 1; sz += 2) {
					bracket(canvas, c, sx, sz, half, arm, th * 2.2, glow); // 옅은 빛 번짐
					bracket(canvas, c, sx, sz, half, arm, th, color);
				}
			}
		});
	}

	/** 모서리 (sx, sz) 쪽의 ㄱ자 꺾쇠: 모서리에서 두 변을 따라 안쪽으로 arm만큼. */
	private static void bracket(FxCanvas canvas, Vec3 c, int sx, int sz, double half, double arm, double th, int argb) {
		double cx = c.x + sx * half;
		double cz = c.z + sz * half;
		// x 방향 팔 (모서리 → 안쪽)
		quad(canvas, c.y, cx, cz, cx - sx * arm, cz - sz * th, argb);
		// z 방향 팔
		quad(canvas, c.y, cx, cz, cx - sx * th, cz - sz * arm, argb);
	}

	/** 바닥에 눕힌 축 정렬 사각형 (x0,z0)~(x1,z1). */
	private static void quad(FxCanvas canvas, double y, double x0, double z0, double x1, double z1, int argb) {
		canvas.quad(new Vec3(x0, y, z0), new Vec3(x1, y, z0), new Vec3(x1, y, z1), new Vec3(x0, y, z1), argb);
	}
}
