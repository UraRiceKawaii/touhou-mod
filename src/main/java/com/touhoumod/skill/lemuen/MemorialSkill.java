package com.touhoumod.skill.lemuen;

import com.touhoumod.TouhouMod;
import com.touhoumod.effect.HiddenBodies;
import com.touhoumod.effect.ItemLocks;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.effect.MotionGuard;
import com.touhoumod.item.SkillItem;
import com.touhoumod.match.MatchEvents;
import com.touhoumod.network.FxCancelPayload;
import com.touhoumod.network.MemorialPayload;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.respawn.DeathCleanup;
import com.touhoumod.respawn.SpawnZones;
import com.touhoumod.skill.DashManager;
import com.touhoumod.skill.Skill;
import com.touhoumod.skill.SkillContext;
import com.touhoumod.skill.SkillDescription;
import com.touhoumod.skill.SkillTargets;
import com.touhoumod.skill.SkillTasks;
import com.touhoumod.skill.fx.Cutscene;
import com.touhoumod.skill.fx.Cutscenes;
import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.skill.fx.ShardWingVisual;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.skill.fx.UltimateFx;
import com.touhoumod.skill.tenshi.KeystonePillars;
import com.touhoumod.team.Relations;
import com.touhoumod.util.Ticks;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 강제적인 추모 (르무엔 궁극기): 쓰는 순간 모든 적의 발밑에 원을 찍고, 잠시 뒤 원마다 하늘에서 큰 탄이 수직으로 떨어진다.
 *
 * <ul>
 *   <li>원의 위치는 쓴 순간에 고정된다. 투명화한 적도 찍히고, 부활 구역 안의 적과 바닥이 없는 적은 찍히지 않는다.
 *       찍을 적이 없으면 발동하지 않는다 (게이지도 쓰지 않음).</li>
 *   <li>탄은 지붕, 벽, 방패에 막히지 않는다. 원이 겹쳐도 한 사람은 한 번만 맞는다.</li>
 *   <li>탄이 떨어질 때까지 고정됨 + {@link ModEffects#BREAKTHROUGH}(무적, CC 면역). 등 뒤에 하얀 날개
 *       ({@link ModEffects#MEMORIAL_WINGS})가 펼쳐지고, 탄이 떨어지면 부서진다.</li>
 * </ul>
 */
public final class MemorialSkill implements Skill {
	/**
	 * @param windupSeconds 탄이 떨어질 때까지 (초)
	 * @param radius        원 반지름 (블록)
	 * @param height        바닥에서 이 높이까지 맞는다 (블록)
	 */
	public record Stats(double windupSeconds, double radius, double height) {
	}

	/** 날개 모습과 소리: 시전(시전자 자리), 조준점이 찍힐 때(원마다), 탄이 떨어질 때(원마다). */
	public record Effects(ShardWingVisual wings, SoundLayers cast, SoundLayers mark, SoundLayers impact) {
	}

	private static final Map<UUID, Cast> CASTING = new HashMap<>();
	private static final String ITEM_LOCK = "memorial";
	/** 시전 동안 손에 든 궁극기 아이템을 총 모습으로 보인다. */
	private static final Identifier RIFLE_MODEL = TouhouMod.id("lemuen_guardian_rifle");
	private static final Identifier ITEM_MODEL = TouhouMod.id("lemuen_forced_memorial");
	/** 발밑 바닥을 찾을 때 발보다 이만큼 위에서 시작한다 (블록). */
	private static final double GROUND_SLACK = 0.05;

	/** 클라이언트가 날개를 그릴 때 쓰는 모습. */
	private static ShardWingVisual wingVisual;

	private final Stats stats;
	private final Effects fx;
	private final Cutscene cutscene;

	public MemorialSkill(Stats stats, Effects fx, Cutscene cutscene) {
		this.stats = stats;
		this.fx = fx;
		this.cutscene = cutscene;
		FxVisual.register(cutscene);
		FxVisual.register(fx.wings());
		wingVisual = fx.wings();
	}

	public static ShardWingVisual wingVisual() {
		return wingVisual;
	}

	public static void register() {
		DeathCleanup.EVENT.register(entity -> {
			if (entity instanceof ServerPlayer player) {
				cancel(player);
			}
		});
		MatchEvents.STARTED.register(server -> cancelAll());
		MatchEvents.ENDED.register((server, winner, forced) -> cancelAll());
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> cancelAll());
	}

	public static void cancel(ServerPlayer player) {
		Cast cast = CASTING.get(player.getUUID());
		if (cast != null) {
			cast.abort();
		}
	}

	private static void cancelAll() {
		for (Cast cast : List.copyOf(CASTING.values())) {
			cast.abort();
		}
	}

	@Override
	public void describe(SkillDescription description) {
		description.text(stats.windupSeconds());
		description.damage();
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		if (player.isPassenger() || CASTING.containsKey(player.getUUID())) {
			return false;
		}
		List<Vec3> marks = marks(player);
		if (marks.isEmpty()) {
			player.sendOverlayMessage(Component.translatable("message.touhoumod.memorial.no_target"));
			return false;
		}
		cast(context, marks);
		return true;
	}

	private void cast(SkillContext context, List<Vec3> marks) {
		Cast cast = new Cast(context, marks);
		CASTING.put(context.player().getUUID(), cast);
		cast.begin();
		SkillTasks.add(cast);
	}

	/** CC 사망 테스트용: 게이지와 적 없이 제자리에 시전한다. 르무엔만. */
	public void startTest(ServerPlayer player) {
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (stack.getItem() instanceof SkillItem item && item.skill() == this) {
				cast(new SkillContext(player, player.level(), stack, item.character(), item.stats(), 1.0),
						List.of(player.position()));
				return;
			}
		}
	}

	/** 지금 모든 적의 발밑 바닥. */
	private static List<Vec3> marks(ServerPlayer caster) {
		List<Vec3> marks = new ArrayList<>();
		for (ServerPlayer enemy : caster.level().players()) {
			if (enemy == caster || !enemy.isAlive() || enemy.isSpectator() || !Relations.isEnemy(caster, enemy)
					|| HiddenBodies.untargetable(enemy) || SpawnZones.isSafeFrom(enemy, caster)) {
				continue;
			}
			Vec3 ground = ground(enemy);
			if (ground != null) {
				marks.add(ground);
			}
		}
		return marks;
	}

	private static Vec3 ground(ServerPlayer enemy) {
		Vec3 from = enemy.position().add(0.0, GROUND_SLACK, 0.0);
		BlockHitResult hit = KeystonePillars.clip(enemy.level(), new ClipContext(from,
				new Vec3(from.x, enemy.level().getMinY() - 1.0, from.z), ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, enemy));
		if (hit.getType() == HitResult.Type.BLOCK) {
			return hit.getLocation();
		}
		// 블록 가장자리에 걸쳐 서 있으면 발 가운데 아래에는 바닥이 없을 수 있다
		return enemy.onGround() ? enemy.position() : null;
	}

	private final class Cast implements SkillTasks.Task {
		private final SkillContext context;
		private final ServerPlayer player;
		private final ServerLevel level;
		private final int life;
		private final int castId = ModNetworking.nextCastId();
		private final List<Vec3> marks;
		private final int windupTicks = Ticks.fromSecondsAtLeastOne(stats.windupSeconds());
		/** 시전한 서버 틱. 여기서부터 정확히 windupTicks 뒤에 탄이 닿는다 (클라이언트 그림과 같은 기준). */
		private final int startTick;
		private boolean done;

		Cast(SkillContext context, List<Vec3> marks) {
			this.context = context;
			this.player = context.player();
			this.level = context.level();
			this.life = MotionGuard.life(player);
			this.startTick = level.getServer().getTickCount();
			this.marks = marks;
		}

		void begin() {
			DashManager.stop(player);
			// 고정됨을 먼저 건다: CC 면역이 걸린 뒤에는 스스로 거는 고정됨도 막힌다
			ModEffects.apply(player, ModEffects.ROOTED, (windupTicks + 10) / (double) Ticks.PER_SECOND);
			ModEffects.applyUntilRemoved(player, ModEffects.BREAKTHROUGH);
			ModEffects.applyUntilRemoved(player, ModEffects.MEMORIAL_WINGS);
			ItemLocks.set(player, ITEM_LOCK, true);
			player.setNoGravity(true); // 공중이면 그 자리에 떠 있는다
			player.connection.teleport(new PositionMoveRotation(player.position(), Vec3.ZERO, 0.0f, 0.0f),
					Relative.ROTATION);
			player.resetFallDistance();
			context.stack().set(DataComponents.ITEM_MODEL, RIFLE_MODEL);
			UltimateFx.run(() -> ModNetworking.sendAround(level, player.position(), new MemorialPayload(castId,
					player.getId(), marks, stats.radius(), windupTicks)));
			fx.cast().play(level, player.getEyePosition());
			marks.forEach(mark -> fx.mark().play(level, mark));
			Cutscenes.playScene(context, cutscene, castId, windupTicks,
					Vec3.directionFromRotation(0.0f, player.getYRot()), marks);
		}

		@Override
		public boolean tick(MinecraftServer server) {
			if (done) {
				return true;
			}
			// 죽었거나 그 사이 부활했으면 아무것도 하지 않고 버린다 (공통 검사)
			if (player.isRemoved() || !MotionGuard.stillSameLife(player, life) || player.level() != level
					|| !player.hasEffect(ModEffects.BREAKTHROUGH)) {
				abort();
				return true;
			}
			// 우클릭은 틱 사이에 처리되므로 같으면 아직 windupTicks가 다 지나지 않았다 (화면의 탄이 1틱 늦게 닿게 된다)
			if (server.getTickCount() - startTick <= windupTicks) {
				return false;
			}
			impact();
			release();
			return true;
		}

		private void impact() {
			marks.forEach(mark -> fx.impact().play(level, mark));
			float damage = context.skillDamage();
			for (ServerPlayer target : List.copyOf(level.players())) {
				if (SkillTargets.isValidTarget(target, player) && Relations.isEnemy(player, target)
						&& marks.stream().anyMatch(mark -> hits(mark, target.getBoundingBox()))) {
					SkillTargets.hurt(context, target, damage);
				}
			}
		}

		/** 몸이 원 위의 원기둥(반지름, 높이)에 조금이라도 들어와 있는지. */
		private boolean hits(Vec3 mark, AABB box) {
			if (box.minY > mark.y + stats.height() || box.maxY < mark.y) {
				return false;
			}
			double dx = Math.clamp(mark.x, box.minX, box.maxX) - mark.x;
			double dz = Math.clamp(mark.z, box.minZ, box.maxZ) - mark.z;
			return dx * dx + dz * dz <= stats.radius() * stats.radius();
		}

		void abort() {
			if (!done) {
				release();
				UltimateFx.run(() -> ModNetworking.sendAround(level, player.position(), new FxCancelPayload(castId)));
			}
		}

		/** 고정, 무적, 날개, 아이템 고정을 풀고 중력과 아이템 모습을 되돌린다. */
		private void release() {
			done = true;
			CASTING.remove(player.getUUID(), this);
			player.removeEffect(ModEffects.ROOTED);
			player.removeEffect(ModEffects.BREAKTHROUGH);
			player.removeEffect(ModEffects.MEMORIAL_WINGS);
			ItemLocks.set(player, ITEM_LOCK, false);
			player.setNoGravity(false);
			context.stack().set(DataComponents.ITEM_MODEL, ITEM_MODEL);
		}

		@Override
		public void cancel() {
			release();
		}
	}
}
