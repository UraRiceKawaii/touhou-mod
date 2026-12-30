package com.touhoumod.client.ffa;

import com.touhoumod.client.fx.shape.LightBeamShape;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.ffa.FfaArenas;
import com.touhoumod.ffa.FfaConfig;
import com.touhoumod.ffa.FfaPoint;
import com.touhoumod.ffa.FfaWalls;
import com.touhoumod.item.FfaCheckItem;
import com.touhoumod.item.FfaPlaceItem;
import com.touhoumod.item.FfaSetupItem;
import com.touhoumod.network.FfaArenaPayload;
import com.touhoumod.team.Relations;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 개인전 월드 표시.
 * <ul>
 *   <li>관리자 (게임 중이 아닐 때): 범위 경계 (반투명 띠와 모서리 기둥), 거점 원과 부활 지점 표시.
 *       검토 중이면 모두, 아니면 개인전 관리자 아이템을 들고 있을 때 (확인 아이템이면 그 종류만).
 *       번호는 {@link FfaLabelsHud}가 벽 너머로 띄운다.</li>
 *   <li>경계벽이 막고 있을 때 (게임 중) 막히는 참가자가 벽에 가까이 가면 그 자리가 붉게 보인다.</li>
 * </ul>
 */
public final class FfaWorldMarkers {
	/** 관리자에게 보이는 경계 띠: 내 발 아래/위로 이만큼 (블록). */
	private static final double BAND_BELOW = 3.0;
	private static final double BAND_ABOVE = 8.0;
	private static final int BAND_RGB = 0xFFE066;
	private static final float BAND_ALPHA = 0.14f;
	private static final double CORNER_HEIGHT = 48.0;
	/** 경계벽이 붉게 보이기 시작하는 거리 (블록). */
	private static final double WALL_SHOW_DISTANCE = 6.0;
	private static final double WALL_PATCH_HALF = 5.0;
	private static final int WALL_RGB = 0xFF2A2A;
	private static final float WALL_ALPHA = 0.55f;

	public static final int ZONE_RGB = 0xFFC83D;
	public static final int ZONE_MANUAL_RGB = 0xFF7A2E;
	public static final int SPAWN_RGB = 0x4FD8FF;
	public static final int SPAWN_MANUAL_RGB = 0x5C7CFF;

	private FfaWorldMarkers() {
	}

	public static void register() {
		FxRender.register(FfaWorldMarkers::render);
	}

	/** 표시 대상: 어떤 종류를 보여 줄지. */
	public record View(boolean boundary, boolean zones, boolean spawns) {
		static final View NONE = new View(false, false, false);
	}

	/** 지금 관리자 표시로 무엇을 보여 줄지. */
	public static View adminView() {
		FfaArenaPayload s = FfaClientState.state();
		LocalPlayer player = Minecraft.getInstance().player;
		if (s == null || !s.admin() || player == null || !FfaClientState.arenaHere()) {
			return View.NONE;
		}
		FfaArenas.Stage stage = FfaClientState.stage();
		if (stage == FfaArenas.Stage.RUNNING) {
			return View.NONE;
		}
		Item held = player.getMainHandItem().getItem();
		if (held instanceof FfaCheckItem check && stage != FfaArenas.Stage.REVIEW) {
			return new View(true, check.kind() == FfaPoint.Kind.ZONE, check.kind() == FfaPoint.Kind.SPAWN);
		}
		boolean holding = held instanceof FfaCheckItem || held instanceof FfaPlaceItem || held instanceof FfaSetupItem;
		if (stage != FfaArenas.Stage.SETUP || holding) {
			return new View(true, true, true);
		}
		return View.NONE;
	}

	public static int color(FfaArenaPayload.Point point) {
		if (point.zone()) {
			return point.manual() ? ZONE_MANUAL_RGB : ZONE_RGB;
		}
		return point.manual() ? SPAWN_MANUAL_RGB : SPAWN_RGB;
	}

	private static void render(FxFrame frame) {
		FfaArenaPayload s = FfaClientState.state();
		LocalPlayer player = Minecraft.getInstance().player;
		if (s == null || player == null || !FfaClientState.arenaHere()) {
			return;
		}
		Vec3 cam = frame.camera();
		View view = adminView();
		List<FfaArenaPayload.Point> points = new ArrayList<>();
		for (FfaArenaPayload.Point p : s.points()) {
			if (p.zone() ? view.zones() : view.spawns()) {
				points.add(p);
			}
		}
		boolean walls = FfaWalls.bounds(true) != null && !player.isSpectator() && Relations.isPlaying(player);
		if (!view.boundary() && points.isEmpty() && !walls) {
			return;
		}
		Vec3 feet = player.getPosition(frame.partialTick());
		frame.draw(FxLayer.GLOW, canvas -> {
			if (view.boundary()) {
				drawBoundary(canvas, s, feet, cam);
			}
			for (FfaArenaPayload.Point p : points) {
				drawPoint(canvas, p, cam);
			}
			if (walls) {
				drawWallGlow(canvas, FfaWalls.bounds(true), feet, cam);
			}
		});
	}

	// ===================== 경계 (관리자) =====================

	private static void drawBoundary(FxCanvas canvas, FfaArenaPayload s, Vec3 feet, Vec3 cam) {
		double x0 = s.minX();
		double x1 = s.maxX() + 1.0;
		double z0 = s.minZ();
		double z1 = s.maxZ() + 1.0;
		double y0 = Math.max(s.floorY(), feet.y - BAND_BELOW);
		double y1 = feet.y + BAND_ABOVE;
		int band = FxCanvas.argb(BAND_RGB, BAND_ALPHA);
		int clear = FxCanvas.argb(BAND_RGB, 0f);
		// 네 변: 아래가 진하고 위로 갈수록 사라지는 띠
		double[][] edges = {{x0, z0, x1, z0}, {x1, z0, x1, z1}, {x1, z1, x0, z1}, {x0, z1, x0, z0}};
		for (double[] e : edges) {
			Vec3 a = new Vec3(e[0], y0, e[1]).subtract(cam);
			Vec3 b = new Vec3(e[2], y0, e[3]).subtract(cam);
			Vec3 c = new Vec3(e[2], y1, e[3]).subtract(cam);
			Vec3 d = new Vec3(e[0], y1, e[1]).subtract(cam);
			canvas.quad(a, b, c, d, band, band, clear, clear);
		}
		// 모서리 기둥
		double[][] corners = {{x0, z0}, {x1, z0}, {x1, z1}, {x0, z1}};
		for (double[] c : corners) {
			Vec3 bottom = new Vec3(c[0], Math.max(s.floorY(), feet.y - 16.0), c[1]).subtract(cam);
			LightBeamShape.draw(canvas, bottom, CORNER_HEIGHT, 0.25, 0.7,
					FxCanvas.argb(0xFFFFFF, 0.8f), FxCanvas.argb(BAND_RGB, 0.35f));
		}
	}

	// ===================== 거점, 부활 지점 (관리자) =====================

	private static void drawPoint(FxCanvas canvas, FfaArenaPayload.Point p, Vec3 cam) {
		int rgb = color(p);
		Vec3 base = new Vec3(p.pos().getX() + 0.5, p.pos().getY() + 0.05, p.pos().getZ() + 0.5).subtract(cam);
		if (p.zone()) {
			drawRing(canvas, base, FfaConfig.ZONE_RADIUS, 0.25, FxCanvas.argb(rgb, 0.65f));
			LightBeamShape.draw(canvas, base, 6.0, 0.3, 0.9, FxCanvas.argb(0xFFFFFF, 0.8f), FxCanvas.argb(rgb, 0.4f));
		} else {
			drawRing(canvas, base, 0.6, 0.15, FxCanvas.argb(rgb, 0.85f));
			LightBeamShape.draw(canvas, base, 2.5, 0.2, 0.6, FxCanvas.argb(0xFFFFFF, 0.8f), FxCanvas.argb(rgb, 0.4f));
		}
	}

	private static void drawRing(FxCanvas canvas, Vec3 center, double radius, double width, int argb) {
		int segments = Math.max(16, (int) (radius * 6));
		double inner = radius - width / 2.0;
		double outer = radius + width / 2.0;
		for (int i = 0; i < segments; i++) {
			double a0 = Math.PI * 2 * i / segments;
			double a1 = Math.PI * 2 * (i + 1) / segments;
			Vec3 p0 = center.add(Math.cos(a0) * inner, 0, Math.sin(a0) * inner);
			Vec3 p1 = center.add(Math.cos(a0) * outer, 0, Math.sin(a0) * outer);
			Vec3 p2 = center.add(Math.cos(a1) * outer, 0, Math.sin(a1) * outer);
			Vec3 p3 = center.add(Math.cos(a1) * inner, 0, Math.sin(a1) * inner);
			canvas.quad(p0, p1, p2, p3, argb);
		}
	}

	// ===================== 경계벽 (게임 중) =====================

	/** 가까운 벽마다 내 앞 자리에 붉은 판 (가운데가 진하고 가장자리로 갈수록 사라짐). */
	private static void drawWallGlow(FxCanvas canvas, FfaWalls.Bounds b, Vec3 feet, Vec3 cam) {
		if (!b.containsXZ(feet.x, feet.z)) {
			return;
		}
		double y = feet.y + 1.0;
		// x = 일정한 벽
		wallPatch(canvas, feet.x - b.minX(), true, b.minX(), feet.z, y, cam);
		wallPatch(canvas, b.maxX() - feet.x, true, b.maxX(), feet.z, y, cam);
		// z = 일정한 벽
		wallPatch(canvas, feet.z - b.minZ(), false, b.minZ(), feet.x, y, cam);
		wallPatch(canvas, b.maxZ() - feet.z, false, b.maxZ(), feet.x, y, cam);
	}

	private static void wallPatch(FxCanvas canvas, double distance, boolean xWall, double plane, double along,
			double y, Vec3 cam) {
		if (distance > WALL_SHOW_DISTANCE) {
			return;
		}
		float strength = (float) (1.0 - distance / WALL_SHOW_DISTANCE);
		int cells = 6;
		double size = WALL_PATCH_HALF * 2.0 / cells;
		for (int i = 0; i < cells; i++) {
			for (int j = 0; j < cells; j++) {
				double u0 = -WALL_PATCH_HALF + i * size;
				double v0 = -WALL_PATCH_HALF + j * size;
				Vec3 a = wallPoint(xWall, plane, along + u0, y + v0, cam);
				Vec3 b = wallPoint(xWall, plane, along + u0 + size, y + v0, cam);
				Vec3 c = wallPoint(xWall, plane, along + u0 + size, y + v0 + size, cam);
				Vec3 d = wallPoint(xWall, plane, along + u0, y + v0 + size, cam);
				canvas.quad(a, b, c, d, fade(u0, v0, strength), fade(u0 + size, v0, strength),
						fade(u0 + size, v0 + size, strength), fade(u0, v0 + size, strength));
			}
		}
		// 격자 선 (벽이 있다는 느낌)
		int line = FxCanvas.argb(WALL_RGB, WALL_ALPHA * strength);
		for (int i = 0; i <= cells; i++) {
			double u = -WALL_PATCH_HALF + i * size;
			double t = 0.04;
			canvas.quad(wallPoint(xWall, plane, along + u - t, y - WALL_PATCH_HALF, cam),
					wallPoint(xWall, plane, along + u + t, y - WALL_PATCH_HALF, cam),
					wallPoint(xWall, plane, along + u + t, y + WALL_PATCH_HALF, cam),
					wallPoint(xWall, plane, along + u - t, y + WALL_PATCH_HALF, cam),
					FxCanvas.argb(WALL_RGB, 0f), line, line, FxCanvas.argb(WALL_RGB, 0f));
			canvas.quad(wallPoint(xWall, plane, along - WALL_PATCH_HALF, y + u - t, cam),
					wallPoint(xWall, plane, along + WALL_PATCH_HALF, y + u - t, cam),
					wallPoint(xWall, plane, along + WALL_PATCH_HALF, y + u + t, cam),
					wallPoint(xWall, plane, along - WALL_PATCH_HALF, y + u + t, cam),
					FxCanvas.argb(WALL_RGB, 0f), FxCanvas.argb(WALL_RGB, 0f), line, line);
		}
	}

	private static Vec3 wallPoint(boolean xWall, double plane, double along, double y, Vec3 cam) {
		return (xWall ? new Vec3(plane, y, along) : new Vec3(along, y, plane)).subtract(cam);
	}

	private static int fade(double u, double v, float strength) {
		double r = Math.sqrt(u * u + v * v) / WALL_PATCH_HALF;
		float alpha = (float) Math.max(0.0, 1.0 - r) * WALL_ALPHA * 0.6f * strength;
		return FxCanvas.argb(WALL_RGB, alpha);
	}
}
