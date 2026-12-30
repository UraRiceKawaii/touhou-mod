package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * 서버 → 클라이언트: 개인전 맵 범위와 거점, 부활 지점 (경계벽, 관리자 표시, 3단계 거점 표시용).
 * 바뀔 때와 접속할 때 보낸다.
 *
 * @param hasArena  범위가 정해졌는지 (아니면 범위 값은 의미 없음)
 * @param dimension 범위의 차원 id
 * @param minX      범위 (블록, 포함)
 * @param maxX      범위 (블록, 포함)
 * @param minZ      범위 (블록, 포함)
 * @param maxZ      범위 (블록, 포함)
 * @param floorY    범위 바닥 (블록, 포함)
 * @param stage     진행 단계 ({@code ffa.FfaArenas.Stage}의 순서)
 * @param walls     경계벽이 지금 막고 있는지 (개인전 게임 중, 시작 카운트다운 중)
 * @param admin     받는 사람이 관리자인지 (검토 표시를 볼 수 있음)
 * @param points    거점, 부활 지점
 */
public record FfaArenaPayload(boolean hasArena, String dimension, int minX, int maxX, int minZ, int maxZ, int floorY,
		int stage, boolean walls, boolean admin, List<Point> points) implements CustomPacketPayload {
	public static final Type<FfaArenaPayload> TYPE = new Type<>(TouhouMod.id("ffa_arena"));
	public static final StreamCodec<RegistryFriendlyByteBuf, FfaArenaPayload> CODEC =
			StreamCodec.ofMember(FfaArenaPayload::write, FfaArenaPayload::read);

	/**
	 * @param zone   거점인지 (아니면 부활 지점)
	 * @param label  번호 (A, B … / 1, 2 …)
	 * @param pos    발 위치 블록
	 * @param manual 직접 설치했는지
	 */
	public record Point(boolean zone, String label, BlockPos pos, boolean manual) {
	}

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeBoolean(hasArena);
		buf.writeUtf(dimension);
		buf.writeInt(minX);
		buf.writeInt(maxX);
		buf.writeInt(minZ);
		buf.writeInt(maxZ);
		buf.writeInt(floorY);
		buf.writeVarInt(stage);
		buf.writeBoolean(walls);
		buf.writeBoolean(admin);
		buf.writeVarInt(points.size());
		for (Point p : points) {
			buf.writeBoolean(p.zone);
			buf.writeUtf(p.label);
			buf.writeBlockPos(p.pos);
			buf.writeBoolean(p.manual);
		}
	}

	private static FfaArenaPayload read(RegistryFriendlyByteBuf buf) {
		boolean hasArena = buf.readBoolean();
		String dimension = buf.readUtf();
		int minX = buf.readInt();
		int maxX = buf.readInt();
		int minZ = buf.readInt();
		int maxZ = buf.readInt();
		int floorY = buf.readInt();
		int stage = buf.readVarInt();
		boolean walls = buf.readBoolean();
		boolean admin = buf.readBoolean();
		int n = buf.readVarInt();
		Point[] points = new Point[n];
		for (int i = 0; i < n; i++) {
			points[i] = new Point(buf.readBoolean(), buf.readUtf(), buf.readBlockPos(), buf.readBoolean());
		}
		return new FfaArenaPayload(hasArena, dimension, minX, maxX, minZ, maxZ, floorY, stage, walls, admin,
				List.of(points));
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

}
