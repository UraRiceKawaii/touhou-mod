package com.touhoumod.skill.fx;

import net.minecraft.resources.Identifier;

/**
 * 시전자 등에 나타나는 반투명 요정 날개 (클라이언트가 그림, 시전자 몸을 따라다닌다). 대요정 "대요정의 축복".
 *
 * <p>움직임 (시전 시간 = 날개가 크게 파닥이는 순간까지):
 * 뒤로 접힌 채 나타남 → 옆으로 펼쳐짐 → 뒤로 크게 젖혔다가 → 시전 시간 끝에 앞으로 크게 한 번 파닥임 → 옅어지며 사라짐.
 * 시간은 모두 시전 시간에 대한 비율이라, 시전 시간을 바꿔도 파닥이는 순간은 항상 시전 끝(효과가 걸리는 순간)이다.
 *
 * @param id           설정 이름
 * @param casterAlpha  시전자 1인칭 화면에서의 불투명도 비율 (컷신 중에는 선명하게)
 * @param innerColor   날개 안쪽(뿌리 쪽) 색 (0xRRGGBB)
 * @param outerColor   날개 바깥쪽 색 (0xRRGGBB)
 * @param edgeColor    날개 테두리 빛 색 (0xRRGGBB)
 * @param alpha        날개 불투명도 (0~1, 반투명하게)
 * @param scale        날개 크기 배율 (1.0 = 위 날개 길이 약 1.5블록)
 * @param unfoldEnd    펼쳐짐이 끝나는 시점 (시전 시간 비율)
 * @param windUpEnd    뒤로 젖히기가 끝나는 시점 (시전 시간 비율). 이때부터 시전 끝까지 크게 파닥인다
 * @param fadeSeconds  파닥인 뒤 사라지는 시간 (초)
 */
public record WingVisual(Identifier id, float casterAlpha, int innerColor, int outerColor, int edgeColor, float alpha,
		double scale, double unfoldEnd, double windUpEnd, double fadeSeconds) implements FxVisual {
}
