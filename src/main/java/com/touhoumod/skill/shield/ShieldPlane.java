package com.touhoumod.skill.shield;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 투사체 방패의 판: 땅에 수직으로 서 있는 직사각형. 앞면으로 들어오는 것만 막는다 (옆, 뒤에서 오는 것은 못 막음).
 * 서버 판정과 클라이언트 그리기가 같은 계산을 쓴다.
 *
 * @param bottom  아래쪽 변의 가운데
 * @param forward 앞면 방향 (수평 단위 벡터, 방패를 세운 사람이 보던 쪽)
 * @param width   가로 (블록)
 * @param height  세로 (블록)
 */
public record ShieldPlane(Vec3 bottom, Vec3 forward, double width, double height) {
	/** 같은 방향과 크기로 다른 자리에 놓은 판. */
	public ShieldPlane at(Vec3 newBottom) {
		return new ShieldPlane(newBottom, forward, width, height);
	}

	/** 판의 오른쪽 방향 (앞면 쪽을 볼 때). */
	public Vec3 right() {
		return new Vec3(-forward.z, 0.0, forward.x);
	}

	/** 판에서 앞쪽으로 떨어진 거리 (뒤쪽이면 음수). */
	public double ahead(Vec3 point) {
		return point.subtract(bottom).dot(forward);
	}

	/**
	 * from → to 선분이 앞면을 뚫는 곳까지의 비율 (0~1). 막지 않으면 음수.
	 *
	 * @param grow 판을 네 방향으로 키우는 길이 (총알 크기의 반 등)
	 */
	public double cross(Vec3 from, Vec3 to, double grow) {
		double d0 = ahead(from);
		double d1 = ahead(to);
		if (d0 <= 0.0 || d1 > 0.0) {
			return -1.0; // 앞에서 뒤로 지나가지 않음
		}
		double t = d0 / (d0 - d1);
		Vec3 at = from.lerp(to, t).subtract(bottom);
		return Math.abs(at.dot(right())) <= width / 2.0 + grow && at.y >= -grow && at.y <= height + grow ? t : -1.0;
	}

	/** 판을 감싸는 상자. */
	public AABB bounds() {
		Vec3 side = right().scale(width / 2.0);
		return new AABB(bottom.subtract(side), bottom.add(side).add(0.0, height, 0.0));
	}

	public void write(RegistryFriendlyByteBuf buf) {
		Vec3.STREAM_CODEC.encode(buf, bottom);
		Vec3.STREAM_CODEC.encode(buf, forward);
		buf.writeDouble(width);
		buf.writeDouble(height);
	}

	public static ShieldPlane read(RegistryFriendlyByteBuf buf) {
		return new ShieldPlane(Vec3.STREAM_CODEC.decode(buf), Vec3.STREAM_CODEC.decode(buf), buf.readDouble(),
				buf.readDouble());
	}
}
