package com.touhoumod.zone;

import com.touhoumod.effect.HiddenBodies;
import com.touhoumod.team.Relations;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.event.EnemyHits;
import com.touhoumod.match.Match;
import com.touhoumod.network.ZoneSyncPayload;
import com.touhoumod.team.Teams;
import com.touhoumod.team.ZoneTeam;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 점령 시도, 점령 성공, 바닥 확장, 클라이언트 동기화. 모든 판정은 서버에서 매 틱 한다.
 *
 * <h2>점령 시도</h2>
 * 팀이 있는 플레이어가 기둥 옆면에서 수평 {@link ZoneConfig#CAPTURE_RANGE} 안에서 웅크리고 있으면 시도에 참여한다.
 * 우리 팀 점령지는 시도하지 않는다. 한 팀이 시도 중이면 상대 팀은 시작할 수 없다.
 * 웅크리기를 떼거나, 범위를 벗어나거나, 죽거나, 적 팀에게 맞거나(평타, 스킬, 궁극기, 투사체, 범위 공격 모두),
 * CC(속박 포함)에 걸리거나, 평타/스킬을 쓰면 그 플레이어만 빠진다.
 * 맞거나 공격해서 빠진 플레이어는 웅크리기를 뗐다가 다시 눌러야 다시 참여한다.
 * 시도 인원이 0명이 되면 게이지는 바로 0이 된다.
 *
 * <h2>바닥 확장</h2>
 * 소유 팀 플레이어가 원 안에 있고 적 팀이 원 안에 없으면 가운데부터 한 겹씩 팀 색으로 바뀐다.
 *
 * <h2>바닥 축소</h2>
 * 상대 팀 점령지를 뺏는 동안 게이지에 맞춰 바깥 겹부터 한 겹씩 회색으로 돌아간다. 시도 시작 때 남은 겹 수 N을
 * 점령 시간 전체에 고르게 나눠, 마지막 가운데 겹이 회색이 되는 순간 점령이 성공한다 (인원 보너스로 빨라지면 같이 빨라짐).
 * 시도가 취소돼도 회색이 된 겹은 되돌아오지 않고, 다음 시도의 점령 시간은 그때 남은 겹 수로 다시 계산한다.
 */
public final class ZoneCapture {
	/** 게이지 상태를 다시 보내야 하는 차원. */
	private static final Set<ResourceKey<Level>> DIRTY = new HashSet<>();

	private ZoneCapture() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(ZoneCapture::tick);

		// 상대 팀에게 맞으면 점령 시도에서 빠진다: 평타, 스킬, 궁극기, 투사체, 범위 공격 모두.
		// (AFTER_DAMAGE는 맞은 직후 0.5초 무적 시간에 무시된 데미지에는 오지 않아서 공통 EnemyHits를 쓴다.)
		EnemyHits.EVENT.register((victim, attacker, source) -> {
			if (attacker instanceof ServerPlayer enemy && Relations.isEnemy(victim, enemy)) {
				interruptByAttack(victim, enemy);
			}
		});

		// 접속, 리스폰, 차원 이동 때 그 차원의 점령지 상태를 보낸다.
		ServerPlayerEvents.JOIN.register(ZoneCapture::syncTo);
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> syncTo(newPlayer));
		ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, from, to) -> syncTo(player));
	}

	/**
	 * 플레이어를 점령 시도에서 뺀다 (평타, 스킬 사용, 적에게 맞음).
	 * 웅크리기를 뗐다가 다시 눌러야 다시 참여할 수 있다. 시도 중이 아니면 아무 일도 없다.
	 */
	public static void interrupt(ServerPlayer player) {
		interrupt(player, null);
	}

	/** 지금 점령 시도에 참여 중인지. */
	public static boolean isAttempting(ServerPlayer player) {
		UUID uuid = player.getUUID();
		for (CaptureZone zone : Zones.in(player.level())) {
			if (zone.attempters.contains(uuid)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * 적 attacker에게 맞아서(죽어서 포함) 점령 시도에서 뺀다. 실제로 시도 중이었으면
	 * {@link ZoneEvents#ATTEMPT_BROKEN}을 알린다 (점령 끊기 기여도).
	 */
	public static void interruptByAttack(ServerPlayer victim, ServerPlayer attacker) {
		interrupt(victim, attacker);
	}

	private static void interrupt(ServerPlayer player, ServerPlayer attacker) {
		UUID uuid = player.getUUID();
		for (CaptureZone zone : Zones.in(player.level())) {
			if (zone.attempters.remove(uuid)) {
				zone.excluded.add(uuid);
				cancelFeedback(player);
				markDirty(player.level());
				if (attacker != null) {
					ZoneEvents.ATTEMPT_BROKEN.invoker().onAttemptBroken(player.level(), zone, player, attacker);
				}
			}
		}
	}

	static void markDirty(ServerLevel level) {
		DIRTY.add(level.dimension());
	}

	/** 점령지가 삭제/초기화될 때: 시도 중이던 플레이어 표시를 지운다. */
	static void onRemoved(ServerLevel level, CaptureZone zone) {
		if (level != null) {
			for (UUID uuid : zone.attempters) {
				if (level.getPlayerByUUID(uuid) instanceof ServerPlayer player) {
					player.sendOverlayMessage(Component.empty());
				}
			}
		}
		zone.clearRuntime();
	}

	// ===================== 매 틱 =====================

	private static void tick(MinecraftServer server) {
		List<CaptureZone> zones = Zones.data(server).zones;
		boolean periodic = server.getTickCount() % ZoneConfig.SYNC_INTERVAL_TICKS == 0;
		for (CaptureZone zone : List.copyOf(zones)) {
			ServerLevel level = server.getLevel(zone.dimension());
			if (level == null) {
				continue;
			}
			if (!zone.shapeChecked) {
				Zones.ensureShape(level, zone);
			}
			if (Match.allowsCapture()) {
				tickCapture(level, zone);
				tickExpansion(level, zone);
			} else if (!zone.attempters.isEmpty() || zone.progressTicks != 0.0) {
				onRemoved(level, zone); // 게임이 끝나면 진행 중이던 점령 시도도 멈춘다
				markDirty(level);
			}
			if (periodic && zone.capturingTeam() != null) {
				markDirty(level);
			}
		}
		if (!DIRTY.isEmpty()) {
			for (ResourceKey<Level> key : List.copyOf(DIRTY)) {
				ServerLevel level = server.getLevel(key);
				if (level != null) {
					ZoneSyncPayload payload = snapshot(level);
					for (ServerPlayer player : level.players()) {
						send(player, payload);
					}
				}
			}
			DIRTY.clear();
		}
	}

	private static void tickCapture(ServerLevel level, CaptureZone zone) {
		// 취소된 플레이어는 웅크리기를 떼면 다시 참여할 수 있다.
		zone.excluded.removeIf(uuid -> !(level.getPlayerByUUID(uuid) instanceof ServerPlayer p) || !p.isShiftKeyDown());

		// 조건을 벗어난 참여자를 뺀다.
		Iterator<UUID> it = zone.attempters.iterator();
		while (it.hasNext()) {
			UUID uuid = it.next();
			ServerPlayer player = level.getPlayerByUUID(uuid) instanceof ServerPlayer p ? p : null;
			if (player == null || !canAttempt(player, zone) || Teams.get(player) != zone.attemptTeam) {
				it.remove();
				if (player != null) {
					cancelFeedback(player);
				}
				markDirty(level);
			}
		}
		if (zone.attempters.isEmpty()) {
			zone.attemptTeam = null;
		}

		// 새 참여자
		for (ServerPlayer player : level.players()) {
			UUID uuid = player.getUUID();
			if (zone.attempters.contains(uuid) || zone.excluded.contains(uuid) || !canAttempt(player, zone)) {
				continue;
			}
			ZoneTeam team = Teams.get(player);
			if (zone.attemptTeam == null) {
				zone.beginAttempt(team); // 점령 시간은 지금 남은 겹 수로 다시 계산
			}
			if (team == zone.attemptTeam) {
				zone.attempters.add(uuid);
				ZoneConfig.START_SOUND.play(level, player.position());
				markDirty(level);
			} else {
				player.sendOverlayMessage(Component.translatable("message.touhoumod.zone.contested")
						.withColor(zone.attemptTeam.rgb()));
			}
		}

		if (zone.attempters.isEmpty()) {
			if (zone.progressTicks != 0.0) {
				zone.progressTicks = 0.0;
				markDirty(level);
			}
			return;
		}

		int count = zone.attempters.size();
		zone.progressTicks += ZoneConfig.crowdSpeed(count);
		double required = zone.attemptRequiredTicks();
		shrinkRings(level, zone);
		if (zone.progressTicks >= required) {
			capture(level, zone, zone.attemptTeam);
			return;
		}
		int percent = (int) Math.floor(zone.progressTicks / required * 100.0);
		Component bar = Component.translatable("message.touhoumod.zone.capturing", percent)
				.withColor(zone.attemptTeam.rgb());
		for (UUID uuid : zone.attempters) {
			if (level.getPlayerByUUID(uuid) instanceof ServerPlayer player) {
				player.sendOverlayMessage(bar);
			}
		}
	}

	/**
	 * 상대 팀 점령지를 뺏는 중: 게이지에 맞춰 바깥 겹부터 한 겹씩 회색으로 되돌린다.
	 * 시도가 취소돼 게이지가 0이 되어도 이미 회색이 된 겹은 그대로 남는다.
	 */
	private static void shrinkRings(ServerLevel level, CaptureZone zone) {
		ZoneTeam owner = zone.owner();
		if (owner == null || owner == zone.attemptTeam) {
			return;
		}
		int target = zone.ringsLeftAtProgress();
		int released = 0;
		while (zone.claimedRings() > target) {
			int ring = zone.claimedRings() - 1;
			Zones.paintFloor(level, zone.ringCells(ring), ZoneConfig.NEUTRAL_BLOCK);
			zone.setClaimedRings(ring);
			ZoneFx.ringReleased(level, zone, ring);
			released++;
		}
		if (released > 0) {
			Zones.data(level.getServer()).setDirty();
			markDirty(level);
			List<ServerPlayer> attackers = new ArrayList<>();
			for (UUID uuid : zone.attempters) {
				if (level.getPlayerByUUID(uuid) instanceof ServerPlayer player) {
					attackers.add(player);
				}
			}
			ZoneEvents.RINGS_RELEASED.invoker().onRingsReleased(level, zone, owner, zone.attemptTeam, released,
					List.copyOf(attackers));
		}
	}

	/** 점령 시도 조건 (팀 있음, 살아 있음, 웅크림, 기둥 근처, 우리 팀 점령지가 아님, 방어 태세나 호시노 궁극기 중이 아님). */
	private static boolean canAttempt(ServerPlayer player, CaptureZone zone) {
		ZoneTeam team = Teams.get(player);
		return team != null && team != zone.owner() && player.isAlive() && !player.isSpectator()
				&& player.isShiftKeyDown() && zone.inCaptureRange(player.position())
				&& !player.hasEffect(ModEffects.DEFENSE_STANCE) && !player.hasEffect(ModEffects.SHIELD_WALL)
				&& !player.hasEffect(ModEffects.BREAKTHROUGH) && !player.hasEffect(ModEffects.DRIVING)
				&& !HiddenBodies.untargetable(player);
	}

	private static void capture(ServerLevel level, CaptureZone zone, ZoneTeam team) {
		ZoneTeam previous = zone.owner();
		List<UUID> capturers = new ArrayList<>(zone.attempters);
		zone.setOwner(team);
		zone.setClaimedRings(0);
		zone.clearRuntime();
		Zones.paintFloor(level, zone.floorCells(), ZoneConfig.NEUTRAL_BLOCK);
		Zones.paintFloor(level, zone.pillarCells(), team.concrete());
		Zones.data(level.getServer()).setDirty();

		ZoneFx.captured(level, zone, team);
		double rangeSqr = ZoneConfig.SUCCESS_SOUND_RANGE * ZoneConfig.SUCCESS_SOUND_RANGE;
		for (ServerPlayer player : level.players()) {
			if (player.position().distanceToSqr(zone.pillarBase()) <= rangeSqr) {
				ZoneConfig.SUCCESS_SOUND.playTo(player);
				ZoneConfig.SUCCESS_SOUND_2.playTo(player);
			}
		}
		Component done = Component.translatable("message.touhoumod.zone.captured").withColor(team.rgb());
		List<ServerPlayer> online = new ArrayList<>();
		for (UUID uuid : capturers) {
			if (level.getPlayerByUUID(uuid) instanceof ServerPlayer player) {
				player.sendOverlayMessage(done);
				online.add(player);
			}
		}
		markDirty(level);
		ZoneEvents.CAPTURED.invoker().onCaptured(level, zone, previous, team, List.copyOf(online));
	}

	private static void tickExpansion(ServerLevel level, CaptureZone zone) {
		ZoneTeam owner = zone.owner();
		if (owner == null || zone.claimedRings() >= zone.ringCount()) {
			return;
		}
		ZoneTeam capturing = zone.capturingTeam();
		if (capturing != null && capturing != owner) {
			return; // 상대 팀이 뺏는 중(겹이 줄어드는 중)에는 퍼지지 않는다
		}
		int allies = 0;
		for (ServerPlayer player : level.players()) {
			ZoneTeam team = Teams.get(player);
			if (team == null || !player.isAlive() || player.isSpectator() || !zone.contains(player.position())
					|| HiddenBodies.untargetable(player)) {
				continue;
			}
			if (team != owner) {
				return; // 적 팀이 원 안에 있으면 멈춤
			}
			allies++;
		}
		if (allies == 0) {
			return;
		}
		zone.ringProgress += ZoneConfig.crowdSpeed(allies) / (ZoneConfig.RING_SECONDS * 20.0);
		while (zone.ringProgress >= 1.0 && zone.claimedRings() < zone.ringCount()) {
			zone.ringProgress -= 1.0;
			int ring = zone.claimedRings();
			Zones.paintFloor(level, zone.ringCells(ring), owner.concrete());
			zone.setClaimedRings(ring + 1);
			Zones.data(level.getServer()).setDirty();
			ZoneFx.ringClaimed(level, zone, ring, owner);
			markDirty(level);
			ZoneEvents.RING_CLAIMED.invoker().onRingClaimed(level, zone, owner, ring + 1);
		}
		if (zone.claimedRings() >= zone.ringCount()) {
			zone.ringProgress = 0.0;
		}
	}

	private static void cancelFeedback(ServerPlayer player) {
		ZoneConfig.CANCEL_SOUND.play(player.level(), player.position());
		player.sendOverlayMessage(Component.translatable("message.touhoumod.zone.cancelled"));
	}

	// ===================== 동기화 =====================

	private static ZoneSyncPayload snapshot(ServerLevel level) {
		List<ZoneSyncPayload.Entry> entries = new ArrayList<>();
		for (CaptureZone zone : Zones.in(level)) {
			ZoneTeam capturing = zone.capturingTeam();
			float rate = 0f;
			if (capturing != null) {
				rate = (float) (ZoneConfig.crowdSpeed(zone.attempters.size()) / zone.attemptRequiredTicks());
			}
			entries.add(new ZoneSyncPayload.Entry(zone.id(), zone.center(), zone.name(), ZoneTeam.toByte(zone.owner()),
					ZoneTeam.toByte(capturing), (float) zone.captureProgress(), rate, (byte) zone.claimedRings(),
					(byte) zone.ringCount()));
		}
		return new ZoneSyncPayload(entries);
	}

	private static void syncTo(ServerPlayer player) {
		send(player, snapshot(player.level()));
	}

	private static void send(ServerPlayer player, ZoneSyncPayload payload) {
		if (ServerPlayNetworking.canSend(player, ZoneSyncPayload.TYPE)) {
			ServerPlayNetworking.send(player, payload);
		}
	}
}
