package com.touhoumod.client.fx;

import com.touhoumod.client.fx.shape.BeamShape;
import com.touhoumod.client.fx.shape.GlowOrbShape;
import com.touhoumod.client.fx.shape.MagicCircleShape;
import com.touhoumod.client.fx.shape.RuneRingShape;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.network.BeamCastPayload;
import com.touhoumod.skill.fx.BeamVisual;
import com.touhoumod.skill.fx.FxShapes;
import com.touhoumod.skill.fx.GlowOrb;
import com.touhoumod.skill.fx.RuneRings;
import net.minecraft.world.phys.Vec3;

/**
 * 빔 스킬 이펙트.
 * <ul>
 *   <li>시전 중: 마법진이 나타나 돌고, 마법진 중심에서 빛나는 구체가 점점 커진다.</li>
 *   <li>발사: 마법진에서 빔이 나가고, 구체가 커지며, 빔을 따라 룬 고리가 시작점 쪽부터 차례로 튀어나와 돈다.</li>
 *   <li>끝: 마지막 shrinkTicks 동안 빔, 고리, 구체가 함께 가늘어지며 사라진다. 마법진도 그때까지 남는다.</li>
 * </ul>
 * 시전자 화면에서는 빔, 고리, 구체를 반투명하게 그린다 (마법진은 선명하게).
 */
final class BeamEffect extends ClientEffect {
	/** 마법진을 빔 시작면보다 이만큼 시전자 쪽으로 띄운다 (겹쳐서 깜빡이지 않게). */
	private static final double CIRCLE_OFFSET = 0.05;

	private final BeamVisual visual;
	private final Vec3 start;
	private final Vec3 axis;
	private final Vec3 right;
	private final Vec3 up;
	private final double radius;
	private final double length;
	private final int chargeTicks;
	private final int visibleTicks;

	BeamEffect(BeamCastPayload payload, BeamVisual visual, boolean viewedByCaster) {
		super(payload.castId(), viewedByCaster);
		this.visual = visual;
		this.start = payload.start();
		this.axis = payload.direction().normalize();
		Vec3[] basis = FxShapes.perpendicularBasis(axis);
		this.right = basis[0];
		this.up = basis[1];
		this.radius = payload.radius();
		this.length = payload.length();
		this.chargeTicks = payload.chargeTicks();
		this.visibleTicks = payload.visibleTicks();
	}

	@Override
	public int durationTicks() {
		return chargeTicks + visibleTicks;
	}

	@Override
	public void render(FxFrame frame, double age) {
		Vec3 rel = start.subtract(frame.camera());
		double beamScale = beamScale(age);
		float beamAlpha = viewedByCaster() ? visual.casterAlpha() : 1f;
		frame.draw(FxLayer.SOLID, canvas -> {
			// 마법진을 먼저(시전자에게 더 가깝다), 그다음 빔을 안쪽 층부터.
			MagicCircleShape.draw(canvas, rel.subtract(axis.scale(CIRCLE_OFFSET)), right, up, visual.circle(),
					age / 20.0, 1f);
			if (beamScale > 0.0) {
				BeamShape.draw(canvas, rel, axis, right, up, visual.layers(), radius * beamScale, length, beamAlpha);
			}
		});
		frame.draw(FxLayer.GLOW, canvas -> {
			drawRuneRings(canvas, rel, age, beamScale, beamAlpha);
			drawOrb(canvas, rel, age, beamScale, beamAlpha);
		});
	}

	/** 빔 굵기 비율: 발사 전 0, 보이는 동안 1, 마지막 shrinkTicks 동안 1 → 0. */
	private double beamScale(double age) {
		if (age < chargeTicks) {
			return 0.0;
		}
		double remaining = durationTicks() - age;
		int shrink = visual.shrinkTicks();
		return shrink > 0 && remaining < shrink ? Math.max(0.0, remaining / shrink) : 1.0;
	}

	/** 빔을 따라 놓인 룬 고리들. 발사 뒤 시작점 쪽부터 차례로 튀어나오고, 빔이 가늘어질 때 같이 줄어든다. */
	private void drawRuneRings(FxCanvas canvas, Vec3 rel, double age, double beamScale,
			float alpha) {
		RuneRings rings = visual.runeRings();
		if (beamScale <= 0.0 || rings.count() <= 0) {
			return;
		}
		double fireAge = age - chargeTicks;
		for (int k = 0; k < rings.count(); k++) {
			double distance = rings.firstDistance() + k * rings.spacing();
			if (distance > length) {
				break;
			}
			double pop = Math.min(1.0, (fireAge - k * rings.staggerTicks()) / Math.max(1, rings.popTicks()));
			if (pop <= 0.0) {
				continue;
			}
			double eased = 1.0 - (1.0 - pop) * (1.0 - pop); // 빠르게 커졌다가 부드럽게 멈춘다
			double ringRadius = radius * rings.radiusRatio() * (0.55 + 0.45 * eased) * beamScale;
			double spin = rings.spinPerSecond() * fireAge / 20.0 * (k % 2 == 0 ? 1.0 : -1.0);
			int color = rings.colors().get(k % rings.colors().size());
			RuneRingShape.draw(canvas, rel.add(axis.scale(distance)), axis, right, up, rings, ringRadius, spin,
					color, alpha * (float) eased);
		}
	}

	/** 빔 시작점의 빛나는 구체. 시전 중에는 점점 커지고, 발사 순간 더 커지며, 빔과 함께 줄어든다. */
	private void drawOrb(FxCanvas canvas, Vec3 rel, double age, double beamScale,
			float alpha) {
		GlowOrb orb = visual.orb();
		double core;
		if (age < chargeTicks) {
			core = orb.chargeRadius() * Math.pow(Math.max(0.0, age / chargeTicks), 0.7);
		} else {
			double pop = Math.min(1.0, (age - chargeTicks) / Math.max(1, orb.popTicks()));
			core = (orb.chargeRadius() + (orb.fireRadius() - orb.chargeRadius()) * pop) * beamScale;
		}
		GlowOrbShape.draw(canvas, rel, core, core * orb.haloScale(), orb.coreColor(), orb.haloColor(), alpha);
	}
}
