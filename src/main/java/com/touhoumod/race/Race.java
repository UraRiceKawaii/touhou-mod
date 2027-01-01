package com.touhoumod.race;

import com.touhoumod.character.CharacterManager;
import com.touhoumod.character.Characters;
import com.touhoumod.character.roster.Lemuen;
import com.touhoumod.effect.ForcedMoves;
import com.touhoumod.effect.MotionGuard;
import com.touhoumod.ffa.FfaReview;
import com.touhoumod.map.RaceMaps;
import com.touhoumod.match.Match;
import com.touhoumod.network.RaceEventPayload;
import com.touhoumod.network.RaceResultPayload;
import com.touhoumod.network.RaceStatePayload;
import com.touhoumod.network.RaceStatePayload.Phase;
import com.touhoumod.respawn.DeathCleanup;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.skill.lemuen.DriveSkill;
import com.touhoumod.util.Ticks;
import com.touhoumod.TouhouMod;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 르무엔 레이싱 진행 (/touhou race). 팀 점령전, 개인전({@link Match})과 따로 돌고, 셋 중 하나만 진행할 수 있다.
 *
 * <ul>
 *   <li>참가({@link #join})는 목록에 이름만 올린다. 시작({@link #start})할 때 참가자만 르무엔으로 바뀌어 출발 자리에 놓이고,
 *       끝나거나 나가면 {@link RaceSnapshot}으로 원래 캐릭터, 아이템, 위치, 체력으로 돌아간다. 참가하지 않은 사람은 건드리지 않는다.</li>
 *   <li>움직임은 르무엔 주행({@link DriveSkill#startRace})과 똑같이 본인 클라이언트가 계산한다. 서버는 진행 거리, 체크포인트,
 *       순위, 시간, 몸싸움만 판정한다.</li>
 *   <li>진행 거리는 지난 틱 위치 근처에서만 찾으므로({@link RaceTrack#project}) 다리 위와 아래가 섞이지 않는다.</li>
 *   <li>시간은 GO부터 잰다. 결승선을 지난 순간은 두 틱 사이를 나누어 계산한다.</li>
 * </ul>
 */
public final class Race {
	private static final RaceTrack TRACK = RaceTrack.get();
	/** 지난 틱 위치에서 앞뒤로 이만큼만 길을 찾는다 (블록). */
	private static final double SEARCH = 8.0;

	/** 다음 경기에 나갈 사람 (참가한 순서). */
	private static final Set<UUID> ENTRANTS = new LinkedHashSet<>();
	private static final List<Racer> RACERS = new ArrayList<>();

	private static Phase phase = Phase.NONE;
	private static RaceMaps.Site site;
	/** COUNTDOWN: GO까지 남은 틱, RUNNING: GO부터 지난 틱. */
	private static int clock;
	private static int endingTicks = -1;

	private Race() {
	}

	public static void register() {
		RaceSnapshot.init();
		ServerTickEvents.END_SERVER_TICK.register(Race::tick);
		// 경기 중에는 데미지가 없다
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !isRacing(entity)
				|| source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY));
		// 그래도 죽으면(/kill 등) 경기에서 빠지고 원래대로 돌아간다
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			Racer racer = racer(entity);
			if (racer == null) {
				return true;
			}
			racer.player.setHealth(racer.player.getMaxHealth());
			DeathCleanup.run(racer.player);
			racer.died = true;
			return false;
		});
		ServerPlayerEvents.LEAVE.register(player -> {
			ENTRANTS.remove(player.getUUID());
			Racer racer = racer(player);
			if (racer != null) {
				DriveSkill.stop(player);
				racer.gone = true; // 원래 모습은 저장되어 있어서 다시 들어올 때 되돌린다
			}
		});
		ServerPlayerEvents.JOIN.register(RaceSnapshot::restore);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			ENTRANTS.clear();
			clear();
		});
	}

	private static void clear() {
		RACERS.clear();
		phase = Phase.NONE;
		site = null;
		endingTicks = -1;
	}

	/** 경기 중인지 (카운트다운 포함). */
	public static boolean isRunning() {
		return phase != Phase.NONE;
	}

	/** entity가 지금 경기에 나가 있는지 (완주하고 관전 중인 사람 포함). */
	public static boolean isRacing(Entity entity) {
		return racer(entity) != null;
	}

	private static Racer racer(Entity entity) {
		for (Racer racer : RACERS) {
			if (racer.player == entity && !racer.gone) {
				return racer;
			}
		}
		return null;
	}

	// ===================== 참가, 나가기 =====================

	/** 다음 경기에 참가한다. 못 하면 그 이유, 했으면 null. */
	public static Component join(ServerPlayer player) {
		if (isRunning()) {
			return Component.translatable(isRacing(player) ? "message.touhoumod.race.already_joined"
					: "message.touhoumod.race.join_running");
		}
		if (!ENTRANTS.add(player.getUUID())) {
			return Component.translatable("message.touhoumod.race.already_joined");
		}
		broadcast(player.level().getServer(), Component.translatable("message.touhoumod.race.joined",
				player.getDisplayName(), ENTRANTS.size()).withStyle(ChatFormatting.YELLOW));
		return null;
	}

	/** 참가를 취소하거나, 경기 중이면 경기에서 빠져 원래대로 돌아간다. 못 하면 그 이유, 했으면 null. */
	public static Component leave(ServerPlayer player) {
		Racer racer = racer(player);
		if (racer != null) {
			retire(racer);
			player.sendSystemMessage(Component.translatable("message.touhoumod.race.left_race")
					.withStyle(ChatFormatting.GRAY));
			return null;
		}
		if (!ENTRANTS.remove(player.getUUID())) {
			return Component.translatable("message.touhoumod.race.not_joined");
		}
		broadcast(player.level().getServer(), Component.translatable("message.touhoumod.race.left",
				player.getDisplayName(), ENTRANTS.size()).withStyle(ChatFormatting.GRAY));
		return null;
	}

	private static void retire(Racer racer) {
		racer.gone = true;
		restore(racer.player);
	}

	private static void restore(ServerPlayer player) {
		RaceSnapshot.restore(player);
		send(player, RaceStatePayload.NONE);
	}

	// ===================== 시작, 끝 =====================

	/** 경기를 시작한다. 못 하면 그 이유, 했으면 null. */
	public static Component start(MinecraftServer server) {
		if (isRunning()) {
			return Component.translatable("message.touhoumod.race.already_running");
		}
		if (Match.isRunning() || FfaReview.countingDown()) {
			return Component.translatable("message.touhoumod.race.match_running");
		}
		RaceMaps.Site built = RaceMaps.site(server).orElse(null);
		if (built == null) {
			return Component.translatable("message.touhoumod.race.no_map");
		}
		List<ServerPlayer> players = new ArrayList<>();
		for (UUID id : ENTRANTS) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player != null && player.isAlive()) {
				players.add(player);
			}
		}
		if (players.isEmpty()) {
			return Component.translatable("message.touhoumod.race.no_players");
		}
		ENTRANTS.clear();
		site = built;
		phase = Phase.COUNTDOWN;
		clock = Ticks.fromSeconds(RaceConfig.READY_SECONDS + RaceConfig.COUNTDOWN_SECONDS);
		endingTicks = -1;
		for (int i = 0; i < players.size(); i++) {
			ServerPlayer player = players.get(i);
			double back = RaceConfig.GRID_FIRST + (i / RaceConfig.GRID_COLUMNS) * RaceConfig.GRID_SPACING;
			double side = (i % RaceConfig.GRID_COLUMNS - (RaceConfig.GRID_COLUMNS - 1) / 2.0) * RaceConfig.GRID_SPACING;
			player.stopRiding();
			if (player.isSleeping()) {
				player.stopSleepInBed(true, true);
			}
			RaceSnapshot.save(player);
			CharacterManager.enterRace(player, Characters.get(TouhouMod.id(Lemuen.ID)));
			player.setGameMode(GameType.ADVENTURE);
			RACERS.add(new Racer(player, -back, side));
		}
		syncAll(); // 놓기 전에: 클라이언트가 카운트다운 중인 것을 먼저 알아야 움직이지 않는다
		for (Racer racer : RACERS) {
			place(racer, racer.gridDistance, racer.gridSide);
		}
		return null;
	}

	/** 경기를 강제로 끝낸다 (결과 없음). 경기 중이 아니면 false. 이미 완주한 바퀴의 기록은 남는다. */
	public static boolean stop() {
		if (!isRunning()) {
			return false;
		}
		for (Racer racer : List.copyOf(RACERS)) {
			if (!racer.gone) {
				restore(racer.player);
				racer.player.sendSystemMessage(Component.translatable("message.touhoumod.race.stopped")
						.withStyle(ChatFormatting.GRAY));
			}
		}
		clear();
		return true;
	}

	private static void finish() {
		List<RaceResultPayload.Row> rows = new ArrayList<>();
		for (Racer r : ranked()) {
			rows.add(new RaceResultPayload.Row(r.id, r.name, r.finish, r.bestLap, r.bestTime));
		}
		RaceResultPayload result = new RaceResultPayload(List.copyOf(rows));
		for (Racer racer : List.copyOf(RACERS)) {
			if (!racer.gone) {
				restore(racer.player);
				send(racer.player, result);
			}
		}
		clear();
	}

	// ===================== 매 틱 =====================

	private static void tick(MinecraftServer server) {
		if (!isRunning()) {
			return;
		}
		for (Racer racer : List.copyOf(RACERS)) {
			if (racer.died && !racer.gone) {
				retire(racer);
			}
		}
		if (RACERS.stream().allMatch(r -> r.gone)) {
			clear();
			return;
		}
		if (phase == Phase.COUNTDOWN) {
			countdown();
			return;
		}
		clock++;
		for (Racer racer : RACERS) {
			if (racer.driving()) {
				advance(server, racer);
			}
		}
		bump(server.getTickCount());
		if (endingTicks > 0) {
			endingTicks--;
			if (endingTicks > 0 && endingTicks % Ticks.PER_SECOND == 0
					&& endingTicks <= RaceConfig.ENDING_WARNING_SECONDS * Ticks.PER_SECOND) {
				soundToAll(RaceConfig.ENDING_SOUND);
			}
		}
		if (endingTicks == 0 || RACERS.stream().noneMatch(Racer::driving)) {
			finish();
			return;
		}
		if (clock % RaceConfig.SYNC_TICKS == 0) {
			syncAll();
		}
	}

	private static void countdown() {
		for (Racer racer : RACERS) {
			if (racer.gone) {
				continue;
			}
			keepDriving(racer);
			Vec3 spot = world(racer.gridDistance, racer.gridSide);
			if (racer.player.position().subtract(spot).horizontalDistance() > 0.5) { // GO 전에 움직였으면 되돌린다
				place(racer, racer.gridDistance, racer.gridSide);
			}
		}
		clock--;
		if (clock == 0) {
			phase = Phase.RUNNING;
			soundToAll(RaceConfig.GO_SOUND);
			syncAll();
			return;
		}
		if (clock % Ticks.PER_SECOND == 0 && clock <= RaceConfig.COUNTDOWN_SECONDS * Ticks.PER_SECOND) {
			soundToAll(RaceConfig.COUNT_SOUND);
		}
		if (clock % RaceConfig.SYNC_TICKS == 0) {
			syncAll();
		}
	}

	/** 우유, /effect clear 등으로 주행이 풀렸으면 다시 건다. */
	private static void keepDriving(Racer racer) {
		if (!DriveSkill.isDriving(racer.player)) {
			Lemuen.DRIVE.startRace(racer.player);
		}
	}

	private static void advance(MinecraftServer server, Racer racer) {
		ServerPlayer player = racer.player;
		keepDriving(racer);
		Vec3 pos = player.position();
		RaceTrack.Spot spot = TRACK.project(pos.x - site.x() - 0.5, pos.z - site.z() - 0.5, TRACK.wrap(racer.distance),
				SEARCH);
		double above = pos.y - site.y() - TRACK.height(spot.s());
		if (player.level() != site.level(server) || Math.abs(spot.side()) > RaceConfig.OFF_TRACK_SIDE
				|| above < -RaceConfig.OFF_TRACK_BELOW || above > RaceConfig.OFF_TRACK_ABOVE) {
			returnToCheckpoint(racer);
			return;
		}
		double before = racer.distance;
		double moved = TRACK.delta(TRACK.wrap(before), spot.s());
		racer.distance = before + moved;
		racer.backwardTicks = moved < -0.05 ? racer.backwardTicks + 1 : moved > 0.05 ? 0 : racer.backwardTicks;
		while (racer.driving() && racer.distance >= TRACK.checkpointDistance(racer.passed)) {
			double target = TRACK.checkpointDistance(racer.passed);
			double part = moved <= 0.0 ? 1.0 : Math.clamp((target - before) / moved, 0.0, 1.0);
			int time = (int) Math.round((clock - 1 + part) * 1000.0 / Ticks.PER_SECOND);
			racer.passed++;
			if (racer.passed > 1 && (racer.passed - 1) % TRACK.checkpoints() == 0) {
				lap(server, racer, time);
			}
		}
	}

	private static void lap(MinecraftServer server, Racer racer, int time) {
		int lapTime = time - racer.lapStart;
		racer.lapStart = time;
		racer.laps++;
		racer.bestLap = racer.bestLap == RaceRecords.NONE ? lapTime : Math.min(racer.bestLap, lapTime);
		boolean best = RaceRecords.lap(server, racer.id, racer.name, lapTime);
		send(racer.player, new RaceEventPayload(RaceEventPayload.Kind.LAP, lapTime, best ? 1f : 0f));
		if (racer.laps >= RaceConfig.LAPS) {
			racer.finish = time;
			racer.bestTime = RaceRecords.race(server, racer.id, racer.name, time);
			DriveSkill.stop(racer.player);
			racer.player.setGameMode(GameType.SPECTATOR);
			RaceConfig.FINISH_SOUND.playTo(racer.player);
			if (endingTicks < 0) {
				endingTicks = RaceConfig.ENDING_SECONDS * Ticks.PER_SECOND;
			}
			for (Racer r : RACERS) {
				if (!r.gone) {
					r.player.sendSystemMessage(Component.translatable("message.touhoumod.race.finished",
							ranked().indexOf(racer) + 1, racer.name, RaceRecords.format(time))
							.withStyle(ChatFormatting.GOLD));
				}
			}
		} else {
			(best ? RaceConfig.BEST_LAP_SOUND : RaceConfig.LAP_SOUND).playTo(racer.player);
			if (racer.laps == RaceConfig.LAPS - 1) {
				send(racer.player, new RaceEventPayload(RaceEventPayload.Kind.FINAL_LAP, 0f, 0f));
				RaceConfig.FINAL_LAP_SOUND.playTo(racer.player);
			}
		}
		syncAll();
	}

	// ===================== 놓기, 몸싸움 =====================

	/** 나아간 거리 distance, 옆 거리 side인 곳의 월드 위치. 반 블록 턱에 끼지 않게 경사에서는 조금 위. */
	private static Vec3 world(double distance, double side) {
		double s = TRACK.wrap(distance);
		double surface = Math.max(TRACK.surface(s), Math.max(TRACK.surface(s - 1.0), TRACK.surface(s + 1.0)));
		return new Vec3(TRACK.x(s, side) + site.x() + 0.5, site.y() + surface, TRACK.z(s, side) + site.z() + 0.5);
	}

	/** 멈춘 채 달리는 방향을 보게 놓는다. */
	private static void place(Racer racer, double distance, double side) {
		ServerPlayer player = racer.player;
		Vec3 pos = world(distance, side);
		float yaw = TRACK.yaw(distance);
		DriveSkill.stop(player); // 주행 물리를 새로 시작한다 (남은 속도, 드리프트, 밀림이 이어지지 않게)
		player.teleportTo(site.level(player.level().getServer()), pos.x, pos.y, pos.z, Set.of(), yaw, 10f, true);
		player.setDeltaMovement(Vec3.ZERO);
		player.resetFallDistance();
		racer.distance = distance;
		racer.backwardTicks = 0;
		racer.last = pos;
		racer.life = MotionGuard.life(player);
		send(player, new RaceEventPayload(RaceEventPayload.Kind.PLACE, yaw, 0f));
		Lemuen.DRIVE.startRace(player);
	}

	private static void returnToCheckpoint(Racer racer) {
		if (racer.passed == 0) {
			place(racer, racer.gridDistance, racer.gridSide);
		} else {
			place(racer, TRACK.checkpointDistance(racer.passed - 1), 0.0);
		}
		racer.player.sendOverlayMessage(Component.translatable("message.touhoumod.race.returned"));
	}

	/**
	 * 몸싸움: 서로 닿은 둘이 반대쪽으로 밀려나고 느려진다. 움직임은 각자의 클라이언트가 계산하므로 밀릴 거리만 알리고,
	 * 클라이언트가 벽 안쪽에서만 옮긴다. 경기 중에는 슈퍼아머여도 밀린다.
	 */
	private static void bump(int now) {
		for (int i = 0; i < RACERS.size(); i++) {
			Racer a = RACERS.get(i);
			if (!a.driving()) {
				continue;
			}
			for (int j = i + 1; j < RACERS.size(); j++) {
				Racer b = RACERS.get(j);
				if (!b.driving() || !canBump(a) || !canBump(b)) {
					continue;
				}
				Integer last = a.bumped.get(b.id);
				if (last != null && now - last < Ticks.fromSeconds(RaceConfig.BUMP_INTERVAL_SECONDS)) {
					continue;
				}
				Vec3 gap = touching(a, b);
				if (gap == null) {
					continue;
				}
				a.bumped.put(b.id, now);
				Vec3 push = gap.scale(RaceConfig.BUMP_DISTANCE);
				push(a, push);
				push(b, push.scale(-1.0));
				Vec3 middle = a.player.position().add(b.player.position()).scale(0.5);
				RaceConfig.BUMP_SOUND.play(a.player.level(), middle);
			}
		}
		for (Racer racer : RACERS) {
			if (!racer.gone) {
				racer.last = racer.player.position();
			}
		}
	}

	private static boolean canBump(Racer racer) {
		return MotionGuard.stillSameLife(racer.player, racer.life);
	}

	private static void push(Racer racer, Vec3 push) {
		ForcedMoves.interrupt(racer.player);
		send(racer.player, new RaceEventPayload(RaceEventPayload.Kind.BUMP, (float) push.x, (float) push.z));
	}

	/** 지난 틱과 이번 틱 사이에 닿았으면 b에서 a 쪽을 가리키는 방향 (길이 1), 아니면 null. 높이가 다르면(다리 위아래) 닿지 않는다. */
	private static Vec3 touching(Racer a, Racer b) {
		Vec3 now = a.player.position().subtract(b.player.position());
		if (Math.abs(now.y) > 1.5) {
			return null;
		}
		now = now.multiply(1.0, 0.0, 1.0);
		Vec3 before = a.last.subtract(b.last).multiply(1.0, 0.0, 1.0);
		Vec3 change = now.subtract(before);
		double k = change.lengthSqr() < 1.0E-8 ? 1.0 : Math.clamp(-before.dot(change) / change.lengthSqr(), 0.0, 1.0);
		Vec3 closest = before.add(change.scale(k));
		if (closest.lengthSqr() > RaceConfig.BUMP_RANGE * RaceConfig.BUMP_RANGE) {
			return null;
		}
		Vec3 away = closest.lengthSqr() > 1.0E-4 ? closest : before;
		return away.lengthSqr() > 1.0E-4 ? away.normalize() : new Vec3(1.0, 0.0, 0.0);
	}

	// ===================== 순위, 알리기 =====================

	/** 순위: 완주한 시간 → 지난 체크포인트(바퀴 포함) → 나아간 거리. 빠진 사람은 맨 뒤. */
	private static List<Racer> ranked() {
		List<Racer> list = new ArrayList<>(RACERS);
		list.sort(Comparator.comparing((Racer r) -> !r.finished())
				.thenComparingInt(r -> r.finish)
				.thenComparing(r -> r.gone)
				.thenComparing(Comparator.comparingInt((Racer r) -> r.passed).reversed())
				.thenComparing(Comparator.comparingDouble((Racer r) -> r.distance).reversed()));
		return list;
	}

	private static void syncAll() {
		List<RaceStatePayload.Row> rows = new ArrayList<>();
		for (Racer r : ranked()) {
			rows.add(new RaceStatePayload.Row(r.id, r.name, Math.min(r.laps + 1, RaceConfig.LAPS), r.finish, r.gone,
					(float) TRACK.wrap(r.distance)));
		}
		List<RaceStatePayload.Row> shared = List.copyOf(rows);
		for (Racer r : RACERS) {
			if (!r.gone) {
				boolean wrongWay = r.driving()
						&& r.backwardTicks >= Ticks.fromSeconds(RaceConfig.WRONG_WAY_SECONDS);
				send(r.player, new RaceStatePayload(phase, clock, endingTicks, r.lapStart, wrongWay, site.x(), site.y(),
						site.z(), shared));
			}
		}
	}

	private static void soundToAll(SoundFx sound) {
		for (Racer racer : RACERS) {
			if (!racer.gone) {
				sound.playTo(racer.player);
			}
		}
	}

	private static void send(ServerPlayer player, CustomPacketPayload payload) {
		if (ServerPlayNetworking.canSend(player, payload.type())) {
			ServerPlayNetworking.send(player, payload);
		}
	}

	private static void broadcast(MinecraftServer server, Component message) {
		server.getPlayerList().broadcastSystemMessage(message, false);
	}
}
