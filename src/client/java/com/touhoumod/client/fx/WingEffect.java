package com.touhoumod.client.fx;

import com.touhoumod.client.fx.shape.FairyWingShape;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.network.WingCastPayload;
import com.touhoumod.skill.fx.WingVisual;
import com.touhoumod.util.Ticks;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 시전자 등에 나타나는 요정 날개 ({@link WingVisual}). 시전자 몸을 따라다니며, 시전 시간 끝에 크게 한 번 파닥인다.
 * 시전자 1인칭 화면에서는 반투명 (컷신 중에는 선명).
 */
final class WingEffect extends ClientEffect {
	/** 날개 판 각도 (도): 접힘, 펼침, 뒤로 젖힘, 앞으로 파닥임, 사라질 때. */
	private static final double FOLDED = 80.0;
	private static final double OPEN = 12.0;
	private static final double WOUND = 48.0;
	private static final double FLAPPED = -28.0;
	private static final double SETTLE = 8.0;
	/** 등에서 날개 뿌리 위치: 발에서 위로 (키 비율), 몸 가운데에서 뒤로 (블록). */
	private static final double ROOT_HEIGHT = 0.72;
	private static final double ROOT_BACK = 0.2;
	/** 날개가 나타나는 시간 (시전 시간 비율). */
	private static final double APPEAR = 0.15;

	private final WingVisual visual;
	private final int casterId;
	private final int chargeTicks;
	private final int fadeTicks;

	WingEffect(WingCastPayload payload, WingVisual visual, boolean viewedByCaster) {
		super(payload.castId(), viewedByCaster);
		this.visual = visual;
		this.casterId = payload.casterId();
		this.chargeTicks = Math.max(1, payload.chargeTicks());
		this.fadeTicks = Math.max(1, (int) Math.round(visual.fadeSeconds() * Ticks.PER_SECOND));
	}

	@Override
	public int durationTicks() {
		return chargeTicks + fadeTicks;
	}

	@Override
	public void render(FxFrame frame, double age) {
		Minecraft mc = Minecraft.getInstance();
		Entity caster = mc.level == null ? null : mc.level.getEntity(casterId);
		if (caster == null || caster.isRemoved()) {
			return;
		}
		float pt = frame.partialTick();
		float bodyYaw = caster instanceof LivingEntity living
				? Mth.rotLerp(pt, living.yBodyRotO, living.yBodyRot) : caster.getYRot(pt);
		double yaw = Math.toRadians(bodyYaw);
		Vec3 forward = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
		Vec3 back = forward.scale(-1.0);
		Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
		Vec3 root = caster.getPosition(pt).add(0.0, caster.getBbHeight() * ROOT_HEIGHT, 0.0).add(back.scale(ROOT_BACK))
				.subtract(frame.camera());

		double t = age / chargeTicks; // 0~1 시전, 1 = 파닥이는 순간
		double sweep;
		double lift;
		double scale = visual.scale();
		float alpha = visual.alpha();
		float glow = 0f;
		if (t < visual.unfoldEnd()) { // 접힌 채 나타나며 옆으로 펼쳐짐
			double u = smooth(t / visual.unfoldEnd());
			sweep = Mth.lerp(u, FOLDED, OPEN);
			lift = Mth.lerp(u, -0.4, 0.15);
			double appear = smooth(Math.min(1.0, t / APPEAR));
			scale *= 0.45 + 0.55 * appear;
			alpha *= (float) appear;
		} else if (t < visual.windUpEnd()) { // 뒤로 크게 젖히며 위로 들어 올림
			double u = smooth((t - visual.unfoldEnd()) / (visual.windUpEnd() - visual.unfoldEnd()));
			sweep = Mth.lerp(u, OPEN, WOUND);
			lift = Mth.lerp(u, 0.15, 0.9);
		} else if (t < 1.0) { // 앞으로 크게 파닥임 (점점 빨라짐)
			double u = (t - visual.windUpEnd()) / (1.0 - visual.windUpEnd());
			u = u * u;
			sweep = Mth.lerp(u, WOUND, FLAPPED);
			lift = Mth.lerp(u, 0.9, -0.7);
			glow = (float) u;
		} else { // 파닥인 뒤 제자리로 돌아오며 옅어짐
			double u = Math.min(1.0, (age - chargeTicks) / fadeTicks);
			double e = smooth(u);
			sweep = Mth.lerp(e, FLAPPED, SETTLE);
			lift = Mth.lerp(e, -0.7, 0.0);
			scale *= 1.0 + 0.12 * e;
			alpha *= (float) (1.0 - e);
			glow = (float) (1.0 - u);
		}
		if (viewedByCaster()) {
			alpha *= visual.casterAlpha();
		}
		float finalAlpha = Math.min(1f, alpha * (1f + 0.6f * glow));
		double finalSweep = sweep;
		double finalLift = lift;
		double finalScale = scale;
		frame.draw(FxLayer.GLOW, canvas -> FairyWingShape.draw(canvas, root, right, back, finalSweep, finalLift,
				finalScale, visual.innerColor(), visual.outerColor(), visual.edgeColor(), finalAlpha));
	}

	private static double smooth(double u) {
		u = Mth.clamp(u, 0.0, 1.0);
		return u * u * (3.0 - 2.0 * u);
	}
}
