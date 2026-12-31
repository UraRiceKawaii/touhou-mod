package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import com.touhoumod.skill.shield.ShieldCut;
import com.touhoumod.skill.shield.ShieldPlane;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * 서버 → 클라이언트: 진행 중인 큰 공격(레이저, 검기)의 일부가 방패에 막혔다. 클라이언트는 그 이펙트에서 가려진 부분을 지운다.
 *
 * @param castId 이펙트 번호
 * @param cuts   새로 막은 방패들 (이미 보낸 것에 더해진다)
 */
public record ShieldCutPayload(int castId, List<ShieldCut> cuts) implements CustomPacketPayload {
	public static final Type<ShieldCutPayload> TYPE = new Type<>(TouhouMod.id("shield_cut"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ShieldCutPayload> CODEC =
			StreamCodec.ofMember(ShieldCutPayload::write, ShieldCutPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(castId);
		buf.writeVarInt(cuts.size());
		for (ShieldCut cut : cuts) {
			buf.writeVarInt(cut.shieldId());
			cut.plane().write(buf);
			buf.writeDouble(cut.since());
		}
	}

	private static ShieldCutPayload read(RegistryFriendlyByteBuf buf) {
		int castId = buf.readVarInt();
		int count = Math.min(buf.readVarInt(), 64);
		List<ShieldCut> cuts = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			int shieldId = buf.readVarInt();
			ShieldPlane plane = ShieldPlane.read(buf);
			cuts.add(new ShieldCut(shieldId, plane, buf.readDouble()));
		}
		return new ShieldCutPayload(castId, cuts);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
