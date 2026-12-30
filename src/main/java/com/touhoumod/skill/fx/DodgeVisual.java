package com.touhoumod.skill.fx;

import net.minecraft.resources.Identifier;

/**
 * 회피한 순간의 모습 (클라이언트가 그림, {@code BurstCastPayload}로 보낸다): 몸이 잠깐 흐릿해지고 글자가 작게 뜬다.
 *
 * @param id          설정 이름
 * @param casterAlpha 회피한 본인 1인칭 화면에서 글자의 불투명도 비율
 * @param textKey     글자 번역 키
 * @param color       글자 색 (0xRRGGBB)
 * @param textHeight  글자 높이 (블록)
 * @param textTicks   글자가 보이는 시간 (틱)
 * @param blurTicks   몸이 흐릿한 시간 (틱)
 */
public record DodgeVisual(Identifier id, float casterAlpha, String textKey, int color, double textHeight,
		int textTicks, int blurTicks) implements FxVisual {
}
