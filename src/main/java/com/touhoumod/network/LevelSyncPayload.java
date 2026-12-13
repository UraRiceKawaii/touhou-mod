package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 서버 → 클라이언트: 내 레벨과 경험치 (화면 아래 레벨 표시용). 바뀔 때마다, 접속 때 보낸다.
 *
 * @param level   현재 레벨
 * @param xp      현재 레벨에서 모은 경험치 (만렙이면 0)
 * @param needed  다음 레벨까지 필요한 경험치 (만렙이면 0)
 * @param gain    이번에 얻은 경험치 (알림용, 0이면 알림 없음)
 * @param source  얻은 방법 ({@link com.touhoumod.level.XpSource} 순서, 알림이 없으면 -1)
 * @param levelUp 이번에 레벨이 올랐는지 (화면 가운데 "레벨 업!")
 */
public record LevelSyncPayload(int level, int xp, int needed, int gain, int source, boolean levelUp)
		implements CustomPacketPayload {
	public static final Type<LevelSyncPayload> TYPE = new Type<>(TouhouMod.id("level_sync"));
	public static final StreamCodec<RegistryFriendlyByteBuf, LevelSyncPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, LevelSyncPayload::level,
			ByteBufCodecs.VAR_INT, LevelSyncPayload::xp,
			ByteBufCodecs.VAR_INT, LevelSyncPayload::needed,
			ByteBufCodecs.VAR_INT, LevelSyncPayload::gain,
			ByteBufCodecs.INT, LevelSyncPayload::source,
			ByteBufCodecs.BOOL, LevelSyncPayload::levelUp,
			LevelSyncPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
