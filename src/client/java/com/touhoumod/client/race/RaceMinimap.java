package com.touhoumod.client.race;

import com.touhoumod.client.drive.DriveClient;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.network.RaceStatePayload;
import com.touhoumod.race.RaceTrack;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 레이싱 미니맵: 위가 북쪽인 트랙 전체. 지금부터 달릴 길은 밝은 노란색(가까울수록 진함), 나는 분홍 화살표, 다른 사람은 점이다.
 * 다리는 아래 길 위에 겹쳐 그린다.
 */
final class RaceMinimap {
	/** 밝게 칠하는 앞길의 길이 (블록). */
	private static final double AHEAD = 80.0;
	/** 길을 나누어 그리는 간격 (블록). */
	private static final double STEP = 2.0;
	private static final double MIN_X = 7.0;
	private static final double MAX_X = 84.0;
	private static final double MIN_Z = 8.0;
	private static final double MAX_Z = 74.0;
	private static final int PADDING = 7;
	private static final double ROAD = 4.0;
	/** 이 높이를 넘는 길은 다리로 보고 마지막에 그린다. */
	private static final double BRIDGE_HEIGHT = 7.0;

	private static final int PANEL = 0x90000000;
	private static final int EDGE = 0xFF20202A;
	private static final int FAR_ROAD = 0xFF8A8A94;
	private static final int NEAR_ROAD = 0xFFFFD21E;
	private static final int START = 0xFFFFFFFF;
	private static final int ME = 0xFFFF3FA4;
	private static final int OTHER = 0xFF5CC8FF;
	private static final int FIRST = 0xFFFFFFFF;

	private final HudCanvas canvas;
	private final double left;
	private final double top;
	private final double scale;
	private final RaceTrack track = RaceTrack.get();

	private RaceMinimap(HudCanvas canvas, double left, double top, double scale) {
		this.canvas = canvas;
		this.left = left;
		this.top = top;
		this.scale = scale;
	}

	static void draw(HudCanvas canvas, int x, int y, int width) {
		double scale = (width - PADDING * 2) / (MAX_X - MIN_X);
		canvas.fill(x, y, x + width, y + (int) Math.ceil((MAX_Z - MIN_Z) * scale) + PADDING * 2, PANEL);
		RaceMinimap map = new RaceMinimap(canvas, x + PADDING, y + PADDING, scale);
		double here = DriveClient.driving() ? RaceClient.spot() : Double.NaN;
		map.road(false, here);
		map.road(true, here);
		map.segment(0.0, 1.5, ROAD + 2.0, START);
		map.racers();
	}

	private double sx(double x) {
		return left + (x - MIN_X) * scale;
	}

	private double sy(double z) {
		return top + (z - MIN_Z) * scale;
	}

	/** 길 가운데 선: 테두리를 먼저, 길을 나중에 그려서 나란한 길이 붙어 보이지 않게 한다. */
	private void road(boolean bridge, double here) {
		int count = (int) Math.ceil(track.length() / STEP);
		double step = track.length() / count;
		for (int pass = 0; pass < 2; pass++) {
			for (int i = 0; i < count; i++) {
				double s = (i + 0.5) * step;
				if (track.height(s) > BRIDGE_HEIGHT != bridge) {
					continue;
				}
				if (pass == 0) {
					segment(s, step + 0.8, ROAD + 2.0, EDGE);
					continue;
				}
				double ahead = Double.isNaN(here) ? AHEAD : track.wrap(s - here);
				segment(s, step + 0.8, ROAD, ahead < AHEAD
						? mix(NEAR_ROAD, FAR_ROAD, Math.max(0.0, ahead / AHEAD * 2.0 - 1.0)) : FAR_ROAD);
			}
		}
	}

	/** s에서 길 방향으로 length 블록, 두께 thickness(화면 픽셀)인 조각. */
	private void segment(double s, double length, double thickness, int color) {
		canvas.rect(sx(track.x(s, 0.0)), sy(track.z(s, 0.0)), length * scale, thickness, angle(track.yaw(s)), color);
	}

	/** yaw(도)가 화면에서 향하는 방향 (라디안). */
	private static double angle(double yaw) {
		return (yaw + 90.0) * Mth.DEG_TO_RAD;
	}

	private static int mix(int a, int b, double k) {
		int color = 0xFF;
		for (int shift = 16; shift >= 0; shift -= 8) {
			color = color << 8 | (int) Math.round(Mth.lerp(k, a >> shift & 0xFF, b >> shift & 0xFF));
		}
		return color;
	}

	private void racers() {
		Minecraft mc = Minecraft.getInstance();
		RaceStatePayload state = RaceClient.state();
		for (int i = state.rows().size() - 1; i >= 0; i--) { // 앞선 사람이 위에 보이게
			RaceStatePayload.Row row = state.rows().get(i);
			if (row.gone() || row.time() >= 0 || row.id().equals(mc.player.getUUID())) {
				continue;
			}
			Player player = mc.level.getPlayerByUUID(row.id());
			double x = track.x(row.at(), 0.0);
			double z = track.z(row.at(), 0.0);
			if (player != null) {
				Vec3 pos = player.getPosition(canvas.partialTick());
				x = pos.x - state.originX() - 0.5;
				z = pos.z - state.originZ() - 0.5;
			}
			canvas.rect(sx(x), sy(z), 5.0, 5.0, 0.0, EDGE);
			canvas.rect(sx(x), sy(z), 3.0, 3.0, 0.0, i == 0 ? FIRST : OTHER);
		}
		if (DriveClient.driving()) {
			Vec3 pos = mc.player.getPosition(canvas.partialTick());
			double x = sx(pos.x - state.originX() - 0.5);
			double y = sy(pos.z - state.originZ() - 0.5);
			arrow(x, y, angle(DriveClient.heading()), 2.0, EDGE);
			arrow(x, y, angle(DriveClient.heading()), 0.0, ME);
		}
	}

	/** 앞이 뾰족한 삼각형: 앞으로 갈수록 좁아지는 막대들. */
	private void arrow(double x, double y, double angle, double grow, int color) {
		for (int i = -4; i <= 4; i++) {
			double width = (5 - i) * 0.8 + grow;
			canvas.rect(x + Math.cos(angle) * i, y + Math.sin(angle) * i, 1.2 + grow, width, angle, color);
		}
	}
}
