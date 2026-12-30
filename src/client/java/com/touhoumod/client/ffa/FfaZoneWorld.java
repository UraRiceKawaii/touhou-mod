package com.touhoumod.client.ffa;

import com.touhoumod.client.fx.shape.LightBeamShape;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.ffa.FfaConfig;
import com.touhoumod.network.FfaStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 개인전 거점 월드 표시 (게임 중): 바닥 지형을 따라 빛나는 원과 하늘로 솟는 빛기둥. 색은 상태 (빈 곳 회색,
 * 혼자 노랑, 여럿 빨강). 혼자 있으면 안쪽 원에 다음 점수까지의 진행이 호로 차오른다.
 */
public final class FfaZoneWorld {
	private static final int SEGMENTS = 72;
	/** 지형 높이를 다시 재는 간격 (틱). */
	private static final int HEIGHT_REFRESH_TICKS = 40;
	/** 지형을 찾는 범위: 거점 바닥에서 위아래 (블록). */
	private static final int HEIGHT_SEARCH = 4;
	private static final double RING_WIDTH = 0.35;
	private static final double GLOW_WIDTH = 1.6;
	private static final double PROGRESS_INSET = 1.2;
	private static final double PILLAR_HEIGHT = 48.0;

	private record Heights(long tick, double[] outer, double[] inner) {
	}

	private static final Map<BlockPos, Heights> HEIGHTS = new HashMap<>();

	private FfaZoneWorld() {
	}

	public static void register() {
		FxRender.register(FfaZoneWorld::render);
	}

	private static void render(FxFrame frame) {
		List<FfaStatePayload.Zone> zones = FfaZoneClient.zones();
		ClientLevel level = Minecraft.getInstance().level;
		if (zones.isEmpty() || level == null) {
			HEIGHTS.clear();
			return;
		}
		Vec3 cam = frame.camera();
		long now = level.getGameTime();
		float pulse = 0.85f + 0.15f * (float) Math.sin((now + frame.partialTick()) / 6.0);
		frame.draw(FxLayer.GLOW, canvas -> {
			for (FfaStatePayload.Zone zone : zones) {
				Heights h = heights(level, zone.pos(), now);
				int rgb = FfaZoneClient.rgb(zone.state());
				drawRing(canvas, zone.pos(), h, rgb, pulse, cam);
				if (zone.state() == FfaStatePayload.ALONE && zone.progress() > 0f) {
					drawProgress(canvas, zone.pos(), h, zone.progress(), cam);
				}
				Vec3 base = new Vec3(zone.pos().getX() + 0.5, zone.pos().getY(), zone.pos().getZ() + 0.5).subtract(cam);
				double distance = base.length();
				double core = Math.max(0.35, distance * 0.006);
				LightBeamShape.draw(canvas, base, PILLAR_HEIGHT, core, core * 3.0,
						FxCanvas.argb(0xFFFFFF, 0.55f * pulse), FxCanvas.argb(rgb, 0.35f * pulse));
			}
		});
	}

	private static double radius() {
		return FfaConfig.ZONE_RADIUS + 0.5;
	}

	private static Vec3 point(BlockPos zone, double r, int i, double y, Vec3 cam) {
		double a = Math.PI * 2 * i / SEGMENTS;
		return new Vec3(zone.getX() + 0.5 + Math.cos(a) * r, y, zone.getZ() + 0.5 + Math.sin(a) * r).subtract(cam);
	}

	private static void drawRing(FxCanvas canvas, BlockPos zone, Heights h, int rgb, float pulse, Vec3 cam) {
		double r = radius();
		int bright = FxCanvas.argb(rgb, 0.85f * pulse);
		int glow = FxCanvas.argb(rgb, 0.35f * pulse);
		int clear = FxCanvas.argb(rgb, 0f);
		for (int i = 0; i < SEGMENTS; i++) {
			int j = (i + 1) % SEGMENTS;
			double y0 = h.outer()[i] + 0.04;
			double y1 = h.outer()[j] + 0.04;
			// 밝은 테두리
			canvas.quad(point(zone, r - RING_WIDTH, i, y0, cam), point(zone, r, i, y0, cam),
					point(zone, r, j, y1, cam), point(zone, r - RING_WIDTH, j, y1, cam), bright);
			// 안쪽으로 번지는 빛
			double yi0 = h.inner()[i] + 0.04;
			double yi1 = h.inner()[j] + 0.04;
			canvas.quad(point(zone, r - RING_WIDTH, i, y0, cam), point(zone, r - RING_WIDTH, j, y1, cam),
					point(zone, r - RING_WIDTH - GLOW_WIDTH, j, yi1, cam),
					point(zone, r - RING_WIDTH - GLOW_WIDTH, i, yi0, cam), glow, glow, clear, clear);
			// 바닥에서 위로 살짝 솟는 빛의 벽
			canvas.quad(point(zone, r, i, y0, cam), point(zone, r, j, y1, cam), point(zone, r, j, y1 + 0.9, cam),
					point(zone, r, i, y0 + 0.9, cam), glow, glow, clear, clear);
		}
	}

	private static void drawProgress(FxCanvas canvas, BlockPos zone, Heights h, float progress, Vec3 cam) {
		double r = radius() - PROGRESS_INSET;
		int end = Math.max(1, Math.round(SEGMENTS * Math.min(1f, progress)));
		int color = FxCanvas.argb(0xFFFFFF, 0.8f);
		for (int k = 0; k < end; k++) {
			// 12시 방향(북쪽)에서 시계 방향으로
			int i = Math.floorMod(SEGMENTS * 3 / 4 + k, SEGMENTS);
			int j = (i + 1) % SEGMENTS;
			double y0 = h.inner()[i] + 0.06;
			double y1 = h.inner()[j] + 0.06;
			canvas.quad(point(zone, r - 0.22, i, y0, cam), point(zone, r, i, y0, cam), point(zone, r, j, y1, cam),
					point(zone, r - 0.22, j, y1, cam), color);
		}
	}

	// ===================== 지형 높이 =====================

	private static Heights heights(ClientLevel level, BlockPos zone, long now) {
		Heights h = HEIGHTS.get(zone);
		if (h != null && now - h.tick() < HEIGHT_REFRESH_TICKS) {
			return h;
		}
		double[] outer = new double[SEGMENTS];
		double[] inner = new double[SEGMENTS];
		double r = radius();
		for (int i = 0; i < SEGMENTS; i++) {
			double a = Math.PI * 2 * i / SEGMENTS;
			outer[i] = surface(level, zone, zone.getX() + 0.5 + Math.cos(a) * (r - 0.2),
					zone.getZ() + 0.5 + Math.sin(a) * (r - 0.2));
			inner[i] = surface(level, zone, zone.getX() + 0.5 + Math.cos(a) * (r - 1.5),
					zone.getZ() + 0.5 + Math.sin(a) * (r - 1.5));
		}
		h = new Heights(now, outer, inner);
		HEIGHTS.put(zone, h);
		return h;
	}

	/** (x, z)에서 거점 높이에 가장 가까운 바닥 윗면 높이. 없으면 거점 높이. */
	private static double surface(ClientLevel level, BlockPos zone, double x, double z) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		double best = zone.getY();
		int bestDy = Integer.MAX_VALUE;
		for (int dy = -HEIGHT_SEARCH; dy <= HEIGHT_SEARCH; dy++) {
			pos.set(Math.floor(x), zone.getY() - 1 + dy, Math.floor(z));
			BlockState state = level.getBlockState(pos);
			VoxelShape shape = state.getCollisionShape(level, pos);
			if (shape.isEmpty()) {
				continue;
			}
			double top = pos.getY() + shape.max(Direction.Axis.Y);
			BlockPos above = pos.above();
			if (!level.getBlockState(above).getCollisionShape(level, above).isEmpty() && top >= pos.getY() + 1.0) {
				continue; // 위가 막힘: 바닥 윗면이 아님
			}
			if (Math.abs(dy) < bestDy) {
				bestDy = Math.abs(dy);
				best = top;
			}
		}
		return best;
	}
}
