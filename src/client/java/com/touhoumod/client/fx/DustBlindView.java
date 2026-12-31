package com.touhoumod.client.fx;

import com.touhoumod.character.roster.Tenshi;
import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.fx.shape.DustStormShape;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.team.Relations;
import com.touhoumod.util.Ticks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 텐시의 황사에 맞은 본인 화면 ({@link ModEffects#DUST_BLIND}): {@link Tenshi#DUST_SIGHT}블록 밖은 모래바람에 가려 보이지 않는다.
 * 이름표는 벽 너머로도 보이므로, 그 밖에 있는 상대는 아예 그리지 않는다 ({@code EntityRenderHideMixin}). HUD는 그대로다.
 */
public final class DustBlindView {
	/** 안쪽 안개 겹: 거리 비율과 불투명도. */
	private static final double[][] HAZE = {{0.96, 0.34}, {0.86, 0.26}, {0.74, 0.18}, {0.6, 0.12}, {0.45, 0.07}};
	private static final double FADE_TICKS = 5.0;

	/** 마지막으로 황사에 가려져 있던 시간 (틱, 보간 포함). */
	private static double lastBlind = Double.NEGATIVE_INFINITY;

	private DustBlindView() {
	}

	public static void register() {
		FxRender.register(DustBlindView::render);
	}

	private static boolean blind() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player != null && player.isAlive() && player.hasEffect(ModEffects.DUST_BLIND) && !CameraControl.isDetached();
	}

	/** 황사에 가려 그리지 않을 상대인지. */
	public static boolean hides(Entity entity) {
		LocalPlayer player = Minecraft.getInstance().player;
		return entity instanceof LivingEntity && entity != player && blind() && !Relations.isAlly(player, entity)
				&& Math.sqrt(entity.getBoundingBox().distanceToSqr(player.getEyePosition())) > Tenshi.DUST_SIGHT;
	}

	private static void render(FxFrame frame) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || CameraControl.isDetached()) {
			return;
		}
		double now = player.level().getGameTime() + frame.partialTick();
		boolean blind = blind();
		if (blind) {
			lastBlind = now;
		}
		double since = now - lastBlind;
		if (since < 0.0 || since >= FADE_TICKS) {
			return;
		}
		float alpha = (float) (1.0 - since / FADE_TICKS); // 끝나면 잠깐 옅어지며 걷힌다
		double seconds = (now % 24000) / Ticks.PER_SECOND;
		Vec3 eye = player.getEyePosition(frame.partialTick());
		Vec3 center = eye.subtract(frame.camera());
		frame.draw(blind ? FxLayer.BACKDROP : FxLayer.GLOW,
				canvas -> DustStormShape.shell(canvas, center, Tenshi.DUST_SIGHT, seconds, alpha));
		frame.draw(FxLayer.GLOW, canvas -> {
			for (double[] haze : HAZE) {
				DustStormShape.shell(canvas, center, Tenshi.DUST_SIGHT * haze[0], seconds, (float) haze[1] * alpha);
			}
			DustStormShape.grains(canvas, eye, frame.camera(), seconds, alpha);
		});
	}
}
