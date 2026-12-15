package com.touhoumod.skill.fx;

import net.minecraft.core.particles.TrailParticleOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * 파티클로 모양을 그리는 공용 함수 모음. 판정 수치(반경, 폭, 높이 등)를 그대로 넘기면
 * 파티클 크기가 실제 판정 범위와 일치한다. 새 캐릭터 이펙트도 이 함수들을 조합해서 만든다.
 */
public final class FxShapes {
	private static final double GOLDEN_ANGLE = Math.PI * (3.0 - Math.sqrt(5.0));

	private FxShapes() {
	}

	/** 점 하나. 멀리서도 보이도록 항상 표시한다. */
	public static void point(ServerLevel level, ParticleFx fx, Vec3 pos) {
		if (!fx.isNone()) {
			UltimateFx.particles(level, fx.particle(), false, pos.x, pos.y, pos.z, 1, 0.0, 0.0, 0.0, 0.0);
		}
	}

	/** 지정한 속도로 날아가는 점 하나. */
	public static void moving(ServerLevel level, ParticleFx fx, Vec3 pos, Vec3 velocity) {
		if (!fx.isNone()) {
			// count가 0이면 (dx, dy, dz)가 방향, speed가 속력으로 쓰인다.
			UltimateFx.particles(level, fx.particle(), false, pos.x, pos.y, pos.z, 0,
					velocity.x, velocity.y, velocity.z, 1.0);
		}
	}

	/** 두 점을 잇는 선 (잔상 등). */
	public static void line(ServerLevel level, ParticleFx fx, Vec3 from, Vec3 to) {
		if (fx.isNone()) {
			return;
		}
		double length = from.distanceTo(to);
		int count = Math.max(1, (int) Math.ceil(length * fx.density()));
		for (int i = 0; i <= count; i++) {
			point(level, fx, from.lerp(to, (double) i / count));
		}
	}

	/** 수평 원 (반경 radius). */
	public static void ring(ServerLevel level, ParticleFx fx, Vec3 center, double radius) {
		if (fx.isNone()) {
			return;
		}
		int count = Math.max(8, (int) Math.ceil(2.0 * Math.PI * radius * fx.density()));
		for (int i = 0; i < count; i++) {
			double angle = 2.0 * Math.PI * i / count;
			point(level, fx, center.add(Math.cos(angle) * radius, 0.0, Math.sin(angle) * radius));
		}
	}

	/** 구 표면 (반경 radius). rotation을 바꿔 가며 그리면 회전하는 느낌이 난다. */
	public static void sphere(ServerLevel level, ParticleFx fx, Vec3 center, double radius, double rotation) {
		if (fx.isNone()) {
			return;
		}
		int count = Math.max(12, (int) Math.ceil(4.0 * Math.PI * radius * radius * fx.density()));
		for (int i = 0; i < count; i++) {
			double y = 1.0 - 2.0 * (i + 0.5) / count;
			double r = Math.sqrt(1.0 - y * y);
			double theta = GOLDEN_ANGLE * i + rotation;
			point(level, fx, center.add(Math.cos(theta) * r * radius, y * radius, Math.sin(theta) * r * radius));
		}
	}

	/**
	 * 수평 방향으로 회전된 상자의 모서리 (검기 기둥 등).
	 *
	 * @param bottomCenter 바닥면의 중심
	 * @param forward      앞 방향 (수평 단위 벡터)
	 * @param width        좌우 폭
	 * @param thickness    앞뒤 두께
	 * @param height       높이
	 */
	public static void orientedBox(ServerLevel level, ParticleFx fx, Vec3 bottomCenter, Vec3 forward,
			double width, double thickness, double height) {
		if (fx.isNone()) {
			return;
		}
		Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
		Vec3 hw = right.scale(width / 2.0);
		Vec3 ht = forward.scale(thickness / 2.0);
		Vec3 up = new Vec3(0.0, height, 0.0);
		Vec3[] corners = {
				bottomCenter.add(hw).add(ht), bottomCenter.add(hw).subtract(ht),
				bottomCenter.subtract(hw).subtract(ht), bottomCenter.subtract(hw).add(ht)
		};
		for (int i = 0; i < 4; i++) {
			Vec3 a = corners[i];
			Vec3 b = corners[(i + 1) % 4];
			line(level, fx, a, b);               // 바닥 테두리
			line(level, fx, a.add(up), b.add(up)); // 윗면 테두리
			line(level, fx, a, a.add(up));       // 세로 모서리
		}
	}

	/**
	 * 상자 안의 무작위 지점으로 바깥에서 빨려 들어오는 입자 (기 모으기 등).
	 *
	 * @param count     이번 틱에 뿌릴 개수
	 * @param spread    상자 바깥 몇 블록 거리에서 출발할지
	 * @param lifeTicks 도착까지 걸리는 대략적인 틱 수
	 */
	public static void converge(ServerLevel level, ParticleFx fx, Vec3 bottomCenter, Vec3 forward,
			double width, double thickness, double height, int count, double spread, int lifeTicks) {
		if (fx.isNone()) {
			return;
		}
		RandomSource random = level.getRandom();
		Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
		for (int i = 0; i < count; i++) {
			Vec3 target = bottomCenter
					.add(right.scale((random.nextDouble() - 0.5) * width))
					.add(forward.scale((random.nextDouble() - 0.5) * thickness))
					.add(0.0, random.nextDouble() * height, 0.0);
			Vec3 offset = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.5, random.nextGaussian())
					.normalize().scale(spread);
			Vec3 start = target.add(offset);
			moving(level, fx, start, offset.scale(-1.0 / lifeTicks));
		}
	}

	/**
	 * 색과 수명을 정할 수 있는 빛 점 하나 (바닐라 TRAIL 파티클).
	 * from에서 생겨 duration 틱 동안 to까지 일정한 속도로 움직이고, duration 틱이 지나면 정확히 사라진다.
	 * to = from이면 제자리에 떠 있다. 항상 최대 밝기로 보인다.
	 *
	 * @param color    0xRRGGBB
	 * @param duration 수명(틱)
	 * @param far      true면 멀리서도(최대 512블록) 보인다. false면 32블록
	 */
	public static void glow(ServerLevel level, Vec3 from, Vec3 to, int color, int duration, boolean far) {
		if (duration <= 0) {
			return;
		}
		UltimateFx.particles(level, new TrailParticleOption(to, color, duration), far,
				from.x, from.y, from.z, 1, 0.0, 0.0, 0.0, 0.0);
	}

	/** 두 색(0xRRGGBB) 사이를 t(0~1) 비율로 섞는다. 0 = from, 1 = to. */
	public static int lerpColor(int from, int to, double t) {
		t = Math.max(0.0, Math.min(1.0, t));
		int r = (int) Math.round(((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * t);
		int g = (int) Math.round(((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * t);
		int b = (int) Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * t);
		return (r << 16) | (g << 8) | b;
	}

	/**
	 * 방향 forward에 수직인 평면의 오른쪽, 위쪽 단위 벡터 [right, up].
	 * forward를 바라보는 사람 기준이며, 거의 수직(위나 아래)을 볼 때도 안전하게 계산된다.
	 */
	public static Vec3[] perpendicularBasis(Vec3 forward) {
		Vec3 worldUp = Math.abs(forward.y) > 0.999 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 right = forward.cross(worldUp).normalize();
		Vec3 up = right.cross(forward).normalize();
		return new Vec3[]{right, up};
	}
}
