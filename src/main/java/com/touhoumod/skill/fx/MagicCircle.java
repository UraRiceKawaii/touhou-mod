package com.touhoumod.skill.fx;

import java.util.List;

/**
 * 클라이언트가 직접 그리는 원형 마법진의 모습 설정. 빔 등 다른 이펙트 설정 안에 넣어 쓴다.
 *
 * <p>크기가 다른 원 여러 개와, 각 원 안쪽을 따라 놓인 룬 무늬로 이루어진다. 원마다 색, 회전 방향, 속도가 다르다.
 * 바깥 원부터 차례로 한 바퀴 그려지며 나타난다.
 *
 * @param rings          원 목록 (바깥에서 안쪽 순서, 이 순서대로 나타난다)
 * @param lineWidth      원 선 굵기 (블록)
 * @param runeSize       룬 무늬 크기 (블록, 대략 높이의 절반)
 * @param runeStroke     룬 무늬 선 굵기 (블록)
 * @param runeInset      원 선에서 안쪽으로 룬 무늬 중심까지의 거리 (블록)
 * @param growSeconds    원 하나가 한 바퀴 그려지며 나타나는 데 걸리는 시간 (초)
 * @param staggerSeconds 다음 원이 나타나기 시작하는 간격 (초)
 */
public record MagicCircle(List<Ring> rings, double lineWidth, double runeSize, double runeStroke, double runeInset,
		double growSeconds, double staggerSeconds) {

	/**
	 * 원 하나.
	 *
	 * @param radius        반경 (블록)
	 * @param color         색 (0xRRGGBB). 원과 룬 무늬가 같은 색이다
	 * @param spinPerSecond 초당 회전 각도 (라디안). + = 마법진을 뒤에서 보는 시전자 기준 시계 방향, - = 반시계
	 * @param runeSpacing   룬 무늬 사이 간격 (블록, 원 둘레 기준). 0 이하면 룬 없음
	 */
	public record Ring(double radius, int color, double spinPerSecond, double runeSpacing) {
	}

	public MagicCircle {
		rings = List.copyOf(rings);
	}
}
