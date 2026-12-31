package com.touhoumod.client.fx;

import com.touhoumod.client.fx.shape.BeamShape;
import com.touhoumod.client.fx.shape.CutBeamShape;
import com.touhoumod.skill.shield.ShieldCut;
import com.touhoumod.client.fx.shape.DevilScopeShape;
import com.touhoumod.client.fx.shape.GlowOrbShape;
import com.touhoumod.client.fx.shape.MagicCircleShape;
import com.touhoumod.client.fx.shape.RuneRingShape;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.network.BeamCastPayload;
import com.touhoumod.skill.fx.BeamVisual;
import com.touhoumod.skill.fx.DevilScope;
import com.touhoumod.skill.fx.FxShapes;
import com.touhoumod.skill.fx.GlowOrb;
import com.touhoumod.skill.fx.RuneRings;
import net.minecraft.world.phys.Vec3;

import java.util.List;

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
		return chargeTicks + Math.max(visibleTicks, visual.scope().flapTicks());
	}

	@Override
	public void render(FxFrame frame, double age) {
		followShields(frame.partialTick());
		Vec3 rel = start.subtract(frame.camera());
		double beamScale = beamScale(age);
		float beamAlpha = viewedByCaster() ? visual.casterAlpha() : 1f;
		frame.draw(FxLayer.SOLID, canvas -> {
			// 마법진을 먼저(시전자에게 더 가깝다), 그다음 빔.
			MagicCircleShape.draw(canvas, rel.subtract(axis.scale(CIRCLE_OFFSET)), right, up, visual.circle(),
					age / 20.0, 1f);
			if (beamScale > 0.0 && cuts().isEmpty()) {
				BeamShape.draw(canvas, rel, axis, right, up, visual.layers(), radius * beamScale, length, beamAlpha);
			} else if (beamScale > 0.0) { // 방패에 가려진 부분은 그리지 않는다
				List<ShieldCut> local = cuts().stream().map(c -> c.moved(frame.camera().scale(-1.0))).toList();
				CutBeamShape.draw(canvas, rel, axis, right, up, visual.layers(), radius * beamScale, length, beamAlpha,
						local);
			}
		});
		frame.draw(FxLayer.GLOW, target -> {
			FxCanvas canvas = cuts().isEmpty() ? target : new CutCanvas(target, p -> ShieldCut.hidden(cuts(),
					p.add(frame.camera()), axis, p.subtract(rel).dot(axis)));
			drawRuneRings(canvas, rel, age, beamScale, beamAlpha);
			drawOrb(canvas, rel, age, beamScale, beamAlpha);
			drawScope(canvas, rel, age - chargeTicks);
		});
	}

	/** 빔 굵기 비율: 발사 전 0, 보이는 동안 1, 마지막 shrinkTicks 동안 1 → 0. */
	private double beamScale(double age) {
		if (age < chargeTicks) {
			return 0.0;
		}
		double remaining = chargeTicks + visibleTicks - age;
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

	/** 발사할 때 시전자 앞에 나타나는 악마 조준경 ({@link DevilScope}). 날개를 한 번 펄럭이고, 끝나는 순간 완전히 사라진다. */
	private void drawScope(FxCanvas canvas, Vec3 rel, double fireAge) {
		DevilScope scope = visual.scope();
		double remaining = scope.flapTicks() - fireAge;
		if (fireAge < 0.0 || remaining <= 0.0 || scope.sizeRatio() <= 0.0) {
			return;
		}
		// 위로 들었다가 아래로 내리친 뒤 제자리로
		double flap = Math.sin(fireAge / scope.flapTicks() * Math.PI * 2.0);
		float fade = (float) Math.min(1.0, remaining / Math.max(1, scope.fadeTicks()));
		// 벽이 가까워 빔이 짧으면 벽에 묻히지 않게 더 가까이
		Vec3 center = rel.add(axis.scale(Math.min(scope.distance(), length * 0.5)));
		DevilScopeShape.draw(canvas, center, axis, scope, radius * scope.sizeRatio(), flap,
				fade * (viewedByCaster() ? scope.casterAlpha() : 1f));
	}
}
