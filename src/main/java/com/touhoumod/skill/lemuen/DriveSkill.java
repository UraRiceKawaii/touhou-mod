package com.touhoumod.skill.lemuen;

import com.touhoumod.effect.ForcedMoves;
import com.touhoumod.effect.ItemLocks;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.effect.MotionGuard;
import com.touhoumod.match.MatchEvents;
import com.touhoumod.network.DriveControlPayload;
import com.touhoumod.network.DriveTuningPayload;
import com.touhoumod.network.DriveView;
import com.touhoumod.network.DriveViewPayload;
import com.touhoumod.respawn.DeathCleanup;
import com.touhoumod.skill.DashManager;
import com.touhoumod.skill.Skill;
import com.touhoumod.skill.SkillContext;
import com.touhoumod.skill.SkillDescription;
import com.touhoumod.skill.SkillTargets;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.util.Ticks;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 무인 조종 휠체어 (르무엔 스킬 2): 잠시 동안 휠체어를 레이싱 게임처럼 몬다 (주행 상태 {@link ModEffects#DRIVING}).
 *
 * <ul>
 *   <li>움직임은 운전하는 본인 클라이언트가 {@link DrivePhysics}로 계산하고 바닐라 이동 패킷으로 보낸다: 핑이 있어도 되돌아가지 않는다.
 *       서버는 상태, 부딪힌 적 밀어내기, 다른 플레이어에게 보일 모습 전달만 한다.</li>
 *   <li>주행 중 슈퍼아머(CC, 슬로우, 강제 이동 면역. 데미지는 받음). 평타, 스킬, 궁극기, 점령 시도, 웅크리기, 점프,
 *       아이템 변경 불가.</li>
 *   <li>다시 우클릭, 시간 끝, 죽음, 게임 시작과 끝, 캐릭터 변경, 접속 종료로 끝난다.</li>
 *   <li>르무엔 레이싱({@code race.Race})도 이 주행을 그대로 쓴다 ({@link #startRace}): 시간 제한이 없고, 우클릭으로 끝나지 않고,
 *       적을 밀어내지 않는다. 나머지는 모두 같다.</li>
 * </ul>
 */
public final class DriveSkill implements Skill {
	/**
	 * @param durationSeconds    주행 시간 (초)
	 * @param speedMultiplier    최고 속도 (이동속도 계수. 달리기가 포함된 값이라 달리기 배율을 곱하지 않는다)
	 * @param boostMultiplier    순간부스트 속도 (최고 속도 배율)
	 * @param boostSeconds       순간부스트가 원래 속도로 돌아오는 시간 (초)
	 * @param boostWindowSeconds 드리프트를 끝낸 뒤 순간부스트를 쓸 수 있는 시간 (초)
	 * @param bumpDistance       부딪힌 적이 밀려나는 거리 (블록)
	 * @param bumpRise           부딪힌 적이 떠오르는 속도 (틱당 블록)
	 * @param bumpInterval       같은 적을 다시 밀 수 있는 간격 (초)
	 */
	public record Stats(double durationSeconds, double speedMultiplier, double boostMultiplier, double boostSeconds,
			double boostWindowSeconds, double bumpDistance, double bumpRise, double bumpInterval) {
		/** 최고 속도 (틱당 블록). */
		public double maxSpeed() {
			return BASE_WALK_SPEED * speedMultiplier / Ticks.PER_SECOND;
		}
	}

	/** 소리: 주행 시작, 끝, 적과 부딪힘. */
	public record Effects(SoundLayers start, SoundLayers end, SoundLayers bump) {
	}

	/** 바닐라 걷기 속도 (초당 블록, 이동속도 계수 1.0). */
	private static final double BASE_WALK_SPEED = 4.317;
	private static final String ITEM_LOCK = "drive";
	/** 휠체어가 몸 판정보다 옆으로 튀어나온 만큼 (블록). */
	private static final double CHAIR_MARGIN = 0.35;
	/** 이보다 느리면 닿아도 밀지 않는다 (틱당 블록). */
	private static final double BUMP_MIN_SPEED = 0.05;

	private static final class Session {
		final ServerPlayer player;
		final DriveSkill skill;
		final int life;
		/** 레이싱 주행: 시간 제한, 우클릭으로 끝내기, 적 밀어내기가 없다. */
		final boolean race;
		final int endTick;
		final Map<UUID, Integer> bumped = new HashMap<>();
		Vec3 last;

		Session(ServerPlayer player, DriveSkill skill, int now, boolean race) {
			this.player = player;
			this.skill = skill;
			this.life = MotionGuard.life(player);
			this.race = race;
			this.endTick = now + Ticks.fromSecondsAtLeastOne(skill.stats.durationSeconds());
			this.last = player.position();
		}
	}

	private static final Map<UUID, Session> SESSIONS = new HashMap<>();

	/** 클라이언트가 물리를 계산할 때 쓰는 수치 (마지막으로 만든 것, 르무엔 하나). */
	private static Stats activeStats;

	private final Stats stats;
	private final Effects fx;

	public DriveSkill(Stats stats, Effects fx) {
		this.stats = stats;
		this.fx = fx;
		activeStats = stats;
	}

	public static Stats stats() {
		return activeStats;
	}

	public static void register() {
		ServerPlayNetworking.registerGlobalReceiver(DriveControlPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			Session session = SESSIONS.get(player.getUUID());
			if (session == null) {
				return;
			}
			if (payload.end()) {
				if (!session.race) {
					end(session, true);
				}
				return;
			}
			DriveView view = payload.view().checked();
			if (view != null) {
				DriveViewPayload relay = new DriveViewPayload(player.getId(), view);
				for (ServerPlayer viewer : PlayerLookup.tracking(player)) {
					if (viewer != player && ServerPlayNetworking.canSend(viewer, DriveViewPayload.TYPE)) {
						ServerPlayNetworking.send(viewer, relay);
					}
				}
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(DriveSkill::tick);
		DeathCleanup.EVENT.register(entity -> {
			if (entity instanceof ServerPlayer player) {
				stop(player);
			}
		});
		MatchEvents.STARTED.register(server -> stopAll());
		MatchEvents.ENDED.register((server, winner, forced) -> stopAll());
		ServerPlayerEvents.LEAVE.register(DriveSkill::stop);
		ServerPlayerEvents.JOIN.register(player -> {
			if (player.hasEffect(ModEffects.DRIVING)) { // 효과는 저장되므로, 주행 중에 서버가 꺼졌으면 지운다
				player.removeEffect(ModEffects.DRIVING);
				player.removeEffect(ModEffects.SUPER_ARMOR);
			}
			sendTuning(player);
		});
		ServerLifecycleEvents.SERVER_STARTING.register(server -> DriveTuning.loadOrDefault());
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> stopAll());
	}

	private static void sendTuning(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, DriveTuningPayload.TYPE)) {
			ServerPlayNetworking.send(player, new DriveTuningPayload(DriveTuning.current().values()));
		}
	}

	/** 다시 읽은 주행 수치를 모두에게 보낸다. 주행 중이어도 바로 바뀐다. */
	public static void broadcastTuning(MinecraftServer server) {
		server.getPlayerList().getPlayers().forEach(DriveSkill::sendTuning);
	}

	@Override
	public void describe(SkillDescription description) {
		description.text(stats.durationSeconds());
	}

	@Override
	public boolean endInSpawnZone(ServerPlayer player) {
		boolean active = isDriving(player);
		stop(player);
		return active;
	}

	@Override
	public boolean use(SkillContext context) {
		start(context.player());
		return true;
	}

	/** 주행을 시작한다 (CC 사망 테스트도 쓴다). */
	public void start(ServerPlayer player) {
		start(player, false);
	}

	/** 레이싱 주행을 시작한다: {@link #stop}을 부를 때까지 끝나지 않는다. */
	public void startRace(ServerPlayer player) {
		start(player, true);
	}

	/** 지금 주행 중인지. */
	public static boolean isDriving(ServerPlayer player) {
		return SESSIONS.containsKey(player.getUUID());
	}

	private void start(ServerPlayer player, boolean race) {
		stop(player);
		DashManager.stop(player);
		Session session = new Session(player, this, player.level().getServer().getTickCount(), race);
		SESSIONS.put(player.getUUID(), session);
		if (race) {
			ModEffects.applyUntilRemoved(player, ModEffects.SUPER_ARMOR);
		} else {
			ModEffects.apply(player, ModEffects.SUPER_ARMOR, stats.durationSeconds());
		}
		ModEffects.applyUntilRemoved(player, ModEffects.DRIVING);
		ItemLocks.set(player, ITEM_LOCK, true);
		player.setSprinting(false);
		fx.start().play(player.level(), player.position());
	}

	/** 주행 중이면 끝낸다 (죽음, 게임 끝, 캐릭터 변경 등). */
	public static void stop(ServerPlayer player) {
		Session session = SESSIONS.get(player.getUUID());
		if (session != null) {
			end(session, false);
		}
	}

	private static void stopAll() {
		for (Session session : List.copyOf(SESSIONS.values())) {
			end(session, false);
		}
	}

	private static void end(Session session, boolean sound) {
		ServerPlayer player = session.player;
		SESSIONS.remove(player.getUUID(), session);
		player.removeEffect(ModEffects.DRIVING);
		player.removeEffect(ModEffects.SUPER_ARMOR);
		ItemLocks.set(player, ITEM_LOCK, false);
		if (sound) {
			session.skill.fx.end().play(player.level(), player.position());
		}
	}

	private static void tick(MinecraftServer server) {
		if (SESSIONS.isEmpty()) {
			return;
		}
		int now = server.getTickCount();
		for (Session session : List.copyOf(SESSIONS.values())) {
			ServerPlayer player = session.player;
			if (player.isRemoved() || !MotionGuard.stillSameLife(player, session.life)
					|| !player.hasEffect(ModEffects.DRIVING)) {
				end(session, false);
			} else if (session.race) {
				continue; // 시간 제한이 없고, 몸싸움은 race.Race가 처리한다
			} else if (now >= session.endTick) {
				end(session, true);
			} else {
				bump(session, now);
				session.last = player.position();
			}
		}
	}

	/** 지난 틱에 지나온 길에 닿은 적을 르무엔에게서 적 쪽으로 밀어낸다. 데미지는 없다. */
	private static void bump(Session session, int now) {
		ServerPlayer player = session.player;
		Stats stats = session.skill.stats;
		Vec3 moved = player.position().subtract(session.last);
		if (moved.horizontalDistance() < BUMP_MIN_SPEED) {
			return;
		}
		AABB chair = player.getBoundingBox().inflate(CHAIR_MARGIN, 0.0, CHAIR_MARGIN);
		if (moved.lengthSqr() < 16.0) { // 순간이동한 틱에는 지나온 길을 보지 않는다
			chair = chair.minmax(chair.move(moved.scale(-1.0)));
		}
		int interval = Ticks.fromSecondsAtLeastOne(stats.bumpInterval());
		for (LivingEntity target : player.level().getEntitiesOfClass(LivingEntity.class, chair,
				e -> SkillTargets.isValidTarget(e, player))) {
			Integer last = session.bumped.get(target.getUUID());
			if (last != null && now - last < interval) {
				continue;
			}
			Vec3 away = target.position().subtract(player.position());
			if (away.horizontalDistance() < 1.0E-3) {
				away = moved;
			}
			if (ForcedMoves.push(target, away, stats.bumpDistance(), stats.bumpRise())) {
				session.bumped.put(target.getUUID(), now);
				session.skill.fx.bump().play(player.level(), target.position());
			}
		}
	}
}
