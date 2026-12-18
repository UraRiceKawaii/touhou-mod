package com.touhoumod.skill.fx;

import net.minecraft.resources.Identifier;

/**
 * 클라이언트가 그리는 밧줄과 밧줄 끝의 눈 (코이시 "캐치 앤드 로즈", {@link FxVisual}).
 * 밧줄은 시전자 손에서 투사체(날아가는 중) 또는 걸린 대상까지 이어진다.
 * 밧줄 끝의 눈은 날아가는 동안 감겨 있고, 대상에게 맞는 순간 번쩍 떠지며 짧게 빛난 뒤 끌어당기는 동안 대상을 바라본다.
 *
 * @param id           설정 이름
 * @param casterAlpha  시전자 화면 불투명도 비율
 * @param ropeColor    밧줄 색 (0xRRGGBB)
 * @param glowColor    밧줄 둘레 빛 색
 * @param ropeWidth    밧줄 굵기 (블록)
 * @param glowWidth    밧줄 둘레 빛 굵기 (블록)
 * @param waveSize     날아가는 동안 밧줄이 출렁이는 폭 (블록)
 * @param eyeSize      눈알 지름 (블록)
 * @param eyeballColor 눈알 색 (동그란 보라색 눈알)
 * @param rimColor     눈알 테두리 색
 * @param lidColor     감긴 눈꺼풀 선 색
 * @param scleraColor  뜬 눈의 흰자 색
 * @param pupilColor   눈동자 색
 * @param openTicks    맞는 순간 눈이 다 떠지기까지 (틱)
 * @param flashColor   맞는 순간 번쩍이는 빛 색
 * @param flashTicks   번쩍이는 시간 (틱)
 * @param flashSize    번쩍이는 빛 크기 (눈알 지름 대비 배율)
 * @param fadeTicks    끝난 뒤 밧줄이 사라지는 시간 (틱)
 */
public record RopeVisual(Identifier id, float casterAlpha, int ropeColor, int glowColor, double ropeWidth,
		double glowWidth, double waveSize, double eyeSize, int eyeballColor, int rimColor, int lidColor,
		int scleraColor, int pupilColor, int openTicks, int flashColor, int flashTicks, double flashSize,
		int fadeTicks) implements FxVisual {
}
