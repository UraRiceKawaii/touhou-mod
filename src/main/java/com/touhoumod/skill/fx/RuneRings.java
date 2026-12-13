package com.touhoumod.skill.fx;

import java.util.List;

/**
 * 빔을 따라 같은 간격으로 놓여 빔을 감싸는 룬 고리들 (클라이언트가 그림).
 * 각 고리는 빔보다 조금 큰 짧은 원통 띠이고, 띠 양쪽 테두리 선과 그 사이의 사다리 모양 룬 무늬가 있다.
 * 발사 순간 시작점 쪽 고리부터 차례로 튀어나오듯 커지고, 서로 반대 방향으로 천천히 돌며, 빔이 가늘어질 때 같이 줄어든다.
 *
 * @param count         고리 개수
 * @param firstDistance 빔 시작면에서 첫 고리까지의 거리 (블록)
 * @param spacing       고리 사이 간격 (블록)
 * @param radiusRatio   빔 반경 대비 고리 반경 (1보다 크면 빔을 둘러싼다)
 * @param bandWidth     띠 폭 (빔 방향 길이, 블록)
 * @param lineWidth     띠 테두리 선 굵기 (블록)
 * @param markSpacing   룬 무늬 간격 (블록, 고리 둘레 기준)
 * @param markWidth     룬 무늬 선 굵기 (블록)
 * @param fillAlpha     띠 바탕 불투명도 (0~1). 선과 무늬는 불투명하다
 * @param spinPerSecond 초당 회전 각도 (라디안). 고리마다 번갈아 반대 방향으로 돈다
 * @param popTicks      고리 하나가 튀어나와 다 커지는 데 걸리는 시간 (틱)
 * @param staggerTicks  다음 고리가 튀어나오기 시작하는 간격 (틱)
 * @param colors        고리 색 (0xRRGGBB). 시작점 쪽 고리부터 차례로 쓰고, 개수보다 적으면 처음부터 반복한다
 */
public record RuneRings(int count, double firstDistance, double spacing, double radiusRatio, double bandWidth,
		double lineWidth, double markSpacing, double markWidth, float fillAlpha, double spinPerSecond, int popTicks,
		int staggerTicks, List<Integer> colors) {
	/** 고리 없음. */
	public static final RuneRings NONE = new RuneRings(0, 0, 1, 1, 0, 0, 1, 0, 0f, 0, 1, 0, List.of(0xFFFFFF));

	public RuneRings {
		colors = List.copyOf(colors);
	}
}
