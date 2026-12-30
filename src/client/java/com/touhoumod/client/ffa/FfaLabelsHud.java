package com.touhoumod.client.ffa;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;
import com.touhoumod.client.render.ScreenProjection;
import com.touhoumod.network.FfaArenaPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * 관리자 화면의 개인전 위치 번호 (거점 A, B, C / 부활 지점 1, 2, 3). 화면 위에 그리므로 벽 너머에서도 보인다.
 * 무엇을 보여 줄지는 {@link FfaWorldMarkers#adminView}와 같다. 번호 상자 색: 거점 금색(직접 설치 주황),
 * 부활 지점 하늘색(직접 설치 파랑). 아래에 거리.
 */
public final class FfaLabelsHud {
	private static final int BOX_BG = 0xB0000000;
	private static final int TEXT = 0xFFFFFFFF;
	private static final int DISTANCE_TEXT = 0xFFD0D0D0;
	private static final float DISTANCE_SCALE = 0.75f;

	private FfaLabelsHud() {
	}

	public static void register() {
		HudRender.register(TouhouMod.id("ffa_labels"), FfaLabelsHud::draw);
	}

	private static void draw(HudCanvas canvas) {
		FfaArenaPayload s = FfaClientState.state();
		LocalPlayer player = Minecraft.getInstance().player;
		FfaWorldMarkers.View view = FfaWorldMarkers.adminView();
		if (s == null || player == null || !(view.zones() || view.spawns())) {
			return;
		}
		for (FfaArenaPayload.Point p : s.points()) {
			if (!(p.zone() ? view.zones() : view.spawns())) {
				continue;
			}
			Vec3 target = new Vec3(p.pos().getX() + 0.5, p.pos().getY() + (p.zone() ? 6.5 : 3.0),
					p.pos().getZ() + 0.5);
			ScreenProjection.Point point = ScreenProjection.project(target);
			if (point == null) {
				return;
			}
			if (!point.inFront() || Math.abs(point.x()) > 1.0 || Math.abs(point.y()) > 1.0) {
				continue;
			}
			int x = (int) Math.round((point.x() + 1.0) / 2.0 * canvas.width());
			int y = (int) Math.round((1.0 - point.y()) / 2.0 * canvas.height());
			String label = p.label();
			int border = 0xFF000000 | FfaWorldMarkers.color(p);
			int half = Math.max(6, canvas.textWidth(label) / 2 + 3);
			int top = y - 6;
			int bottom = y + 6;
			canvas.fill(x - half, top, x + half, bottom, BOX_BG);
			canvas.outline(x - half, top, x + half, bottom, border);
			canvas.centeredText(label, x, top + 2, p.zone() ? border : TEXT);
			int meters = (int) Math.round(player.position().distanceTo(
					new Vec3(p.pos().getX() + 0.5, p.pos().getY(), p.pos().getZ() + 0.5)));
			canvas.scaledCenteredText(meters + "m", x, bottom + 2, DISTANCE_SCALE, DISTANCE_TEXT);
		}
	}
}
