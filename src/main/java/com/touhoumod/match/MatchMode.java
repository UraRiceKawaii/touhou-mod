package com.touhoumod.match;

import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

/** 게임 방식: 팀 점령전 또는 개인전. 월드에 저장된다 ({@link MatchModes}). */
public enum MatchMode implements StringRepresentable {
	/** 블루, 레드 두 팀의 점령전. */
	TEAM("team"),
	/** 개인전: 참가자끼리 모두 적. */
	FFA("ffa");

	public static final StringRepresentable.EnumCodec<MatchMode> CODEC = StringRepresentable.fromEnum(MatchMode::values);

	private final String id;

	MatchMode(String id) {
		this.id = id;
	}

	public String id() {
		return id;
	}

	public Component displayName() {
		return Component.translatable("mode.touhoumod." + id);
	}

	@Override
	public String getSerializedName() {
		return id;
	}
}
