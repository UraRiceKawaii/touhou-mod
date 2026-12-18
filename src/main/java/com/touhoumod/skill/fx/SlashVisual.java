package com.touhoumod.skill.fx;

import net.minecraft.resources.Identifier;

/**
 * 클라이언트가 그리는 짧게 번쩍이는 베기 자국 (코이시 기습 등, {@link FxVisual}).
 * 대상 앞에 비스듬한 초승달 모양 빛이 나타났다가 lifeTicks 동안 옆으로 그어지며 사라진다.
 *
 * @param id          설정 이름
 * @param casterAlpha 시전자 화면 불투명도 비율
 * @param coreColor   가운데 밝은 색 (0xRRGGBB)
 * @param edgeColor   바깥 빛 색
 * @param radius      초승달 반지름 (블록)
 * @param thickness   초승달 가장 두꺼운 곳 두께 (블록)
 * @param arcDegrees  초승달이 그어지는 각도 (도)
 * @param tiltDegrees 비스듬히 기운 각도 (도, 0 = 수평으로 베기)
 * @param lifeTicks   보이는 시간 (틱)
 */
public record SlashVisual(Identifier id, float casterAlpha, int coreColor, int edgeColor, double radius,
		double thickness, double arcDegrees, double tiltDegrees, int lifeTicks) implements FxVisual {
}
