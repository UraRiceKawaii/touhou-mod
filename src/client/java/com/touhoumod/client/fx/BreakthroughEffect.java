package com.touhoumod.client.fx;

import com.touhoumod.client.breakthrough.BreakthroughClient;
import com.touhoumod.client.fx.shape.EnergyBoltShape;
import com.touhoumod.client.fx.shape.GlowOrbShape;
import com.touhoumod.client.fx.shape.HorusMarkShape;
import com.touhoumod.client.fx.shape.ImpactShape;
import com.touhoumod.client.fx.shape.LightBeamShape;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.network.BreakthroughPayload.Phase;
import com.touhoumod.network.BreakthroughPayload;
import com.touhoumod.util.Ticks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

/**
 * 집중 돌파(호시노)의 모든 그림. 호시노의 문양({@link HorusMarkShape})을 기본으로, 흰색과 분홍색 에너지로 그린다. 모두에게 보인다.
 * <ul>
 *   <li>준비: 발밑에 문양이 펼쳐지고, 머리 위에 에너지가 모인다.</li>
 *   <li>뛰어오름: 빛줄기가 하늘(천장)로 솟고, 문양이 퍼지며 에너지가 튄다.</li>
 *   <li>움직이는 동안: 바닥의 문양만 남아 지형을 따라 움직인다. 바깥 고리가 데미지 범위다.</li>
 *   <li>고정: 문양의 색이 진해지고, 위에 늘어선 문양들을 뚫고 에너지가 수직으로 떨어진다. 천장이 있으면 천장 바로 아래에서 시작한다.</li>
 *   <li>착륙: 섬광과 반구, 퍼지는 문양, 땅을 따라 뻗는 빛살, 튀는 불똥.</li>
 * </ul>
 */
final class BreakthroughEffect extends ClientEffect {
	private static final int WHITE = 0xFFFFFF;
	private static final int PALE = 0xFFE3EE;
	private static final int PINK = 0xFF7FAE;
	private static final int DEEP = 0xFF2F7A;

	private static final HorusMarkShape.Colors CALM = new HorusMarkShape.Colors(FxCanvas.argb(WHITE, 0.8f),
			FxCanvas.argb(0xFF8FB4, 1f), FxCanvas.argb(PINK, 0.5f));
	private static final HorusMarkShape.Colors ALERT = new HorusMarkShape.Colors(FxCanvas.argb(0xFFB3CF, 0.95f),
			FxCanvas.argb(DEEP, 1f), FxCanvas.argb(DEEP, 0.85f));

	private static final double LIFT = 0.05;
	private static final int LEAP_TICKS = 14;
	private static final int IMPACT_TICKS = 24;
	/** 끝났다는 소식을 못 받았을 때 지우는 시간 (틱). */
	private static final int LONGEST_TICKS = 300;
	/** 표시가 새로 받은 위치까지 가는 시간 (틱). 조금 길게 잡아 도착 간격이 흔들려도 끊기지 않게. */
	private static final double FOLLOW_TICKS = 2.0;
	/** 준비할 때 에너지가 모이는 높이 (블록). */
	private static final double GATHER_HEIGHT = 5.5;
	/** 시전자는 폭발 한가운데에서 1인칭으로 돌아오므로 폭발을 옅게 본다. */
	private static final float CASTER_IMPACT_ALPHA = 0.4f;
	/** 떨어지기 전에 하늘에 머무는 비율. */
	private static final double HANG = 0.25;

	private final int seed;
	private final double radius;
	private final float yaw;
	private final ClientLevel level;
	private final long startTime;
	private final GroundDrape drape = new GroundDrape();

	private Phase phase;
	private double phaseStart;
	private int phaseTicks;
	private double headroom;
	/** 뛰어오른 자리와 그 위의 천장까지 높이. */
	private Vec3 origin;
	private double originHeadroom;

	/** 표시의 실제 위치, 화면에 보이는 위치, 이번 움직임의 시작. */
	private Vec3 mark;
	private Vec3 shown;
	private Vec3 moveFrom;
	private double moveStart;
	private double lastAge;

	BreakthroughEffect(BreakthroughPayload payload, ClientLevel level, boolean viewedByCaster) {
		super(payload.castId(), viewedByCaster);
		this.level = level;
		this.startTime = level.getGameTime();
		this.seed = payload.castId() % 1000;
		this.radius = payload.radius();
		this.yaw = payload.yaw();
		this.mark = this.shown = this.moveFrom = this.origin = payload.position();
		this.originHeadroom = payload.headroom();
		enter(payload);
	}

	/** 다음 단계로 넘어간다. */
	void enter(BreakthroughPayload payload) {
		phase = payload.phase();
		phaseStart = level.getGameTime() - startTime;
		phaseTicks = Math.max(1, payload.ticks());
		headroom = payload.headroom();
		if (phase == Phase.AIR) {
			origin = payload.position();
			originHeadroom = headroom;
		}
		move(payload.position());
	}

	void move(Vec3 to) {
		moveFrom = shown;
		moveStart = lastAge;
		mark = to;
	}

	@Override
	public int durationTicks() {
		return phase == Phase.LAND ? (int) phaseStart + IMPACT_TICKS : LONGEST_TICKS;
	}

	@Override
	public void render(FxFrame frame, double age) {
		lastAge = age;
		if (BreakthroughClient.owns(castId())) { // 내 표시는 입력에 바로 반응하는 쪽을 그린다
			mark = BreakthroughClient.position();
			shown = BreakthroughClient.shown(frame.partialTick());
		} else {
			shown = phase == Phase.LAND ? mark : moveFrom.lerp(mark, Math.clamp((age - moveStart) / FOLLOW_TICKS, 0.0, 1.0));
		}
		drape.update(level, mark);
		HorusMarkShape.Ground ground = (x, z) -> drape.at(shown.x + x, shown.z + z);
		Vec3 center = shown.add(0.0, LIFT, 0.0).subtract(frame.camera());
		double inPhase = Math.max(0.0, age - phaseStart);
		double k = Math.min(1.0, inPhase / phaseTicks);
		double seconds = age / Ticks.PER_SECOND;
		frame.draw(FxLayer.GLOW, canvas -> {
			switch (phase) {
				case WINDUP -> windup(canvas, center, ground, k, seconds);
				case AIR -> {
					marker(canvas, center, ground, CALM, 0.10f);
					if (inPhase < LEAP_TICKS) {
						leap(canvas, origin.add(0.0, LIFT, 0.0).subtract(frame.camera()), inPhase / LEAP_TICKS, seconds);
					}
				}
				case FIXED -> {
					float pulse = (float) (0.85 + 0.15 * Math.sin(inPhase * 1.4));
					marker(canvas, center, ground, ALERT.fade(pulse), 0.30f);
					fall(canvas, center, k, seconds);
				}
				case LAND -> impact(canvas, center, ground, Math.min(1.0, inPhase / IMPACT_TICKS),
						viewedByCaster() && Minecraft.getInstance().options.getCameraType().isFirstPerson() ? CASTER_IMPACT_ALPHA : 1f);
			}
		});
	}

	private void marker(FxCanvas canvas, Vec3 center, HorusMarkShape.Ground ground, HorusMarkShape.Colors colors,
			float inside) {
		HorusMarkShape.disc(canvas, center, radius, ground, FxCanvas.argb(colors.line(), inside * 0.4f),
				FxCanvas.argb(colors.line(), inside));
		HorusMarkShape.draw(canvas, center, radius, yaw, ground, colors);
	}

	/** 준비: 문양이 돌면서 펼쳐지고, 위에 에너지가 모인다. */
	private void windup(FxCanvas canvas, Vec3 center, HorusMarkShape.Ground ground, double k, double seconds) {
		double open = 1.0 - Math.pow(1.0 - Math.min(1.0, k / 0.7), 3.0);
		HorusMarkShape.draw(canvas, center, radius * open, yaw + 90.0 * (1.0 - open), ground, CALM.fade((float) open));
		ImpactShape.motes(canvas, center, radius * open, 30, seed, seconds, WHITE, PINK, 0.8f);
		double height = Math.min(GATHER_HEIGHT, originHeadroom - 0.6);
		Vec3 sky = center.add(0.0, height, 0.0);
		ImpactShape.gather(canvas, sky, 4.5, 40, seed, seconds, PALE, PINK, (float) k);
		GlowOrbShape.draw(canvas, sky, 0.12 + 0.28 * k, 0.5 + 1.3 * k, WHITE, PINK, 0.9f * (float) k);
		HorusMarkShape.draw(canvas, sky, 1.5 * k, yaw - seconds * 200.0, HorusMarkShape.Ground.FLAT, CALM.fade((float) k));
	}

	/** 뛰어오름: 몸 대신 빛줄기가 솟고 에너지가 사방으로 튄다. @param k 진행된 정도 (0~1) */
	private void leap(FxCanvas canvas, Vec3 center, double k, double seconds) {
		float fade = (float) (1.0 - k);
		double eased = 1.0 - Math.pow(1.0 - k, 3.0);
		double top = originHeadroom;
		double width = 1.8 * (1.0 - eased) + 0.05;
		LightBeamShape.draw(canvas, center, top, width * 0.35, width, FxCanvas.argb(WHITE, fade * 0.9f),
				FxCanvas.argb(PINK, fade * 0.6f));
		double head = Math.min(top, 1.0 + 26.0 * k);
		if (head < top) {
			EnergyBoltShape.draw(canvas, center.add(0.0, head, 0.0), new Vec3(0.0, 1.0, 0.0), Math.min(6.0, head), 0.6, WHITE,
					PINK, PALE, seconds, fade);
		}
		for (int i = 0; i < 2; i++) { // 솟은 자리를 따라 떠오르며 퍼지는 문양
			HorusMarkShape.draw(canvas, center.add(0.0, Math.min(top * 0.8, (1.5 + 2.5 * i) * eased), 0.0),
					(0.8 + 1.6 * eased) * (1.0 - 0.3 * i), yaw + 120.0 * eased * (i == 0 ? 1 : -1), HorusMarkShape.Ground.FLAT,
					CALM.fade(fade));
		}
		ImpactShape.rays(canvas, center, radius * 0.4 * eased, radius * (0.4 + 0.6 * eased), 18, seed + 7, WHITE, fade);
		ImpactShape.sparks(canvas, center, 6.5, 44, seed + 7, k * LEAP_TICKS / Ticks.PER_SECOND, WHITE, PINK, fade);
	}

	/** 고정된 뒤: 위에서 바닥까지 이어지는 빛줄기, 그 사이에 늘어선 문양, 떨어지는 에너지. */
	private void fall(FxCanvas canvas, Vec3 center, double k, double seconds) {
		double top = Math.max(1.0, headroom - 0.3);
		double width = 0.25 + 1.0 * k * k;
		LightBeamShape.draw(canvas, center, top, width * 0.25, width, FxCanvas.argb(WHITE, 0.75f), FxCanvas.argb(PINK, 0.45f));
		double drop = Math.pow(Math.max(0.0, (k - HANG) / (1.0 - HANG)), 1.7);
		double head = top * (1.0 - drop);
		for (int i = 1; i <= 4; i++) {
			double height = top * i / 4.5;
			float open = (float) Math.clamp(k * 6.0 - (4 - i) * 0.5, 0.0, 1.0);
			double passed = Math.clamp((height - head) / 3.0, 0.0, 1.0); // 에너지가 지나가면 퍼지며 사라진다
			HorusMarkShape.draw(canvas, center.add(0.0, height, 0.0), (1.1 + 0.15 * i) * open * (1.0 + 0.9 * passed),
					yaw + seconds * (i % 2 == 0 ? 160.0 : -160.0), HorusMarkShape.Ground.FLAT,
					CALM.fade(open * (float) (1.0 - passed)));
		}
		Vec3 at = center.add(0.0, head, 0.0);
		if (drop <= 0.0) {
			ImpactShape.gather(canvas, at, 3.5, 30, seed, seconds, PALE, PINK, (float) Math.min(1.0, k * 6.0));
		}
		EnergyBoltShape.draw(canvas, at, new Vec3(0.0, -1.0, 0.0), Math.min(9.0, top - head), 0.8, WHITE, PINK, PALE, seconds, 1f);
	}

	/** 착륙. @param k 진행된 정도 (0~1) */
	private void impact(FxCanvas canvas, Vec3 center, HorusMarkShape.Ground ground, double k, float mine) {
		float fade = (float) (1.0 - k) * mine;
		double eased = 1.0 - Math.pow(1.0 - k, 3.0);
		marker(canvas, center, ground, ALERT.fade(fade), 0.45f * fade);
		HorusMarkShape.draw(canvas, center.add(0.0, 0.1, 0.0), radius * (0.3 + 0.95 * eased), yaw, HorusMarkShape.Ground.FLAT,
				CALM.fade(fade));
		HorusMarkShape.draw(canvas, center.add(0.0, 0.4 + Math.min(2.5, headroom * 0.5) * eased, 0.0), radius * (0.2 + 0.5 * eased),
				yaw + 140.0 * eased, HorusMarkShape.Ground.FLAT, CALM.fade(fade * 0.8f));
		ImpactShape.rays(canvas, center, radius * 0.7 * eased * k, radius * (0.5 + 0.6 * eased), 24, seed, WHITE, fade);
		ImpactShape.dome(canvas, center, Math.min(headroom, radius) * (0.25 + 0.75 * eased), PINK, WHITE, fade * fade * 0.7f);
		ImpactShape.sparks(canvas, center, 7.5, 60, seed, k * IMPACT_TICKS / Ticks.PER_SECOND, WHITE, PINK, fade);
		double width = 2.6 * (1.0 - eased) + 0.1;
		LightBeamShape.draw(canvas, center, headroom, width * 0.35, width, FxCanvas.argb(WHITE, fade * 0.9f),
				FxCanvas.argb(PINK, fade * 0.6f));
		if (k < 0.35) { // 닿는 순간의 섬광
			float flash = (float) (1.0 - k / 0.35) * mine;
			GlowOrbShape.draw(canvas, center.add(0.0, 0.6, 0.0), 0.6 + 1.2 * k, 3.2 + 3.0 * k, WHITE, PINK, flash);
		}
	}
}
