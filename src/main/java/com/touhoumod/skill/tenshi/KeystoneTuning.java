package com.touhoumod.skill.tenshi;

import com.touhoumod.tuning.TuningFile;

import java.util.List;

/**
 * 요석의 충전 시간과 사거리. 기본값은 여기 있고, 서버의 {@code config/touhoumod_keystone.properties}에서 읽는다 ({@link TuningFile}).
 * 파일을 고치고 {@code /touhou keystone reload}를 치면 게임을 켠 채로 바로 적용된다.
 *
 * <p>충전 한 번은 시작할 때의 수치를 끝까지 쓴다: 충전 도중에 바뀌어도 보인 자리와 솟는 자리가 같다.
 *
 * @param chargeSeconds 최소 거리에서 최대 거리까지 나아가는 시간 (초) = 최대 충전 시간
 * @param minRange      충전하지 않았을 때 거리 (블록)
 * @param maxRange      최대로 충전했을 때 거리
 */
public record KeystoneTuning(double chargeSeconds, double minRange, double maxRange) {
	public static final TuningFile FILE = new TuningFile("keystone", "텐시 요석 수치", List.of(
			new TuningFile.Param("charge_seconds", 1.8, 0.1, 20, "위치 표시가 최소 거리에서 최대 거리까지 일정한 속도로 나아가는 시간 (초) = 최대 충전 시간"),
			new TuningFile.Param("min_range", 3, 0, 50, "충전을 시작할 때의 거리 (블록)"),
			new TuningFile.Param("max_range", 15, 0, 50, "최대로 충전했을 때의 거리 (블록). min_range보다 작을 수 없다")),
			(values, wrong) -> {
				if (values[2] < values[1]) {
					values[2] = values[1];
					wrong.add("max_range");
				}
			});

	/** 지금 적용 중인 수치. */
	public static KeystoneTuning current() {
		double[] v = FILE.values();
		return new KeystoneTuning(v[0], v[1], v[2]);
	}

	/** 충전을 시작한 뒤 seconds초가 지났을 때의 거리: 최소 거리에서 최대 거리까지 일정한 속도로 나아가고, 끝에서 멈춘다. */
	public double rangeAfter(double seconds) {
		return rangeAt(seconds / chargeSeconds);
	}

	/** 충전 정도(0~1)에 따른 거리. */
	double rangeAt(double charge) {
		return minRange + (maxRange - minRange) * Math.clamp(charge, 0.0, 1.0);
	}
}
