package com.touhoumod.client.fx;

import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.fx.shape.EyeShape;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.network.RopeFxPayload;
import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.skill.fx.RopeVisual;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * 밧줄과 밧줄 끝의 눈 ({@link RopeVisual}, 코이시 "캐치 앤드 로즈"). 서버가 {@link RopeFxPayload}로 상태를 알려 준다.
 *
 * <ul>
 *   <li>던짐: 시전자 손에서 날아가는 끝까지 출렁이는 밧줄. 끝에는 눈꺼풀이 감긴 동그란 보라색 눈.</li>
 *   <li>맞음: 끝이 대상 앞에 붙고, 눈이 번쩍 떠지며 짧게 빛난다. 끌어당기는 동안 밧줄은 팽팽하고 눈은 대상을 바라본다.</li>
 *   <li>끝남: 밧줄과 눈이 잠깐 흐려지며 사라진다.</li>
 * </ul>
 * 시전자 화면(1인칭)에서는 시야를 가리지 않게 {@link RopeVisual#casterAlpha()} 비율로 반투명하게 그린다.
 */
public final class RopeEffects {
	/** 밧줄을 나누는 마디 수. */
	private static final int SEGMENTS = 24;
	/** 날아가는 동안 밧줄이 출렁이는 물결 수. */
	private static final double WAVES = 2.5;
	/** 오래 남아 있는 밧줄을 지우는 시간 (서버가 끝을 못 보낸 경우 대비, 틱). */
	private static final double MAX_AGE_TICKS = 20 * 10;

	/** 밧줄 하나의 클라이언트 상태. */
	private static final class Rope {
		final RopeVisual visual;
		final int casterId;
		final Vec3 origin;
		final Vec3 direction;
		final float stepPerTick;
		final float range;
		final double launchTime;
		int targetId = -1;
		double attachTime = Double.NaN;
		double endTime = Double.NaN;
		/** 끝나는 순간 끝 위치 (사라지는 동안 그 자리에). */
		Vec3 endTip;
		/** 마지막으로 그린 끝 위치. */
		Vec3 lastTip;

		Rope(RopeVisual visual, int casterId, Vec3 origin, Vec3 direction, float stepPerTick, float range,
				double launchTime) {
			this.visual = visual;
			this.casterId = casterId;
			this.origin = origin;
			this.direction = direction.normalize();
			this.stepPerTick = stepPerTick;
			this.range = range;
			this.launchTime = launchTime;
			this.lastTip = origin;
		}
	}

	private static final Map<Integer, Rope> ROPES = new HashMap<>();

	private RopeEffects() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(RopeFxPayload.TYPE, (payload, context) -> receive(payload));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(ROPES::clear));
		FxRender.register(RopeEffects::render);
	}

	private static void receive(RopeFxPayload payload) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return;
		}
		double now = level.getGameTime();
		switch (payload.state()) {
			case RopeFxPayload.LAUNCH -> {
				RopeVisual visual = FxVisual.get(payload.visual(), RopeVisual.class);
				if (visual != null) {
					ROPES.put(payload.castId(), new Rope(visual, payload.casterId(), payload.origin(),
							payload.direction(), payload.stepPerTick(), payload.range(), now));
				}
			}
			case RopeFxPayload.ATTACH -> {
				Rope rope = ROPES.get(payload.castId());
				if (rope != null) {
					rope.targetId = payload.targetId();
					rope.attachTime = now;
				}
			}
			case RopeFxPayload.END -> {
				Rope rope = ROPES.get(payload.castId());
				if (rope != null && Double.isNaN(rope.endTime)) {
					rope.endTime = now;
					rope.endTip = rope.targetId >= 0 ? rope.lastTip : payload.origin();
				}
			}
			default -> {
			}
		}
	}

	private static void render(FxFrame frame) {
		if (ROPES.isEmpty()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null) {
			ROPES.clear();
			return;
		}
		float pt = frame.partialTick();
		double now = level.getGameTime() + pt;
		Iterator<Rope> it = ROPES.values().iterator();
		while (it.hasNext()) {
			Rope rope = it.next();
			RopeVisual v = rope.visual;
			if (!Double.isNaN(rope.endTime) && now - rope.endTime > v.fadeTicks()
					|| now - rope.launchTime > MAX_AGE_TICKS) {
				it.remove();
				continue;
			}
			draw(frame, mc, level, rope, now, pt);
		}
	}

	private static void draw(FxFrame frame, Minecraft mc, ClientLevel level, Rope rope, double now, float pt) {
		RopeVisual v = rope.visual;
		Entity caster = level.getEntity(rope.casterId);
		Entity target = rope.targetId >= 0 ? level.getEntity(rope.targetId) : null;
		boolean attached = !Double.isNaN(rope.attachTime);
		boolean ended = !Double.isNaN(rope.endTime);

		// 밧줄 끝 (월드 좌표)
		Vec3 tip;
		Vec3 targetCenter = null;
		if (ended) {
			tip = rope.endTip;
		} else if (attached && target != null) {
			targetCenter = target.getPosition(pt).add(0.0, target.getBbHeight() * 0.55, 0.0);
			Vec3 hand = hand(mc, caster, rope, pt);
			Vec3 toCaster = hand.subtract(targetCenter);
			double gap = target.getBbWidth() * 0.5 + v.eyeSize() * 0.7;
			tip = toCaster.lengthSqr() > gap * gap ? targetCenter.add(toCaster.normalize().scale(gap)) : targetCenter;
		} else if (attached) {
			tip = rope.lastTip;
		} else {
			double flown = Math.min(rope.range, rope.stepPerTick * (now - rope.launchTime));
			tip = rope.origin.add(rope.direction.scale(flown));
		}
		rope.lastTip = tip;
		if (target != null && targetCenter == null) {
			targetCenter = target.getPosition(pt).add(0.0, target.getBbHeight() * 0.55, 0.0);
		}

		boolean caster1p = caster == mc.player && mc.options.getCameraType().isFirstPerson()
				&& !CameraControl.isDetached();
		float alpha = caster1p ? v.casterAlpha() : 1.0f;
		if (ended) {
			alpha *= (float) Mth.clamp(1.0 - (now - rope.endTime) / Math.max(1, v.fadeTicks()), 0.0, 1.0);
		}
		if (alpha <= 0.01f) {
			return;
		}

		Vec3 camera = frame.camera();
		Vec3 hand = hand(mc, caster, rope, pt).subtract(camera);
		Vec3 end = tip.subtract(camera);
		// 날아가는 동안 출렁이고, 걸린 뒤에는 팽팽하게 (출렁임이 빠르게 잦아든다)
		double slack = attached ? Math.max(0.0, 1.0 - (now - rope.attachTime) / 4.0) : 1.0;
		drawRope(frame, hand, end, v, now, slack, alpha);

		// 밧줄 끝의 눈
		double openness = 0.0;
		double flash = 0.0;
		if (attached) {
			double since = now - rope.attachTime;
			openness = Mth.clamp(since / Math.max(1, v.openTicks()), 0.0, 1.0);
			openness = 1.0 - (1.0 - openness) * (1.0 - openness); // 번쩍 떠지게 (처음에 빠름)
			flash = Mth.clamp(1.0 - since / Math.max(1, v.flashTicks()), 0.0, 1.0);
		}
		Vec3 lookAt = targetCenter == null ? null : targetCenter.subtract(camera);
		drawEye(frame, end, lookAt, v, openness, flash, alpha);
	}

	/** 밧줄이 시작하는 손 위치 (월드 좌표). 시전자가 안 보이면 던진 위치. */
	private static Vec3 hand(Minecraft mc, Entity caster, Rope rope, float pt) {
		if (caster == null) {
			return rope.origin;
		}
		if (caster == mc.player && mc.options.getCameraType().isFirstPerson() && !CameraControl.isDetached()) {
			Vec3 look = caster.getViewVector(pt);
			Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
			right = right.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
			return caster.getEyePosition(pt).add(look.scale(0.5)).add(right.scale(0.3)).add(0.0, -0.3, 0.0);
		}
		float yaw = caster instanceof LivingEntity living ? Mth.rotLerp(pt, living.yBodyRotO, living.yBodyRot)
				: caster.getYRot();
		double rad = Math.toRadians(yaw);
		Vec3 forward = new Vec3(-Math.sin(rad), 0.0, Math.cos(rad));
		Vec3 right = new Vec3(-Math.cos(rad), 0.0, -Math.sin(rad));
		return caster.getPosition(pt).add(0.0, caster.getBbHeight() * 0.55, 0.0).add(right.scale(0.35))
				.add(forward.scale(0.25));
	}

	/** 손에서 끝까지 카메라를 향한 띠 (가운데 진한 줄 + 둘레 빛). */
	private static void drawRope(FxFrame frame, Vec3 from, Vec3 to, RopeVisual v, double time, double slack,
			float alpha) {
		Vec3 axis = to.subtract(from);
		double length = axis.length();
		if (length < 1.0E-3) {
			return;
		}
		Vec3 dir = axis.scale(1.0 / length);
		Vec3 mid = from.add(to).scale(0.5);
		Vec3 wobble = dir.cross(mid.scale(-1.0)); // 카메라에서 볼 때 옆으로 출렁이는 방향
		wobble = wobble.lengthSqr() < 1.0E-9 ? new Vec3(0.0, 1.0, 0.0) : wobble.normalize();
		Vec3[] points = new Vec3[SEGMENTS + 1];
		for (int i = 0; i <= SEGMENTS; i++) {
			double s = (double) i / SEGMENTS;
			double wave = Math.sin(s * Math.PI * 2.0 * WAVES - time * 0.9) * Math.sin(Math.PI * s);
			points[i] = from.add(axis.scale(s)).add(wobble.scale(wave * v.waveSize() * slack));
		}
		int glow = FxCanvas.argb(v.glowColor(), 0.35f * alpha);
		int core = FxCanvas.argb(v.ropeColor(), alpha);
		frame.draw(FxLayer.GLOW, canvas -> strip(canvas, points, v.glowWidth(), glow));
		frame.draw(FxLayer.SOLID, canvas -> strip(canvas, points, v.ropeWidth(), core));
	}

	/** 점들을 잇는 카메라를 향한 띠. */
	private static void strip(FxCanvas canvas, Vec3[] points, double width, int argb) {
		double half = width * 0.5;
		for (int i = 0; i < points.length - 1; i++) {
			Vec3 a = points[i];
			Vec3 b = points[i + 1];
			Vec3 side = b.subtract(a).cross(a.add(b).scale(-0.5));
			if (side.lengthSqr() < 1.0E-12) {
				continue;
			}
			side = side.normalize().scale(half);
			canvas.quad(a.subtract(side), b.subtract(side), b.add(side), a.add(side), argb);
		}
	}

	/**
	 * 동그란 보라색 눈알. openness 0 = 눈꺼풀이 감김 (곡선), 1 = 다 뜸 (흰자 + 눈동자). lookAt이 있으면 눈동자가 그쪽을 본다.
	 * flash(1 → 0) 동안 눈알 둘레가 번쩍 빛난다.
	 */
	private static void drawEye(FxFrame frame, Vec3 center, Vec3 lookAt, RopeVisual v, double openness,
			double flash, float alpha) {
		Vec3 front = center.scale(-1.0);
		if (front.lengthSqr() < 1.0E-6) {
			return;
		}
		front = front.normalize();
		Vec3 right = new Vec3(0.0, 1.0, 0.0).cross(front);
		right = right.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
		Vec3 up = front.cross(right).normalize();
		EyeShape.Frame f = new EyeShape.Frame(center, right, up, front);
		double r = v.eyeSize() * 0.5;
		double halfW = r * 0.8;
		double halfH = r * 0.5;

		// 눈동자가 볼 방향 (눈 평면에 투영)
		double px = 0.0;
		double py = 0.0;
		if (lookAt != null && openness > 0.0) {
			Vec3 to = lookAt.subtract(center);
			double x = to.dot(right);
			double y = to.dot(up);
			double len = Math.sqrt(x * x + y * y);
			if (len > 1.0E-4) {
				double reach = halfW * 0.4;
				px = x / len * reach;
				py = y / len * Math.min(reach, halfH * 0.35);
			}
		}
		double eyeOpen = openness;
		double lookX = px;
		double lookY = py;
		frame.draw(FxLayer.SOLID, canvas -> {
			EyeShape.disk(canvas, f, 0.0, 0.0, 0.0, r * 1.08, FxCanvas.argb(v.rimColor(), alpha));
			EyeShape.disk(canvas, f, 0.004, 0.0, 0.0, r, FxCanvas.argb(v.eyeballColor(), alpha));
			if (eyeOpen < 0.15) {
				EyeShape.closedLid(canvas, f, 0.008, halfW, r * 0.18, r * 0.09, 4, r * 0.22,
						FxCanvas.argb(v.lidColor(), alpha));
			} else {
				EyeShape.almond(canvas, f, 0.008, halfW * 1.06, halfH * 1.06, eyeOpen, r * 0.05,
						FxCanvas.argb(v.lidColor(), alpha));
				EyeShape.almond(canvas, f, 0.012, halfW, halfH, eyeOpen, 0.0, FxCanvas.argb(v.scleraColor(), alpha));
				EyeShape.clippedDisk(canvas, f, 0.016, lookX, lookY, halfH * 0.75, halfW, halfH, eyeOpen,
						FxCanvas.argb(v.pupilColor(), alpha));
			}
		});
		if (flash > 0.0) {
			float glowAlpha = (float) (flash * alpha);
			frame.draw(FxLayer.GLOW, canvas -> EyeShape.glow(canvas, f, 0.02, r * v.flashSize() * (0.6 + 0.4 * flash),
					FxCanvas.argb(v.flashColor(), glowAlpha), FxCanvas.argb(v.flashColor(), 0.0f)));
		}
	}
}
