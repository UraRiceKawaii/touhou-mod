package com.touhoumod.skill.fx;

/**
 * 초승달 칼날(검기) 모양의 수치와 계산. 세로로 긴 초승달 ")"의 위쪽 절반 모양이다.
 * 클라이언트 렌더링(칼날 그리기)과 서버 파티클(속도선 위치) 양쪽에서 같은 모양을 쓴다.
 *
 * <ul>
 *   <li>옆에서 보면: 땅에서 솟아올라 위로 갈수록 뒤로 휘어진다. 볼록한 쪽이 앞(진행 방향)을 향한다.
 *       호의 가운데가 가장 두껍고 위쪽 끝으로 갈수록 얇아져 뾰족하다.</li>
 *   <li>바닥: 좌우 bottomWidth x 앞뒤 bottomDepth로 입체적으로 두껍고, 위로 갈수록 얇아져 칼날로 이어진다.</li>
 *   <li>앞이나 뒤에서 보면: 바닥 폭이 가장 넓고 위로 갈수록 좁아진다.</li>
 * </ul>
 * 로컬 좌표: 오른쪽(좌우), 위, 앞(진행 방향). 원점은 칼날 중심선의 바닥이다.
 *
 * @param bottomWidth 바닥 폭 (블록, 좌우). 위로 갈수록 좁아진다
 * @param bottomDepth 바닥 앞뒤 길이 (블록)
 * @param height      높이 (블록)
 * @param sweepBack   꼭대기 끝이 바닥보다 뒤로 휘어진 거리 (블록)
 * @param thickness   호 가운데의 가장 두꺼운 곳 두께 (블록, 옆에서 본 초승달 두께)
 * @param baseRise    바닥 두께가 사라지는 높이 비율 (0~1). 이 높이 위로는 초승달 칼날 두께만 남는다
 */
public record BladeShape(double bottomWidth, double bottomDepth, double height, double sweepBack, double thickness,
		double baseRise) {

	/** 칼날 중심선 원호의 반지름. */
	private double arcRadius() {
		return (height * height + sweepBack * sweepBack) / (2.0 * sweepBack);
	}

	private double sweepAngle() {
		return Math.asin(Math.min(1.0, height / arcRadius()));
	}

	/** s 높이(0 = 바닥, 1 = 꼭대기)에서의 좌우 폭. 위로 갈수록 좁아진다. */
	public double widthAt(double s) {
		return bottomWidth * Math.pow(Math.max(0.0, 1.0 - s), 0.8);
	}

	/**
	 * s 높이에서의 두께 = 초승달 칼날 두께 + 바닥 두께.
	 * 초승달은 호 가운데가 가장 두껍고 양 끝에서 0 (뾰족), 바닥 두께는 baseRise 높이까지 부드럽게 0으로 줄어든다.
	 */
	public double thicknessAt(double s) {
		double crescent = thickness * Math.pow(Math.max(0.0, Math.sin(Math.PI * s)), 0.8);
		double base = 0.0;
		if (baseRise > 0.0 && s < baseRise) {
			double k = 1.0 - s / baseRise;
			base = bottomDepth * k * k;
		}
		return crescent + base;
	}

	/**
	 * s 높이에서 중심선 위의 점과 바깥(앞쪽) 법선: [위, 앞, 법선의 위 성분, 법선의 앞 성분].
	 * 두께는 이 법선 방향으로 붙는다.
	 */
	public double[] arc(double s) {
		double r = arcRadius();
		double theta = s * sweepAngle();
		return new double[]{r * Math.sin(theta), -r * (1.0 - Math.cos(theta)), Math.sin(theta), Math.cos(theta)};
	}

	/** s 높이, 좌우 u, 두께 방향 offset(+ 앞쪽, - 뒤쪽) 위치의 로컬 좌표 [오른쪽, 위, 앞]. */
	public double[] point(double s, double u, double offset) {
		double[] a = arc(s);
		return new double[]{u, a[0] + a[2] * offset, a[1] + a[3] * offset};
	}
}
