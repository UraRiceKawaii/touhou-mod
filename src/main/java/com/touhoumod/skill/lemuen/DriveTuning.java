package com.touhoumod.skill.lemuen;

import com.touhoumod.TouhouMod;
import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * 르무엔 휠체어의 주행 감각 수치. 기본값은 {@link Param}에 있고, 서버의 {@code config/touhoumod_drive.properties}에서 읽는다
 * (없으면 기본값으로 만든다). 파일을 고치고 {@code /touhou drive reload}를 치면 게임을 켠 채로 바로 적용되고,
 * 모든 클라이언트에 보내진다 ({@code DriveTuningPayload}).
 *
 * <p>최고 속도와 순간부스트는 밸런스 수치라 여기에 없다 ({@code roster/Lemuen}의 {@code DriveSkill.Stats}).
 */
public final class DriveTuning {
	/** 파일의 항목 하나: 이름, 기본값, 허용 범위, 설명. */
	public enum Param {
		ACCEL_SECONDS("accel_seconds", 1.0, 0.05, 20, "정지에서 최고 속도까지 걸리는 시간 (초). 처음에 빠르고 최고 속도 근처에서 천천히 붙는다"),
		COAST_SECONDS("coast_seconds", 2.0, 0.05, 20, "키를 모두 뗐을 때 최고 속도에서 멈출 때까지 (초)"),
		BRAKE_SECONDS("brake_seconds", 0.8, 0.1, 20, "브레이크로 최고 속도에서 멈출 때까지 (초)"),
		BRAKE_RAMP_SECONDS("brake_ramp_seconds", 0.35, 0.0, 5, "브레이크가 끝까지 듣기까지 걸리는 시간 (초). 클수록 묵직하다"),
		REVERSE_SPEED("reverse_speed", 0.3, 0.0, 1, "후진 최고 속도 (최고 속도 비율)"),
		REVERSE_SECONDS("reverse_seconds", 0.8, 0.05, 20, "후진 최고 속도까지 걸리는 시간 (초)"),
		TURN_RATE("turn_rate", 90, 0, 720, "일반 회전 (초당 도)"),
		STEER_SECONDS("steer_seconds", 0.15, 0.0, 5, "핸들이 끝까지 꺾이거나 풀리는 시간 (초)"),
		TURN_FULL_SPEED("turn_full_speed", 0.25, 0.01, 1, "이 속도(최고 속도 비율)보다 느리면 그만큼 덜 꺾인다. 멈추면 돌지 않는다"),
		CORNER_SPEED("corner_speed", 0.8, 0.1, 1, "계속 꺾을 때 줄어드는 최고 속도 (비율)"),
		CORNER_SECONDS("corner_seconds", 1.5, 0.05, 20, "계속 꺾어 그 속도까지 줄어드는 시간 (초)"),
		CORNER_RECOVER_SECONDS("corner_recover_seconds", 0.4, 0.05, 20, "핸들을 편 뒤 최고 속도 제한이 풀리는 시간 (초)"),
		DRIFT_MIN_SPEED("drift_min_speed", 0.5, 0.0, 1, "드리프트를 시작할 수 있는 속도 (최고 속도 비율)"),
		DRIFT_TURN_RATE("drift_turn_rate", 180, 0, 720, "드리프트 회전 (초당 도)"),
		DRIFT_NEUTRAL("drift_neutral", 0.55, 0.0, 1, "드리프트 중 방향키를 뗐을 때의 회전 비율"),
		DRIFT_COUNTER("drift_counter", 0.2, 0.0, 1, "드리프트 중 쉬프트를 누른 채 반대 방향키를 눌렀을 때의 회전 비율"),
		DRIFT_GRIP("drift_grip", 4.5, 0.1, 50, "드리프트 중 가는 방향이 차체 방향을 따라오는 세기. 작을수록 많이 미끄러진다"),
		DRIFT_MAX_SLIP("drift_max_slip", 50, 0, 89, "차체와 가는 방향이 벌어지는 최대 각도 (도)"),
		DRIFT_SPEED("drift_speed", 0.9, 0.1, 1, "드리프트 중 줄어드는 최저 속도 (최고 속도 비율)"),
		DRIFT_LOSS_SECONDS("drift_loss_seconds", 0.8, 0.05, 20, "최고 속도에서 그 속도까지 줄어드는 시간 (초)"),
		DRIFT_RELEASE_SECONDS("drift_release_seconds", 0.6, 0.05, 10, "쉬프트만 뗐을 때 드리프트가 서서히 풀리는 시간 (초)"),
		STRAIGHTEN_SECONDS("straighten_seconds", 0.15, 0.0, 5, "반대 방향키로 끝냈을 때 차체가 바로잡히는 시간 (초)"),
		DRIFT_TILT("drift_tilt", 9, 0, 45, "드리프트 중 차체가 기우는 각도 (도)"),
		TURN_TILT("turn_tilt", 2.5, 0, 45, "일반 회전 중 차체가 기우는 각도 (도)");

		final String key;
		final double normal;
		final double min;
		final double max;
		final String description;

		Param(String key, double normal, double min, double max, String description) {
			this.key = key;
			this.normal = normal;
			this.min = min;
			this.max = max;
			this.description = description;
		}
	}


	/** 지금 적용 중인 수치. 서버는 파일에서, 클라이언트는 서버가 보낸 것으로 바꾼다. */
	private static volatile DriveTuning current = new DriveTuning(defaults());

	private final double[] values;

	private DriveTuning(double[] values) {
		this.values = values;
	}

	public double get(Param param) {
		return values[param.ordinal()];
	}

	public static DriveTuning current() {
		return current;
	}

	/** 패킷으로 보낼 값 (Param 순서). */
	public double[] values() {
		return values.clone();
	}

	/** 서버가 보낸 수치를 적용한다 (클라이언트). */
	public static void accept(double[] values) {
		if (values.length == Param.values().length) {
			current = new DriveTuning(clamp(values.clone()));
		}
	}

	private static double[] defaults() {
		double[] values = new double[Param.values().length];
		for (Param param : Param.values()) {
			values[param.ordinal()] = param.normal;
		}
		return values;
	}

	private static double[] clamp(double[] values) {
		for (Param param : Param.values()) {
			double v = values[param.ordinal()];
			values[param.ordinal()] = Double.isFinite(v) ? Math.clamp(v, param.min, param.max) : param.normal;
		}
		return values;
	}

	public static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("touhoumod_drive.properties");
	}

	/**
	 * 파일을 다시 읽어 적용한다 (서버). 파일이 없으면 기본값으로 만든다.
	 *
	 * @return 숫자가 아니거나 범위를 벗어나 고쳐 쓴 항목 이름들
	 * @throws IOException 파일을 읽거나 만들 수 없을 때 (지금 수치는 그대로)
	 */
	public static List<String> load() throws IOException {
		if (!Files.exists(file())) {
			write();
		}
		Properties properties = new Properties();
		try (BufferedReader reader = Files.newBufferedReader(file(), StandardCharsets.UTF_8)) {
			properties.load(reader);
		} catch (IllegalArgumentException e) { // 잘못된 \\u 표기
			throw new IOException(e);
		}
		double[] values = defaults();
		List<String> wrong = new ArrayList<>();
		for (Param param : Param.values()) {
			String text = properties.getProperty(param.key);
			if (text == null) {
				continue; // 빠진 항목은 기본값
			}
			try {
				double value = Double.parseDouble(text.trim());
				values[param.ordinal()] = value;
				if (!(value >= param.min && value <= param.max)) {
					wrong.add(param.key);
				}
			} catch (NumberFormatException e) {
				wrong.add(param.key);
			}
		}
		current = new DriveTuning(clamp(values));
		return wrong;
	}

	/** 서버가 켜질 때: 읽지 못하면 기본값으로 계속한다. */
	static void loadOrDefault() {
		try {
			List<String> wrong = load();
			if (!wrong.isEmpty()) {
				TouhouMod.LOGGER.warn("주행 수치가 잘못됨 {}: {}", file(), wrong);
			}
		} catch (IOException e) {
			TouhouMod.LOGGER.warn("주행 수치를 읽지 못해 기본값을 씀: {}", file(), e);
		}
	}

	private static void write() throws IOException {
		StringBuilder text = new StringBuilder("# 르무엔 휠체어 주행 수치. 고친 뒤 게임에서 /touhou drive reload 를 치면 바로 적용된다.\n"
				+ "# 이 파일을 지우고 다시 불러오면 기본값으로 새로 만든다.\n");
		for (Param param : Param.values()) {
			text.append(String.format(Locale.ROOT, "%n# %s (기본 %s, %s ~ %s)%n%s = %s%n", param.description, param.normal,
					param.min, param.max, param.key, param.normal));
		}
		Files.createDirectories(file().getParent());
		Files.writeString(file(), text.toString(), StandardCharsets.UTF_8);
	}
}
