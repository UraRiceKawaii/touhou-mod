package com.touhoumod.client.drive;

import com.touhoumod.client.fx.InvisibleClient;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.network.DriveView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** 주행 이펙트: 드리프트의 바퀴 자국, 연기, 타이어 소리와 순간부스트의 불꽃, 소리. 모든 휠체어에 같이 나온다. */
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
		if (!view.drifting() || !driver.onGround()) {
			LAST.remove(id);
			return;
		}
		Vec3[] now = {wheel(driver, view, -1.0), wheel(driver, view, 1.0)};
		Vec3[] last = LAST.put(id, now);
		for (int i = 0; i < 2; i++) {
			if (last != null && last[i].distanceToSqr(now[i]) < 4.0 && Math.abs(last[i].y - now[i].y) < 0.1) {
				MARKS.addLast(new Mark(level, last[i], now[i], level.getGameTime()));
			}
			level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, now[i].x, now[i].y + 0.05, now[i].z,
					(level.getRandom().nextDouble() - 0.5) * 0.03, 0.01, (level.getRandom().nextDouble() - 0.5) * 0.03);
			level.addParticle(ParticleTypes.POOF, now[i].x, now[i].y + 0.08, now[i].z, 0.0, 0.02, 0.0);
		}
		while (MARKS.size() > MAX_MARKS) {
			MARKS.removeFirst();
		}
		if (level.getGameTime() % TIRE_SOUND_INTERVAL == 0) {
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
			level.addParticle(ParticleTypes.FLAME, at.x, at.y + 0.35, at.z, Math.sin(rad) * 0.12, 0.0, -Math.cos(rad) * 0.12);
			level.addParticle(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 0.35, at.z, Math.sin(rad) * 0.5, 0.05,
					-Math.cos(rad) * 0.5);
		}
	}

	private static void sound(ClientLevel level, LivingEntity at, SoundEvent sound, float volume, float pitch) {
		level.playLocalSound(at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, volume, pitch, false);
	}

	/** 땅에 남은 바퀴 자국. */
	private static void render(FxFrame frame) {
		ClientLevel level = Minecraft.getInstance().level;
		if (MARKS.isEmpty()) {
			return;
		}
		double now = (level == null ? 0L : level.getGameTime()) + frame.partialTick();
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
