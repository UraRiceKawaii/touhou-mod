package com.touhoumod.skill.fx;

import net.minecraft.resources.Identifier;

/**
 * 바닥의 카메라 초점 표시 (클라이언트가 그림): 사각형의 네 모서리에 꺾쇠 4개. 크게 나타나 판정 크기로 좁혀 들어오고,
 * 판정 순간 번쩍인 뒤 사라진다. 하타테 포커스 샷, 캡처 샷.
 *
 * @param id          설정 이름
 * @param casterAlpha 시전자 화면에서의 불투명도 비율 (바닥 표시라 시야를 거의 가리지 않음)
 * @param color       꺾쇠 색 (0xRRGGBB)
 * @param size        사각형 한 변 (블록, 판정 범위와 같게)
 * @param armLength   꺾쇠 한 팔의 길이 (사각형 한 변 비율, 0~0.5)
 * @param thickness   꺾쇠 굵기 (블록)
 * @param startScale  나타날 때 크기 배율 (판정 순간 1배가 된다)
 * @param fadeTicks   판정 뒤 사라지는 시간 (틱)
 */
public record FocusVisual(Identifier id, float casterAlpha, int color, double size, double armLength, double thickness,
		double startScale, int fadeTicks) implements FxVisual {
}
