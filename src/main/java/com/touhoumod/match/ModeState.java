package com.touhoumod.match;

import java.util.Set;
import java.util.UUID;

/**
 * 지금 게임 방식과 개인전 참가자. 서버와 클라이언트가 각자 가진다 (싱글플레이처럼 한 프로그램에서 함께 돌아도 섞이지 않게).
 * 서버 값은 {@link MatchModes}가, 클라이언트 값은 서버가 보낸 {@code MatchModePayload}로 채운다.
 * 적, 아군 판정({@code team.Relations})이 이 값을 읽는다.
 *
 * @param mode         게임 방식
 * @param participants 개인전 참가자 (팀전에서는 비어 있음)
 */
public record ModeState(MatchMode mode, Set<UUID> participants) {
	public static final ModeState DEFAULT = new ModeState(MatchMode.TEAM, Set.of());

	private static volatile ModeState server = DEFAULT;
	private static volatile ModeState client = DEFAULT;

	public ModeState {
		participants = Set.copyOf(participants);
	}

	/** clientSide면 클라이언트 값, 아니면 서버 값. */
	public static ModeState of(boolean clientSide) {
		return clientSide ? client : server;
	}

	static void setServer(ModeState state) {
		server = state;
	}

	/** 클라이언트 값 (서버가 보낸 것, 접속이 끊기면 DEFAULT). */
	public static void setClient(ModeState state) {
		client = state;
	}

	public boolean isFfa() {
		return mode == MatchMode.FFA;
	}

	public boolean participates(UUID id) {
		return participants.contains(id);
	}
}
