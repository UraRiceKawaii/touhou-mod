package com.touhoumod.client.fx;

import com.touhoumod.client.cutscene.CutsceneDirector;
import com.touhoumod.client.fx.shape.EnergyBoltShape;
import com.touhoumod.client.fx.shape.GlowOrbShape;
import com.touhoumod.client.fx.shape.GroundRingShape;
import com.touhoumod.client.fx.shape.ImpactShape;
import com.touhoumod.client.fx.shape.LightBeamShape;
import com.touhoumod.client.fx.shape.MagicCircleShape;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.network.LeapMarkPayload;
import com.touhoumod.skill.fx.MagicCircle;
import com.touhoumod.util.Ticks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 도약 공격(호시노 "집중 돌파")의 에너지. 준비를 시작할 때부터 착륙 뒤까지 모두에게 보인다.
 * <ul>
 *   <li>떨어질 자리: 범위 테두리와 마법진, 피어오르는 빛, 착륙 순간에 맞춰 좁아지는 고리, 점점 굵어지는 빛기둥.</li>
 *   <li>시전자의 컷신: 하늘에 모인 에너지 덩어리가 꼬리를 끌며 내리꽂힌다 ({@link CutsceneDirector#fall}).</li>
 *   <li>다른 플레이어: 도약하는 시전자의 몸을 같은 에너지가 감싼다.</li>
 *   <li>착륙: 섬광, 부풀어 오르는 반구, 빛기둥, 땅을 따라 뻗는 빛살과 퍼지는 고리, 튀는 불똥.</li>
 * </ul>
 */
final class LeapMarkEffect extends ClientEffect {
	private static final int RGB = 0xFF4F96;
	private static final int BRIGHT_RGB = 0xFFE3F0;
	private static final int ACCENT_RGB = 0x7FE0FF;
	private static final double LIFT = 0.04;
	private static final int IMPACT_TICKS = 20;
	/** 시전자는 폭발 한가운데에서 1인칭으로 돌아오므로 폭발을 옅게 본다. */
	private static final float CASTER_IMPACT_ALPHA = 0.4f;
	/** 에너지 덩어리의 머리 반지름과 꼬리 길이 (블록): 컷신 / 도약하는 몸. */
	private static final double FALL_SIZE = 0.9;
	private static final double FALL_TAIL = 9.0;
	private static final double LEAP_SIZE = 0.55;
	private static final double LEAP_TAIL = 5.0;
	/** 몸이 이 속도(블록/틱)를 넘게 움직일 때만 도약 중으로 보고 꼬리를 그린다. */
	private static final double LEAP_SPEED = 0.25;

	private final int ownerId;
	private final int seed;
	private final Vec3 landing;
	private final double radius;
	private final int ticks;
	private final MagicCircle circle;

	LeapMarkEffect(LeapMarkPayload payload, boolean viewedByCaster) {
		super(payload.castId(), viewedByCaster);
		this.ownerId = payload.casterId();
		this.seed = payload.castId() % 1000;
		this.landing = payload.landing();
		this.radius = payload.radius();
		this.ticks = Math.max(1, payload.ticks());
		// MagicCircle(원 목록, 선 굵기, 룬 크기, 룬 굵기, 룬 자리, 그려지는 시간(초), 다음 원 간격(초))
		this.circle = new MagicCircle(List.of(
				new MagicCircle.Ring(radius * 0.92, RGB, 0.9, 0.62),
				new MagicCircle.Ring(radius * 0.66, BRIGHT_RGB, -1.3, 0.0),
				new MagicCircle.Ring(radius * 0.60, RGB, -1.3, 0.5),
				new MagicCircle.Ring(radius * 0.30, ACCENT_RGB, 2.2, 0.0)), 0.06, 0.16, 0.04, 0.28, 0.35, 0.1);
	}

	@Override
	public int durationTicks() {
		return ticks + IMPACT_TICKS;
	}

	@Override
	public void render(FxFrame frame, double age) {
		Vec3 center = landing.add(0.0, LIFT, 0.0).subtract(frame.camera());
		if (age >= ticks) {
			double k = (age - ticks) / IMPACT_TICKS;
			float mine = viewedByCaster() ? CASTER_IMPACT_ALPHA : 1f;
			frame.draw(FxLayer.GLOW, canvas -> drawImpact(canvas, center, k, mine));
			return;
		}
		frame.draw(FxLayer.GLOW, canvas -> {
			drawMark(canvas, center, age);
			CutsceneDirector.Fall fall = viewedByOwner() ? CutsceneDirector.fall(frame.partialTick()) : null;
			if (fall != null) {
				drawFall(canvas, frame, fall, age / Ticks.PER_SECOND);
			} else if (!viewedByCaster()) {
				drawLeap(canvas, frame, age / Ticks.PER_SECOND);
			}
		});
	}

	private boolean viewedByOwner() {
		return Minecraft.getInstance().player != null && Minecraft.getInstance().player.getId() == ownerId;
	}

	private void drawMark(FxCanvas canvas, Vec3 center, double age) {
		double k = age / ticks;
		double seconds = age / Ticks.PER_SECOND;
		float pulse = (float) (0.75 + 0.25 * Math.sin(age * 0.9));
		GroundRingShape.draw(canvas, center, radius, 0.22, RGB, pulse);
		GroundRingShape.draw(canvas, center, radius * 0.5, radius, RGB, 0.12f + 0.2f * (float) k);
		MagicCircleShape.draw(canvas, center, new Vec3(1.0, 0.0, 0.0), new Vec3(0.0, 0.0, 1.0), circle, seconds, 0.85f);
		GroundRingShape.draw(canvas, center, radius * (1.0 - k), 0.2, BRIGHT_RGB, 0.95f);
		ImpactShape.motes(canvas, center, radius, 34, seed, seconds, BRIGHT_RGB, ACCENT_RGB, 0.8f);
		double width = 0.3 + 0.9 * k * k;
		LightBeamShape.draw(canvas, center, 16.0, width * 0.18, width, FxCanvas.argb(BRIGHT_RGB, 0.6f),
				FxCanvas.argb(RGB, 0.35f));
	}

	/** 컷신: 하늘에 에너지가 모였다가 떨어진다. */
	private void drawFall(FxCanvas canvas, FxFrame frame, CutsceneDirector.Fall fall, double seconds) {
		Vec3 at = fall.position().subtract(frame.camera());
		if (fall.charge() < 1.0) {
			double size = FALL_SIZE * (0.15 + 0.85 * fall.charge());
			ImpactShape.gather(canvas, at, 5.0, 36, seed, seconds, BRIGHT_RGB, ACCENT_RGB, (float) fall.charge());
			EnergyBoltShape.draw(canvas, at, fall.direction(), 0.0, size, BRIGHT_RGB, RGB, ACCENT_RGB, seconds, 1f);
			return;
		}
		EnergyBoltShape.draw(canvas, at, fall.direction(), FALL_TAIL, FALL_SIZE, BRIGHT_RGB, RGB, ACCENT_RGB, seconds, 1f);
	}

	/** 다른 플레이어 화면: 날아가는 시전자의 몸을 감싸는 에너지. */
	private void drawLeap(FxCanvas canvas, FxFrame frame, double seconds) {
		ClientLevel level = Minecraft.getInstance().level;
		Entity owner = level == null ? null : level.getEntity(ownerId);
		if (owner == null) {
			return;
		}
		Vec3 motion = owner.position().subtract(owner.xOld, owner.yOld, owner.zOld);
		if (motion.length() < LEAP_SPEED) {
			return;
		}
		// 화면에 그려지는 몸과 같은 자리
		Vec3 body = new Vec3(owner.xOld, owner.yOld, owner.zOld).add(motion.scale(frame.partialTick())).add(0.0, owner.getBbHeight() * 0.5, 0.0).subtract(frame.camera());
		EnergyBoltShape.draw(canvas, body, motion.normalize(), LEAP_TAIL, LEAP_SIZE, BRIGHT_RGB, RGB, ACCENT_RGB, seconds, 0.75f);
	}

	/** @param k 폭발이 진행된 정도 (0~1) */
	private void drawImpact(FxCanvas canvas, Vec3 center, double k, float mine) {
		float fade = (float) (1.0 - k) * mine;
		double eased = 1.0 - Math.pow(1.0 - k, 3.0);
		for (int i = 0; i < 3; i++) { // 땅을 따라 퍼지는 고리 세 겹
			double local = (k - i * 0.12) / (1.0 - i * 0.12);
			if (local > 0.0) {
				double spread = 1.0 - Math.pow(1.0 - local, 3.0);
				GroundRingShape.draw(canvas, center, radius * 1.15 * spread, 1.1 - 0.25 * i, i == 1 ? ACCENT_RGB : RGB,
						(float) (1.0 - local) * mine * 0.9f);
				GroundRingShape.draw(canvas, center, radius * 1.15 * spread, 0.3, BRIGHT_RGB, (float) (1.0 - local) * mine);
			}
		}
		ImpactShape.rays(canvas, center, radius * 0.7 * eased * k, radius * (0.5 + 0.65 * eased), 22, seed, BRIGHT_RGB, fade);
		ImpactShape.dome(canvas, center, radius * (0.25 + 0.75 * eased), RGB, BRIGHT_RGB, fade * fade * 0.75f);
		ImpactShape.sparks(canvas, center, 7.0, 46, seed, k * IMPACT_TICKS / Ticks.PER_SECOND, BRIGHT_RGB, ACCENT_RGB, fade);
		double width = 2.6 * (1.0 - eased) + 0.1;
		LightBeamShape.draw(canvas, center, 18.0, width * 0.35, width, FxCanvas.argb(BRIGHT_RGB, fade * 0.9f),
				FxCanvas.argb(RGB, fade * 0.6f));
		if (k < 0.35) { // 닿는 순간의 섬광
			float flash = (float) (1.0 - k / 0.35) * mine;
			GlowOrbShape.draw(canvas, center.add(0.0, 0.6, 0.0), 0.6 + 1.2 * k, 3.2 + 3.0 * k, BRIGHT_RGB, RGB, flash);
		}
	}
}
