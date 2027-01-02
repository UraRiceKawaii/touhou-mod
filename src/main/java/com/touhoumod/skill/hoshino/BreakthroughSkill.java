package com.touhoumod.skill.hoshino;

import com.touhoumod.effect.HiddenBodies;
import com.touhoumod.effect.ItemLocks;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.effect.MotionGuard;
import com.touhoumod.effect.StatusDisplay;
import com.touhoumod.item.SkillItem;
import com.touhoumod.match.MatchEvents;
import com.touhoumod.network.BreakthroughInputPayload;
import com.touhoumod.network.BreakthroughMovePayload;
import com.touhoumod.network.BreakthroughPayload.Phase;
import com.touhoumod.network.BreakthroughPayload;
import com.touhoumod.network.FxCancelPayload;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.respawn.DeathCleanup;
import com.touhoumod.skill.DashManager;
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
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 집중 돌파 (호시노 공격모드 궁극기): 준비 → 하늘로 사라져 착륙 지점을 움직임 → 고정 → 착륙.
 *
 * <ol>
 *   <li>준비: 누르면 바로 게이지를 쓰고 위치와 시야가 고정된다. 바닥에 서 있을 때만 쓸 수 있다.</li>
 *   <li>사라짐: 몸이 모두에게 보이지 않고({@link HiddenBodies}) 바닥에 착륙 표시만 남는다. 호시노의 이동 키로 표시가 지형을 따라
 *       움직인다 ({@link BreakthroughPath}). 실제 몸은 뛰어오른 자리에 그대로 있다.</li>
 *   <li>고정: 시간이 다 되거나 우클릭하면 표시가 멈추고, 잠시 뒤 그 자리에 떨어진다.</li>
 *   <li>착륙: 같은 층의 적에게 한 번 데미지, 태세 변화를 쓴 것처럼 방어모드가 된다 (내부 쿨타임 포함).</li>
 * </ol>
 * 준비부터 착륙까지 {@link ModEffects#BREAKTHROUGH}(무적, CC 면역, 다른 행동 불가)와 {@link ModEffects#UNTARGETABLE}.
 * 도중에 끝나면(게임 끝, 나감, 죽음, 캐릭터 변경) 착륙하지 않고 몸이 있던 자리에서 모두 풀린다.
 */
public final class BreakthroughSkill implements Skill {
	/**
	 * @param radius          착륙 데미지 반지름 (블록)
	 * @param above           데미지 높이: 착륙한 바닥에서 위로 (블록)
	 * @param below           데미지 높이: 착륙한 바닥에서 아래로 (블록)
	 * @param windupSeconds   준비 시간 (초)
	 * @param airSeconds      표시를 움직일 수 있는 시간 (초)
	 * @param speedMultiplier 표시의 이동 속도 계수 (달리기 포함, 더 곱하지 않는다)
	 * @param fixedSeconds    고정된 뒤 착륙까지 (초)
	 */
	public record Stats(double radius, double above, double below, double windupSeconds, double airSeconds,
			double speedMultiplier, double fixedSeconds) {
		/** 표시가 한 틱에 가는 거리 (블록). 클라이언트의 미리 보기도 쓴다. */
		public double distancePerTick() {
			return speedMultiplier * WALK_SPEED / Ticks.PER_SECOND;
		}
	}

	public record Effects(SoundLayers windup, SoundLayers leap, SoundLayers fixed, SoundLayers land) {
	}

	/** CC 사망 테스트에서 죽일 단계. */
	public enum TestStage {
		WINDUP, AIR, FIXED
	}

	private static final Map<UUID, Dive> DIVING = new HashMap<>();
	/** 준비부터 착륙까지 아이템 잠금 이유. */
	private static final String ITEM_LOCK = "breakthrough";
	private static final Vec3 UP = new Vec3(0.0, 1.0, 0.0);
	/** 이동 속도 계수 1.0의 걷는 속도 (블록/초). */
	private static final double WALK_SPEED = 4.32;
	/** 천장이 없을 때 떨어지기 시작하는 높이 (블록). */
	private static final double SKY = 18.0;
	/** 입력이 늦게 도착해도 기다려 주는 시간, 앞당겨 도착해도 받아 주는 개수 (틱). */
	private static final int INPUT_GRACE = 6;
	/** 몸을 착륙 지점으로 미리 옮기는 시간 (틱). 몸이 다시 보일 때 다른 사람 화면에서 미끄러져 오지 않게. */
	private static final int ARRIVE_EARLY = 4;

	private final Stats stats;
	private final Effects fx;
	private Cutscene windupScene;
	private Cutscene diveScene;

	public BreakthroughSkill(Stats stats, Effects fx) {
		this.stats = stats;
		this.fx = fx;
	}

	/** 시전자 화면에서만 보이는 카메라 연출: 준비하는 동안(원점은 시전자)과 떨어지는 동안(원점은 착륙 지점). */
	public BreakthroughSkill cutscenes(Cutscene windup, Cutscene dive) {
		FxVisual.register(windup);
		FxVisual.register(dive);
		this.windupScene = windup;
		this.diveScene = dive;
		return this;
	}

	public Stats stats() {
		return stats;
	}

	public static void register() {
		DeathCleanup.EVENT.register(entity -> {
			if (entity instanceof ServerPlayer player) {
				cancel(player);
			}
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
				!entity.hasEffect(ModEffects.BREAKTHROUGH) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY));
		ServerPlayNetworking.registerGlobalReceiver(BreakthroughInputPayload.TYPE, (payload, context) -> {
			Dive dive = DIVING.get(context.player().getUUID());
			if (dive != null) {
				UltimateFx.run(() -> dive.input(payload));
			}
		});
		MatchEvents.ENDED.register((server, winner, forced) -> List.copyOf(DIVING.values()).forEach(Dive::abort));
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> List.copyOf(DIVING.values()).forEach(Dive::release));
		// 떠 있는 동안 서버가 강제로 꺼져 그대로 저장됐을 때
		ServerPlayerEvents.JOIN.register(player -> {
			if (player.hasEffect(ModEffects.HIDDEN_BODY)) {
				player.setNoGravity(false);
				HiddenBodies.show(player);
			}
			player.removeEffect(ModEffects.BREAKTHROUGH);
			player.removeEffect(ModEffects.UNTARGETABLE);
		});
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		if (StatusDisplay.hasCrowdControl(player) || player.isPassenger()) {
			return false;
		}
		if (!player.onGround()) {
			player.sendOverlayMessage(Component.translatable("message.touhoumod.breakthrough.ground_only"));
			return false;
		}
		UltimateGauge.consume(player);
		start(context);
		return true;
	}

	private Dive start(SkillContext context) {
		cancel(context.player());
		Dive dive = new Dive(context);
		DIVING.put(context.player().getUUID(), dive);
		dive.begin();
		SkillTasks.add(dive);
		return dive;
	}

	/** CC 사망 테스트용: 게이지 없이 시작해 stage 단계까지 넘긴다. */
	public void startTest(ServerPlayer player, TestStage stage) {
		SkillItem item = HoshinoModes.itemOf(player, StanceUltimateSkill.class);
		if (item == null) {
			return;
		}
		UltimateFx.run(() -> {
			Dive dive = start(new SkillContext(player, player.level(), new ItemStack(item), item.character(), item.stats(), 1.0));
			if (stage != TestStage.WINDUP) {
				dive.takeOff();
			}
			if (stage == TestStage.FIXED) {
				dive.fix();
			}
		});
	}

	/** 도중에 끝낸다 (죽음, 캐릭터 변경, 나감). 착륙하지 않는다. */
	public static void cancel(ServerPlayer player) {
		Dive dive = DIVING.get(player.getUUID());
		if (dive != null) {
			dive.abort();
		}
	}

	private final class Dive implements SkillTasks.Task {
		private final SkillContext context;
		private final ServerPlayer player;
		private final ServerLevel level;
		private final int life;
		private final int castId = ModNetworking.nextCastId();
		/** 뛰어오른 자리. 떠 있는 동안 실제 몸은 여기에 있다. */
		private final Vec3 origin;
		private final float facing;
		private final int windupTicks = Ticks.fromSecondsAtLeastOne(stats.windupSeconds());
		private final int airTicks = Ticks.fromSecondsAtLeastOne(stats.airSeconds());
		private final int fixedTicks = Ticks.fromSecondsAtLeastOne(stats.fixedSeconds());

		private Phase phase = Phase.WINDUP;
		/** 이 단계가 시작된 뒤 (틱). */
		private int age;
		private Vec3 mark;
		private float viewYaw;
		/** 마지막으로 받은 입력 번호, 실제로 움직인 횟수. */
		private int sequence;
		private int moves;
		private boolean arrived;
		private boolean done;

		Dive(SkillContext context) {
			this.context = context;
			this.player = context.player();
			this.level = context.level();
			this.life = MotionGuard.life(player);
			this.origin = player.position();
			this.facing = player.getYRot();
			this.mark = origin;
			this.viewYaw = facing;
		}

		void begin() {
			DashManager.stop(player);
			// 고정됨을 먼저 건다: CC 면역이 걸린 뒤에는 스스로 거는 고정됨도 막힌다
			ModEffects.apply(player, ModEffects.ROOTED, stats.windupSeconds() + 0.5);
			ModEffects.applyUntilRemoved(player, ModEffects.BREAKTHROUGH);
			ModEffects.applyUntilRemoved(player, ModEffects.UNTARGETABLE);
			ItemLocks.set(player, ITEM_LOCK, true);
			UltimateFx.run(() -> {
				announce(windupTicks);
				fx.windup().play(level, origin);
			});
			Cutscenes.play(context, windupScene, castId, windupTicks, Vec3.directionFromRotation(0.0f, facing), origin);
		}

		@Override
		public boolean tick(MinecraftServer server) {
			if (done) {
				return true;
			}
			// 죽었거나 그 사이 부활했으면 아무 데도 옮기지 않고 버린다 (공통 검사)
			if (!valid()) {
				abort();
				return true;
			}
			age++;
			switch (phase) {
				case WINDUP -> {
					if (age >= windupTicks) {
						takeOff();
					}
				}
				case AIR -> {
					stay();
					ModNetworking.sendAround(level, mark, new BreakthroughMovePayload(castId, sequence, mark));
					if (sequence >= airTicks || age >= airTicks + INPUT_GRACE) {
						fix();
					}
				}
				case FIXED -> {
					if (age >= fixedTicks) {
						land();
						return true;
					}
					if (age >= fixedTicks - ARRIVE_EARLY) {
						arrive();
					} else {
						stay();
					}
				}
				case LAND -> {
				}
			}
			return done;
		}

		private boolean valid() {
			return !player.isRemoved() && MotionGuard.stillSameLife(player, life) && player.level() == level
					&& player.hasEffect(ModEffects.BREAKTHROUGH);
		}

		/** 지금 단계를 모두에게 알린다. */
		private void announce(int ticks) {
			ModNetworking.sendAround(level, mark, new BreakthroughPayload(castId, player.getId(), phase, mark,
					(float) stats.radius(), ticks, (float) BreakthroughPath.headroom(level, mark, SKY), facing));
		}

		private void takeOff() {
			phase = Phase.AIR;
			age = 0;
			player.removeEffect(ModEffects.ROOTED);
			player.setNoGravity(true);
			player.setDeltaMovement(Vec3.ZERO);
			HiddenBodies.hide(player);
			announce(airTicks);
			fx.leap().play(level, origin);
			dust(origin);
		}

		/** 시전자의 입력 하나: 표시를 한 틱 움직인다. */
		void input(BreakthroughInputPayload input) {
			if (phase != Phase.AIR || input.castId() != castId || input.sequence() <= sequence
					|| input.sequence() > airTicks || !Float.isFinite(input.yaw()) || !valid()) {
				return;
			}
			sequence = input.sequence();
			viewYaw = input.yaw();
			if (moves < age + INPUT_GRACE) { // 시간보다 빨리 움직일 수 없다
				moves++;
				mark = BreakthroughPath.step(level, player, mark, input.keys(), input.yaw(), stats.distancePerTick());
			}
			if (input.fix()) {
				fix();
			}
		}

		private void fix() {
			phase = Phase.FIXED;
			age = 0;
			announce(fixedTicks);
			fx.fixed().play(level, mark);
			Cutscenes.playUntitled(context, diveScene, castId, fixedTicks, Vec3.directionFromRotation(0.0f, viewYaw), mark);
		}

		/** 물살 등에 밀렸으면 뛰어오른 자리로 되돌린다. */
		private void stay() {
			if (player.position().distanceToSqr(origin) > 0.01) {
				place(origin);
			}
		}

		private void arrive() {
			if (!arrived) {
				arrived = true;
				place(mark);
			}
		}

		/** 위치는 서버가 정하고 시선은 그대로 둔다. */
		private void place(Vec3 position) {
			player.connection.teleport(new PositionMoveRotation(position, Vec3.ZERO, 0.0f, 0.0f), Relative.ROTATION);
			player.resetFallDistance();
			player.needsSync = true;
		}

		private void land() {
			arrive();
			phase = Phase.LAND;
			release();
			announce(0);
			fx.land().play(level, mark);
			dust(mark); // 큰 폭발은 클라이언트가 그린다 (BreakthroughEffect)
			float damage = context.skillDamage();
			for (LivingEntity target : SkillTargets.inCylinder(level, player, mark.add(0.0, -stats.below(), 0.0), UP,
					stats.radius(), stats.above() + stats.below())) {
				if (BreakthroughPath.sameFloor(level, mark, target.getBoundingBox())) {
					SkillTargets.hurt(context, target, damage);
				}
			}
			// 태세 변화를 쓴 것과 같게: 방어모드, 스킬 1 들기, 내부 쿨타임
			if (MotionGuard.stillSameLife(player, life)
					&& HoshinoModes.itemOf(player, StanceChangeSkill.class) instanceof SkillItem item
					&& item.skill() instanceof StanceChangeSkill change) {
				change.change(player, HoshinoModes.Mode.DEFENSE);
				SkillCasts.startCooldown(player, item);
			}
		}

		private void dust(Vec3 at) {
			UltimateFx.particles(level, ParticleTypes.CLOUD, true, at.x, at.y + 0.1, at.z, 16,
					stats.radius() * 0.45, 0.05, stats.radius() * 0.45, 0.05);
		}

		private void abort() {
			if (!done) {
				release();
				UltimateFx.run(() -> ModNetworking.sendAround(level, mark, new FxCancelPayload(castId)));
			}
		}

		/** 무적, 숨김, 고정을 풀고 중력을 되돌린다. */
		void release() {
			done = true;
			DIVING.remove(player.getUUID(), this);
			player.removeEffect(ModEffects.ROOTED);
			player.removeEffect(ModEffects.BREAKTHROUGH);
			player.removeEffect(ModEffects.UNTARGETABLE);
			HiddenBodies.show(player);
			ItemLocks.set(player, ITEM_LOCK, false);
			player.setNoGravity(false);
		}

		@Override
		public void cancel() {
			release();
		}
	}
}
