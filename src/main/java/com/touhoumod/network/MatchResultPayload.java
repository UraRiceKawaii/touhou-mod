package com.touhoumod.network;

import com.touhoumod.TouhouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 서버 → 클라이언트: 마지막 게임 결과 (결과 화면, 게임 끝난 뒤 탭 목록용).
 * 게임이 끝날 때(fresh = true, 결과 화면을 바로 띄움), 결과가 남아 있을 때 접속하면(fresh = false) 보낸다.
 * 다음 게임이 시작되면 active = false로 보내서 지운다.
 *
 * @param active    결과가 있는지 (false면 나머지는 비어 있다)
 * @param fresh     방금 끝난 게임인지 (결과 화면을 자동으로 띄운다)
 * @param winner    이긴 팀 ({@code ZoneTeam.toByte}, 0 = 무승부 / 중단)
 * @param forced    /touhou match stop으로 멈췄는지
 * @param blueZones 끝났을 때 블루 팀 점령지 수
 * @param redZones  끝났을 때 레드 팀 점령지 수
 * @param rows      팀이 있었던 플레이어 (순서 없음)
 */
public record MatchResultPayload(boolean active, boolean fresh, byte winner, boolean forced, int blueZones,
		int redZones, List<Row> rows) implements CustomPacketPayload {
	/** 배지: 없음. */
	public static final byte BADGE_NONE = 0;
	/** 배지: 팀 1위. */
	public static final byte BADGE_TEAM_BEST = 1;
	/** 배지: 전체 1위 (MVP). */
	public static final byte BADGE_MVP = 2;

	/**
	 * 플레이어 한 명.
	 *
	 * @param id        UUID
	 * @param name      이름
	 * @param team      팀 ({@code ZoneTeam.toByte})
	 * @param character 캐릭터 id (없으면 빈 문자열)
	 * @param level     최종 레벨
	 * @param online    끝났을 때 접속 중이었는지
	 * @param kills     킬 수
	 * @param deaths    데스 수
	 * @param assists   어시스트 수
	 * @param points    항목별 기여도 ({@code ContributionSource} 순서, 반올림)
	 * @param badge     {@link #BADGE_NONE}, {@link #BADGE_TEAM_BEST}, {@link #BADGE_MVP}
	 */
	public record Row(UUID id, String name, byte team, String character, int level, boolean online, int kills,
			int deaths, int assists, int[] points, byte badge) {
		/** 기여도 합계 (반올림한 항목의 합). */
		public int total() {
			int sum = 0;
			for (int value : points) {
				sum += value;
			}
			return sum;
		}

		/** 항목 하나의 점수 (없는 번호면 0). */
		public int points(int ordinal) {
			return ordinal >= 0 && ordinal < points.length ? points[ordinal] : 0;
		}

		private void write(RegistryFriendlyByteBuf buf) {
			buf.writeUUID(id);
			buf.writeUtf(name);
			buf.writeByte(team);
			buf.writeUtf(character);
			buf.writeVarInt(level);
			buf.writeBoolean(online);
			buf.writeVarInt(kills);
			buf.writeVarInt(deaths);
			buf.writeVarInt(assists);
			buf.writeVarInt(points.length);
			for (int value : points) {
				buf.writeVarInt(value);
			}
			buf.writeByte(badge);
		}

		private static Row read(RegistryFriendlyByteBuf buf) {
			UUID id = buf.readUUID();
			String name = buf.readUtf();
			byte team = buf.readByte();
			String character = buf.readUtf();
			int level = buf.readVarInt();
			boolean online = buf.readBoolean();
			int kills = buf.readVarInt();
			int deaths = buf.readVarInt();
			int assists = buf.readVarInt();
			int[] points = new int[buf.readVarInt()];
			for (int i = 0; i < points.length; i++) {
				points[i] = buf.readVarInt();
			}
			byte badge = buf.readByte();
			return new Row(id, name, team, character, level, online, kills, deaths, assists, points, badge);
		}
	}

	public static final Type<MatchResultPayload> TYPE = new Type<>(TouhouMod.id("match_result"));
	public static final StreamCodec<RegistryFriendlyByteBuf, MatchResultPayload> CODEC =
			StreamCodec.ofMember(MatchResultPayload::write, MatchResultPayload::read);

	/** 결과 지우기 (다음 게임 시작). */
	public static MatchResultPayload cleared() {
		return new MatchResultPayload(false, false, (byte) 0, false, 0, 0, List.of());
	}

	/** 같은 결과를 fresh만 바꿔서. */
	public MatchResultPayload withFresh(boolean fresh) {
		return new MatchResultPayload(active, fresh, winner, forced, blueZones, redZones, rows);
	}

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeBoolean(active);
		buf.writeBoolean(fresh);
		buf.writeByte(winner);
		buf.writeBoolean(forced);
		buf.writeVarInt(blueZones);
		buf.writeVarInt(redZones);
		buf.writeVarInt(rows.size());
		for (Row row : rows) {
			row.write(buf);
		}
	}

	private static MatchResultPayload read(RegistryFriendlyByteBuf buf) {
		boolean active = buf.readBoolean();
		boolean fresh = buf.readBoolean();
		byte winner = buf.readByte();
		boolean forced = buf.readBoolean();
		int blueZones = buf.readVarInt();
		int redZones = buf.readVarInt();
		int count = buf.readVarInt();
		List<Row> rows = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			rows.add(Row.read(buf));
		}
		return new MatchResultPayload(active, fresh, winner, forced, blueZones, redZones, List.copyOf(rows));
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
