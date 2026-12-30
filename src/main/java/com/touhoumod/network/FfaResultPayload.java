package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 서버 → 클라이언트: 개인전 결과 (게임이 끝날 때). 다음 게임이 시작되면 active=false로 지운다.
 *
 * @param active 보여 줄 결과가 있는지
 * @param rows   순위 순서
 */
public record FfaResultPayload(boolean active, List<Row> rows) implements CustomPacketPayload {
	public static final Type<FfaResultPayload> TYPE = new Type<>(TouhouMod.id("ffa_result"));
	public static final StreamCodec<RegistryFriendlyByteBuf, FfaResultPayload> CODEC =
			StreamCodec.ofMember(FfaResultPayload::write, FfaResultPayload::read);
	public static final FfaResultPayload CLEAR = new FfaResultPayload(false, List.of());

	/**
	 * @param rank      순위 (같은 기록은 같은 순위)
	 * @param character 캐릭터 id (없으면 빈 문자열)
	 * @param damage    적에게 준 데미지 (반올림)
	 */
	public record Row(UUID id, String name, int rank, String character, int level, int score, int kills, int deaths,
			int damage) {
	}

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeBoolean(active);
		buf.writeVarInt(rows.size());
		for (Row r : rows) {
			UUIDUtil.STREAM_CODEC.encode(buf, r.id);
			buf.writeUtf(r.name);
			buf.writeVarInt(r.rank);
			buf.writeUtf(r.character);
			buf.writeVarInt(r.level);
			buf.writeVarInt(r.score);
			buf.writeVarInt(r.kills);
			buf.writeVarInt(r.deaths);
			buf.writeVarInt(r.damage);
		}
	}

	private static FfaResultPayload read(RegistryFriendlyByteBuf buf) {
		boolean active = buf.readBoolean();
		int n = buf.readVarInt();
		List<Row> rows = new ArrayList<>(n);
		for (int i = 0; i < n; i++) {
			rows.add(new Row(UUIDUtil.STREAM_CODEC.decode(buf), buf.readUtf(), buf.readVarInt(), buf.readUtf(),
					buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));
		}
		return new FfaResultPayload(active, List.copyOf(rows));
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
