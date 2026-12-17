package com.touhoumod.client.fx;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.effect.ModEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 기절({@link ModEffects#DAZED})한 엔티티 머리 위를 도는 별 (모두에게 보임, 플레이어와 몹 모두).
 * 내 별은 1인칭일 때 그리지 않는다 (머리 위라 거의 보이지 않고, 위를 볼 때 시야를 가리지 않게).
 *
 * <p>그림: {@code assets/touhoumod/textures/fx/dazed_star.png} (정사각형, 투명 배경). 이 파일만 바꾸면 된다.
 */
public final class DazedStars {
	// ===================== 모습 (여기서 바꾼다) =====================

	private static final Identifier TEXTURE = TouhouMod.id("textures/fx/dazed_star.png");
	/** 별 개수, 크기 (블록). */
	private static final int COUNT = 3;
	private static final double SIZE = 0.28;
	/** 도는 반지름 (블록), 머리 위 높이 (블록). */
	private static final double RADIUS = 0.45;
	private static final double ABOVE_HEAD = 0.3;
	/** 한 바퀴 도는 시간 (틱). */
	private static final double PERIOD_TICKS = 24.0;
	/** 위아래로 출렁이는 폭 (블록). */
	private static final double WAVE = 0.06;

	private DazedStars() {
	}

	public static void register() {
		FxRender.register(DazedStars::render);
	}

	private static void render(FxFrame frame) {
		List<Integer> holders = StatusMarkersClient.holders(ModEffects.DAZED);
		if (holders.isEmpty()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null) {
			return;
		}
		double time = level.getGameTime() + frame.partialTick();
		for (int id : holders) {
			Entity entity = level.getEntity(id);
			if (entity == null || entity.isRemoved() || entity.isInvisibleTo(mc.player)) {
				continue;
			}
			if (entity == mc.player && mc.options.getCameraType().isFirstPerson() && !CameraControl.isDetached()) {
				continue;
			}
			Vec3 top = entity.getPosition(frame.partialTick()).add(0.0, entity.getBbHeight() + ABOVE_HEAD, 0.0);
			for (int i = 0; i < COUNT; i++) {
				double angle = (time / PERIOD_TICKS + (double) i / COUNT) * Math.PI * 2.0;
				double wave = Math.sin(angle * 2.0) * WAVE;
				Vec3 pos = top.add(Math.cos(angle) * RADIUS, wave, Math.sin(angle) * RADIUS).subtract(frame.camera());
				frame.billboardSprite(TEXTURE, pos, SIZE, 0xFFFFFFFF);
			}
		}
	}
}
