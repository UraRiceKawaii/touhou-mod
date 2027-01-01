package com.touhoumod.client.drive;

import com.touhoumod.client.fx.InvisibleClient;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.network.DriveView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import com.touhoumod.client.fx.shape.EnergyBoltShape;
import com.touhoumod.skill.lemuen.DriveSkill;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** 주행 이펙트: 드리프트와 브레이크의 바퀴 자국, 연기, 소리, 빠를 때의 바람 줄기, 순간부스트의 불꽃. 모든 휠체어에 같이 나온다. */
final class DriveFx {
	/** 바퀴가 땅에 닿는 자리 (옆으로, 뒤로. 블록). */
	private static final double WHEEL_SIDE = 0.84;
	private static final double WHEEL_BACK = 0.08;
	private static final double MARK_HALF_WIDTH = 0.06;
	private static final int MARK_TICKS = 60;
	private static final int MAX_MARKS = 600;
	private static final int TIRE_SOUND_INTERVAL = 4;

	/** 바퀴 자국 한 토막. */
	private record Mark(ClientLevel level, Vec3 from, Vec3 to, long time) {
	}

	private static final Deque<Mark> MARKS = new ArrayDeque<>();
	/** 엔티티 id → 지난 틱 두 바퀴가 닿은 자리 (드리프트 중일 때만). */
	private static final Map<Integer, Vec3[]> LAST = new HashMap<>();
	private static final Set<Integer> BOOSTING = new HashSet<>();
	private static final Set<Integer> BRAKING = new HashSet<>();

	private static final int WHITE = 0xFFFFFF;
	private static final int PINK = 0xFF6FB8;
	private static final int LIGHT_PINK = 0xFFC8E6;
	private static final DustParticleOptions PINK_DUST = new DustParticleOptions(0xFF9AD0, 1.0f);

	/** 이 속도(최고 속도 비율)부터 바람 줄기가 생긴다. */
	private static final double WIND_FROM = 0.55;
	private static final double WIND_TICKS = 7.0;

	/** 허공에 잠깐 남는 바람 줄기 하나. */
	private record Wind(ClientLevel level, Vec3 at, Vec3 direction, double length, int color, long time) {
	}

	private static final Deque<Wind> WINDS = new ArrayDeque<>();

	/** 더 이상 주행 중이 아니다: 다음 주행에서 소리와 자국이 처음부터 시작하게 지운다. */
	static void forget(int id) {
		LAST.remove(id);
		BOOSTING.remove(id);
		BRAKING.remove(id);
	}

	private DriveFx() {
	}

	static void register() {
		FxRender.register(DriveFx::render);
	}

	static void tick(LivingEntity driver, DriveView view) {
		Minecraft mc = Minecraft.getInstance();
		if (!(driver.level() instanceof ClientLevel level) || InvisibleClient.hiddenFromMe(driver)) {
			return;
		}
		int id = driver.getId();
		if (view.boosting()) {
			if (BOOSTING.add(id) && driver != mc.player) { // 내 것은 시작하는 순간 바로 낸다
				boost(driver, view);
			}
			boostTrail(level, driver, view);
		} else {
			BOOSTING.remove(id);
		}
		wind(level, driver, view);
		if (!view.braking() || !driver.onGround()) {
			BRAKING.remove(id);
		} else if (BRAKING.add(id)) { // 밟는 순간: 브레이크가 물리는 소리
			sound(level, driver, SoundEvents.IRON_TRAPDOOR_CLOSE, 0.5f, 1.5f);
			sound(level, driver, SoundEvents.GRINDSTONE_USE, 0.6f, 1.15f);
		}
		if (!view.drifting() && !view.braking() || !driver.onGround()) {
			LAST.remove(id);
			return;
		}
		Vec3[] now = {wheel(driver, view, -1.0), wheel(driver, view, 1.0)};
		Vec3[] last = LAST.put(id, now);
		for (int i = 0; i < 2; i++) {
			if (last != null && last[i].distanceToSqr(now[i]) < 4.0 && Math.abs(last[i].y - now[i].y) < 0.1) {
				MARKS.addLast(new Mark(level, last[i], now[i], level.getGameTime()));
			}
			if (view.braking() && level.getRandom().nextInt(3) != 0) {
				continue; // 브레이크 연기는 드리프트보다 옅게
			}
			level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, now[i].x, now[i].y + 0.05, now[i].z,
					(level.getRandom().nextDouble() - 0.5) * 0.03, 0.01, (level.getRandom().nextDouble() - 0.5) * 0.03);
			level.addParticle(ParticleTypes.POOF, now[i].x, now[i].y + 0.08, now[i].z, 0.0, 0.02, 0.0);
		}
		while (MARKS.size() > MAX_MARKS) {
			MARKS.removeFirst();
		}
		if (level.getGameTime() % TIRE_SOUND_INTERVAL != 0) {
			return;
		}
		if (view.braking()) { // 느려질수록 낮아진다
			double speed = Math.min(1.0, horizontalSpeed(driver) / DriveSkill.stats().maxSpeed());
			sound(level, driver, SoundEvents.GRINDSTONE_USE, 0.25f + 0.25f * (float) speed, 0.75f + 0.45f * (float) speed);
		} else {
			sound(level, driver, SoundEvents.GRINDSTONE_USE, 0.35f, 1.7f + level.getRandom().nextFloat() * 0.25f);
		}
	}

	private static Vec3 wheel(LivingEntity driver, DriveView view, double side) {
		double rad = view.heading() * Mth.DEG_TO_RAD;
		Vec3 forward = new Vec3(-Math.sin(rad), 0.0, Math.cos(rad));
		Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
		return driver.position().add(right.scale(side * WHEEL_SIDE)).add(forward.scale(-WHEEL_BACK)).add(0.0, 0.012, 0.0);
	}

	/** 순간부스트가 시작되는 순간. */
	static void boost(LivingEntity driver, DriveView view) {
		if (!(driver.level() instanceof ClientLevel level)) {
			return;
		}
		sound(level, driver, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.2f, 0.8f);
		sound(level, driver, SoundEvents.BREEZE_SHOOT, 0.7f, 1.4f);
		double rad = view.heading() * Mth.DEG_TO_RAD;
		for (int i = 0; i < 14; i++) {
			double spread = (level.getRandom().nextDouble() - 0.5) * 0.9;
			level.addParticle(ParticleTypes.END_ROD, driver.getX(), driver.getY() + 0.5, driver.getZ(),
					Math.sin(rad + spread) * 0.35, 0.05 * level.getRandom().nextDouble(), -Math.cos(rad + spread) * 0.35);
		}
	}

	private static void boostTrail(ClientLevel level, LivingEntity driver, DriveView view) {
		double rad = view.heading() * Mth.DEG_TO_RAD;
		for (double side = -1.0; side <= 1.0; side += 2.0) {
			Vec3 at = wheel(driver, view, side * 0.6);
			level.addParticle(PINK_DUST, at.x, at.y + 0.35, at.z, Math.sin(rad) * 0.3, 0.0, -Math.cos(rad) * 0.3);
			level.addParticle(ParticleTypes.END_ROD, at.x, at.y + 0.35, at.z, Math.sin(rad) * 0.2, 0.02, -Math.cos(rad) * 0.2);
		}
	}

	private static double horizontalSpeed(LivingEntity driver) {
		return Math.hypot(driver.getX() - driver.xo, driver.getZ() - driver.zo);
	}

	/** 빠르게 달리면 휠체어 둘레로 바람 줄기가 스쳐 지나간다 (제자리에 남는 빛줄기라 달릴수록 빨리 지나가 보인다). */
	private static void wind(ClientLevel level, LivingEntity driver, DriveView view) {
		double pace = horizontalSpeed(driver) / DriveSkill.stats().maxSpeed();
		if (pace < WIND_FROM || pace > 2.0) {
			return;
		}
		RandomSource random = level.getRandom();
		double rad = view.course() * Mth.DEG_TO_RAD;
		Vec3 forward = new Vec3(-Math.sin(rad), 0.0, Math.cos(rad));
		Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
		int count = view.boosting() ? 5 : pace > 0.85 ? 3 : 2;
		for (int i = 0; i < count; i++) {
			double side = (random.nextBoolean() ? 1.0 : -1.0) * (1.05 + random.nextDouble() * 1.3);
			Vec3 at = driver.position().add(forward.scale(random.nextDouble() * 3.0)).add(right.scale(side))
					.add(0.0, 0.15 + random.nextDouble() * 1.9, 0.0);
			WINDS.addLast(new Wind(level, at, forward, (1.2 + random.nextDouble() * 1.6) * Math.min(1.3, pace),
					view.boosting() ? LIGHT_PINK : WHITE, level.getGameTime()));
		}
	}

	/** 바람 줄기들. */
	private static void renderWinds(FxFrame frame, ClientLevel level, double now) {
		WINDS.removeIf(wind -> wind.level() != level || now - wind.time() >= WIND_TICKS);
		if (WINDS.isEmpty()) {
			return;
		}
		frame.draw(FxLayer.GLOW, canvas -> {
			for (Wind wind : WINDS) {
				Vec3 head = wind.at().subtract(frame.camera());
				Vec3 tail = head.subtract(wind.direction().scale(wind.length()));
				Vec3 side = wind.direction().cross(head); // 보는 사람 쪽으로 눕힌 얇은 띠
				if (side.lengthSqr() < 1.0E-6) {
					continue;
				}
				side = side.normalize().scale(0.018);
				double k = Math.max(0.0, (now - wind.time()) / WIND_TICKS);
				float alpha = (float) (0.55 * Math.sin(Math.PI * Math.min(1.0, k)));
				int bright = FxCanvas.argb(wind.color(), alpha);
				int clear = FxCanvas.argb(wind.color(), 0f);
				canvas.quad(tail.subtract(side), head.subtract(side), head.add(side), tail.add(side), clear, bright, bright,
						clear);
			}
		});
	}

	/** 순간부스트의 불꽃: 바퀴 안쪽 두 곳에서 뒤로 뿜는 하얗고 분홍빛 에너지. */
	private static void renderJets(FxFrame frame, ClientLevel level) {
		for (int id : BOOSTING) {
			if (!(level.getEntity(id) instanceof LivingEntity driver) || InvisibleClient.hiddenFromMe(driver)) {
				continue;
			}
			DriveView view = DriveViews.get(driver, frame.partialTick());
			if (view == null || !view.boosting()) {
				continue;
			}
			double rad = view.heading() * Mth.DEG_TO_RAD;
			Vec3 forward = new Vec3(-Math.sin(rad), 0.0, Math.cos(rad));
			Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
			Vec3 base = driver.getPosition(frame.partialTick()).subtract(frame.camera()).add(0.0, 0.42, 0.0)
					.add(forward.scale(-0.35));
			double seconds = (level.getGameTime() + frame.partialTick()) / 20.0;
			double flicker = 1.0 + 0.15 * Math.sin(seconds * 70.0);
			frame.draw(FxLayer.GLOW, canvas -> {
				for (double side = -0.42; side <= 0.5; side += 0.84) {
					EnergyBoltShape.draw(canvas, base.add(right.scale(side)), forward, 1.7 * flicker, 0.13, WHITE, PINK,
							LIGHT_PINK, seconds, 0.8f);
				}
			});
		}
	}

	private static void sound(ClientLevel level, LivingEntity at, SoundEvent sound, float volume, float pitch) {
		level.playLocalSound(at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, volume, pitch, false);
	}

	/** 땅에 남은 바퀴 자국. */
	private static void render(FxFrame frame) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			MARKS.clear();
			WINDS.clear();
			return;
		}
		double now = level.getGameTime() + frame.partialTick();
		renderWinds(frame, level, now);
		renderJets(frame, level);
		MARKS.removeIf(mark -> mark.level() != level || now - mark.time() >= MARK_TICKS);
		if (MARKS.isEmpty()) {
			return;
		}
		frame.draw(FxLayer.GLOW, canvas -> {
			for (Mark mark : MARKS) {
				Vec3 along = mark.to().subtract(mark.from());
				Vec3 side = new Vec3(-along.z, 0.0, along.x);
				if (side.lengthSqr() < 1.0E-8) {
					continue;
				}
				side = side.normalize().scale(MARK_HALF_WIDTH);
				Vec3 a = mark.from().subtract(frame.camera());
				Vec3 b = mark.to().subtract(frame.camera());
				float alpha = (float) (0.55 * Math.min(1.0, 2.0 * (1.0 - (now - mark.time()) / MARK_TICKS)));
				canvas.quad(a.subtract(side), b.subtract(side), b.add(side), a.add(side), FxCanvas.argb(0x1C1C20, alpha));
			}
		});
	}
}
