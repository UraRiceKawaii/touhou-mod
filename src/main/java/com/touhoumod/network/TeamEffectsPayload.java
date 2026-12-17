package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.UUID;

/**
 * 서버 → 클라이언트: 같은 팀 플레이어(나 포함)가 지금 받고 있는 효과 (탭 목록 아이콘용).
 * 받는 사람마다 따로 만들어서 <b>같은 팀 것만</b> 보낸다 (상대 팀 효과는 보내지 않음). 바뀌었을 때 일정 간격으로 보낸다.
 */
public record TeamEffectsPayload(List<Entry> players) implements CustomPacketPayload {
	/**
	 * @param id      플레이어 UUID
	 * @param effects 버프창에 보이는 효과 id (좋은 효과 먼저)
	 */
	public record Entry(UUID id, List<Identifier> effects) {
		public static final StreamCodec<ByteBuf, Entry> CODEC = StreamCodec.composite(
				UUIDUtil.STREAM_CODEC, Entry::id,
				Identifier.STREAM_CODEC.apply(ByteBufCodecs.list()), Entry::effects,
				Entry::new);
	}

	public static final Type<TeamEffectsPayload> TYPE = new Type<>(TouhouMod.id("team_effects"));
	public static final StreamCodec<RegistryFriendlyByteBuf, TeamEffectsPayload> CODEC = StreamCodec.composite(
			Entry.CODEC.apply(ByteBufCodecs.list()), TeamEffectsPayload::players, TeamEffectsPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
