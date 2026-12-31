package com.touhoumod.skill.fx;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/**
 * 날아가는 칼날 뒤쪽에 짧게 남는 직선 속도선 (파티클). 칼날 자체는 클라이언트가 그리고, 속도선만 서버가 파티클로 보낸다.
 *
 * @param lines     한 번에 그리는 줄 수
 * @param length    한 줄 길이 (블록)
 * @param spacing   줄을 이루는 점 간격 (블록)
 * @param lifetime  속도선이 남아 있는 시간 (틱)
 * @param headColor 칼날 쪽 끝 색 (0xRRGGBB)
 * @param tailColor 꼬리 쪽 끝 색 (0xRRGGBB). 옅게 하면 사라지듯 보인다
 */
public record SpeedLineFx(int lines, double length, double spacing, int lifetime, int headColor, int tailColor) {
	public static final SpeedLineFx NONE = new SpeedLineFx(0, 0.0, 1.0, 0, 0, 0);

	/**
	 * 칼날 뒤쪽에서 진행 반대 방향으로 뻗는 속도선을 그린다. 선은 제자리에 잠깐 남았다 사라진다.
	 *
	 * @param shape   칼날 모양 (속도선을 칼날 뒷면에 붙이는 데 쓴다)
	 * @param origin  칼날 중심선 바닥의 월드 위치
	 * @param forward 진행 방향 (수평 단위 벡터)
	 * @param hidden  그리지 않을 자리 (방패에 가려진 부분)
	 */
	public void draw(ServerLevel level, BladeShape shape, Vec3 origin, Vec3 forward, Predicate<Vec3> hidden) {
		if (lines <= 0 || lifetime <= 0) {
			return;
		}
		RandomSource random = level.getRandom();
		Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
		int steps = Math.max(1, (int) Math.round(length / spacing));
		for (int i = 0; i < lines; i++) {
			double s = 0.05 + random.nextDouble() * 0.85;
			double u = (random.nextDouble() - 0.5) * shape.widthAt(s) * 0.9;
			double[] back = shape.point(s, u, -shape.thicknessAt(s) / 2.0 - 0.2);
			Vec3 head = origin.add(right.scale(back[0])).add(0.0, back[1], 0.0).add(forward.scale(back[2]));
			if (hidden.test(head)) {
				continue;
			}
			for (int k = 0; k <= steps; k++) {
				double t = (double) k / steps;
				Vec3 pos = head.subtract(forward.scale(length * t));
				FxShapes.glow(level, pos, pos, FxShapes.lerpColor(headColor, tailColor, t), lifetime, true);
			}
		}
	}
}
