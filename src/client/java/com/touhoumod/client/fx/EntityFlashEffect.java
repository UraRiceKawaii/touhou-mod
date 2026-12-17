package com.touhoumod.client.fx;

import com.touhoumod.client.fx.shape.GlowOrbShape;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 엔티티 몸이 짧게 번쩍이는 빛 (몸을 따라다님). 하타테 "풀 파노라마 샷"에 찍힌 상대 등. */
public final class EntityFlashEffect extends ClientEffect {
	private final int entityId;
	private final int durationTicks;
	private final int coreColor;
	private final int glowColor;

	/**
	 * @param durationTicks 번쩍임 시간 (틱)
	 * @param coreColor     가운데 색 (0xRRGGBB)
	 * @param glowColor     바깥 빛 색 (0xRRGGBB)
	 * @param viewedByCaster 이 화면의 플레이어가 그 엔티티인지 (자기 몸이면 반투명)
	 */
	public EntityFlashEffect(int castId, int entityId, int durationTicks, int coreColor, int glowColor,
			boolean viewedByCaster) {
		super(castId, viewedByCaster);
		this.entityId = entityId;
		this.durationTicks = durationTicks;
		this.coreColor = coreColor;
		this.glowColor = glowColor;
	}

	@Override
	public int durationTicks() {
		return durationTicks;
	}

	@Override
	public void render(FxFrame frame, double age) {
		Minecraft mc = Minecraft.getInstance();
		Entity entity = mc.level == null ? null : mc.level.getEntity(entityId);
		if (entity == null) {
			return;
		}
		double t = age / durationTicks;
		float alpha = (float) (1.0 - t) * (viewedByCaster() ? 0.25f : 0.9f);
		double height = entity.getBbHeight();
		double core = Math.max(0.4, height * 0.38) * (1.0 + 0.3 * t);
		Vec3 center = entity.getPosition(frame.partialTick()).add(0.0, height * 0.5, 0.0).subtract(frame.camera());
		frame.draw(FxLayer.GLOW, canvas -> GlowOrbShape.draw(canvas, center, core, core * 2.4, coreColor, glowColor,
				alpha));
	}
}
