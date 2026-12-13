package com.touhoumod.client.zone;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;
import com.touhoumod.client.render.ScreenProjection;
import com.touhoumod.network.ZoneSyncPayload;
import com.touhoumod.zone.ZoneConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * 화면 위 거점 아이콘. 모든 거점을 보여 준다 (블루, 레드, 팀 없음 모두 같은 정보).
 * <ul>
 *   <li>거점이 화면 안에 보이는 방향이면 그 자리에 작은 아이콘 (안에 이름, 색은 소유 팀 색, 중립 회색)과
 *       아래에 거리 (예: 42m).</li>
 *   <li>화면 밖(옆, 뒤)이면 화면 가장자리에 그 방향을 가리키는 화살표와 아이콘.</li>
 *   <li>점령 시도 중이면 시도 팀 색으로 깜빡인다 (빛기둥, 현황판과 같은 색).</li>
 *   <li>화면 위쪽 점령 현황판, 아래쪽 핫바/액션바/레벨 표시 자리는 비워 둔다
 *       ({@link ZoneConfig#WAYPOINT_TOP_MARGIN}, {@link ZoneConfig#WAYPOINT_BOTTOM_MARGIN}).</li>
 * </ul>
 */
public final class ZoneWaypointHud {
	private static final int BORDER = 0xFFFFFFFF;
	private static final int TEXT = 0xFFFFFFFF;
	private static final int DISTANCE_TEXT = 0xFFE0E0E0;
	private static final float DISTANCE_SCALE = 0.75f;
	/** 화면 밖 아이콘에서 화살표 끝까지의 거리 (GUI 좌표). */
	private static final int ARROW_OFFSET = 11;
	/** 화살표 길이의 반 (GUI 좌표). */
	private static final double ARROW_HALF = 4.5;

	private ZoneWaypointHud() {
	}

	public static void register() {
		HudRender.register(TouhouMod.id("zone_waypoints"), ZoneWaypointHud::draw);
	}

	private static void draw(HudCanvas canvas) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || ZoneClientState.zones().isEmpty()) {
			return;
		}
		int half = ZoneConfig.WAYPOINT_ICON_SIZE / 2;
		// 아이콘 가운데가 들어갈 수 있는 범위 (아이콘, 거리 글자, 화살표가 화면 밖으로 안 나가게)
		double left = ZoneConfig.WAYPOINT_SIDE_MARGIN + half + ARROW_OFFSET;
		double right = canvas.width() - ZoneConfig.WAYPOINT_SIDE_MARGIN - half - ARROW_OFFSET;
		double top = ZoneConfig.WAYPOINT_TOP_MARGIN + half + ARROW_OFFSET;
		double bottom = canvas.height() - ZoneConfig.WAYPOINT_BOTTOM_MARGIN - half - ARROW_OFFSET;
		if (right <= left || bottom <= top) {
			return; // 화면이 너무 작음
		}
		double centerX = canvas.width() / 2.0;
		double centerY = Math.max(top, Math.min(bottom, canvas.height() / 2.0));

		for (ZoneSyncPayload.Entry zone : ZoneClientState.zones()) {
			Vec3 target = new Vec3(zone.center().getX() + 0.5,
					zone.center().getY() + 1.0 + ZoneConfig.PILLAR_HEIGHT + ZoneConfig.GAUGE_ABOVE_PILLAR,
					zone.center().getZ() + 0.5);
			ScreenProjection.Point point = ScreenProjection.project(target);
			if (point == null) {
				return;
			}
			int rgb = ZoneClientState.displayRgb(zone, canvas.partialTick());
			Vec3 floor = new Vec3(zone.center().getX() + 0.5, zone.center().getY() + 1.0, zone.center().getZ() + 0.5);
			int meters = (int) Math.round(player.position().distanceTo(floor));

			double sx = (point.x() + 1.0) / 2.0 * canvas.width();
			double sy = (1.0 - point.y()) / 2.0 * canvas.height();
			if (point.inFront() && sx >= left && sx <= right && sy >= top && sy <= bottom) {
				drawIcon(canvas, (int) Math.round(sx), (int) Math.round(sy), zone.name(), rgb, meters);
				continue;
			}

			// 화면 밖: 화면 가운데에서 그 방향으로 나가다 범위 끝에 닿는 자리
			double dx;
			double dy;
			if (point.inFront()) {
				dx = sx - centerX;
				dy = sy - centerY;
			} else {
				dx = point.dirX();
				dy = -point.dirY();
			}
			double length = Math.sqrt(dx * dx + dy * dy);
			if (length < 1.0e-6) {
				dx = 0.0;
				dy = 1.0; // 바로 뒤: 아래쪽 가장자리
			} else {
				dx /= length;
				dy /= length;
			}
			double t = Double.MAX_VALUE;
			if (dx > 1.0e-6) {
				t = Math.min(t, (right - centerX) / dx);
			} else if (dx < -1.0e-6) {
				t = Math.min(t, (left - centerX) / dx);
			}
			if (dy > 1.0e-6) {
				t = Math.min(t, (bottom - centerY) / dy);
			} else if (dy < -1.0e-6) {
				t = Math.min(t, (top - centerY) / dy);
			}
			int ix = (int) Math.round(centerX + dx * t);
			int iy = (int) Math.round(centerY + dy * t);
			drawArrow(canvas, ix + dx * ARROW_OFFSET, iy + dy * ARROW_OFFSET, dx, dy, rgb);
			drawIcon(canvas, ix, iy, zone.name(), rgb, meters);
		}
	}

	/** 아이콘 (가운데 cx, cy): 팀 색 네모 + 흰 테두리 + 이름, 아래에 작은 거리 글자. */
	private static void drawIcon(HudCanvas canvas, int cx, int cy, String name, int rgb, int meters) {
		int w = Math.max(ZoneConfig.WAYPOINT_ICON_SIZE, canvas.textWidth(name) + 4);
		int h = ZoneConfig.WAYPOINT_ICON_SIZE;
		int x0 = cx - w / 2;
		int y0 = cy - h / 2;
		canvas.fill(x0, y0, x0 + w, y0 + h, 0xE0000000 | rgb);
		canvas.outline(x0, y0, x0 + w, y0 + h, BORDER);
		canvas.centeredText(name, cx + 1, y0 + (h - canvas.lineHeight()) / 2 + 1, TEXT);
		canvas.scaledCenteredText(meters + "m", cx, y0 + h + 2, DISTANCE_SCALE, DISTANCE_TEXT);
	}

	/** (cx, cy)를 가운데로, (dx, dy) 방향을 가리키는 작은 삼각형 화살표. */
	private static void drawArrow(HudCanvas canvas, double cx, double cy, double dx, double dy, int rgb) {
		// 꼭짓점: 끝 = 가운데 + 방향 x 길이, 뒤쪽 두 점 = 가운데 - 방향 x 길이 ± 옆 방향 x 폭
		double tipX = cx + dx * ARROW_HALF;
		double tipY = cy + dy * ARROW_HALF;
		double baseX = cx - dx * ARROW_HALF;
		double baseY = cy - dy * ARROW_HALF;
		double px = -dy * ARROW_HALF;
		double py = dx * ARROW_HALF;
		double ax = baseX + px;
		double ay = baseY + py;
		double bx = baseX - px;
		double by = baseY - py;
		int r = (int) Math.ceil(ARROW_HALF) + 1;
		int color = 0xFF000000 | rgb;
		int x0 = (int) Math.floor(cx);
		int y0 = (int) Math.floor(cy);
		for (int y = y0 - r; y <= y0 + r; y++) {
			for (int x = x0 - r; x <= x0 + r; x++) {
				double px2 = x + 0.5;
				double py2 = y + 0.5;
				if (inTriangle(px2, py2, tipX, tipY, ax, ay, bx, by)) {
					canvas.fill(x, y, x + 1, y + 1, color);
				}
			}
		}
	}

	private static boolean inTriangle(double px, double py, double ax, double ay, double bx, double by,
			double cx, double cy) {
		double d1 = cross(px, py, ax, ay, bx, by);
		double d2 = cross(px, py, bx, by, cx, cy);
		double d3 = cross(px, py, cx, cy, ax, ay);
		boolean negative = d1 < 0 || d2 < 0 || d3 < 0;
		boolean positive = d1 > 0 || d2 > 0 || d3 > 0;
		return !(negative && positive);
	}

	private static double cross(double px, double py, double ax, double ay, double bx, double by) {
		return (px - bx) * (ay - by) - (ax - bx) * (py - by);
	}
}
