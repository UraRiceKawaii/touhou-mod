package com.touhoumod.race;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 경기 중인 참가자 한 명의 진행 상황. 시간은 GO부터 잰 밀리초. */
final class Racer {
	final UUID id;
	final String name;
	final ServerPlayer player;
	/** 출발 자리: 출발선을 처음 지날 때까지의 거리(음수)와 옆 거리. */
	final double gridDistance;
	final double gridSide;

	/** 출발선을 처음 지난 곳에서 나아간 거리. 바퀴를 돌아도 이어서 늘어난다. */
	double distance;
	Vec3 last;
	/** 지금까지 순서대로 지난 체크포인트 수 (출발선을 처음 지난 것 포함). */
	int passed;
	int laps;
	int lapStart;
	int bestLap = RaceRecords.NONE;
	int finish = RaceRecords.NONE;
	boolean bestTime;
	/** 경기에서 빠졌는지 (나감, 접속 끊김, 죽음). */
	boolean gone;
	/** 죽어서 이번 틱에 경기에서 빼야 하는지. */
	boolean died;
	int backwardTicks;
	int life;
	/** 상대마다 마지막으로 부딪힌 틱. */
	final Map<UUID, Integer> bumped = new HashMap<>();

	Racer(ServerPlayer player, double gridDistance, double gridSide) {
		this.id = player.getUUID();
		this.name = player.getGameProfile().name();
		this.player = player;
		this.gridDistance = gridDistance;
		this.gridSide = gridSide;
		this.distance = gridDistance;
	}

	boolean finished() {
		return finish != RaceRecords.NONE;
	}

	/** 아직 달리는 중인지. */
	boolean driving() {
		return !gone && !finished();
	}
}
