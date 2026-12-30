package com.touhoumod.skill.fx;

/**
 * 빔을 쏠 때 시전자 앞에 나타나는 문양: 저격총 조준경 양쪽에 악마 날개, 위에 뿔 두 개.
 * 빔이 원 가운데를 지나가게 빔 방향으로 세워지며, 크기는 그대로인 채 날개를 한 번 펄럭이고 옅어지며 사라진다.
 *
 * @param sizeRatio    조준경 원 지름 ÷ 빔 지름 (0이면 문양 없음). 날개와 뿔은 원 바깥에 붙는다
 * @param distance     빔 시작점에서 앞으로 떨어진 거리 (블록)
 * @param casterAlpha  시전자 화면에서의 불투명도 비율
 * @param darkColor    테두리, 뼈대, 뿔의 어두운 색 (0xRRGGBB)
 * @param wingColor    날개 막 색
 * @param lineColor    십자선, 가장자리에서 빛나는 색
 * @param flapTicks    날개를 한 번 펄럭이는 시간 (틱). 펄럭임이 끝나는 순간 완전히 사라진다
 * @param fadeTicks    그중 마지막에 옅어지는 시간 (틱)
 */
public record DevilScope(double sizeRatio, double distance, float casterAlpha, int darkColor,
		int wingColor, int lineColor, int flapTicks, int fadeTicks) {
	/** 문양 없음. */
	public static final DevilScope NONE = new DevilScope(0.0, 0.0, 0f, 0, 0, 0, 0, 1);
}
