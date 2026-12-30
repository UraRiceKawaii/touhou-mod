package com.touhoumod.client.fx;

import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.network.BurstCastPayload;
import com.touhoumod.skill.fx.DodgeVisual;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 회피 ({@link DodgeVisual}): 머리 위에 글자가 작게 떠오르며 사라진다. 몸이 흐릿해지는 것은 {@link BodyTints}가 한다.
 * 회피한 본인 1인칭 화면에서는 글자가 시야 앞 위쪽에 반투명하게 뜬다.
 */
final class DodgeEffect extends ClientEffect {
	/** 글자가 떠오르는 높이 (블록). */
	private static final double RISE = 0.35;

	private final DodgeVisual visual;
	private final int entityId;
	private final Vec3 feet;
	private final double height;

	DodgeEffect(BurstCastPayload payload, DodgeVisual visual, boolean viewedByCaster) {
		super(payload.castId(), viewedByCaster);
		this.visual = visual;
		this.entityId = payload.casterId();
		this.feet = payload.feet();
		this.height = payload.height();
		BodyTints.blur(entityId, visual.blurTicks());
	}

	@Override
	public int durationTicks() {
		return visual.textTicks();
	}

	@Override
	public void render(FxFrame frame, double age) {
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		Entity entity = level == null ? null : level.getEntity(entityId);
		double t = age / visual.textTicks();
		boolean firstPerson = viewedByCaster() && mc.options.getCameraType().isFirstPerson();
		Vec3 pos;
		if (firstPerson && entity != null) {
			Vec3 look = entity.getViewVector(frame.partialTick());
			pos = look.scale(4.0).add(0.0, 0.7 + RISE * t, 0.0);
		} else {
			Vec3 base = entity == null ? feet : entity.getPosition(frame.partialTick());
			pos = base.add(0.0, height + 0.35 + RISE * t, 0.0).subtract(frame.camera());
		}
		float alpha = (float) Math.min(1.0, (1.0 - t) * 2.0) * (firstPerson ? visual.casterAlpha() : 1f);
		if (alpha > 0.05f) {
			frame.billboardText(pos, I18n.get(visual.textKey()), visual.textHeight(), FxCanvas.argb(visual.color(), alpha));
		}
	}
}
