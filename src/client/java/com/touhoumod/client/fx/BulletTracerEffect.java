package com.touhoumod.client.fx;

import com.touhoumod.client.fx.shape.EnergyPelletShape;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.skill.tenshi.KeystonePillars;
import com.touhoumod.skill.gun.GunVisual;
import com.touhoumod.util.Ticks;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.Random;

/**
 * 총알 하나의 모습 ({@link GunVisual}): 총구에서 번쩍이는 화염과, 날아가는 궤적.
 * 추가 이펙트({@link GunVisual.Extras})가 있으면 궤적 둘레 빛, 별처럼 뻗는 빛줄기, 퍼지는 빛 고리, 앞으로 뿜어지는 불꽃,
 * 튀는 불티도 그린다 (쏠 때마다 빛줄기 각도와 불티 방향이 다르다).
 * 에너지체 총알({@link GunVisual.Energy})은 궤적 선 대신 {@link EnergyPelletShape}로 그린다.
 *
 * <p>판정은 서버가 하고, 여기서는 궤적이 어디서 멈출지만 클라이언트가 직접 찾는다 (블록, 처음 닿는 생명체, 사거리 끝).
 * 궤적은 실제 판정 경로를 따라 날아가되 모습은 눈이 아니라 총구 위치에서 출발한다.
 * 쏘는 사람 1인칭 화면에서는 시야를 가리지 않게 반투명.
 */
final class BulletTracerEffect extends ClientEffect {
	private final GunVisual visual;
	private final int tracerColor;
	private final double tracerWidth;
	private final Vec3 muzzle;
	private final Vec3 aimEnd;
	/** 에너지체 총알이 날아가 멈추는 곳 (월드 좌표). */
	private final Vec3 energyEnd;
	private final double endDistance;
	private final ClientLevel level;
	private final Entity shooter;
	private final Vec3 origin;
	private final Vec3 direction;
	private final double half;
	/** 방패에 막힌 거리 (아직 안 막혔으면 음수)와, 지난 프레임까지 날아간 거리. */
	private double shieldedAt = -1.0;
	private double lastTraveled;
	private final double speed;
	private final double startAge;
	private final int duration;
	/** 지나간 길이 남아 있는 시간 (틱, 0이면 궤적 길이만큼만 보인다). */
	private final double trail;
	/** 총구 화염이 보이는 시간 (틱). */
	private final double flashTicks;
	/** 쏘는 사람 1인칭 화면에서 총구 화염(빛줄기, 고리, 불꽃 포함) 크기 배율. */
	private static final double FIRST_PERSON_FLASH_SCALE = 0.4;
	/** 한 프레임 사이에 방패가 앞으로 나올 수 있는 거리 (블록). */
	private static final double SHIELD_SLACK = 0.3;
	/** 쏠 때마다 다른 빛줄기·불티 모양을 위한 수. */
	private final long seed;

	/**
	 * @param muzzle    모습이 출발하는 총구 위치 (월드 좌표)
	 * @param origin    판정 출발 위치 (눈)
	 * @param direction 날아가는 방향 (단위 벡터)
	 * @param speed     틱당 블록
	 * @param startAge  패킷이 만들어진 틱이 끝날 때 이미 날아간 시간 (틱)
	 */
	BulletTracerEffect(GunVisual visual, boolean viewedByCaster, ClientLevel level, Entity shooter, Vec3 muzzle,
			Vec3 origin, Vec3 direction, double speed, double range, double size, double startAge) {
		super(0, viewedByCaster);
		this.visual = visual;
		float lost = visual.lowHealth() != null && shooter instanceof LivingEntity living
				? 1f - Mth.clamp(living.getHealth() / living.getMaxHealth(), 0f, 1f) : 0f;
		this.tracerColor = lost > 0f ? ARGB.linearLerp(lost, visual.tracerColor(), visual.lowHealth().color()) : visual.tracerColor();
		this.tracerWidth = visual.tracerWidth() * (lost > 0f ? Mth.lerp(lost, 1.0, visual.lowHealth().widthScale()) : 1.0);
		this.muzzle = muzzle;
		this.level = level;
		this.shooter = shooter;
		this.origin = origin;
		this.direction = direction;
		this.half = size / 2.0;
		this.speed = Math.max(0.01, speed);
		this.startAge = startAge;
		this.endDistance = stopDistance(level, shooter, origin, direction, range, size);
		this.aimEnd = origin.add(direction.scale(endDistance));
		this.trail = visual.trailSeconds() * Ticks.PER_SECOND;
		this.duration = (int) Math.ceil((endDistance + (trail > 0.0 ? 0.0 : visual.tracerLength())) / this.speed
				+ trail - startAge) + 1;
		this.flashTicks = Math.max(0.5, visual.extras().flashTicks());
		this.seed = Double.doubleToLongBits(muzzle.x * 31.0 + muzzle.y * 7.0 + muzzle.z * 17.0 + startAge)
				^ Double.doubleToLongBits(direction.x + direction.z * 3.0);
		this.energyEnd = visual.extras().energy() == null ? aimEnd : levelEnd();
	}

	/** 궤적이 멈출 거리: 블록, 처음 닿는 생명체(쏜 사람 제외), 사거리 끝 중 가까운 것. */
	private static double stopDistance(ClientLevel level, Entity shooter, Vec3 origin, Vec3 direction, double range,
			double size) {
		Vec3 far = origin.add(direction.scale(range));
		BlockHitResult block = KeystonePillars.clip(level, new ClipContext(origin, far, ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, shooter));
		double best = block.getType() == HitResult.Type.BLOCK ? origin.distanceTo(block.getLocation()) : range;
		double half = size / 2.0;

		Vec3 end = origin.add(direction.scale(best));
		for (Entity e : level.getEntities(shooter, new AABB(origin, end).inflate(half),
				e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator())) {
			AABB box = e.getBoundingBox().inflate(half);
			if (box.contains(origin)) {
				return 0.0;
			}
			Optional<Vec3> hit = box.clip(origin, end);
			if (hit.isPresent()) {
				best = Math.min(best, origin.distanceTo(hit.get()));
			}
		}
		return best;
	}

	/** 움직이는 방패에 닿았는지 이번 프레임에 날아간 구간만 본다. @return 궤적이 지금 멈춰야 하는 거리 */
	private double limit(double traveled, float partialTick) {
		if (shieldedAt < 0.0) {
			double stop = ShieldWallEffect.stopDistance(level, shooter, origin, direction, endDistance, half, partialTick);
			if (stop < endDistance && stop <= traveled && stop >= lastTraveled - SHIELD_SLACK) {
				shieldedAt = stop;
			}
			lastTraveled = Math.min(traveled, endDistance);
		}
		return shieldedAt < 0.0 ? endDistance : shieldedAt;
	}

	@Override
	public int durationTicks() {
		GunVisual.Energy energy = visual.extras().energy();
		double glowing = energy == null ? 0.0
				: endDistance / speed - startAge + Math.max(energy.trailTicks(), energy.burstTicks());
		return Math.max(1, Math.max(Math.max(duration, (int) Math.ceil(glowing)), (int) Math.ceil(flashTicks) + 1));
	}

	/**
	 * 에너지체가 멈추는 곳: 판정이 끝나는 자리를 총구 높이만큼 내린 곳. 굵은 탄은 총구에서 눈높이로 가면 아래에서 위로 쏘는 것처럼
	 * 보이므로 조준 방향과 나란히 날아간다. 그 길에 블록이 있으면 (바닥을 쏠 때) 거기서 멈춘다.
	 */
	private Vec3 levelEnd() {
		if (shooter == null) {
			return aimEnd;
		}
		Vec3 up = shooter.getUpVector(1f);
		Vec3 level = aimEnd.add(up.scale(muzzle.subtract(origin).dot(up)));
		BlockHitResult block = KeystonePillars.clip(this.level, new ClipContext(muzzle, level, ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, shooter));
		return block.getType() == HitResult.Type.BLOCK ? block.getLocation() : level;
	}

	/** 에너지체 총알: 날아가는 덩어리, 지나간 자리의 빛, 멈춘 곳에서 터지는 모습. stop = 멈추는 거리. */
	private void energy(FxCanvas canvas, GunVisual.Energy energy, Vec3 camera, double traveled, double stop, double age,
			float alpha) {
		Vec3 start = muzzle.subtract(camera);
		Vec3 end = muzzle.lerp(energyEnd, stop / Math.max(1.0E-3, endDistance)).subtract(camera);
		Vec3 path = end.subtract(start);
		double length = path.length();
		Vec3 way = length < 1.0E-4 ? direction : path.scale(1.0 / length);
		// 총구와 눈의 위치가 달라 모습이 지나는 길이는 판정과 조금 다르다: 닿는 순간은 같게 맞춘다
		double ratio = stop < 1.0E-4 ? 1.0 : length / stop;
		EnergyPelletShape.Colors colors = new EnergyPelletShape.Colors(energy.coreColor(), energy.color(), energy.accentColor());
		double flown = Math.min(length, traveled * ratio);
		EnergyPelletShape.wake(canvas, start, way, flown, traveled * ratio, energy.trailTicks() * speed * ratio,
				energy.size(), colors, alpha);
		if (traveled < stop) {
			double grown = energy.size() * Math.min(1.0, 0.45 + flown); // 총구에서 작게 나와 커진다
			EnergyPelletShape.bolt(canvas, start.add(way.scale(flown)), way, Math.min(energy.tail(), flown), grown, colors,
					age / Ticks.PER_SECOND, alpha);
			return;
		}
		double k = (traveled - stop) / speed / energy.burstTicks();
		float clear = (float) Mth.clamp((end.length() - 0.5) / 0.7, 0.0, 1.0); // 눈앞에서 터지면 시야를 가리지 않게
		if (k < 1.0 && clear > 0f) {
			EnergyPelletShape.burst(canvas, end, way, k, energy.size(), colors, seed, alpha * clear);
		}
	}

	@Override
	public void render(FxFrame frame, double age) {
		float alpha = viewedByCaster() ? visual.casterAlpha() : 1.0f;
		// 쏘는 사람 1인칭 화면에서는 총구가 눈앞이라 화염을 작게 (연사해도 시야를 가리지 않게)
		double fs = viewedByCaster() && !visual.extras().equals(GunVisual.Extras.NONE) ? FIRST_PERSON_FLASH_SCALE : 1.0;
		GunVisual.Extras ex = visual.extras();
		Vec3 camera = frame.camera();
		double traveled = (age + startAge) * speed;
		double total = Math.max(1.0E-3, endDistance);
		double limit = limit(traveled, frame.partialTick()) / total;
		double headT = Math.min(limit, traveled / total);
		double length = trail > 0.0 ? trail * speed : visual.tracerLength();
		double tailT = Math.max(0.0, Math.min(limit, (traveled - length) / total));
		// 레이저 궤적: 점마다 총알이 지나간 뒤 지난 시간만큼 옅어진다. 아니면 머리가 가장 진하다
		float headAlpha = trail > 0.0 ? (float) Mth.clamp(1.0 - (traveled - headT * total) / length, 0.0, 1.0) : 1f;
		float tailAlpha = trail > 0.0 ? (float) Mth.clamp(1.0 - (traveled - tailT * total) / length, 0.0, 1.0) : 0f;
		Vec3 head = muzzle.lerp(aimEnd, headT).subtract(camera);
		Vec3 tail = muzzle.lerp(aimEnd, tailT).subtract(camera);
		Vec3 flashAt = muzzle.subtract(camera);
		Vec3 shotDir = aimEnd.subtract(muzzle);
		shotDir = shotDir.lengthSqr() < 1.0E-8 ? new Vec3(0.0, 0.0, 1.0) : shotDir.normalize();
		Vec3 dir = shotDir;
		if (ex.energy() != null) {
			frame.draw(FxLayer.GLOW, canvas -> energy(canvas, ex.energy(), camera, traveled, limit * total, age, alpha));
		}

		frame.draw(FxLayer.GLOW, canvas -> {
			if (headT > tailT) {
				if (ex.glowWidth() > 0.0) { // 궤적 둘레로 번지는 빛
					line(canvas, tail, head, tracerWidth * ex.glowWidth(), ex.glowColor(), alpha * 0.35f * tailAlpha,
							alpha * 0.35f * headAlpha, false);
				}
				line(canvas, tail, head, tracerWidth, tracerColor, alpha * tailAlpha, alpha * headAlpha, true);
			}
			if (age < flashTicks) {
				float k = (float) (1.0 - age / flashTicks);
				double u = age / flashTicks; // 0 → 1
				if (ex.ringSize() > 0.0) { // 퍼지는 빛 고리
					ring(canvas, flashAt, fs * ex.ringSize() * 0.5 * (0.25 + 0.75 * easeOut(u)), fs * visual.flashSize() * 0.08,
							visual.flashColor(), alpha * k * 0.8f);
				}
				if (ex.flameLength() > 0.0) { // 총구 앞으로 뿜어지는 불꽃 (총구 쪽이 진하고 앞쪽 끝은 투명)
					Vec3 tip = flashAt.add(dir.scale(fs * ex.flameLength() * (0.6 + 0.4 * k)));
					line(canvas, tip, flashAt, fs * visual.flashSize() * 0.55 * k, visual.flashColor(), alpha * k, true);
				}
				if (ex.rays() > 0) { // 별처럼 뻗는 빛줄기
					rays(canvas, flashAt, ex.rays(), fs * visual.flashSize() * 0.5 * ex.rayLength() * (0.7 + 0.3 * k),
							visual.flashColor(), alpha * k, seed);
				}
				flash(canvas, flashAt, fs * visual.flashSize() * (0.6 + 0.4 * k), visual.flashColor(), alpha * k);
				if (ex.sparks() > 0) { // 앞으로 튀는 불티
					sparks(canvas, flashAt, dir, ex, age, alpha * k, seed);
				}
			}
		});
	}

	/** 카메라를 향한 얇은 띠 (꼬리 투명 → 머리 진함). 좌표는 카메라 기준. */
	private static void line(FxCanvas canvas, Vec3 tail, Vec3 head, double width, int rgb, float alpha,
			boolean core) {
		line(canvas, tail, head, width, rgb, 0f, alpha, core);
	}

	private static void line(FxCanvas canvas, Vec3 tail, Vec3 head, double width, int rgb, float tailAlpha, float alpha,
			boolean core) {
		Vec3 axis = head.subtract(tail);
		Vec3 side = axis.cross(tail.add(head).scale(0.5));
		if (side.lengthSqr() < 1.0E-10 || width <= 0.0) {
			return;
		}
		side = side.normalize().scale(width / 2.0);
		int tailColor = FxCanvas.argb(rgb, tailAlpha);
		int headColor = FxCanvas.argb(rgb, alpha);
		canvas.quad(tail.add(side), head.add(side), head.subtract(side), tail.subtract(side),
				tailColor, headColor, headColor, tailColor);
		if (core) { // 가운데 밝은 심
			Vec3 c = side.scale(0.35);
			int coreHead = FxCanvas.argb(0xFFFFFF, alpha * 0.8f);
			int coreTail = tailAlpha > 0f ? FxCanvas.argb(0xFFFFFF, tailAlpha * 0.8f) : tailColor;
			canvas.quad(tail.add(c), head.add(c), head.subtract(c), tail.subtract(c),
					coreTail, coreHead, coreHead, coreTail);
		}
	}

	/** 카메라를 향한 면의 두 축 (오른쪽, 위). */
	private static Vec3[] facing(Vec3 center) {
		Vec3 view = center.normalize();
		Vec3 right = view.cross(new Vec3(0.0, 1.0, 0.0));
		if (right.lengthSqr() < 1.0E-6) {
			right = new Vec3(1.0, 0.0, 0.0);
		}
		right = right.normalize();
		return new Vec3[] {right, right.cross(view).normalize()};
	}

	/** 총구에서 별처럼 뻗는 빛줄기: 길고 짧은 것이 번갈아, 쏠 때마다 다른 각도로. */
	private static void rays(FxCanvas canvas, Vec3 center, int count, double length, int rgb, float alpha,
			long seed) {
		if (alpha <= 0.01f || center.lengthSqr() < 1.0E-6) {
			return;
		}
		Vec3[] axes = facing(center);
		Random r = new Random(seed);
		double turn = r.nextDouble() * Math.PI * 2.0;
		int core = FxCanvas.argb(0xFFFFFF, alpha);
		int edge = FxCanvas.argb(rgb, 0f);
		for (int i = 0; i < count; i++) {
			double a = turn + Math.PI * 2.0 * i / count + (r.nextDouble() - 0.5) * 0.3;
			double len = length * (i % 2 == 0 ? 1.0 : 0.55) * (0.75 + 0.5 * r.nextDouble());
			double half = length * 0.07;
			Vec3 d = axes[0].scale(Math.cos(a)).add(axes[1].scale(Math.sin(a)));
			Vec3 n = axes[0].scale(-Math.sin(a)).add(axes[1].scale(Math.cos(a)));
			Vec3 tip = center.add(d.scale(len));
			canvas.quad(center.add(n.scale(half)), tip, tip, center.subtract(n.scale(half)), core, edge, edge, core);
		}
	}

	/** 총구에서 퍼지는 빛 고리. */
	private static void ring(FxCanvas canvas, Vec3 center, double radius, double width, int rgb, float alpha) {
		if (alpha <= 0.01f || center.lengthSqr() < 1.0E-6) {
			return;
		}
		Vec3[] axes = facing(center);
		int body = FxCanvas.argb(rgb, alpha);
		int none = FxCanvas.argb(rgb, 0f);
		int segments = 24;
		for (int i = 0; i < segments; i++) {
			double a0 = Math.PI * 2.0 * i / segments;
			double a1 = Math.PI * 2.0 * (i + 1) / segments;
			Vec3 d0 = axes[0].scale(Math.cos(a0)).add(axes[1].scale(Math.sin(a0)));
			Vec3 d1 = axes[0].scale(Math.cos(a1)).add(axes[1].scale(Math.sin(a1)));
			canvas.quad(center.add(d0.scale(radius - width)), center.add(d1.scale(radius - width)),
					center.add(d1.scale(radius)), center.add(d0.scale(radius)), none, none, body, body);
			canvas.quad(center.add(d0.scale(radius)), center.add(d1.scale(radius)),
					center.add(d1.scale(radius + width)), center.add(d0.scale(radius + width)), body, body, none,
					none);
		}
	}

	/** 총구에서 총알 방향으로 튀는 불티: 쏠 때마다 다른 방향으로 짧은 빛줄기가 날아가며 사라진다. */
	private static void sparks(FxCanvas canvas, Vec3 center, Vec3 dir, GunVisual.Extras ex, double age, float alpha,
			long seed) {
		Random r = new Random(seed * 31L + 7L);
		Vec3 up = Math.abs(dir.y) > 0.95 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 s1 = dir.cross(up).normalize();
		Vec3 s2 = dir.cross(s1).normalize();
		for (int i = 0; i < ex.sparks(); i++) {
			double a = r.nextDouble() * Math.PI * 2.0;
			double spread = ex.sparkSpread() * (0.3 + 0.7 * r.nextDouble());
			Vec3 d = dir.add(s1.scale(Math.cos(a) * spread)).add(s2.scale(Math.sin(a) * spread)).normalize();
			double speed = ex.sparkSpeed() * (0.6 + 0.6 * r.nextDouble());
			Vec3 head = center.add(d.scale(speed * (age + 0.3)));
			Vec3 tail = center.add(d.scale(Math.max(0.0, speed * (age + 0.3) - speed * 0.9)));
			line(canvas, tail, head, 0.04, ex.sparkColor(), alpha, true);
		}
	}

	private static double easeOut(double u) {
		u = Math.max(0.0, Math.min(1.0, u));
		return 1.0 - (1.0 - u) * (1.0 - u);
	}

	/** 총구 화염: 카메라를 향한 십자 모양 빛. 좌표는 카메라 기준. */
	private static void flash(FxCanvas canvas, Vec3 center, double size, int rgb, float alpha) {
		if (alpha <= 0.01f || center.lengthSqr() < 1.0E-6) {
			return;
		}
		Vec3 view = center.normalize();
		Vec3 right = view.cross(new Vec3(0.0, 1.0, 0.0));
		if (right.lengthSqr() < 1.0E-6) {
			right = new Vec3(1.0, 0.0, 0.0);
		}
		right = right.normalize();
		Vec3 up = right.cross(view).normalize();
		int core = FxCanvas.argb(0xFFFFFF, alpha);
		int glow = FxCanvas.argb(rgb, alpha * 0.9f);
		int edge = FxCanvas.argb(rgb, 0f);
		double r = size / 2.0;
		double thin = r * 0.22;
		// 가로, 세로로 길쭉한 마름모 빛 두 장 (끝은 투명, 가운데는 하얗게) + 둥근 빛
		for (Vec3[] axes : new Vec3[][] {{right, up}, {up, right}}) {
			Vec3 a = axes[0].scale(r);
			Vec3 b = axes[1].scale(thin);
			canvas.quad(center.subtract(a), center.add(b), center.add(a), center.subtract(b), edge, core, edge, core);
		}
		Vec3 rr = right.scale(r * 0.45);
		Vec3 uu = up.scale(r * 0.45);
		canvas.quad(center.subtract(rr).subtract(uu), center.add(rr).subtract(uu), center.add(rr).add(uu),
				center.subtract(rr).add(uu), glow);
	}
}
