package com.touhoumod.skill.fx;

import net.minecraft.resources.Identifier;

/**
 * 크게 퍼지는 빛 (클라이언트가 그림). 시전자 발밑에서 빛 고리가 바깥으로 퍼지며 옅어지고, 몸 가운데의 빛 덩어리가
 * 번쩍 커졌다가 사라지며, 빛기둥이 잠깐 솟는다. 대요정 "대요정의 축복" 등.
 *
 * @param id             설정 이름
 * @param casterAlpha    시전자 화면에서의 불투명도 비율 (시야를 가리지 않게)
 * @param coreColor      밝은 가운데 색 (0xRRGGBB)
 * @param glowColor      바깥 빛 색 (0xRRGGBB)
 * @param ringRadius     고리가 다 퍼졌을 때의 반경 (블록)
 * @param ringWidth      고리 띠 폭 (블록)
 * @param rings          차례로 퍼지는 고리 수
 * @param ringStagger    다음 고리가 퍼지기 시작하는 간격 (틱)
 * @param orbRadius      몸 가운데 빛 덩어리의 최대 반경 (블록)
 * @param columnHeight   빛기둥 높이 (블록, 0이면 없음)
 * @param columnWidth    빛기둥 굵기 (블록, 바깥 빛까지. 가운데 밝은 부분은 이것의 40%)
 * @param durationTicks  고리 하나가 다 퍼지는 시간 (틱)
 */
public record BurstVisual(Identifier id, float casterAlpha, int coreColor, int glowColor, double ringRadius,
		double ringWidth, int rings, int ringStagger, double orbRadius, double columnHeight, double columnWidth, int durationTicks)
		implements FxVisual {
	/** 이펙트 전체 시간 (틱). */
	public int totalTicks() {
		return durationTicks + Math.max(0, rings - 1) * ringStagger;
	}
}
