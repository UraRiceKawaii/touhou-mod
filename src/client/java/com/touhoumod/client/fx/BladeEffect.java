package com.touhoumod.client.fx;

import com.touhoumod.client.fx.shape.BladeMesh;
import com.touhoumod.client.fx.shape.GlowOrbShape;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.network.BladeCastPayload;
import com.touhoumod.skill.fx.BladeVisual;
import com.touhoumod.skill.shield.ShieldCut;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/**
 * 칼날(검기) 스킬 이펙트: 시전하는 순간 완성된 크기와 모양으로 한 번에 나타나며 짧게 번쩍이고 ({@link BladeVisual.Flash}),
 * 시전 시간 동안 그 자리에 머문 뒤 진행 방향으로 날아가다 사거리 끝에서 사라진다. 시전자 화면에서는 반투명하게 그린다.
 */
final class BladeEffect extends ClientEffect {
	private final BladeVisual visual;
	private final Vec3 origin;
	private final Vec3 forward;
	private final int chargeTicks;
	private final double stepPerTick;
	private final double range;
	private final int flyTicks;

	BladeEffect(BladeCastPayload payload, BladeVisual visual, boolean viewedByCaster) {
		super(payload.castId(), viewedByCaster);
		this.visual = visual;
		this.origin = payload.origin();
		Vec3 f = payload.forward();
		this.forward = new Vec3(f.x, 0.0, f.z).normalize();
		this.chargeTicks = payload.chargeTicks();
		this.stepPerTick = payload.stepPerTick();
		this.range = payload.range();
		this.flyTicks = stepPerTick > 0.0 ? (int) Math.ceil(range / stepPerTick - 1.0E-6) : 0;
	}

	@Override
	public int durationTicks() {
		return chargeTicks + flyTicks;
	}

	@Override
	public void render(FxFrame frame, double age) {
		double traveled = age < chargeTicks ? 0.0 : Math.min(range, stepPerTick * (age - chargeTicks));
		Vec3 rel = origin.add(forward.scale(traveled)).subtract(frame.camera());
		float alphaMul = viewedByCaster() ? visual.casterAlpha() : 1f;
		// 방패에 가려진 부분은 그리지 않는다
		Predicate<Vec3> hidden = p -> ShieldCut.hidden(cuts(), p.add(frame.camera()), forward, traveled);
		frame.draw(FxLayer.GLOW, canvas -> BladeMesh.draw(cuts().isEmpty() ? canvas : new CutCanvas(canvas, hidden),
				rel, forward, visual, 1.0, alphaMul));

		// 나타나는 순간 번쩍임: 시작에 가장 밝고 빠르게 사라진다
		BladeVisual.Flash flash = visual.flash();
		if (flash.ticks() > 0 && age < flash.ticks()) {
			double fade = 1.0 - age / flash.ticks();
			float strength = (float) (fade * fade);
			if (flash.bladeGlow() > 0f) {
				float glow = alphaMul * flash.bladeGlow() * strength;
				frame.draw(FxLayer.GLOW, canvas -> BladeMesh.draw(canvas, rel, forward, visual, 1.0, glow));
			}
			if (flash.radius() > 0.0) {
				Vec3 center = rel.add(0.0, visual.shape().height() * flash.height(), 0.0);
				double core = flash.radius() * (0.6 + 0.4 * fade);
				float orbAlpha = alphaMul * strength;
				frame.draw(FxLayer.GLOW, canvas -> GlowOrbShape.draw(canvas, center, core, core * 3.0,
						flash.coreColor(), flash.haloColor(), orbAlpha));
			}
		}
	}
}
