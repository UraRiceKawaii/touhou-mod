package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 서버 → 시전자 클라이언트 하나: 궁극기 카메라 연출 시작. 시전자에게만, 연출 설정이 켜져 있을 때만 보낸다.
 * 시전이 취소되면 같은 castId로 {@link FxCancelPayload}가 오고 연출도 바로 끝난다.
 *
 * @param castId      시전 번호 (스킬 이펙트와 같은 번호)
 * @param cutscene    연출 설정 id ({@link com.touhoumod.skill.fx.Cutscene})
 * @param titleKey    화면에 띄울 궁극기 이름의 번역 키
 * @param direction   스킬 방향 (로컬 좌표의 "앞"은 이 방향의 수평 성분)
 * @param chargeTicks 시전 시간 (틱). 이 시간이 지나면(발사 순간) 1인칭으로 돌아온다
 * @param anchor      로컬 좌표의 원점 (null이면 시전자의 발)
 * @param points      둘째 장면이 비출 지점들 (없으면 빈 목록)
 */
public record CutscenePayload(int castId, Identifier cutscene, String titleKey, Vec3 direction, int chargeTicks,
		Vec3 anchor, List<Vec3> points) implements CustomPacketPayload {
	public static final Type<CutscenePayload> TYPE = new Type<>(TouhouMod.id("cutscene"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CutscenePayload> CODEC =
			StreamCodec.ofMember(CutscenePayload::write, CutscenePayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(castId);
		Identifier.STREAM_CODEC.encode(buf, cutscene);
		buf.writeUtf(titleKey);
		Vec3.STREAM_CODEC.encode(buf, direction);
		buf.writeVarInt(chargeTicks);
		buf.writeBoolean(anchor != null);
		if (anchor != null) {
			Vec3.STREAM_CODEC.encode(buf, anchor);
		}
		buf.writeVarInt(points.size());
		for (Vec3 point : points) {
			Vec3.STREAM_CODEC.encode(buf, point);
		}
	}

	private static CutscenePayload read(RegistryFriendlyByteBuf buf) {
		return new CutscenePayload(buf.readVarInt(), Identifier.STREAM_CODEC.decode(buf), buf.readUtf(),
				Vec3.STREAM_CODEC.decode(buf), buf.readVarInt(),
				buf.readBoolean() ? Vec3.STREAM_CODEC.decode(buf) : null, readPoints(buf));
	}

	private static List<Vec3> readPoints(RegistryFriendlyByteBuf buf) {
		int count = buf.readVarInt();
		List<Vec3> points = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			points.add(Vec3.STREAM_CODEC.decode(buf));
		}
		return List.copyOf(points);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
