package com.touhoumod.skill;

import com.touhoumod.effect.ModEffects;
import com.touhoumod.ffa.FfaZones;
import com.touhoumod.match.MatchModes;
import com.touhoumod.effect.MotionGuard;
import com.touhoumod.effect.StatusDisplay;
import com.touhoumod.respawn.DeathCleanup;
import com.touhoumod.respawn.SpawnZones;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.skill.fx.UltimateFx;
import com.touhoumod.util.SafeSpots;
import com.touhoumod.util.Ticks;
import com.touhoumod.zone.CaptureZone;
import com.touhoumod.zone.ZoneAim;
import com.touhoumod.zone.Zones;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 거점으로 순간이동 (일반 스킬, 모미지 "천리안").
 *
 * <ul>
 *   <li>바라보는 방향에 가장 가까운 거점({@link ZoneAim})을 고른다 (개인전이면 개인전 거점). 벽 너머여도 되고 거리 제한은 없다.
 *       고를 거점이 없거나 그 기둥 옆에 안전한 위치가 없으면 아무 일도 없다 (내부 쿨타임도 없음).
 *       스킬을 손에 들고 있으면 고른 거점이 화면에서 강조된다 (클라이언트 {@code ZoneWaypointHud}).</li>
 *   <li>시전 (castSeconds, 0이면 시전 없이 바로 이동): 이동, 점프, 평타, 다른 스킬 불가, 시야는 자유 (유지형 스킬과 같은 제한, ACTION_LOCK).
 *       시작하는 순간 도착할 기둥 옆에 늑대 발자국과 울음소리 (모든 플레이어에게 보이고 들림).</li>
 *   <li>시전이 끝나면 기둥에서 수평 {@code radius}블록 안의 안전한 위치(발밑에 블록이 있고 머리 위 2칸이 빈 곳)로 이동.
 *       출발, 도착 위치에 흰 바람이 흩어진다.</li>
 *   <li>시전 중 CC(행동 불가, 기절 등)나 속박에 걸리거나, 죽거나 나가면 취소되고 내부 쿨타임은 돌지 않는다.</li>
 *   <li>강제 이동 규칙({@link MotionGuard}): 시작할 때 생명 번호를 기억하고, 옮기기 직전 같은 생명인지 확인한다.
 *       죽으면 {@link DeathCleanup#EVENT}에서 시전을 바로 버린다.</li>
 * </ul>
 */
public final class ZoneWarpSkill implements Skill {
	/**
	 * 이펙트 설정.
	 *
	 * @param paw          늑대 발자국 파티클
	 * @param pawPrints    도착 위치까지 이어지는 발자국 수 (시전 동안 하나씩 나타남)
	 * @param pawStep      발자국 사이 거리 (블록)
	 * @param pawRedraw    발자국을 다시 그리는 간격 (틱, 파티클이 사라지지 않게)
	 * @param castSound    시전 시작 순간 도착 위치에서 나는 늑대 울음소리 (모든 플레이어에게)
	 * @param wind         출발, 도착 위치에 흩어지는 바람 파티클 (density = 개수)
	 * @param windSpread   바람이 퍼지는 범위 (블록)
	 * @param windSpeed    바람 파티클이 흩어지는 속도
	 * @param departure    출발 위치 소리
	 * @param arrival      도착 위치 소리
	 */
	public record Effects(ParticleOptions paw, int pawPrints, double pawStep, int pawRedraw, SoundLayers castSound,
			List<ParticleFx> wind, double windSpread, double windSpeed, SoundLayers departure, SoundLayers arrival) {
	}

	/** 안전한 위치를 찾는 위아래 칸 수 (거점 바닥 높이 기준). */
	private static final int SEARCH_HEIGHT = 2;
	/** 시전 중 행동 제한을 거는 시간의 여유 (초). 시전이 끝나면 바로 지우고, 나가도 남지 않게 시간 제한을 둔다. */
	private static final double LOCK_MARGIN_SECONDS = 0.5;

	/** 진행 중인 시전 (플레이어마다 하나). */
	private static final Map<UUID, Cast> CASTS = new HashMap<>();
	/** 시전이 취소로 끝난 플레이어 (내부 쿨타임을 돌리지 않음, {@link #takeCancelled}). */
	private static final Set<UUID> CANCELLED = new HashSet<>();

	private final double castSeconds;
	private final double radius;
	private final Effects fx;

	/**
	 * @param castSeconds 시전 시간 (초)
	 * @param radius      도착 위치: 기둥 중심축에서의 최대 수평 거리 (블록)
	 */
	public ZoneWarpSkill(double castSeconds, double radius, Effects fx) {
		this.castSeconds = castSeconds;
		this.radius = radius;
		this.fx = fx;
	}

	public static void register() {
		// 죽으면 시전을 바로 버린다 (부활 텔레포트 전에): 부활한 뒤 거점으로 끌려가지 않게
		DeathCleanup.EVENT.register(entity -> {
			if (entity instanceof ServerPlayer player) {
				cancel(player);
			}
		});
	}

	/** 진행 중인 시전을 취소한다 (내부 쿨타임 없음). 시전 중이 아니면 아무 일도 없다. */
	public static void cancel(ServerPlayer player) {
		Cast cast = CASTS.remove(player.getUUID());
		if (cast != null) {
			CANCELLED.add(player.getUUID());
			player.removeEffect(ModEffects.ACTION_LOCK);
		}
	}

	/** 시전 시간이 있으면 "N초 뒤", 없으면 "바로" 이동한다는 문구. */
	@Override
	public void describe(SkillDescription description) {
		if (castSeconds > 0.0) {
			description.variant(".cast", castSeconds);
		} else {
			description.text();
		}
	}

	@Override
	public boolean usableInSpawnZone() {
		return true;
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		ServerLevel level = context.level();
		BlockPos zone = ZoneAim.pick(player.getEyePosition(), player.getViewVector(1.0f), targets(level), c -> c);
		return zone != null && startCast(player, level, zone);
	}

	/** 테스트용 ({@code /touhou cctest senrigan}): 가장 가까운 거점으로 시전을 시작한다. 거점이 없으면 false. */
	public boolean startTestCast(ServerPlayer player) {
		ServerLevel level = player.level();
		BlockPos nearest = targets(level).stream()
				.min(Comparator.comparingDouble(c -> c.distToCenterSqr(player.position()))).orElse(null);
		return nearest != null && startCast(player, level, nearest);
	}

	/** 순간이동할 수 있는 거점의 바닥 가운데 블록: 개인전이면 개인전 거점, 아니면 팀전 점령지. */
	private static List<BlockPos> targets(ServerLevel level) {
		if (MatchModes.isFfa()) {
			return FfaZones.centers(level);
		}
		return Zones.in(level).stream().map(CaptureZone::center).toList();
	}

	private boolean startCast(ServerPlayer player, ServerLevel level, BlockPos zone) {
		if (CASTS.containsKey(player.getUUID()) || StatusDisplay.hasCrowdControl(player)
				|| player.hasEffect(ModEffects.BOUND)) {
			return false; // 이미 시전 중이거나, 시작하자마자 취소될 상태 (고정됨 등 CC, 속박)
		}
		Vec3 destination = findDestination(level, player, zone);
		if (destination == null) {
			return false;
		}
		CANCELLED.remove(player.getUUID()); // 지난 시전의 취소 표시가 남아 있으면 지운다
		DashManager.stop(player);
		player.setDeltaMovement(0.0, Math.min(0.0, player.getDeltaMovement().y), 0.0);
		player.needsSync = true;

		Cast cast = new Cast(player, level, zone, destination);
		if (cast.castTicks <= 0) {
			// 시전 시간 없음: 도착 위치에 울음소리와 발자국(전부)을 남기고 바로 이동
			UltimateFx.run(() -> {
				fx.castSound().play(level, destination);
				cast.drawPaws(0);
			});
			return cast.warp(player);
		}
		ModEffects.apply(player, ModEffects.ACTION_LOCK, castSeconds + LOCK_MARGIN_SECONDS);
		CASTS.put(player.getUUID(), cast);
		// 상대도 모미지가 온다는 것을 알 수 있게: 모든 플레이어에게 (궁극기와 같은 전달 방식)
		UltimateFx.run(() -> {
			fx.castSound().play(level, destination);
			cast.drawPaws(0);
		});
		SkillTasks.add(cast);
		return true;
	}

	@Override
	public boolean busy(ServerPlayer player) {
		return CASTS.containsKey(player.getUUID());
	}

	@Override
	public boolean cooldownAfterAction() {
		return true; // 순간이동한 순간부터 내부 쿨타임 (취소되면 없음)
	}

	@Override
	public boolean takeCancelled(ServerPlayer player) {
		return CANCELLED.remove(player.getUUID());
	}

	/**
	 * 기둥에서 수평 radius 안의 안전한 위치 (발밑에 블록이 있고 발, 머리 칸이 빔, 상대 팀 부활 지역 밖).
	 * 시전자가 있는 쪽 기둥 옆을 먼저 고른다. 없으면 null.
	 */
	private Vec3 findDestination(ServerLevel level, ServerPlayer player, BlockPos zone) {
		Vec3 axis = pillarBase(zone);
		Vec3 toCaster = new Vec3(player.getX() - axis.x, 0.0, player.getZ() - axis.z);
		toCaster = toCaster.lengthSqr() < 1.0e-6 ? new Vec3(1.0, 0.0, 0.0) : toCaster.normalize();
		Vec3 preferred = axis.add(toCaster.scale(Math.min(1.5, radius)));
		BlockPos floor = zone.above();
		int reach = (int) Math.floor(radius);

		List<Vec3> candidates = new ArrayList<>();
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				if (dx == 0 && dz == 0) {
					continue; // 기둥 자리
				}
				if (Math.hypot(dx, dz) > radius + 1.0e-6) {
					continue;
				}
				for (int dy = -SEARCH_HEIGHT; dy <= SEARCH_HEIGHT; dy++) {
					BlockPos feet = floor.offset(dx, dy, dz);
					if (SafeSpots.isSafe(level, feet)) {
						candidates.add(new Vec3(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5));
					}
				}
			}
		}
		candidates.sort(Comparator.<Vec3>comparingDouble(pos -> horizontalSqr(pos, preferred))
				.thenComparingDouble(pos -> Math.abs(pos.y - floor.getY())));
		for (Vec3 pos : candidates) {
			AABB box = player.getDimensions(Pose.STANDING).makeBoundingBox(pos);
			if (level.noCollision(player, box) && !SpawnZones.blocks(player, box)) {
				return pos;
			}
		}
		return null;
	}

	/** 거점 기둥 축의 바닥 (바닥 가운데 블록 위). */
	private static Vec3 pillarBase(BlockPos center) {
		return new Vec3(center.getX() + 0.5, center.getY() + 1.0, center.getZ() + 0.5);
	}

	private static double horizontalSqr(Vec3 a, Vec3 b) {
		double dx = a.x - b.x;
		double dz = a.z - b.z;
		return dx * dx + dz * dz;
	}

	/** 흰 바람이 흩어지는 이펙트와 소리. */
	private void wind(ServerLevel level, Vec3 feet, double height, SoundLayers sound) {
		for (ParticleFx particle : fx.wind()) {
			if (!particle.isNone()) {
				level.sendParticles(particle.particle(), feet.x, feet.y + height * 0.5, feet.z,
						(int) Math.round(particle.density()), fx.windSpread(), height * 0.4, fx.windSpread(),
						fx.windSpeed());
			}
		}
		sound.play(level, feet);
	}

	/** 시전 하나: 시전 시간이 지나면 순간이동. */
	private final class Cast implements SkillTasks.Task {
		private final UUID ownerId;
		/** 시작할 때의 생명 번호 ({@link MotionGuard#life}). 그 사이 죽었다 부활했으면 옮기지 않는다. */
		private final int ownerLife;
		private final ServerLevel level;
		/** 거점 바닥 가운데 블록. */
		private final BlockPos zone;
		/** 시전 시간 (틱). 0이면 시전 없이 바로 이동. */
		private final int castTicks = castSeconds <= 0.0 ? 0 : Ticks.fromSecondsAtLeastOne(castSeconds);
		private Vec3 destination;
		private int age;

		Cast(ServerPlayer player, ServerLevel level, BlockPos zone, Vec3 destination) {
			this.ownerId = player.getUUID();
			this.ownerLife = MotionGuard.life(player);
			this.level = level;
			this.zone = zone;
			this.destination = destination;
		}

		@Override
		public boolean tick(MinecraftServer server) {
			if (CASTS.get(ownerId) != this) {
				return true; // 이미 취소됨 (죽음 등)
			}
			ServerPlayer player = server.getPlayerList().getPlayer(ownerId);
			if (player == null) {
				CASTS.remove(ownerId);
				CANCELLED.add(ownerId);
				return true;
			}
			if (player.level() != level || !MotionGuard.stillSameLife(player, ownerLife)
					|| StatusDisplay.hasCrowdControl(player) || player.hasEffect(ModEffects.BOUND)) {
				ZoneWarpSkill.cancel(player); // 차원 이동, 죽음, CC, 속박: 취소 (내부 쿨타임 없음)
				return true;
			}
			age++;
			if (age < castTicks) {
				if (age % fx.pawRedraw() == 0) {
					UltimateFx.run(() -> drawPaws(age));
				}
				return false;
			}
			warp(player);
			return true;
		}

		@Override
		public void cancel() {
			CASTS.remove(ownerId, this);
		}

		/**
		 * 시전 끝 (시전 시간이 없으면 바로): 도착 위치가 아직 안전한지 다시 보고 옮긴다. 안전한 위치가 없어졌으면 취소.
		 *
		 * @return 옮겼으면 true
		 */
		private boolean warp(ServerPlayer player) {
			AABB box = player.getDimensions(Pose.STANDING).makeBoundingBox(destination);
			if (!SafeSpots.isSafe(level, BlockPos.containing(destination)) || !level.noCollision(player, box)
					|| SpawnZones.blocks(player, box)) {
				destination = findDestination(level, player, zone);
			}
			if (destination == null || !MotionGuard.stillSameLife(player, ownerLife)) {
				ZoneWarpSkill.cancel(player);
				return false;
			}
			if (CASTS.remove(ownerId) != null) {
				player.removeEffect(ModEffects.ACTION_LOCK); // 시전 중 행동 제한 해제 (시전 시간이 없으면 걸지 않았음)
			}
			double height = player.getBbHeight();
			wind(level, player.position(), height, fx.departure());
			SafeSpots.moveTo(player, level, destination);
			wind(level, destination, height, fx.arrival());
			return true;
		}

		/**
		 * 기둥 쪽에서 도착 위치로 걸어오는 늑대 발자국. 시전 동안 하나씩 늘어나고, 마지막 발자국이 도착 위치다.
		 * 발자국 하나 = 큰 발바닥 + 앞쪽 발가락 4개.
		 */
		void drawPaws(int atAge) {
			Vec3 axis = pillarBase(zone);
			Vec3 dir = new Vec3(destination.x - axis.x, 0.0, destination.z - axis.z);
			dir = dir.lengthSqr() < 1.0e-6 ? new Vec3(1.0, 0.0, 0.0) : dir.normalize();
			Vec3 side = new Vec3(-dir.z, 0.0, dir.x);
			int shown = castTicks <= 0 ? fx.pawPrints() // 시전 없음: 한 번에 모두
					: Math.min(fx.pawPrints(), 1 + atAge * fx.pawPrints() / castTicks);
			for (int i = 0; i < shown; i++) {
				int fromEnd = fx.pawPrints() - 1 - i; // 0 = 도착 위치
				double lateral = (i % 2 == 0 ? 1.0 : -1.0) * 0.14;
				Vec3 at = destination.subtract(dir.scale(fromEnd * fx.pawStep())).add(side.scale(lateral))
						.add(0.0, 0.05, 0.0);
				drawPaw(at, dir, side);
			}
		}

		private void drawPaw(Vec3 at, Vec3 dir, Vec3 side) {
			double[][] pad = {{0.0, 0.0}, {0.05, -0.03}, {-0.05, -0.03}, {0.0, -0.07}, {0.04, 0.03}, {-0.04, 0.03}};
			double[][] toes = {{0.17, -0.11}, {0.22, -0.04}, {0.22, 0.04}, {0.17, 0.11}};
			for (double[] p : pad) {
				dot(at.add(dir.scale(p[0])).add(side.scale(p[1])));
			}
			for (double[] t : toes) {
				dot(at.add(dir.scale(t[0])).add(side.scale(t[1])));
			}
		}

		private void dot(Vec3 pos) {
			UltimateFx.particles(level, fx.paw(), true, pos.x, pos.y, pos.z, 1, 0.0, 0.0, 0.0, 0.0);
		}
	}
}
