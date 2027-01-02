package com.touhoumod.skill.hoshino;

import com.touhoumod.effect.ItemLocks;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.effect.MotionGuard;
import com.touhoumod.effect.StatusDisplay;
import com.touhoumod.item.SkillItem;
import com.touhoumod.network.FxCancelPayload;
import com.touhoumod.network.LandingPreviewPayload;
import com.touhoumod.network.LeapMarkPayload;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.respawn.DeathCleanup;
import com.touhoumod.skill.DashManager;
import com.touhoumod.skill.LedgeAim;
import com.touhoumod.skill.Skill;
import com.touhoumod.skill.SkillCasts;
import com.touhoumod.skill.SkillContext;
import com.touhoumod.skill.SkillTargets;
import com.touhoumod.skill.SkillTasks;
import com.touhoumod.skill.fx.Cutscene;
import com.touhoumod.skill.fx.Cutscenes;
import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.skill.fx.UltimateFx;
import com.touhoumod.ultimate.UltimateGauge;
import com.touhoumod.util.Ticks;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 집중 돌파 (호시노 공격모드 궁극기): 조준 → 준비 → 도약 → 착륙. 두 번 눌러 쓴다.
 *
 * <ol>
 *   <li>조준 (첫 우클릭): 본인 화면에만 도착 지점이 보인다 ({@link LedgeAim}). 이동과 점프는 자유. 시간이 지나거나, 다른 칸으로
 *       바꾸거나, CC에 걸리거나(속박 제외), 죽으면 취소되고 게이지는 그대로.</li>
 *   <li>준비 (두 번째 우클릭): 게이지를 쓰고 위치와 시야가 고정된다. 이때부터 도착 지점이 모두에게 보인다.
 *       컷신을 붙이면 이때부터 착륙까지 재생된다 ({@link #cutscene}).</li>
 *   <li>도약: 포물선으로 날아간다. 서버가 매 틱 위치를 정하므로 블록에 걸리지 않는다.</li>
 *   <li>착륙: 범위 안의 적에게 한 번 데미지, 태세 변화를 쓴 것처럼 방어모드가 된다 (내부 쿨타임 포함).</li>
 * </ol>
 * 준비부터 착륙까지 {@link ModEffects#BREAKTHROUGH}: 무적, CC 면역, 다른 행동 불가.
 */
public final class BreakthroughSkill implements Skill {
	/**
	 * @param aimSeconds    조준할 수 있는 시간 (초)
	 * @param range         사거리 (블록, 눈에서)
	 * @param radius        착륙 데미지 반지름 (블록)
	 * @param height        착륙 데미지 높이 (바닥에서 위로, 블록)
	 * @param windupSeconds 준비 시간 (초)
	 * @param leapSeconds   도약 시간 (초)
	 * @param arc           두 지점을 잇는 직선보다 가장 높이 뜨는 높이 (블록)
	 */
	public record Stats(double aimSeconds, double range, double radius, double height, double windupSeconds,
			double leapSeconds, double arc) {
	}

	public record Effects(SoundLayers aim, SoundLayers windup, SoundLayers leap, SoundLayers land) {
	}

	private record Aim(SkillItem item, ServerLevel level, int endTick) {
	}

	private static final Map<UUID, Aim> AIMING = new HashMap<>();
	private static final Map<UUID, Leap> LEAPING = new HashMap<>();
	/** 준비와 도약 중 아이템 잠금 이유. */
	private static final String ITEM_LOCK = "breakthrough";
	private static final Vec3 UP = new Vec3(0.0, 1.0, 0.0);
	/** 아래층의 머리가 바닥에 닿는 것까지 맞지 않게 판정을 띄우는 높이. */
	private static final double FLOOR_GAP = 0.05;

	private final Stats stats;
	private final Effects fx;
	/** 준비부터 착륙까지 시전자 화면에서 재생할 연출 (없으면 null). */
	private Cutscene cutscene;

	public BreakthroughSkill(Stats stats, Effects fx) {
		this.stats = stats;
		this.fx = fx;
	}

	/** 준비부터 착륙까지 시전자 화면에서만 보이는 카메라 연출을 붙인다. 로컬 좌표의 원점은 도착 지점이다. */
	public BreakthroughSkill cutscene(Cutscene cutscene) {
		FxVisual.register(cutscene);
		this.cutscene = cutscene;
		return this;
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(BreakthroughSkill::tickAim);
		DeathCleanup.EVENT.register(entity -> {
			if (entity instanceof ServerPlayer player) {
				cancel(player);
			}
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
				!entity.hasEffect(ModEffects.BREAKTHROUGH) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY));
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			AIMING.clear();
			for (Leap leap : List.copyOf(LEAPING.values())) {
				leap.release();
			}
		});
	}

	@Override
	public boolean isFollowUpUse(ServerPlayer player) {
		return AIMING.containsKey(player.getUUID());
	}

	/** 조준만 끝낸다 (게이지는 아직 쓰지 않았다). 이미 시작한 도약은 그대로 착륙한다. */
	@Override
	public boolean endInSpawnZone(ServerPlayer player) {
		boolean active = isFollowUpUse(player);
		stopAiming(player);
		return active;
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		if (!isFollowUpUse(player)) {
			if (!(context.stack().getItem() instanceof SkillItem item) || StatusDisplay.hasCrowdControl(player)) {
				return false;
			}
			AIMING.put(player.getUUID(), new Aim(item, player.level(),
					player.level().getServer().getTickCount() + Ticks.fromSecondsAtLeastOne(stats.aimSeconds())));
			fx.aim().playOnlyTo(player);
			return true;
		}
		Vec3 landing = LedgeAim.aim(player, stats.range());
		if (landing == null || player.isPassenger()) {
			return false; // 지정할 수 없는 곳: 조준을 계속한다
		}
		stopAiming(player);
		UltimateGauge.consume(player);
		start(context, landing);
		return true;
	}

	private void start(SkillContext context, Vec3 landing) {
		Leap leap = new Leap(context, landing);
		LEAPING.put(context.player().getUUID(), leap);
		leap.begin();
		SkillTasks.add(leap);
	}

	/** CC 사망 테스트용: 조준을 시작한다. */
	public void startTestAim(ServerPlayer player) {
		SkillItem item = HoshinoModes.itemOf(player, StanceUltimateSkill.class);
		if (item != null) {
			AIMING.put(player.getUUID(), new Aim(item, player.level(), Integer.MAX_VALUE));
		}
	}

	/** CC 사망 테스트용: 지금 자리에서 앞 distance블록 지점으로 준비(leaping이면 도약 중간)를 시작한다. 호시노가 아니면 false. */
	public boolean startTest(ServerPlayer player, double distance, boolean leaping) {
		SkillItem item = HoshinoModes.itemOf(player, StanceUltimateSkill.class);
		if (item == null) {
			return false;
		}
		SkillContext context = new SkillContext(player, player.level(), new net.minecraft.world.item.ItemStack(item),
				item.character(), item.stats(), 1.0);
		start(context, player.position().add(Vec3.directionFromRotation(0.0f, player.getYRot()).scale(distance)));
		if (leaping) {
			LEAPING.get(player.getUUID()).skipToLeap();
		}
		return true;
	}

	// ===================== 조준 =====================

	private static void tickAim(MinecraftServer server) {
		for (Map.Entry<UUID, Aim> entry : List.copyOf(AIMING.entrySet())) {
			Aim aim = entry.getValue();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null) {
				AIMING.remove(entry.getKey());
				continue;
			}
			if (!player.isAlive() || player.level() != aim.level || player.getMainHandItem().getItem() != aim.item
					|| server.getTickCount() >= aim.endTick || StatusDisplay.hasCrowdControl(player)) {
				stopAiming(player); // 게이지는 아직 쓰지 않았으므로 그대로
				continue;
			}
			if (aim.item.skill() instanceof StanceUltimateSkill skill) {
				BreakthroughSkill self = skill.attack();
				Vec3 landing = LedgeAim.aim(player, self.stats.range());
				preview(player, landing == null ? LandingPreviewPayload.hide()
						: new LandingPreviewPayload(landing, self.stats.radius()));
			}
		}
	}

	private static void stopAiming(ServerPlayer player) {
		if (AIMING.remove(player.getUUID()) != null) {
			preview(player, LandingPreviewPayload.hide());
		}
	}

	private static void preview(ServerPlayer player, LandingPreviewPayload payload) {
		if (ServerPlayNetworking.canSend(player, payload.type())) {
			ServerPlayNetworking.send(player, payload);
		}
	}

	/** 조준, 준비, 도약을 모두 끝낸다 (죽음, 캐릭터 변경, 나감). 착륙하지 않는다. */
	public static void cancel(ServerPlayer player) {
		stopAiming(player);
		Leap leap = LEAPING.get(player.getUUID());
		if (leap != null) {
			leap.abort();
		}
	}

	// ===================== 준비, 도약, 착륙 =====================

	private final class Leap implements SkillTasks.Task {
		private final SkillContext context;
		private final ServerPlayer player;
		private final ServerLevel level;
		private final int life;
		private final int castId = ModNetworking.nextCastId();
		private final Vec3 landing;
		private final int windupTicks = Ticks.fromSecondsAtLeastOne(stats.windupSeconds());
		private final int leapTicks = Ticks.fromSecondsAtLeastOne(stats.leapSeconds());
		private int age;
		/** 도약을 시작한 자리 (아직 준비 중이면 null). */
		private Vec3 from;
		private boolean done;

		Leap(SkillContext context, Vec3 landing) {
			this.context = context;
			this.player = context.player();
			this.level = context.level();
			this.life = MotionGuard.life(player);
			this.landing = landing;
		}

		void begin() {
			DashManager.stop(player);
			// 고정됨을 먼저 건다: CC 면역이 걸린 뒤에는 스스로 거는 고정됨도 막힌다
			ModEffects.apply(player, ModEffects.ROOTED, stats.windupSeconds() + 0.5);
			ModEffects.applyUntilRemoved(player, ModEffects.BREAKTHROUGH);
			ItemLocks.set(player, ITEM_LOCK, true);
			UltimateFx.run(() -> {
				ModNetworking.sendAround(level, landing, new LeapMarkPayload(castId, player.getId(), landing,
						(float) stats.radius(), windupTicks + leapTicks));
				fx.windup().play(level, player.position());
			});
			Vec3 toward = landing.subtract(player.position());
			Cutscenes.play(context, cutscene, castId, windupTicks + leapTicks,
					toward.lengthSqr() < 1.0E-6 ? player.getLookAngle() : toward.normalize(), landing);
		}

		void skipToLeap() {
			age = windupTicks;
			takeOff();
			move(leapTicks / 2);
		}

		@Override
		public boolean tick(MinecraftServer server) {
			if (done) {
				return true;
			}
			// 죽었거나 그 사이 부활했으면 아무 데도 옮기지 않고 버린다 (공통 검사)
			if (player.isRemoved() || !MotionGuard.stillSameLife(player, life) || player.level() != level
					|| !player.hasEffect(ModEffects.BREAKTHROUGH)) {
				abort();
				return true;
			}
			age++;
			if (age < windupTicks) {
				return false;
			}
			if (from == null) {
				if (!LedgeAim.canStand(player, landing)) {
					abort(); // 준비하는 사이 도착 지점이 막혔다: 끼이지 않게 뛰지 않는다
					return true;
				}
				takeOff();
				return false;
			}
			int flown = age - windupTicks;
			if (flown < leapTicks) {
				move(flown);
				return false;
			}
			land();
			return true;
		}

		private void takeOff() {
			player.removeEffect(ModEffects.ROOTED);
			player.setNoGravity(true);
			from = player.position();
			fx.leap().play(level, from);
			place(from, at(1).subtract(from));
		}

		private void move(int flown) {
			place(at(flown), at(flown + 1).subtract(at(flown)));
		}

		/** 도약한 지 t틱 뒤의 위치 (직선 + 포물선 높이). */
		private Vec3 at(int t) {
			double k = Math.min(1.0, (double) t / leapTicks);
			return from.lerp(landing, k).add(0.0, stats.arc() * 4.0 * k * (1.0 - k), 0.0);
		}

		/** 위치는 서버가 정하고 시선은 그대로 둔다. velocity는 다음 틱에 갈 만큼 (화면이 부드럽게 이어지게). */
		private void place(Vec3 position, Vec3 velocity) {
			player.connection.teleport(new PositionMoveRotation(position, velocity, 0.0f, 0.0f), Relative.ROTATION);
			player.resetFallDistance();
			player.needsSync = true;
		}

		private void land() {
			place(landing, Vec3.ZERO);
			release();
			fx.land().play(level, landing);
			// 큰 폭발은 클라이언트가 그린다 (LeapMarkEffect). 여기서는 땅에 깔리는 먼지만
			UltimateFx.particles(level, ParticleTypes.CLOUD, true, landing.x, landing.y + 0.1, landing.z, 16,
					stats.radius() * 0.45, 0.05, stats.radius() * 0.45, 0.05);
			float damage = context.skillDamage();
			for (LivingEntity target : SkillTargets.inCylinder(level, player, landing.add(0.0, FLOOR_GAP, 0.0), UP,
					stats.radius(), stats.height() - FLOOR_GAP)) {
				SkillTargets.hurt(context, target, damage);
			}
			// 태세 변화를 쓴 것과 같게: 방어모드, 스킬 1 들기, 내부 쿨타임
			if (MotionGuard.stillSameLife(player, life)
					&& HoshinoModes.itemOf(player, StanceChangeSkill.class) instanceof SkillItem item
					&& item.skill() instanceof StanceChangeSkill change) {
				change.change(player, HoshinoModes.Mode.DEFENSE);
				SkillCasts.startCooldown(player, item);
			}
		}

		private void abort() {
			if (!done) {
				release();
				UltimateFx.run(() -> ModNetworking.sendAround(level, landing, new FxCancelPayload(castId)));
			}
		}

		/** 무적과 고정을 풀고 중력을 되돌린다. */
		void release() {
			done = true;
			LEAPING.remove(player.getUUID(), this);
			player.removeEffect(ModEffects.ROOTED);
			player.removeEffect(ModEffects.BREAKTHROUGH);
			ItemLocks.set(player, ITEM_LOCK, false);
			player.setNoGravity(false);
		}

		@Override
		public void cancel() {
			release();
		}
	}
}
