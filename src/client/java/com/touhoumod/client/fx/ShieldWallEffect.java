package com.touhoumod.client.fx;

import com.mojang.blaze3d.platform.NativeImage;
import com.touhoumod.TouhouMod;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.team.Relations;
import com.touhoumod.network.ShieldWallPayload;
import com.touhoumod.skill.shield.ShieldCut;
import com.touhoumod.skill.shield.ShieldPlane;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 투사체를 막는 방패 (호시노 "방어태세 강화"). 궁극기 아이콘 그림({@link #ICON})을 그대로 크게 세운 모습: 가운데 접이식 방패와
 * 양옆의 분홍색 반투명 판. 아이콘을 바꾸면 방패도 같이 바뀐다. 아래에서 위로 빠르게 펼쳐지고, 끝나기 직전에 깜빡인다.
 *
 * <p>위치는 매 프레임 세운 사람의 화면 속 위치에서 계산하므로 걸어도 떨리지 않는다. 상대가 쏜 총알 궤적은 이 방패에서 멈춘다
 * ({@link #stopDistance}).
 */
public final class ShieldWallEffect extends ClientEffect {
	private static final Identifier ICON = TouhouMod.id("textures/item/defense_wall.png");
	/** 양옆 판과 가운데 방패의 불투명도. 세운 사람 화면에서는 앞이 보이게 더 투명하다. */
	private static final float PANEL_ALPHA = 0.6f;
	private static final float CENTER_ALPHA = 0.95f;
	private static final float OWN_PANEL_ALPHA = 0.28f;
	private static final float OWN_CENTER_ALPHA = 0.4f;
	private static final int RISE_TICKS = 4;
	private static final int WARN_TICKS = 30;
	/** 그림을 읽지 못했을 때의 색. */
	private static final int FALLBACK_RGB = 0xFF74B6;

	/** 그림에서 같은 색이 이어진 네모. x는 -0.5~0.5 (방패 가로 비율), y는 0부터 (방패 세로 비율). */
	private record Cell(double x0, double x1, double y0, double y1, int rgb, boolean center) {
	}

	private final int ownerId;
	private final boolean mine;
	private final double distance;
	private final int ticks;
	private final List<Cell> cells;
	private ShieldPlane plane;

	ShieldWallEffect(ShieldWallPayload payload, boolean viewedByCaster) {
		super(payload.castId(), viewedByCaster);
		this.ownerId = payload.ownerId();
		this.mine = viewedByCaster;
		this.plane = payload.plane();
		this.distance = payload.distance();
		this.ticks = payload.ticks();
		this.cells = readIcon();
	}

	// ===================== 위치 =====================

	/** 지금 방패 위치: 세운 사람 앞. 세운 사람이 멀어 안 보이면 마지막 위치. */
	private ShieldPlane plane(float partialTick) {
		ClientLevel level = Minecraft.getInstance().level;
		Entity owner = level == null ? null : level.getEntity(ownerId);
		if (owner != null) {
			plane = plane.at(owner.getPosition(partialTick).add(plane.forward().scale(distance)));
		}
		return plane;
	}

	/** 이 엔티티가 방패를 세운 중이면 방패가 향한 방향(도), 아니면 null. */
	public static Float facing(int entityId) {
		for (ShieldWallEffect shield : ClientFx.active(ShieldWallEffect.class)) {
			if (shield.ownerId == entityId) {
				Vec3 forward = shield.plane.forward();
				return (float) Math.toDegrees(Math.atan2(-forward.x, forward.z));
			}
		}
		return null;
	}

	/** 가려진 부분을 지금 방패 위치로 옮긴 것 (방패가 이미 사라졌으면 그대로). */
	static ShieldCut follow(ShieldCut cut, float partialTick) {
		for (ShieldWallEffect shield : ClientFx.active(ShieldWallEffect.class)) {
			if (shield.castId() == cut.shieldId()) {
				return cut.at(shield.plane(partialTick).bottom());
			}
		}
		return cut;
	}

	/** shooter가 쏜 총알이 방패에 막히는 거리 (안 막히면 distance 그대로). 서버와 같은 규칙: 아군과 본인의 총알은 통과. */
	static double stopDistance(ClientLevel level, Entity shooter, Vec3 origin, Vec3 direction, double distance,
			double half, float partialTick) {
		double best = distance;
		for (ShieldWallEffect shield : ClientFx.active(ShieldWallEffect.class)) {
			Entity owner = level.getEntity(shield.ownerId);
			if (shooter != null && (shooter.getId() == shield.ownerId
					|| owner != null && Relations.isAlly(shooter, owner))) {
				continue;
			}
			double t = shield.plane(partialTick).cross(origin, origin.add(direction.scale(distance)), half);
			if (t >= 0.0) {
				best = Math.min(best, t * distance);
			}
		}
		return best;
	}

	// ===================== 그리기 =====================

	@Override
	public int durationTicks() {
		return ticks;
	}

	@Override
	public void render(FxFrame frame, double age) {
		double rise = Math.min(1.0, age / RISE_TICKS);
		ShieldPlane now = plane(frame.partialTick());
		double height = now.height() * (1.0 - (1.0 - rise) * (1.0 - rise));
		float blink = ticks - age < WARN_TICKS ? (float) (0.65 + 0.35 * Math.cos(age * 0.8)) : 1f;
		float panel = (mine ? OWN_PANEL_ALPHA : PANEL_ALPHA) * blink;
		float center = (mine ? OWN_CENTER_ALPHA : CENTER_ALPHA) * blink;
		Vec3 bottom = now.bottom().subtract(frame.camera());
		Vec3 right = now.right().scale(now.width());
		frame.draw(FxLayer.GLOW, canvas -> {
			for (Cell c : cells) {
				canvas.quad(at(bottom, right, c.x0, c.y0 * height), at(bottom, right, c.x1, c.y0 * height),
						at(bottom, right, c.x1, c.y1 * height), at(bottom, right, c.x0, c.y1 * height),
						FxCanvas.argb(c.rgb, c.center ? center : panel));
			}
		});
	}

	private static Vec3 at(Vec3 bottom, Vec3 right, double x, double y) {
		return bottom.add(right.scale(x)).add(0.0, y, 0.0);
	}

	// ===================== 아이콘 → 네모 =====================

	/** 양옆 판이 방패 크기에 꼭 맞게 그림을 네모로 나눈다. 판보다 위로 튀어나온 가운데 방패는 그만큼 더 높다. */
	private static List<Cell> readIcon() {
		try (InputStream in = Minecraft.getInstance().getResourceManager().open(ICON);
				NativeImage image = NativeImage.read(in)) {
			return toCells(image);
		} catch (IOException e) {
			return List.of(new Cell(-0.5, 0.5, 0.0, 1.0, FALLBACK_RGB, false));
		}
	}

	private static List<Cell> toCells(NativeImage image) {
		int w = image.getWidth();
		int h = image.getHeight();
		int left = w;
		int end = 0;
		int metalFrom = w;
		int metalTo = -1;
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int c = image.getPixel(x, y);
				if (c >>> 24 != 0) {
					left = Math.min(left, x);
					end = Math.max(end, x + 1);
					if ((c & 0xFF) > (c >> 16 & 0xFF)) { // 푸른빛 = 가운데 방패의 금속
						metalFrom = Math.min(metalFrom, x);
						metalTo = Math.max(metalTo, x);
					}
				}
			}
		}
		// 판의 위아래 끝: 가운데 방패 바깥 칸에서 찾는다
		int top = h;
		int bottom = 0;
		for (int y = 0; y < h; y++) {
			for (int x = left; x < end; x++) {
				if ((x < metalFrom || x > metalTo) && image.getPixel(x, y) >>> 24 != 0) {
					top = Math.min(top, y);
					bottom = Math.max(bottom, y + 1);
				}
			}
		}
		List<Cell> cells = new ArrayList<>();
		if (end <= left || bottom <= top) {
			return cells;
		}
		double width = end - left;
		double height = bottom - top;
		boolean[][] used = new boolean[h][w];
		for (int y = 0; y < bottom; y++) { // 판 아래로 튀어나온 부분은 땅속이라 그리지 않는다
			for (int x = left; x < end; x++) {
				int c = image.getPixel(x, y);
				if (used[y][x] || c >>> 24 == 0) {
					continue;
				}
				boolean center = x >= metalFrom && x <= metalTo;
				int x1 = x + 1;
				while (x1 < end && same(image, used, x1, y, c, center, metalFrom, metalTo)) {
					x1++;
				}
				int y1 = y + 1;
				while (y1 < bottom && rowSame(image, used, x, x1, y1, c, center, metalFrom, metalTo)) {
					y1++;
				}
				for (int yy = y; yy < y1; yy++) {
					for (int xx = x; xx < x1; xx++) {
						used[yy][xx] = true;
					}
				}
				cells.add(new Cell((x - left) / width - 0.5, (x1 - left) / width - 0.5, (bottom - y1) / height,
						(bottom - y) / height, c & 0xFFFFFF, center));
			}
		}
		return cells;
	}

	private static boolean rowSame(NativeImage image, boolean[][] used, int x0, int x1, int y, int color, boolean center,
			int metalFrom, int metalTo) {
		for (int x = x0; x < x1; x++) {
			if (!same(image, used, x, y, color, center, metalFrom, metalTo)) {
				return false;
			}
		}
		return true;
	}

	private static boolean same(NativeImage image, boolean[][] used, int x, int y, int color, boolean center,
			int metalFrom, int metalTo) {
		return !used[y][x] && image.getPixel(x, y) == color && (x >= metalFrom && x <= metalTo) == center;
	}
}
