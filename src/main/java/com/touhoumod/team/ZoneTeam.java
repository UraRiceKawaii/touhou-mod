package com.touhoumod.team;

import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.scores.TeamColor;

/** 점령전 팀. 팀 소속은 마인크래프트 스코어보드 팀으로 저장되어 월드를 껐다 켜도 유지된다 ({@link Teams}). */
public enum ZoneTeam implements StringRepresentable {
	BLUE("blue", TeamColor.BLUE, 0x3C78FF),
	RED("red", TeamColor.RED, 0xFF4040);

	public static final StringRepresentable.EnumCodec<ZoneTeam> CODEC = StringRepresentable.fromEnum(ZoneTeam::values);

	private final String id;
	private final TeamColor nameColor;
	private final int rgb;

	ZoneTeam(String id, TeamColor nameColor, int rgb) {
		this.id = id;
		this.nameColor = nameColor;
		this.rgb = rgb;
	}

	public String id() {
		return id;
	}

	/** 스코어보드 팀 이름. */
	public String scoreboardName() {
		return "touhou_" + id;
	}

	/** 플레이어 이름 색. */
	public TeamColor nameColor() {
		return nameColor;
	}

	/** 이펙트, 게이지에 쓰는 팀 색 (0xRRGGBB). */
	public int rgb() {
		return rgb;
	}

	/** 팀 색 콘크리트 (점령지 기둥, 확장된 바닥). */
	public BlockState concrete() {
		return (this == BLUE ? Blocks.CONCRETE.blue() : Blocks.CONCRETE.red()).defaultBlockState();
	}

	/** 팀 이름 (팀 색 글자). */
	public Component displayName() {
		return Component.translatable("team.touhoumod." + id).withColor(nameColor.rgb());
	}

	@Override
	public String getSerializedName() {
		return id;
	}

	/** 스코어보드 팀 이름으로 찾는다 (점령전 팀이 아니면 null). 클라이언트 탭 목록에서도 쓴다. */
	public static ZoneTeam byScoreboardName(String name) {
		for (ZoneTeam team : values()) {
			if (team.scoreboardName().equals(name)) {
				return team;
			}
		}
		return null;
	}

	/** 네트워크용 번호: 0 = 없음, 1 = 블루, 2 = 레드. */
	public static byte toByte(ZoneTeam team) {
		return team == null ? 0 : (byte) (team.ordinal() + 1);
	}

	public static ZoneTeam fromByte(byte value) {
		return value <= 0 || value > values().length ? null : values()[value - 1];
	}
}
