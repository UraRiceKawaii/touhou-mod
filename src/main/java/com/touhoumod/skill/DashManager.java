package com.touhoumod.skill;

import com.touhoumod.effect.ModEffects;
import com.touhoumod.effect.MotionGuard;
import com.touhoumod.respawn.DeathCleanup;
import com.touhoumod.respawn.SpawnZones;
import com.touhoumod.skill.tenshi.KeystonePillars;
import com.touhoumod.skill.fx.FxShapes;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.UltimateFx;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashMap;
import java.util.Iterator;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * 진행 중인 대시(돌진)를 매 서버 틱마다 이동시킨다.
 * 대시 중에는 중력을 끄고 정해진 직선 경로를 따라 움직이며, 끝나면 속도 0에서 자연스럽게 떨어진다.
 *
 * <p>지형 따라가기({@link Request#followTerrain()})를 켜면 수평으로 나아가면서 높이만 지형에 맞춘다.
 * <ul>
 *   <li>{@link #STEP_UP} 이하의 턱(계단, 반 블록, 1블록 턱)은 타고 올라가 계속 돌진한다. 그보다 높은 벽 앞에서는 멈춘다.</li>
 *   <li>바닥이 {@link #STEP_DOWN} 이하로 낮아지면 바닥을 따라 내려간다. 그보다 깊으면(성벽 끝 등)
 *       높이를 그대로 두고 수평으로 계속 가며, 돌진이 끝나면 떨어진다.</li>
 * </ul>
 */
public final class DashManager {
	private static final double COLLISION_STEP = 0.05;
	/** 지형 따라가기: 이 높이(블록)까지의 턱은 타고 올라간다. */
	private static final double STEP_UP = 1.0;
	/** 지형 따라가기: 바닥이 이만큼(블록)까지 낮아지면 바닥을 따라 내려간다. */
	private static final double STEP_DOWN = 1.0;
	/** 높이 비교 여유 (부동소수점 오차). */
	private static final double HEIGHT_EPSILON = 1.0E-4;

	private static final Map<UUID, DashState> ACTIVE = new HashMap<>();
	/** 공중에서 돌진을 쓴 뒤 아직 땅에 닿지 않은 플레이어. 공중 돌진은 땅에 닿기 전까지 한 번만 쓸 수 있다. */
	private static final Set<UUID> AIR_DASHED = new HashSet<>();

	private DashManager() {
	}

	/**
	 * 대시 요청. onFinish는 대시가 정상적으로 끝나면(목표 도달 또는 벽에 막힘) 도착 위치(발 위치)와 함께 호출된다.
	 * followTerrain이면 지형을 따라간다 (direction은 수평이어야 하고, distance는 수평 거리).
	 * stopBefore가 있으면 돌진 중 그 대상이 경로에 들어올 때 대상 바로 앞에서 멈춘다 (없으면 null).
	 */
	public record Request(Vec3 direction, double distance, double blocksPerTick, ParticleFx trail,
			Consumer<Vec3> onFinish, boolean followTerrain, Entity stopBefore) {
	}

	/** 한 번의 이동 결과: 도착 발 위치와 실제로 간 거리. */
	public record Move(Vec3 position, double moved) {
	}

	private static final class DashState {
		final ServerLevel level;
		final Request request;
		Vec3 position; // 대시 경로상 현재 위치 (클라이언트 입력에 흔들리지 않도록 서버가 직접 관리)
		double remaining;
		/** 궁극기 범위 안에서 시작한 돌진인지 ({@link UltimateFx}). */
		final boolean ultimate = UltimateFx.active();
		/** 돌진을 시작한 생명 ({@link MotionGuard#life}). 그 사이 죽어 부활했으면 더 옮기지 않는다. */
		final int life;

		DashState(ServerPlayer player, Request request, Vec3 start) {
			this.level = player.level();
			this.request = request;
			this.position = start;
			this.remaining = request.distance();
			this.life = MotionGuard.life(player);
		}
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(DashManager::tick);
		ServerPlayerEvents.LEAVE.register(DashManager::stop);
		// 죽으면 (부활 텔레포트 전에) 돌진을 끝낸다
		DeathCleanup.EVENT.register(entity -> {
			if (entity instanceof ServerPlayer player) {
				stop(player);
			}
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			ACTIVE.remove(oldPlayer.getUUID());
			AIR_DASHED.remove(oldPlayer.getUUID());
			newPlayer.setNoGravity(false);
		});
		// 대시 도중 서버가 꺼졌던 경우를 대비해 접속 시 중력을 되돌린다.
		ServerPlayerEvents.JOIN.register(player -> player.setNoGravity(false));
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (ACTIVE.containsKey(player.getUUID())) {
					player.setNoGravity(false);
				}
			}
			ACTIVE.clear();
			AIR_DASHED.clear();
		});
	}

	/**
	 * 대시를 시작한다. 바로 앞이 막혀 있거나, 공중 돌진을 이미 쓰고 아직 땅에 닿지 않았으면 false.
	 * 공중에서 시작하면 땅에 닿을 때까지 다음 공중 돌진을 막는다 (모든 캐릭터의 돌진 공통).
	 */
	public static boolean start(ServerPlayer player, Request request) {
		if (player.isPassenger() || request.blocksPerTick() <= 0.0 || !canDash(player)
				|| move(player, player.position(), request.direction(), COLLISION_STEP, request.followTerrain(),
						request.stopBefore())
						.moved() <= 0.0) {
			return false;
		}
		if (!player.onGround()) {
			AIR_DASHED.add(player.getUUID());
		}
		ACTIVE.put(player.getUUID(), new DashState(player, request, player.position()));
		player.setNoGravity(true);
		player.resetFallDistance();
		return true;
	}

	public static boolean isDashing(ServerPlayer player) {
		return ACTIVE.containsKey(player.getUUID());
	}

	/** 지금 돌진할 수 있는지: 땅 위이거나, 이번 체공 중에 아직 공중 돌진을 쓰지 않았으면 true. */
	public static boolean canDash(ServerPlayer player) {
		return player.onGround() || !AIR_DASHED.contains(player.getUUID());
	}

	/**
	 * 지금 위치에서 direction으로 distance만큼 돌진하면 멈추는 발 위치.
	 * 실제 돌진({@link #tick})과 같은 충돌 검사(벽, 땅, 상대 부활 지역)와 지형 따라가기 규칙을 쓴다.
	 */
	public static Vec3 landing(ServerPlayer player, Vec3 direction, double distance, boolean followTerrain,
			Entity stopBefore) {
		return move(player, player.position(), direction, distance, followTerrain, stopBefore).position();
	}

	/** 대시를 중단한다 (도착 후 동작은 실행하지 않음). */
	public static void stop(ServerPlayer player) {
		if (ACTIVE.remove(player.getUUID()) != null) {
			player.setNoGravity(false);
		}
	}

	private static void tick(MinecraftServer server) {
		// 땅에 닿으면 다시 공중 돌진을 쓸 수 있다 (돌진 중에는 그대로)
		AIR_DASHED.removeIf(id -> {
			ServerPlayer p = server.getPlayerList().getPlayer(id);
			return p == null || (p.onGround() && !ACTIVE.containsKey(id));
		});
		Iterator<Map.Entry<UUID, DashState>> it = ACTIVE.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, DashState> entry = it.next();
			DashState state = entry.getValue();
			Request request = state.request;
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());

			// 죽었거나 돌진 중에 부활했으면 아무 데도 옮기지 않고 끝낸다 (공통 검사 MotionGuard)
			if (player == null || !MotionGuard.stillSameLife(player, state.life) || player.level() != state.level || player.isPassenger()
					|| player.hasEffect(ModEffects.ROOTED)) {
				if (player != null) {
					player.setNoGravity(false);
				}
				it.remove();
				continue;
			}

			double want = Math.min(request.blocksPerTick(), state.remaining);
			Vec3 from = state.position;
			Move step = move(player, from, request.direction(), want, request.followTerrain(), request.stopBefore());
			double moved = step.moved();
			Vec3 target = step.position();
			state.position = target;
			state.remaining -= moved;
			boolean blocked = moved + 1.0E-6 < want;
			boolean finished = blocked || state.remaining <= 1.0E-6;

			// [멀티 동기화]
			// 위치는 서버가 정한 절대 위치로 보낸다. 서버는 이 이동이 클라이언트에 확인될 때까지 클라이언트가 보낸
			// 이동 패킷을 무시하므로, 서버 이동 검사(moved too quickly 등)에 걸려 되돌아가지 않는다.
			// 속도는 "다음 틱에 갈 거리"로 함께 보내, 시전자 클라이언트가 다음 패킷이 오기 전까지 같은 방향으로
			// 스스로 움직이게 한다(화면이 끊기지 않고 부드럽게 보임). 마지막 틱에는 속도 0으로 멈춘다.
			Vec3 velocity = finished ? Vec3.ZERO
					: request.direction().scale(Math.min(request.blocksPerTick(), state.remaining));
			player.connection.teleport(new PositionMoveRotation(target, velocity, 0.0f, 0.0f), Relative.ROTATION);
			player.resetFallDistance();
			// 다른 플레이어에게 위치를 매 틱 보낸다 (플레이어는 기본적으로 2틱마다 보내서 빠른 이동이 끊겨 보임).
			player.needsSync = true;

			// 지나간 자리에 잔상 (몸 중심 높이). 궁극기 돌진이면 잔상, 도착 동작도 궁극기 범위 안에서 (UltimateFx)
			Vec3 bodyOffset = new Vec3(0.0, player.getBbHeight() / 2.0, 0.0);
			UltimateFx.call(state.ultimate, () -> {
				FxShapes.line(state.level, request.trail(), from.add(bodyOffset), target.add(bodyOffset));
				return null;
			});

			if (finished) {
				player.setNoGravity(false); // 속도 0인 상태에서 중력이 돌아오므로 자연스럽게 떨어진다
				it.remove();
				if (request.onFinish() != null) {
					UltimateFx.call(state.ultimate, () -> {
						request.onFinish().accept(target);
						return null;
					});
				}
			}
		}
	}

	/**
	 * entity를 from(발 위치)에서 direction(수평 단위 벡터)으로 최대 maxDistance만큼 옮겼을 때의 위치 (실제로 옮기지는 않음).
	 * followTerrain이면 지형을 따라간다 (낮은 턱은 타고 넘고, 2블록 이상 벽에서 멈춤). stop은 겹치면 멈출 대상 (없으면 null).
	 * 돌진뿐 아니라 다른 스킬이 엔티티(플레이어, 몹)를 밀 때도 쓴다.
	 */
	public static Move move(Entity player, Vec3 from, Vec3 direction, double maxDistance, boolean followTerrain,
			Entity stop) {
		if (!followTerrain) {
			double moved = freeDistance(player, from, direction, maxDistance, stop);
			return new Move(from.add(direction.scale(moved)), moved);
		}
		Vec3 position = from;
		double reached = 0.0;
		while (maxDistance - reached > 1.0E-9) {
			double step = Math.min(COLLISION_STEP, maxDistance - reached);
			Vec3 next = terrainStep(player, position, direction.scale(step), stop);
			if (next == null) {
				break; // 넘을 수 없는 벽
			}
			position = next;
			reached += step;
		}
		return new Move(position, reached);
	}

	/** entity가 발 위치 feet에 설 수 있는지 (블록, 상대 부활 지역에 막히지 않음). */
	public static boolean fitsAt(Entity entity, Vec3 feet) {
		return isFree(entity, boxAt(entity, feet), null);
	}

	/** entity가 발 위치 feet에서 아래로 막히지 않고 떨어질 수 있는 거리 (최대 maxDrop). 0이면 바닥에 서 있음. */
	public static double freeDrop(Entity entity, Vec3 feet, double maxDrop) {
		return freeDistance(entity, feet, new Vec3(0.0, -1.0, 0.0), maxDrop, null);
	}

	/**
	 * 지형 따라가기 한 걸음: position에서 수평으로 delta만큼 간 발 위치. 낮은 턱이면 그 위로, 바닥이 조금 낮아지면
	 * 바닥을 따라 내려간다. 넘을 수 없는 벽(턱이 STEP_UP보다 높거나 올라갈 머리 위 공간이 없음)이면 null.
	 */
	private static Vec3 terrainStep(Entity player, Vec3 position, Vec3 delta, Entity stop) {
		Vec3 ahead = position.add(delta);
		AABB aheadBox = boxAt(player, ahead);
		if (isFree(player, aheadBox, stop)) {
			// 바닥이 조금 낮아졌으면 따라 내려간다. 바닥이 STEP_DOWN보다 깊으면 높이 그대로 수평으로 간다.
			double ground = groundTop(player, aheadBox);
			if (!Double.isNaN(ground) && ground < ahead.y - HEIGHT_EPSILON) {
				Vec3 lowered = new Vec3(ahead.x, ground, ahead.z);
				if (isFree(player, boxAt(player, lowered), stop)) {
					return lowered;
				}
			}
			return ahead;
		}

		// 막혔으면 막은 블록 윗면까지 올라가 본다 (계단처럼 한 번 올라도 또 걸리면 몇 번 더)
		double y = ahead.y;
		for (int i = 0; i < 4; i++) {
			double top = blockingTop(player, boxAt(player, new Vec3(ahead.x, y, ahead.z)));
			if (Double.isNaN(top) || top <= y + HEIGHT_EPSILON || top - position.y > STEP_UP + HEIGHT_EPSILON) {
				return null; // 블록이 아닌 것(부활 지역 벽 등)에 막혔거나, 턱이 너무 높음
			}
			y = top;
			Vec3 climbed = new Vec3(ahead.x, y, ahead.z);
			if (isFree(player, boxAt(player, climbed), stop)) {
				// 지금 자리에서 그 높이까지 올라갈 머리 위 공간도 있어야 한다
				return isFree(player, boxAt(player, new Vec3(position.x, y, position.z)), stop) ? climbed : null;
			}
		}
		return null;
	}

	/** 발 위치 feet에 선 플레이어의 몸 상자 (발 높이 = 상자 바닥으로 정확히 맞춘다). */
	private static AABB boxAt(Entity player, Vec3 feet) {
		return player.getDimensions(player.getPose()).makeBoundingBox(feet);
	}

	/** box와 겹치는 블록 충돌 모양 중 가장 높은 윗면. 블록과 겹치지 않으면 NaN. */
	private static double blockingTop(Entity player, AABB box) {
		double top = Double.NaN;
		for (VoxelShape shape : player.level().getBlockCollisions(player, box)) {
			for (AABB part : shape.toAabbs()) {
				if (part.intersects(box) && (Double.isNaN(top) || part.maxY > top)) {
					top = part.maxY;
				}
			}
		}
		return top;
	}

	/** box 바로 아래 STEP_DOWN 안에 있는 가장 높은 바닥 높이. 없으면 NaN. */
	private static double groundTop(Entity player, AABB box) {
		AABB below = new AABB(box.minX, box.minY - STEP_DOWN - 0.01, box.minZ, box.maxX, box.minY, box.maxZ);
		double top = Double.NaN;
		for (VoxelShape shape : player.level().getBlockCollisions(player, below)) {
			for (AABB part : shape.toAabbs()) {
				if (part.intersects(below) && part.maxY <= box.minY + HEIGHT_EPSILON
						&& (Double.isNaN(top) || part.maxY > top)) {
					top = part.maxY;
				}
			}
		}
		return top;
	}

	/**
	 * from 위치에서 direction으로 최대 maxDistance까지 부딪히지 않고 갈 수 있는 거리.
	 * COLLISION_STEP 간격으로 검사하고, 마지막에는 반드시 maxDistance 지점 자체도 검사한다.
	 * (간격의 배수가 아닌 거리에서 끝 지점을 검사하지 않으면, 장애물이 없어도 "막힘"으로 오판한다.)
	 */
	private static double freeDistance(Entity player, Vec3 from, Vec3 direction, double maxDistance, Entity stop) {
		AABB box = player.getBoundingBox().move(from.subtract(player.position()));
		int fullSteps = (int) Math.floor(maxDistance / COLLISION_STEP);
		double reached = 0.0;
		for (int i = 1; i <= fullSteps; i++) {
			double d = i * COLLISION_STEP;
			if (!isFree(player, box.move(direction.scale(d)), stop)) {
				return reached;
			}
			reached = d;
		}
		if (maxDistance > reached && isFree(player, box.move(direction.scale(maxDistance)), stop)) {
			reached = maxDistance;
		}
		return reached;
	}

	/**
	 * 블록에 막히지 않고, 상대 팀 부활 지역에도 들어가지 않고(부활 지역 경계에서 멈춘다),
	 * 앞에서 멈출 대상(stop, 없으면 null)과도 겹치지 않는지.
	 */
	private static boolean isFree(Entity player, AABB box, Entity stop) {
		if (stop != null && stop.isAlive() && stop.level() == player.level() && box.intersects(stop.getBoundingBox())) {
			return false;
		}
		return player.level().noCollision(player, box) && !KeystonePillars.blocks(player, box)
				&& !(player instanceof ServerPlayer sp && SpawnZones.blocks(sp, box));
	}
}
