package com.touhoumod.client.render;

import net.minecraft.world.phys.Vec3;

/**
 * 렌더링 이펙트 모양을 그리는 붓. 모양 코드(빔, 마법진, 칼날, 구체 등)는 이 인터페이스만 쓰므로
 * 마인크래프트 렌더링 API가 바뀌어도 손댈 필요가 없다. 실제 구현은 {@link FxRender}에 있다.
 *
 * <p>좌표는 모두 카메라 기준(월드 좌표 - 카메라 위치)이다. 멀리서도 정밀도가 유지되고,
 * 카메라가 원점이라 "카메라를 향한 면인지", "카메라를 바라보게 세우기" 같은 계산이 쉽다.
 */
@FunctionalInterface
public interface FxCanvas {
	/**
	 * 사각형 하나 (a → b → c → d 순서의 네 꼭짓점), 꼭짓점마다 색이 다르다 (사이는 부드럽게 섞인다). 앞뒷면 모두 보인다.
	 * 색은 0xAARRGGBB. 알파가 255 미만이면 반투명.
	 */
	void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int argbA, int argbB, int argbC, int argbD);

	/** 한 가지 색 사각형. */
	default void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int argb) {
		quad(a, b, c, d, argb, argb, argb, argb);
	}

	/** 0xRRGGBB 색에 불투명도(0~1)를 붙여 0xAARRGGBB로 만든다. */
	static int argb(int rgb, float alpha) {
		int a = Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f);
		return (a << 24) | (rgb & 0xFFFFFF);
	}
}
