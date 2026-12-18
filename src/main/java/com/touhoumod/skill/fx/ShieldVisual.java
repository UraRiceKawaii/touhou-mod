package com.touhoumod.skill.fx;

import net.minecraft.resources.Identifier;

/**
 * 방어 태세 동안 몸 주변을 도는 방패 (클라이언트가 그림, 모미지 "익스펠리즈 가나안").
 * 흰 바탕, 검은 테두리, 가운데 단풍잎 무늬. {@link #count}개가 같은 간격으로 몸 중심 둘레를 돌고 (2개면 서로 반대편),
 * 무늬가 있는 앞면은 항상 바깥쪽을 향한다. 데미지를 받을 때마다 살짝 흔들린다.
 * 모두에게 보이고, 시전자 화면에서는 {@link #casterAlpha} 비율로 반투명하다.
 *
 * <p>방어 태세({@code ModEffects.DEFENSE_STANCE})를 가진 엔티티마다 그린다 (누가 가졌는지는 {@code StatusMarkers}가 알림).
 *
 * @param id            설정 이름
 * @param casterAlpha   시전자 화면에서의 불투명도 비율 (시야를 가리지 않게)
 * @param plateColor    방패 바탕 색 (0xRRGGBB)
 * @param borderColor   방패 테두리 색 (0xRRGGBB)
 * @param emblemColor   가운데 단풍잎 색 (0xRRGGBB)
 * @param width         방패 너비 (블록)
 * @param height        방패 높이 (블록, 아래 뾰족한 끝까지)
 * @param border        테두리 두께 (블록)
 * @param emblemSize    단풍잎 크기 (방패 너비 비율)
 * @param count         방패 수 (몸 둘레에 같은 간격으로)
 * @param radius        몸 중심에서 방패까지의 거리 (블록, 수평)
 * @param centerHeight  방패 가운데 높이 (발에서, 블록)
 * @param periodSeconds 한 바퀴 도는 시간 (초)
 * @param shakeDistance 데미지를 받았을 때 흔들리는 폭 (블록)
 * @param shakeDegrees  데미지를 받았을 때 기울어지는 각도 (도)
 */
public record ShieldVisual(Identifier id, float casterAlpha, int plateColor, int borderColor, int emblemColor,
		double width, double height, double border, double emblemSize, int count, double radius,
		double centerHeight, double periodSeconds, double shakeDistance, double shakeDegrees) implements FxVisual {
}
