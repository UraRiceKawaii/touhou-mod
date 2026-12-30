package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 서버 → 클라이언트: 개인전 게임 상황 (거점 상태, 점수 순위). 게임 중 {@code ffa.FfaConfig#SYNC_INTERVAL_TICKS}마다,
 * 끝나면 active=false로 한 번 보낸다.
 *
 * @param active  개인전 게임 중인지
 * @param zones   거점 (번호 순서)
 * @param players 참가자 (순위 순서)
 */
public record FfaStatePayload(boolean active, List<Zone> zones, List<Player> players) implements CustomPacketPayload {
	public static final Type<FfaStatePayload> TYPE = new Type<>(TouhouMod.id("ffa_state"));
	public static final StreamCodec<RegistryFriendlyByteBuf, FfaStatePayload> CODEC =
			StreamCodec.ofMember(FfaStatePayload::write, FfaStatePayload::read);
	public static final FfaStatePayload INACTIVE = new FfaStatePayload(false, List.of(), List.of());

	/** 거점 상태: 빈 곳. */
	public static final int EMPTY = 0;
	/** 거점 상태: 혼자 (점수가 쌓임). */
	public static final int ALONE = 1;
	/** 거점 상태: 여럿 (아무도 점수를 못 얻음). */
	public static final int CONTESTED = 2;

	/**
	 * @param label    번호 (A, B …)
	 * @param pos      발 자리 블록 (바닥 바로 위)
	 * @param state    {@link #EMPTY}, {@link #ALONE}, {@link #CONTESTED}
	 * @param holder   혼자 있는 사람 (아니면 null)
	 * @param progress 혼자 있는 사람의 다음 점수까지 지난 비율 (0~1)
	 */
	public record Zone(String label, BlockPos pos, int state, UUID holder, float progress) {
	}

	/**
	 * @param id     플레이어
	 * @param name   이름
	 * @param score  점수
	 * @param kills  킬
	 * @param deaths 데스
	 * @param rank   순위 (같은 점수는 같은 순위)
	 * @param leader 1위인지 (왕관, 동점 1위 모두)
	 */
	public record Player(UUID id, String name, int score, int kills, int deaths, int rank, boolean leader) {
	}

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeBoolean(active);
		buf.writeVarInt(zones.size());
		for (Zone z : zones) {
			buf.writeUtf(z.label);
			buf.writeBlockPos(z.pos);
			buf.writeByte(z.state);
			buf.writeBoolean(z.holder != null);
			if (z.holder != null) {
				UUIDUtil.STREAM_CODEC.encode(buf, z.holder);
			}
			buf.writeFloat(z.progress);
		}
		buf.writeVarInt(players.size());
		for (Player p : players) {
			UUIDUtil.STREAM_CODEC.encode(buf, p.id);
			buf.writeUtf(p.name);
			buf.writeVarInt(p.score);
			buf.writeVarInt(p.kills);
			buf.writeVarInt(p.deaths);
			buf.writeVarInt(p.rank);
			buf.writeBoolean(p.leader);
		}
	}

	private static FfaStatePayload read(RegistryFriendlyByteBuf buf) {
		boolean active = buf.readBoolean();
		int zoneCount = buf.readVarInt();
		List<Zone> zones = new ArrayList<>(zoneCount);
		for (int i = 0; i < zoneCount; i++) {
			String label = buf.readUtf();
			BlockPos pos = buf.readBlockPos();
			int state = buf.readByte();
			UUID holder = buf.readBoolean() ? UUIDUtil.STREAM_CODEC.decode(buf) : null;
			zones.add(new Zone(label, pos, state, holder, buf.readFloat()));
		}
		int playerCount = buf.readVarInt();
		List<Player> players = new ArrayList<>(playerCount);
		for (int i = 0; i < playerCount; i++) {
			players.add(new Player(UUIDUtil.STREAM_CODEC.decode(buf), buf.readUtf(), buf.readVarInt(), buf.readVarInt(),
					buf.readVarInt(), buf.readVarInt(), buf.readBoolean()));
		}
		return new FfaStatePayload(active, List.copyOf(zones), List.copyOf(players));
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
