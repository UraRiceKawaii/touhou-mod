package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * 서버 → 클라이언트: 칼날(검기) 스킬 시전 시작. 클라이언트는 받은 순간 칼날을 한 번에 나타내 chargeTicks 동안 그 자리에 그리고,
 * 그 뒤에는 forward 방향으로 틱당 stepPerTick 블록씩 range까지 날아가는 모습을 그린다.
 * 판정과 데미지, 속도선 파티클은 서버가 따로 한다.
 *
 * @param castId      시전 번호 (취소할 때 같은 번호로 {@link FxCancelPayload}를 보낸다)
 * @param casterId    시전자 엔티티 id (시전자 화면에서는 칼날을 반투명하게 그린다)
 * @param visual      모습 설정 id ({@link com.touhoumod.skill.fx.BladeVisual})
 * @param origin      시전 위치에서의 칼날 중심선 바닥
 * @param forward     진행 방향 (수평 단위 벡터)
 * @param chargeTicks 시전 시간 (틱)
 * @param stepPerTick 비행 속도 (틱당 블록)
 * @param range       비행 거리 (블록)
 */
public record BladeCastPayload(int castId, int casterId, Identifier visual, Vec3 origin, Vec3 forward,
		int chargeTicks, float stepPerTick, float range) implements CustomPacketPayload {
	public static final Type<BladeCastPayload> TYPE = new Type<>(TouhouMod.id("blade_cast"));
	public static final StreamCodec<RegistryFriendlyByteBuf, BladeCastPayload> CODEC =
			StreamCodec.ofMember(BladeCastPayload::write, BladeCastPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(castId);
		buf.writeVarInt(casterId);
		Identifier.STREAM_CODEC.encode(buf, visual);
		Vec3.STREAM_CODEC.encode(buf, origin);
		Vec3.STREAM_CODEC.encode(buf, forward);
		buf.writeVarInt(chargeTicks);
		buf.writeFloat(stepPerTick);
		buf.writeFloat(range);
	}

	private static BladeCastPayload read(RegistryFriendlyByteBuf buf) {
		return new BladeCastPayload(buf.readVarInt(), buf.readVarInt(), Identifier.STREAM_CODEC.decode(buf),
				Vec3.STREAM_CODEC.decode(buf), Vec3.STREAM_CODEC.decode(buf),
				buf.readVarInt(), buf.readFloat(), buf.readFloat());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
