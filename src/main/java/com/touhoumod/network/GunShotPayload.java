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
 * 서버 → 주변 클라이언트: 이번 틱에 쏜 총알들 (쏘는 사람 하나, 틱 하나에 패킷 하나).
 * 클라이언트는 총구 화염과 날아가는 궤적을 그리고 발사음을 낸다. 판정과 데미지는 서버가 따로 한다.
 *
 * @param shooterId 쏜 사람 엔티티 id
 * @param visual    모습 설정 id ({@link com.touhoumod.skill.gun.GunVisual})
 * @param offhand   왼손 권총에서 나왔는지 (총구 위치)
 * @param speed     총알 속도 (틱당 블록)
 * @param range     사거리 (블록)
 * @param size      총알 판정 크기 (블록, 클라이언트가 궤적이 멈출 대상을 찾을 때)
 * @param shots     총알들
 */
public record GunShotPayload(int shooterId, Identifier visual, boolean offhand, float speed, float range, float size,
		List<Shot> shots) implements CustomPacketPayload {
	/**
	 * @param origin    판정 출발 위치 (눈 위치)
	 * @param direction 날아가는 방향 (단위 벡터)
	 * @param age       이 틱이 끝날 때 이미 날아간 시간 (틱, 0~1). 한 틱에 여러 발을 쏘면 앞선 총알일수록 크다
	 */
	public record Shot(Vec3 origin, Vec3 direction, float age) {
	}

	public static final Type<GunShotPayload> TYPE = new Type<>(TouhouMod.id("gun_shot"));
	public static final StreamCodec<RegistryFriendlyByteBuf, GunShotPayload> CODEC =
			StreamCodec.ofMember(GunShotPayload::write, GunShotPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(shooterId);
		Identifier.STREAM_CODEC.encode(buf, visual);
		buf.writeBoolean(offhand);
		buf.writeFloat(speed);
		buf.writeFloat(range);
		buf.writeFloat(size);
		buf.writeVarInt(shots.size());
		for (Shot shot : shots) {
			Vec3.STREAM_CODEC.encode(buf, shot.origin());
			buf.writeFloat((float) shot.direction().x);
			buf.writeFloat((float) shot.direction().y);
			buf.writeFloat((float) shot.direction().z);
			buf.writeFloat(shot.age());
		}
	}

	private static GunShotPayload read(RegistryFriendlyByteBuf buf) {
		int shooterId = buf.readVarInt();
		Identifier visual = Identifier.STREAM_CODEC.decode(buf);
		boolean offhand = buf.readBoolean();
		float speed = buf.readFloat();
		float range = buf.readFloat();
		float size = buf.readFloat();
		int count = Math.min(buf.readVarInt(), 64);
		List<Shot> shots = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			Vec3 origin = Vec3.STREAM_CODEC.decode(buf);
			Vec3 direction = new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat());
			shots.add(new Shot(origin, direction, buf.readFloat()));
		}
		return new GunShotPayload(shooterId, visual, offhand, speed, range, size, shots);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
