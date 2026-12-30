package com.touhoumod.client.ffa;

import com.touhoumod.client.fx.InvisibleClient;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.network.FfaStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 개인전 1위 머리 위 금색 왕관 (동점 1위 모두). 투명화 중이면 숨긴다. 내 왕관은 3인칭일 때만.
 * 카메라를 바라보게 세운 납작한 왕관 (띠 + 뾰족한 세 봉우리 + 보석).
 */
public final class FfaCrowns {
	private static final int GOLD = 0xFFD23F;
	private static final int GOLD_DARK = 0xC98A12;
	private static final int JEWEL = 0xE8314A;
	private static final double ABOVE_HEAD = 0.75;
	private static final double WIDTH = 0.5;
	private static final double BAND = 0.13;
	private static final double SPIKE = 0.2;

	private FfaCrowns() {
	}

	public static void register() {
		FxRender.register(FfaCrowns::render);
	}

	private static void render(FxFrame frame) {
		Minecraft mc = Minecraft.getInstance();
		if (!FfaZoneClient.active() || mc.level == null) {
			return;
		}
		Vec3 cam = frame.camera();
		float pt = frame.partialTick();
		long time = mc.level.getGameTime();
		frame.draw(FxLayer.SOLID, canvas -> {
			for (FfaStatePayload.Player p : FfaZoneClient.players()) {
				if (!p.leader()) {
					continue;
				}
				Player entity = mc.level.getPlayerByUUID(p.id());
				if (entity == null || entity.isSpectator() || InvisibleClient.isMarked(entity)
						|| entity.isInvisible()) {
					continue;
				}
				if (entity == mc.player && mc.options.getCameraType().isFirstPerson()) {
					continue;
				}
				double bob = Math.sin((time + pt) / 10.0) * 0.04;
				Vec3 base = entity.getPosition(pt).add(0.0, entity.getBbHeight() + ABOVE_HEAD + bob, 0.0)
						.subtract(cam);
				drawCrown(canvas, base);
			}
		});
	}

	private static void drawCrown(FxCanvas canvas, Vec3 base) {
		Vec3 toCam = new Vec3(-base.x, 0.0, -base.z);
		if (toCam.lengthSqr() < 1.0e-6) {
			toCam = new Vec3(0.0, 0.0, 1.0);
		}
		toCam = toCam.normalize();
		Vec3 right = new Vec3(toCam.z, 0.0, -toCam.x);
		Vec3 up = new Vec3(0.0, 1.0, 0.0);
		double h = WIDTH / 2.0;
		Vec3 bl = base.add(right.scale(-h));
		Vec3 br = base.add(right.scale(h));
		int gold = 0xFF000000 | GOLD;
		int dark = 0xFF000000 | GOLD_DARK;
		// 띠
		canvas.quad(bl, br, br.add(up.scale(BAND)), bl.add(up.scale(BAND)), dark, dark, gold, gold);
		// 봉우리 셋 (가운데가 조금 높다)
		double[] centers = {-h + WIDTH / 6.0, 0.0, h - WIDTH / 6.0};
		double[] heights = {SPIKE, SPIKE * 1.3, SPIKE};
		for (int i = 0; i < 3; i++) {
			Vec3 left = base.add(right.scale(centers[i] - WIDTH / 6.0)).add(up.scale(BAND));
			Vec3 rightP = base.add(right.scale(centers[i] + WIDTH / 6.0)).add(up.scale(BAND));
			Vec3 tip = base.add(right.scale(centers[i])).add(up.scale(BAND + heights[i]));
			canvas.quad(left, rightP, tip, tip, gold);
			// 끝의 작은 구슬
			Vec3 t = tip.add(up.scale(0.02));
			double s = 0.025;
			canvas.quad(t.add(right.scale(-s)), t.add(right.scale(s)), t.add(right.scale(s)).add(up.scale(s * 2)),
					t.add(right.scale(-s)).add(up.scale(s * 2)), gold);
		}
		// 가운데 보석
		Vec3 c = base.add(up.scale(BAND / 2.0)).add(toCam.scale(0.005));
		double j = 0.035;
		int jewel = 0xFF000000 | JEWEL;
		canvas.quad(c.add(up.scale(-j)), c.add(right.scale(j)), c.add(up.scale(j)), c.add(right.scale(-j)), jewel);
	}
}
