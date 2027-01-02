package com.touhoumod.tuning;

import com.touhoumod.TouhouMod;
import com.touhoumod.network.TuningPayload;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * 게임을 켠 채로 고칠 수 있는 수치 파일 하나 (휠체어 주행, 요석).
 *
 * <p>서버의 {@code config/touhoumod_<id>.properties}에서 읽는다 (없으면 기본값으로 만든다). 파일을 고치고
 * {@code /touhou <id> reload}를 치면 바로 적용되고, 접속한 모두에게 보내진다 ({@link TuningPayload}). 접속할 때도 보낸다.
 * 새 파일은 {@link Param} 목록으로 하나 만들어 {@link #register}하고 {@code TouhouCommand}에 명령어를 더하면 된다.
 */
public final class TuningFile {
	/** 파일의 항목 하나: 이름, 기본값, 허용 범위, 설명. */
	public record Param(String key, double normal, double min, double max, String description) {
	}

	/** 항목끼리의 관계를 확인해 고친다 (없으면 아무 일도 안 함). 고친 항목 이름을 wrong에 더한다. */
	@FunctionalInterface
	public interface Check {
		void fix(double[] values, List<String> wrong);
	}

	private static final Map<String, TuningFile> FILES = new LinkedHashMap<>();

	private final String id;
	private final String title;
	private final List<Param> params;
	private final Check check;
	/** 지금 적용 중인 수치 (항목 순서, 바꾸지 않고 통째로 갈아 끼운다). 서버는 파일에서, 클라이언트는 서버가 보낸 것으로 바꾼다. */
	private volatile double[] values;

	public TuningFile(String id, String title, List<Param> params, Check check) {
		this.id = id;
		this.title = title;
		this.params = List.copyOf(params);
		this.check = check;
		this.values = defaults();
	}

	/** 서버가 켜질 때 읽고, 접속한 플레이어에게 보내도록 등록한다. */
	public static void register(TuningFile file) {
		FILES.put(file.id, file);
		ServerLifecycleEvents.SERVER_STARTING.register(server -> file.loadOrDefault());
		ServerPlayerEvents.JOIN.register(file::send);
	}

	/** 서버가 보낸 수치를 적용한다 (클라이언트). */
	public static void accept(TuningPayload payload) {
		TuningFile file = FILES.get(payload.id());
		if (file != null && payload.values().length == file.params.size()) {
			file.values = file.clamp(payload.values().clone());
		}
	}

	public String id() {
		return id;
	}

	/** 지금 적용 중인 수치 (항목 순서). 고치면 안 된다. */
	public double[] values() {
		return values;
	}

	public Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("touhoumod_" + id + ".properties");
	}

	private void send(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, TuningPayload.TYPE)) {
			ServerPlayNetworking.send(player, new TuningPayload(id, values));
		}
	}

	/** 지금 수치를 접속한 모두에게 보낸다. */
	public void broadcast(MinecraftServer server) {
		server.getPlayerList().getPlayers().forEach(this::send);
	}

	private double[] defaults() {
		return params.stream().mapToDouble(Param::normal).toArray();
	}

	private double[] clamp(double[] values) {
		for (int i = 0; i < values.length; i++) {
			Param param = params.get(i);
			values[i] = Double.isFinite(values[i]) ? Math.clamp(values[i], param.min(), param.max()) : param.normal();
		}
		return values;
	}

	/**
	 * 파일을 다시 읽어 적용한다 (서버). 파일이 없으면 기본값으로 만든다.
	 *
	 * @return 숫자가 아니거나 범위를 벗어나 고쳐 쓴 항목 이름들
	 * @throws IOException 파일을 읽거나 만들 수 없을 때 (지금 수치는 그대로)
	 */
	public List<String> load() throws IOException {
		if (!Files.exists(path())) {
			write();
		}
		Properties properties = new Properties();
		try (BufferedReader reader = Files.newBufferedReader(path(), StandardCharsets.UTF_8)) {
			properties.load(reader);
		} catch (IllegalArgumentException e) { // 잘못된 \\u 표기
			throw new IOException(e);
		}
		double[] read = defaults();
		List<String> wrong = new ArrayList<>();
		for (int i = 0; i < read.length; i++) {
			Param param = params.get(i);
			String text = properties.getProperty(param.key());
			if (text == null) {
				continue; // 빠진 항목은 기본값
			}
			try {
				double value = Double.parseDouble(text.trim());
				read[i] = value;
				if (!(value >= param.min() && value <= param.max())) {
					wrong.add(param.key());
				}
			} catch (NumberFormatException e) {
				wrong.add(param.key());
			}
		}
		clamp(read);
		check.fix(read, wrong);
		values = read;
		return wrong;
	}

	/** 서버가 켜질 때: 읽지 못하면 기본값으로 계속한다. */
	private void loadOrDefault() {
		try {
			List<String> wrong = load();
			if (!wrong.isEmpty()) {
				TouhouMod.LOGGER.warn("수치가 잘못됨 {}: {}", path(), wrong);
			}
		} catch (IOException e) {
			TouhouMod.LOGGER.warn("수치를 읽지 못해 기본값을 씀: {}", path(), e);
		}
	}

	private void write() throws IOException {
		StringBuilder text = new StringBuilder("# " + title + ". 고친 뒤 게임에서 /touhou " + id + " reload 를 치면 바로 적용된다.\n"
				+ "# 이 파일을 지우고 다시 불러오면 기본값으로 새로 만든다.\n");
		for (Param param : params) {
			text.append(String.format(Locale.ROOT, "%n# %s (기본 %s, %s ~ %s)%n%s = %s%n", param.description(),
					param.normal(), param.min(), param.max(), param.key(), param.normal()));
		}
		Files.createDirectories(path().getParent());
		Files.writeString(path(), text.toString(), StandardCharsets.UTF_8);
	}
}
