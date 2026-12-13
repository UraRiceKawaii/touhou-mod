package com.touhoumod.zone;

import com.touhoumod.team.ZoneTeam;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** 점령지 관련 채팅 메시지. */
public final class ZoneMessages {
	private ZoneMessages() {
	}

	public static Component createResult(Zones.CreateResult result, BlockPos center) {
		return switch (result) {
			case SUCCESS -> Component.translatable("message.touhoumod.zone.created", pos(center))
					.withStyle(ChatFormatting.GREEN);
			case PILLAR_BLOCKED -> Component.translatable("message.touhoumod.zone.pillar_blocked")
					.withStyle(ChatFormatting.RED);
			case OVERLAP -> Component.translatable("message.touhoumod.zone.overlap").withStyle(ChatFormatting.RED);
			case OUT_OF_WORLD -> Component.translatable("message.touhoumod.zone.out_of_world")
					.withStyle(ChatFormatting.RED);
		};
	}

	/** 목록 한 줄: #번호 차원 x, y, z - 소유 팀 (겹 수). */
	public static Component listLine(CaptureZone zone) {
		ZoneTeam owner = zone.owner();
		Component ownerName = owner == null
				? Component.translatable("team.touhoumod.neutral").withStyle(ChatFormatting.GRAY)
				: owner.displayName();
		return Component.translatable("message.touhoumod.zone.list_line", zone.name(),
				zone.dimension().identifier().toString(), pos(zone.center()), ownerName, zone.claimedRings(),
				ZoneConfig.ringCount());
	}

	static String pos(BlockPos pos) {
		return pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
	}
}
