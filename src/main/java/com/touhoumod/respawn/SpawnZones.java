package com.touhoumod.respawn;

import com.touhoumod.effect.ForcedMoves;
import com.touhoumod.ffa.FfaWalls;
import com.touhoumod.team.Relations;
import com.touhoumod.network.SpawnAreaSyncPayload;
import com.touhoumod.skill.DashManager;
import com.touhoumod.team.Teams;
import com.touhoumod.team.ZoneTeam;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 팀 부활 지역: 부활 포인트 바닥 표시와 같은 위치, 크기({@link RespawnConfig#ZONE_SIZE}, 고정)의 정사각형 기둥 (높이 제한 없음).
 *
 * <ul>
 *   <li>상대 팀 플레이어는 들어갈 수 없다. 경계는 보이지 않는 벽처럼 막는다 ({@link SpawnAreas#walls},
 *       서버와 클라이언트 양쪽 충돌 계산). 벽에 닿아 있으면 액션바에 "상대 팀 부활 지역입니다"가 뜬다.</li>
 *   <li>돌진 같은 이동 스킬은 경계에서 멈춘다 ({@link DashManager}가 {@link #blocks}로 확인).</li>
 *   <li>그래도 안에 들어와 있으면 (부활 포인트를 새로 설치했을 때, 순간이동 등) 가장 가까운 경계 밖으로 밀어낸다.</li>
 *   <li>자기 팀 부활 지역 안(발 위치)에 있는 플레이어는 상대 팀의 평타, 스킬, 궁극기 데미지를 받지 않고,
 *       스킬 대상에서도 빠진다 ({@code SkillTargets.isValidTarget}).</li>
 *   <li>경계는 팀 색 파티클로 은은하게 표시된다 (모든 플레이어에게 보임).</li>
 * </ul>
 * 팀이 없는 플레이어, 관전자는 막지 않는다. 클라이언트에는 지역 목록이 바뀔 때마다 보낸다.
 */
public final class SpawnZones {
	/** 벽에 닿았다고 보는 거리 (블록). 벽에 막혀 멈춘 플레이어는 경계에서 이 거리 안에 있다. */
	private static final double TOUCH_DISTANCE = 0.05;

	/** 마지막으로 "상대 팀 부활 지역입니다"를 띄운 서버 틱. */
	private static final Map<UUID, Integer> LAST_MESSAGE = new HashMap<>();
	/** 클라이언트에 마지막으로 보낸 지역 목록. */
	private static List<SpawnArea> lastSent;

	private SpawnZones() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(SpawnZones::tick);
		ServerLifecycleEvents.SERVER_STARTED.register(SpawnPoints::refitFloors);
		ServerPlayerEvents.JOIN.register(player -> send(player, SpawnAreas.fromServer(player.level().getServer())));
		ServerPlayerEvents.LEAVE.register(player -> LAST_MESSAGE.remove(player.getUUID()));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			LAST_MESSAGE.clear();
			lastSent = null;
		});

		// 자기 팀 부활 지역 안에서는 상대 팀 데미지를 받지 않는다.
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
				!(source.getEntity() instanceof ServerPlayer attacker && isSafeFrom(entity, attacker)));
	}

	// ===================== 범위 =====================

	/** target이 자기 팀 부활 지역 안에 있어서 attacker(상대 팀)의 공격을 받지 않는지. */
	public static boolean isSafeFrom(Entity target, Entity attacker) {
		if (!(target instanceof ServerPlayer player) || attacker == null || !Relations.isEnemy(player, attacker)) {
			return false;
		}
		return inOwnArea(player);
	}

	/** 지금 자기 팀 부활 구역 안에 있는지. */
	public static boolean inOwnArea(Player player) {
		ZoneTeam team = Teams.get(player);
		if (team == null) {
			return false;
		}
		for (SpawnArea area : SpawnAreas.all(player.level())) {
			if (area.team() == team && area.dimension() == player.level().dimension()
					&& area.contains(player.position())) {
				return true;
			}
		}
		return false;
	}

	/** 이 플레이어가 box 자리에 가면 상대 팀 부활 지역에 들어가게 되는지 (돌진 경로 검사용). 개인전 경계 밖으로 나가는 것도 막는다 ({@link FfaWalls#blocks}). 클라이언트에서도 쓴다. */
	public static boolean blocks(Player player, AABB box) {
		if (FfaWalls.blocks(player, box)) {
			return true;
		}
		for (SpawnArea area : SpawnAreas.all(player.level())) {
			if (SpawnAreas.isBlockedFor(player, area) && area.overlaps(box)) {
				return true;
			}
		}
		return false;
	}

	// ===================== 매 틱 =====================

	private static void tick(MinecraftServer server) {
		List<SpawnArea> areas = SpawnAreas.fromServer(server);
		if (!areas.equals(lastSent)) {
			lastSent = areas;
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				send(player, areas);
			}
		}
		if (areas.isEmpty()) {
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!player.isAlive()) {
				continue;
			}
			for (SpawnArea area : areas) {
				if (!SpawnAreas.isBlockedFor(player, area)) {
					continue;
				}
				AABB box = player.getBoundingBox();
				if (area.overlaps(box)) {
					pushOut(server, player, area); // 벽 안쪽에 들어와 있는 경우만 (설치, 순간이동 등)
				} else if (area.overlaps(box.inflate(TOUCH_DISTANCE, 0.0, TOUCH_DISTANCE))) {
					warn(server, player); // 벽에 막혀 닿아 있음
				}
			}
		}
		if (server.getTickCount() % RespawnConfig.ZONE_BORDER_PARTICLE_INTERVAL == 0) {
			for (SpawnArea area : areas) {
				drawBorder(server, area);
			}
		}
	}

	private static void send(ServerPlayer player, List<SpawnArea> areas) {
		if (ServerPlayNetworking.canSend(player, SpawnAreaSyncPayload.TYPE)) {
			ServerPlayNetworking.send(player, new SpawnAreaSyncPayload(areas));
		}
	}

	private static void warn(MinecraftServer server, ServerPlayer player) {
		int now = server.getTickCount();
		Integer last = LAST_MESSAGE.get(player.getUUID());
		if (last == null || now - last >= RespawnConfig.ZONE_MESSAGE_INTERVAL_TICKS) {
			LAST_MESSAGE.put(player.getUUID(), now);
			player.sendOverlayMessage(Component.translatable("message.touhoumod.spawn.enemy_zone"));
		}
	}

	/** 가장 가까운 경계 밖으로 옮긴다 (벽에 딱 붙은 자리, 속도 0). */
	private static void pushOut(MinecraftServer server, ServerPlayer player, SpawnArea area) {
		AABB box = player.getBoundingBox();
		double margin = RespawnConfig.ZONE_PUSH_MARGIN;
		// 네 방향으로 빠져나가는 데 필요한 이동 거리 중 가장 짧은 것
		double west = area.minX() - box.maxX - margin;  // 음수
		double east = area.maxX() - box.minX + margin;  // 양수
		double north = area.minZ() - box.maxZ - margin; // 음수
		double south = area.maxZ() - box.minZ + margin; // 양수
		double dx = 0.0;
		double dz = 0.0;
		double best = Double.MAX_VALUE;
		for (double[] move : new double[][]{{west, 0}, {east, 0}, {0, north}, {0, south}}) {
			double length = Math.abs(move[0]) + Math.abs(move[1]);
			if (length < best) {
				best = length;
				dx = move[0];
				dz = move[1];
			}
		}

		DashManager.stop(player); // 혹시 돌진 중이면 멈춘다
		ForcedMoves.interrupt(player); // 위치를 바꾸는 효과: 하던 일이 끊긴다
		Vec3 target = player.position().add(dx, 0.0, dz);
		player.connection.teleport(new PositionMoveRotation(target, Vec3.ZERO, 0.0f, 0.0f), Relative.ROTATION);
		player.resetFallDistance();
		player.needsSync = true;
		warn(server, player);
	}

	/** 경계: 네 변을 따라 바닥에서 위로 은은하게 피어오르는 팀 색 점. */
	private static void drawBorder(MinecraftServer server, SpawnArea area) {
		ServerLevel level = server.getLevel(area.dimension());
		SpawnPoint point = SpawnPoints.get(server, area.team()).orElse(null);
		if (level == null || point == null) {
			return;
		}
		BlockPos floor = point.floorCenter();
		if (!level.isLoaded(floor)) {
			return;
		}
		int size = area.size();
		RandomSource random = level.getRandom();
		DustParticleOptions dust = new DustParticleOptions(area.team().rgb(), RespawnConfig.ZONE_BORDER_PARTICLE_SIZE);
		double perimeter = size * 4.0;
		int count = Math.max(4, (int) Math.round(perimeter * RespawnConfig.ZONE_BORDER_PARTICLES_PER_BLOCK));
		double floorY = floor.getY() + 1.0;
		for (int i = 0; i < count; i++) {
			double t = random.nextDouble() * perimeter; // 경계 위 한 점 (둘레를 따라 잰 거리)
			double x;
			double z;
			if (t < size) {
				x = area.minX() + t;
				z = area.minZ();
			} else if (t < size * 2) {
				x = area.maxX();
				z = area.minZ() + (t - size);
			} else if (t < size * 3) {
				x = area.maxX() - (t - size * 2);
				z = area.maxZ();
			} else {
				x = area.minX();
				z = area.maxZ() - (t - size * 3);
			}
			// 바닥 쪽에 더 많이 (제곱으로 치우치게)
			double y = floorY + random.nextDouble() * random.nextDouble() * RespawnConfig.ZONE_BORDER_HEIGHT;
			level.sendParticles(dust, false, false, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
		}
	}
}
