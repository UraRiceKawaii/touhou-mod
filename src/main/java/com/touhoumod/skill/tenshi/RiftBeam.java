package com.touhoumod.skill.tenshi;

import com.touhoumod.skill.shield.ShieldCut;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 균열에서 뿜어져 나와 점점 넓어지는 빔의 모양과 막힘 계산 (텐시 "전 인류의 비상천"). 서버 판정과 클라이언트 그림이 같이 쓴다.
 *
 * <p>단면은 세로 전체에서 가로 폭이 같고 위아래 끝 10%({@link #CAP})만 둥글게 줄어드는 모양이다. 빔은 균열의 각 점에서 부채꼴로 퍼지는 줄기들이라, 줄기마다 따로
 * 블록, 기둥, 방패에 막힌다 (막힌 줄기만 사라지고 옆 줄기는 그대로 나간다).
 *
 * <p>줄기 좌표: v = 위아래(-1~1, 단면 높이 비율), u = 좌우(-1~1, 그 높이에서의 폭 비율), s = 빔 방향 거리(블록).
 *
 * @param center     균열 가운데
 * @param forward    수평 방향 (단위 벡터)
 * @param downAngle  아래로 기운 각도 (도)
 * @param length     사거리 (블록)
 * @param height     균열 세로
 * @param width      균열 가로
 * @param heightGrow 1블록마다 늘어나는 세로
 * @param widthGrow  1블록마다 늘어나는 가로
 * @param ceiling    텐시가 서 있는 층의 천장 높이 (없으면 무한대). 그 위(위층과 천장)는 빔을 막지 않는다
 */
public record RiftBeam(Vec3 center, Vec3 forward, double downAngle, double length, double height, double width,
		double heightGrow, double widthGrow, double ceiling) {
	/** 위아래 끝에서 둥글게 줄어드는 부분 (v 기준: 세로 전체의 10% = 0.2). */
	public static final double CAP = 0.2;
	/** 천장 아랫면에 딱 붙어 시작해 천장 블록에 걸리지 않게 띄우는 높이. */
	private static final double CEILING_GAP = 0.01;

	/** 빔이 나아가는 방향 (가운데 축). */
	public Vec3 axis() {
		double a = Math.toRadians(downAngle);
		return forward.scale(Math.cos(a)).add(0.0, -Math.sin(a), 0.0);
	}

	/** 단면의 위쪽 (축에 수직). */
	public Vec3 up() {
		double a = Math.toRadians(downAngle);
		return forward.scale(Math.sin(a)).add(0.0, Math.cos(a), 0.0);
	}

	public Vec3 right() {
		return new Vec3(-forward.z, 0.0, forward.x);
	}

	public double heightAt(double s) {
		return height + heightGrow * s;
	}

	public double widthAt(double s) {
		return width + widthGrow * s;
	}

	/** 높이 비율 v에서의 폭 비율 (위아래 끝 {@link #CAP}만 타원 모양으로 1 → 0, 나머지는 1). */
	public static double profile(double v) {
		double k = (Math.abs(v) - (1.0 - CAP)) / CAP;
		return k <= 0.0 ? 1.0 : Math.sqrt(Math.max(0.0, 1.0 - k * k));
	}

	/** 줄기 (u, v)가 거리 s에서 있는 곳. */
	public Vec3 point(double u, double v, double s) {
		return center.add(axis().scale(s)).add(right().scale(u * profile(v) * widthAt(s) / 2.0))
				.add(up().scale(v * heightAt(s) / 2.0));
	}

	/** 점이 빔 범위 안인지 (막힘은 보지 않음). */
	public boolean contains(Vec3 p) {
		Vec3 d = p.subtract(center);
		double s = d.dot(axis());
		if (s < 0.0 || s > length) {
			return false;
		}
		double v = d.dot(up()) / (heightAt(s) / 2.0);
		return Math.abs(v) <= 1.0 && Math.abs(d.dot(right())) <= profile(v) * widthAt(s) / 2.0;
	}

	/** 범위 안의 점 p를 지나는 줄기가 균열에서 출발한 자리. */
	private Vec3 origin(Vec3 p) {
		Vec3 d = p.subtract(center);
		double s = d.dot(axis());
		return center.add(right().scale(d.dot(right()) * width / widthAt(s)))
				.add(up().scale(d.dot(up()) * height / heightAt(s)));
	}

	/** 범위 안의 점 p까지 오는 줄기가 블록, 기둥, 방패 어디에도 막히지 않는지. */
	public boolean reaches(Level level, Entity caster, Vec3 p, List<ShieldCut> cuts) {
		Vec3 from = origin(p);
		double distance = from.distanceTo(p);
		if (distance < 1.0E-6) {
			return true;
		}
		return !ShieldCut.hidden(cuts, p, p.subtract(from).scale(1.0 / distance), distance)
				&& blockedAt(level, caster, from, p) >= 1.0;
	}

	/** 줄기 (u, v)가 블록이나 기둥에 막히는 거리 s (안 막히면 length). */
	public double blockReach(Level level, Entity caster, double u, double v) {
		return length * blockedAt(level, caster, point(u, v, 0.0), point(u, v, length));
	}

	/** 줄기 (u, v)가 방패에 막히는 거리 s (안 막히면 length). */
	public double shieldReach(List<ShieldCut> cuts, double u, double v) {
		Vec3 from = point(u, v, 0.0);
		Vec3 way = point(u, v, length).subtract(from);
		double distance = way.length();
		return length * ShieldCut.reach(cuts, from, way.scale(1.0 / distance), distance) / distance;
	}

	/** from → to가 막히는 곳까지의 비율 (안 막히면 1). 천장 위쪽 구간은 막지 않는다. */
	private double blockedAt(Level level, Entity caster, Vec3 from, Vec3 to) {
		double skipped = 0.0;
		if (from.y > ceiling - CEILING_GAP) {
			if (to.y >= ceiling - CEILING_GAP) {
				return 1.0;
			}
			skipped = (from.y - (ceiling - CEILING_GAP)) / (from.y - to.y);
		}
		Vec3 start = from.lerp(to, skipped);
		HitResult hit = KeystonePillars.clip(level, new ClipContext(start, to, ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, caster));
		return hit.getType() == HitResult.Type.MISS ? 1.0
				: Math.min(1.0, hit.getLocation().distanceTo(from) / from.distanceTo(to));
	}

	public void write(RegistryFriendlyByteBuf buf) {
		Vec3.STREAM_CODEC.encode(buf, center);
		Vec3.STREAM_CODEC.encode(buf, forward);
		for (double value : new double[] {downAngle, length, height, width, heightGrow, widthGrow, ceiling}) {
			buf.writeDouble(value);
		}
	}

	public static RiftBeam read(RegistryFriendlyByteBuf buf) {
		return new RiftBeam(Vec3.STREAM_CODEC.decode(buf), Vec3.STREAM_CODEC.decode(buf), buf.readDouble(),
				buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble());
	}
}
