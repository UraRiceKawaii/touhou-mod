package com.touhoumod.client.fx;

import com.touhoumod.client.fx.shape.ImpactShape;
import com.touhoumod.client.fx.shape.RiftBeamShape;
import com.touhoumod.client.fx.shape.RiftShape;
import com.touhoumod.client.fx.shape.SlashMarkShape;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.network.RiftBeamPayload;
import com.touhoumod.skill.tenshi.RiftBeam;
import com.touhoumod.util.Ticks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * 텐시 "전 인류의 비상천": 검을 휘두르면 검기가 솟아 허공을 가르고, 균열이 벌어지며 빛이 모인 뒤, 균열에서 빔이 뿜어져 나온다.
 * 막히는 곳은 서버 판정과 같은 계산({@link RiftBeam})으로 구한다: 블록과 기둥은 발사하는 순간, 방패는 움직이는 대로.
 */
final class RiftBeamEffect extends ClientEffect {
	private static final int SLASH_TICK = 5;
	private static final double SLASH_TICKS = 3.0;
	private static final double OPEN_TICKS = 9.0;
	/** 빔이 사거리 끝까지 뻗는 시간, 마지막에 가늘어지는 시간, 균열이 닫히는 시간 (틱). */
	private static final double EXTEND_TICKS = 5.0;
	private static final double SHRINK_TICKS = 5.0;
	private static final int CLOSE_TICKS = 5;
	private static final double MAX_SINK = 0.9;
	/** 시전자가 1인칭으로 볼 때(컷신을 껐을 때)의 불투명도. */
	private static final float CASTER_ALPHA = 0.35f;

	private final RiftBeam beam;
	private final int casterId;
	private final int windupTicks;
	private final int visibleTicks;
	/** 칸마다 블록에 막히는 거리 (발사하는 순간 한 번 구한다). */
	private double[][] blockReach;

	RiftBeamEffect(RiftBeamPayload payload, boolean viewedByCaster) {
		super(payload.castId(), viewedByCaster);
		this.beam = payload.beam();
		this.casterId = payload.casterId();
		this.windupTicks = payload.windupTicks();
		this.visibleTicks = payload.visibleTicks();
	}

	@Override
	public int durationTicks() {
		return windupTicks + visibleTicks + CLOSE_TICKS;
	}

	@Override
	public void render(FxFrame frame, double age) {
		drawSlash(frame, age);
		drawRift(frame, age);
		double fired = age - windupTicks;
		if (fired < 0.0 || fired >= visibleTicks) {
			return;
		}
		followShields(frame.partialTick());
		double thickness = Math.min(1.0, (visibleTicks - fired) / SHRINK_TICKS);
		double front = beam.length() * Math.min(1.0, (fired + 0.5) / EXTEND_TICKS);
		RiftBeamShape shape = new RiftBeamShape(beam, frame.camera(), reach(front), thickness, fired / Ticks.PER_SECOND);
		float alpha = viewedByCaster() ? CASTER_ALPHA : 1f;
		frame.draw(FxLayer.SOLID, canvas -> shape.body(canvas, alpha));
		frame.draw(FxLayer.GLOW, canvas -> shape.glow(canvas, alpha));
	}

	/** 칸마다 빔이 끝나는 거리: 지금 뻗은 곳, 블록과 기둥, 방패 중 가장 가까운 곳. */
	private double[][] reach(double front) {
		int across = RiftBeamShape.ACROSS;
		int down = RiftBeamShape.DOWN;
		if (blockReach == null) {
			ClientLevel level = Minecraft.getInstance().level;
			blockReach = new double[across][down];
			for (int i = 0; i < across; i++) {
				for (int j = 0; j < down; j++) {
					double u = RiftBeamShape.middle(i, across);
					double v = RiftBeamShape.middle(j, down);
					blockReach[i][j] = sink(level, u, v, beam.blockReach(level, level.getEntity(casterId), u, v));
				}
			}
		}
		double[][] reach = new double[across][down];
		for (int i = 0; i < across; i++) {
			for (int j = 0; j < down; j++) {
				double r = Math.min(front, blockReach[i][j]);
				reach[i][j] = cuts().isEmpty() ? r
						: Math.min(r, beam.shieldReach(cuts(), RiftBeamShape.middle(i, across), RiftBeamShape.middle(j, down)));
			}
		}
		return reach;
	}

	/** 꽉 찬 블록에 막힌 칸은 블록 속까지 조금 더 그린다: 비스듬한 바닥에서 칸마다 끝나는 단이 계단처럼 드러나지 않는다. */
	private double sink(ClientLevel level, double u, double v, double reach) {
		if (reach >= beam.length()) {
			return reach;
		}
		double deeper = reach + Math.min(MAX_SINK, beam.heightAt(reach) / RiftBeamShape.DOWN * 3.0);
		BlockPos inside = BlockPos.containing(beam.point(u, v, deeper));
		return level.getBlockState(inside).isCollisionShapeFullBlock(level, inside) ? deeper : reach;
	}

	/** 몸 앞에서 균열 자리로 솟아오르는 검기. */
	private void drawSlash(FxFrame frame, double age) {
		double k = (age - SLASH_TICK) / SLASH_TICKS;
		if (k < 0.0 || k >= 1.0) {
			return;
		}
		Vec3 from = beam.center().add(0.0, -4.6, 0.0).add(beam.forward().scale(0.9));
		Vec3 at = from.lerp(beam.center(), k).subtract(frame.camera());
		frame.draw(FxLayer.GLOW, canvas -> SlashMarkShape.draw(canvas, at, beam.right(), beam.up(), 1.5 + 2.0 * k,
				0.16, 0xFFF3C0, 0xFF6A20, 1f));
	}

	private void drawRift(FxFrame frame, double age) {
		double since = age - SLASH_TICK - SLASH_TICKS + 1.0;
		if (since <= 0.0) {
			return;
		}
		double closing = Math.clamp((durationTicks() - age) / CLOSE_TICKS, 0.0, 1.0);
		double tall = Math.min(1.0, since / 2.0) * (0.4 + 0.6 * closing);
		double open = Math.clamp((since - 1.5) / OPEN_TICKS, 0.0, 1.0);
		double wide = Math.max(0.08, 1.0 - Math.pow(1.0 - open, 2.0)) * closing;
		float pulse = (float) (0.85 + 0.15 * Math.sin(age * 0.9));
		frame.draw(FxLayer.SOLID, canvas -> RiftShape.body(canvas, beam, frame.camera(), tall, wide));
		frame.draw(FxLayer.GLOW, canvas -> {
			RiftShape.glow(canvas, beam, frame.camera(), tall, wide, pulse * (float) closing);
			if (age < windupTicks) { // 발사 직전까지 균열로 빛이 빨려 든다
				ImpactShape.gather(canvas, beam.center().add(beam.axis().scale(0.2)).subtract(frame.camera()), 3.2, 40,
						castId() % 1000, age / Ticks.PER_SECOND, 0xFFE27A, 0xFF7A22, (float) open);
			}
		});
	}
}
