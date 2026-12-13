package com.touhoumod.client.fx;

import com.touhoumod.client.fx.shape.BladeMesh;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.network.BladeCastPayload;
import com.touhoumod.skill.fx.BladeVisual;
import net.minecraft.world.phys.Vec3;

/**
 * 칼날(검기) 스킬 이펙트: 시전하는 동안 칼날이 바닥에서부터 솟아오르고,
 * 그 뒤 진행 방향으로 날아가다 사거리 끝에서 사라진다. 시전자 화면에서는 반투명하게 그린다.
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
		double reveal;
		double traveled;
		if (age < chargeTicks) {
			reveal = chargeTicks > 0 ? Math.min(1.0, (age + 1.0) / chargeTicks) : 1.0;
			traveled = 0.0;
		} else {
			reveal = 1.0;
			traveled = Math.min(range, stepPerTick * (age - chargeTicks));
		}
		Vec3 rel = origin.add(forward.scale(traveled)).subtract(frame.camera());
		float alphaMul = viewedByCaster() ? visual.casterAlpha() : 1f;
		frame.draw(FxLayer.GLOW, canvas ->
				BladeMesh.draw(canvas, rel, forward, visual, reveal, alphaMul));
	}
}
