package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * 서버 → 모든 클라이언트: 몸 주변에 표시가 보이는 효과(부활 보호 아이콘, 기절 별 등)를 지금 가진 엔티티 id.
 * 상대 팀 것도 보낸다 (모두에게 보이는 표시). 바뀌었을 때만 보낸다. 처리는 {@link com.touhoumod.effect.StatusMarkers}.
 */
public record StatusMarkersPayload(List<Entry> markers) implements CustomPacketPayload {
	/**
	 * @param effect    효과 id
	 * @param entityIds 그 효과를 가진 엔티티 id
	 */
	public record Entry(Identifier effect, List<Integer> entityIds) {
		public static final StreamCodec<ByteBuf, Entry> CODEC = StreamCodec.composite(
				Identifier.STREAM_CODEC, Entry::effect,
				ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), Entry::entityIds,
				Entry::new);
	}

	public static final Type<StatusMarkersPayload> TYPE = new Type<>(TouhouMod.id("status_markers"));
	public static final StreamCodec<RegistryFriendlyByteBuf, StatusMarkersPayload> CODEC = StreamCodec.composite(
			Entry.CODEC.apply(ByteBufCodecs.list()), StatusMarkersPayload::markers, StatusMarkersPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
