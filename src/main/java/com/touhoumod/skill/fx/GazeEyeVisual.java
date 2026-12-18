package com.touhoumod.skill.fx;

import net.minecraft.resources.Identifier;

/**
 * 무의식의 시선(코이시 궁극기)에 걸린 대상의 머리 위에 떠 있는 큰 눈과, 당한 본인 화면 연출 (클라이언트가 그림).
 *
 * @param id              설정 이름
 * @param casterAlpha     당한 본인 화면(1인칭)에서의 불투명도 비율 (머리 위라 거의 보이지 않지만 위를 볼 때 가리지 않게)
 * @param rimColor        눈 테두리 색 (보라)
 * @param eyeColor        눈 안쪽 색 (검정)
 * @param irisColor       눈동자 둘레 색 (아주 어두운 보라)
 * @param pupilColor      눈동자 색 (검정)
 * @param glowColor       눈 둘레에 은은하게 번지는 빛 색
 * @param width           눈 너비 (블록)
 * @param height          다 떠졌을 때 눈 높이 (블록)
 * @param aboveHead       머리 꼭대기에서 눈 가운데까지 높이 (블록)
 * @param lookDownDegrees 대상을 내려다보도록 아래로 숙인 각도 (도)
 * @param openSeconds     천천히 떠지는 시간 (초)
 * @param closeSeconds    끝날 때 감기는 시간 (초)
 * @param screenEyeSeconds 당한 본인 화면 가운데에 큰 눈이 떴다 사라지는 시간 (초)
 * @param screenEyeSize   화면 가운데 눈 너비 (화면 너비 대비 비율)
 * @param vignetteColor   그 뒤 화면 가장자리를 어둡게 덮는 색
 * @param vignetteAlpha   화면 가장자리 가장 진한 곳의 불투명도 (0~1)
 * @param vignetteSize    어두워지는 가장자리 폭 (화면 짧은 변 대비 비율)
 */
public record GazeEyeVisual(Identifier id, float casterAlpha, int rimColor, int eyeColor, int irisColor,
		int pupilColor, int glowColor, double width, double height, double aboveHead, double lookDownDegrees,
		double openSeconds, double closeSeconds, double screenEyeSeconds, double screenEyeSize, int vignetteColor,
		float vignetteAlpha, double vignetteSize) implements FxVisual {
}
