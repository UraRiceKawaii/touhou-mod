package com.touhoumod.client.fx;

import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.network.ShieldWallPayload;
import com.touhoumod.skill.shield.ShieldPlane;
import com.touhoumod.team.Relations;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 투사체를 막는 방패 (호시노 "방어태세 강화"): 푸르게 빛나는 반투명 벽. 아래에서 위로 빠르게 펼쳐지고, 끝나기 직전에 깜빡인다.
 * 상대가 쏜 총알 궤적은 이 방패에서 멈춘다 ({@link #stopDistance}).
 */
final class ShieldWallEffect extends ClientEffect {
	private static final int FILL_RGB = 0x5FB4FF;
	private static final int LINE_RGB = 0xCDEBFF;
	private static final float FILL_ALPHA = 0.26f;
	private static final float LINE_ALPHA = 0.85f;
	/** 시전자 화면의 불투명도 배율 (바로 앞에 있어 시야를 가리지 않게). */
	private static final float CASTER_ALPHA = 0.45f;
	private static final int RISE_TICKS = 4;
	private static final int WARN_TICKS = 30;
	private static final double EDGE = 0.07;
	private static final double LINE = 0.02;
	/** 격자 한 칸 (블록). */
	private static final double GRID = 1.0;

	private final int ownerId;
	private final ShieldPlane plane;
	private final int ticks;

	ShieldWallEffect(ShieldWallPayload payload, boolean viewedByCaster) {
		super(payload.castId(), viewedByCaster);
		this.ownerId = payload.ownerId();
		this.plane = payload.plane();
		this.ticks = payload.ticks();
	}

	/** shooter가 쏜 총알이 방패에 막히는 거리 (안 막히면 distance 그대로). 서버와 같은 규칙: 아군과 본인의 총알은 통과. */
	static double stopDistance(ClientLevel level, Entity shooter, Vec3 origin, Vec3 direction, double distance,
			double half) {
		double best = distance;
		for (ShieldWallEffect shield : ClientFx.active(ShieldWallEffect.class)) {
			Entity owner = level.getEntity(shield.ownerId);
			if (shooter != null && (shooter.getId() == shield.ownerId
					|| owner != null && Relations.isAlly(shooter, owner))) {
				continue;
			}
			double t = shield.plane.cross(origin, origin.add(direction.scale(distance)), half);
			if (t >= 0.0) {
				best = Math.min(best, t * distance);
			}
		}
		return best;
	}

	@Override
	public int durationTicks() {
		return ticks;
	}

	@Override
	public void render(FxFrame frame, double age) {
		double rise = Math.min(1.0, age / RISE_TICKS);
		double height = plane.height() * (1.0 - (1.0 - rise) * (1.0 - rise));
		double left = ticks - age;
		float alpha = viewedByCaster() ? CASTER_ALPHA : 1f;
		if (left < WARN_TICKS) {
			alpha *= (float) (0.65 + 0.35 * Math.cos(age * 0.8));
		}
		float a = alpha;
		Vec3 bottom = plane.bottom().subtract(frame.camera());
		Vec3 right = plane.right();
		double half = plane.width() / 2.0;
		frame.draw(FxLayer.GLOW, canvas -> {
			int low = FxCanvas.argb(FILL_RGB, FILL_ALPHA * a);
			int high = FxCanvas.argb(FILL_RGB, FILL_ALPHA * 0.6f * a);
			canvas.quad(at(bottom, right, -half, 0.0), at(bottom, right, half, 0.0), at(bottom, right, half, height),
					at(bottom, right, -half, height), low, low, high, high);
			int grid = FxCanvas.argb(LINE_RGB, 0.3f * a);
			for (double x = -half + GRID; x < half - 0.01; x += GRID) {
				rect(canvas, bottom, right, x - LINE, x + LINE, 0.0, height, grid);
			}
			for (double y = GRID; y < height - 0.01; y += GRID) {
				rect(canvas, bottom, right, -half, half, y - LINE, y + LINE, grid);
			}
			int edge = FxCanvas.argb(LINE_RGB, LINE_ALPHA * a);
			rect(canvas, bottom, right, -half, -half + EDGE, 0.0, height, edge);
			rect(canvas, bottom, right, half - EDGE, half, 0.0, height, edge);
			rect(canvas, bottom, right, -half, half, Math.max(0.0, height - EDGE), height, edge);
			rect(canvas, bottom, right, -half, half, 0.0, Math.min(height, EDGE), edge);
		});
	}

	private static void rect(FxCanvas canvas, Vec3 bottom, Vec3 right, double x0, double x1, double y0, double y1,
			int color) {
		canvas.quad(at(bottom, right, x0, y0), at(bottom, right, x1, y0), at(bottom, right, x1, y1),
				at(bottom, right, x0, y1), color);
	}

	private static Vec3 at(Vec3 bottom, Vec3 right, double x, double y) {
		return bottom.add(right.scale(x)).add(0.0, y, 0.0);
	}
}
