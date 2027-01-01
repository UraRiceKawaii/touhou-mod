package com.touhoumod.race;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.touhoumod.TouhouMod;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.ToIntFunction;

/** 플레이어마다 가장 빠른 랩과 가장 빠른 완주 기록 (밀리초). 월드에 저장되어 서버를 껐다 켜도 남는다. */
public final class RaceRecords extends SavedData {
	/** 기록이 없음. */
	public static final int NONE = -1;

	/** @param lap 가장 빠른 한 바퀴, @param race 가장 빠른 완주. 없으면 {@link #NONE} */
	public record Entry(UUID id, String name, int lap, int race) {
		private static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
				UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(Entry::id),
				Codec.STRING.fieldOf("name").forGetter(Entry::name),
				Codec.INT.optionalFieldOf("lap", NONE).forGetter(Entry::lap),
				Codec.INT.optionalFieldOf("race", NONE).forGetter(Entry::race)
		).apply(i, Entry::new));
	}

	private static final Codec<RaceRecords> CODEC = Entry.CODEC.listOf().xmap(list -> {
		RaceRecords records = new RaceRecords();
		list.forEach(e -> records.entries.put(e.id(), e));
		return records;
	}, records -> List.copyOf(records.entries.values())).fieldOf("records").codec();

	private static final SavedDataType<RaceRecords> TYPE = new SavedDataType<>(TouhouMod.id("race_records"),
			RaceRecords::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final Map<UUID, Entry> entries = new HashMap<>();

	private static RaceRecords data(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	public static Entry get(MinecraftServer server, UUID id) {
		Entry entry = data(server).entries.get(id);
		return entry == null ? new Entry(id, "", NONE, NONE) : entry;
	}

	/** 한 바퀴 기록을 넣는다. 개인 최고 기록이면 true. */
	static boolean lap(MinecraftServer server, UUID id, String name, int ms) {
		Entry old = get(server, id);
		boolean best = old.lap() == NONE || ms < old.lap();
		put(server, new Entry(id, name, best ? ms : old.lap(), old.race()));
		return best;
	}

	/** 완주 기록을 넣는다. 개인 최고 기록이면 true. */
	static boolean race(MinecraftServer server, UUID id, String name, int ms) {
		Entry old = get(server, id);
		boolean best = old.race() == NONE || ms < old.race();
		put(server, new Entry(id, name, old.lap(), best ? ms : old.race()));
		return best;
	}

	private static void put(MinecraftServer server, Entry entry) {
		RaceRecords data = data(server);
		data.entries.put(entry.id(), entry);
		data.setDirty();
	}

	/** 빠른 순서대로 상위 기록. time = {@link Entry#lap} 또는 {@link Entry#race}. */
	public static List<Entry> top(MinecraftServer server, ToIntFunction<Entry> time) {
		return data(server).entries.values().stream().filter(e -> time.applyAsInt(e) != NONE)
				.sorted(Comparator.comparingInt(time)).limit(RaceConfig.RECORD_TOP).toList();
	}

	/** 분:초.백분의 일 초 (예: 1:52.37). 기록이 없으면 "-". */
	public static String format(int ms) {
		if (ms < 0) {
			return "-";
		}
		return String.format(Locale.ROOT, "%d:%02d.%02d", ms / 60000, ms / 1000 % 60, ms / 10 % 100);
	}
}
