package com.touhoumod.settings;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.touhoumod.TouhouMod;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * 서버 전체 설정 (월드에 저장, /touhou settings로 바꿈).
 * <ul>
 *   <li>mobSpawn: 몹 자연 스폰 (기본 꺼짐). 스폰알, 명령어 소환은 항상 된다.</li>
 *   <li>clearWeather: 날씨 맑음 고정 (기본 켜짐)</li>
 *   <li>fixedDaytime: 낮(정오) 고정 (기본 켜짐)</li>
 *   <li>noCooldown: 쿨타임 0 모드 (기본 꺼짐). 궁극기 게이지에만 적용: 게이지가 없어도 궁극기를 쓸 수 있고, 써도 줄지 않는다.
 *       일반 스킬에는 쿨타임이 없다 (선딜, 후딜만 있음, {@link com.touhoumod.skill.SkillCasts}).</li>
 *   <li>xpLog: 게임이 끝나면 플레이어별 경험치 기록을 채팅에 보여 줌 (기본 켜짐, 테스트용)</li>
 * </ul>
 * 다른 코드는 static 메서드({@link #mobSpawn()} 등)로 읽는다. 서버가 없을 때(클라이언트 등)는 기본값.
 */
public final class TouhouSettings extends SavedData {
	/** 설정 종류. 명령어 이름과 저장 이름. */
	public enum Key {
		MOB_SPAWN("mobspawn", false),
		WEATHER("weather", true),
		DAYTIME("daytime", true),
		NO_COOLDOWN("nocooldown", false),
		XP_LOG("xplog", true);

		private final String id;
		private final boolean defaultValue;

		Key(String id, boolean defaultValue) {
			this.id = id;
			this.defaultValue = defaultValue;
		}

		public String id() {
			return id;
		}

		public boolean defaultValue() {
			return defaultValue;
		}
	}

	private static final Codec<TouhouSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.BOOL.optionalFieldOf("mob_spawn", Key.MOB_SPAWN.defaultValue).forGetter(s -> s.mobSpawn),
			Codec.BOOL.optionalFieldOf("clear_weather", Key.WEATHER.defaultValue).forGetter(s -> s.clearWeather),
			Codec.BOOL.optionalFieldOf("fixed_daytime", Key.DAYTIME.defaultValue).forGetter(s -> s.fixedDaytime),
			Codec.BOOL.optionalFieldOf("no_cooldown", Key.NO_COOLDOWN.defaultValue).forGetter(s -> s.noCooldown),
			Codec.BOOL.optionalFieldOf("xp_log", Key.XP_LOG.defaultValue).forGetter(s -> s.xpLog)
	).apply(i, (mob, weather, day, noCd, xpLog) -> {
		TouhouSettings s = new TouhouSettings();
		s.mobSpawn = mob;
		s.clearWeather = weather;
		s.fixedDaytime = day;
		s.noCooldown = noCd;
		s.xpLog = xpLog;
		return s;
	}));

	private static final SavedDataType<TouhouSettings> TYPE = new SavedDataType<>(TouhouMod.id("settings"),
			TouhouSettings::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	/** 지금 서버의 설정 (서버 시작 때 읽고, 서버가 멈추면 지운다). */
	private static TouhouSettings current;

	private boolean mobSpawn = Key.MOB_SPAWN.defaultValue;
	private boolean clearWeather = Key.WEATHER.defaultValue;
	private boolean fixedDaytime = Key.DAYTIME.defaultValue;
	private boolean noCooldown = Key.NO_COOLDOWN.defaultValue;
	private boolean xpLog = Key.XP_LOG.defaultValue;

	static void load(MinecraftServer server) {
		current = server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	static void unload() {
		current = null;
	}

	public static boolean get(Key key) {
		TouhouSettings s = current;
		if (s == null) {
			return key.defaultValue;
		}
		return switch (key) {
			case MOB_SPAWN -> s.mobSpawn;
			case WEATHER -> s.clearWeather;
			case DAYTIME -> s.fixedDaytime;
			case NO_COOLDOWN -> s.noCooldown;
			case XP_LOG -> s.xpLog;
		};
	}

	/** 설정을 바꾸고 바로 적용한다. */
	public static void set(MinecraftServer server, Key key, boolean value) {
		if (current == null) {
			load(server);
		}
		switch (key) {
			case MOB_SPAWN -> current.mobSpawn = value;
			case WEATHER -> current.clearWeather = value;
			case DAYTIME -> current.fixedDaytime = value;
			case NO_COOLDOWN -> current.noCooldown = value;
			case XP_LOG -> current.xpLog = value;
		}
		current.setDirty();
		WorldRules.apply(server, key);
	}

	/** 몹 자연 스폰이 켜져 있는지. */
	public static boolean mobSpawn() {
		return get(Key.MOB_SPAWN);
	}

	/** 쿨타임 0 모드인지 (궁극기 게이지 무시: 게이지 없이 사용, 써도 줄지 않음). */
	public static boolean noCooldown() {
		return get(Key.NO_COOLDOWN);
	}
}
