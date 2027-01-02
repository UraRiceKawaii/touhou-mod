package com.touhoumod.skill.tenshi;

import com.touhoumod.TouhouMod;
import com.touhoumod.effect.ItemLocks;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.effect.MotionGuard;
import com.touhoumod.item.SkillItem;
import com.touhoumod.match.MatchEvents;
import com.touhoumod.network.FxCancelPayload;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.network.RiftBeamPayload;
import com.touhoumod.respawn.DeathCleanup;
import com.touhoumod.skill.DashManager;
import com.touhoumod.skill.Skill;
import com.touhoumod.skill.SkillContext;
import com.touhoumod.skill.SkillDescription;
import com.touhoumod.skill.SkillTargets;
import com.touhoumod.skill.SkillTasks;
import com.touhoumod.util.Ticks;
import com.touhoumod.skill.fx.Cutscene;
import com.touhoumod.skill.fx.Cutscenes;
import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.skill.fx.UltimateFx;
import com.touhoumod.skill.shield.ProjectileShields;
import com.touhoumod.skill.shield.ShieldCut;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 전 인류의 비상천 (텐시 궁극기): 허공을 베어 머리 위에 균열을 내고, 잠시 뒤 균열에서 점점 넓어지는 빔({@link RiftBeam})을 뿜는다.
 *
 * <ul>
 *   <li>방향은 우클릭한 순간의 수평 방향으로 고정된다. 공중에서 쓰면 그 자리에 떠 있는다.</li>
 *   <li>발사하는 순간 범위 안의 적에게 한 번 데미지. 블록, 요석 기둥, 투사체 방패에 가려진 부분은 이펙트와 판정이 같이 사라진다.</li>
 *   <li>시전부터 빔이 끝날 때까지 고정됨 + {@link ModEffects#BREAKTHROUGH}(무적, CC 면역). 컷신도 그동안 재생된다.</li>
 *   <li>죽거나, 게임이 시작되거나 끝나거나, 캐릭터를 바꾸면 이펙트까지 바로 끝난다.</li>
 * </ul>
 */
public final class RiftBeamSkill implements Skill {
	/**
	 * @param windupSeconds  발사까지 (초)
	 * @param visibleSeconds 빔이 보이는 시간 (초)
	 * @param riftHeight     균열 가운데 높이 (발에서, 블록)
	 * @param shape          빔 모양 (위치와 천장은 시전할 때 정한다)
	 */
	public record Stats(double windupSeconds, double visibleSeconds, double riftHeight, RiftBeam shape) {
	}

	/** 소리: 검을 휘두를 때, 균열이 벌어질 때, 발사할 때. */
	public record Effects(SoundLayers slash, SoundLayers open, SoundLayers fire) {
	}

	private static final Map<UUID, Cast> CASTING = new HashMap<>();
	private static final String ITEM_LOCK = "rift_beam";
	/** 시전 동안 손에 든 궁극기 아이템을 검 모습으로 보인다. */
	private static final Identifier SWORD_MODEL = TouhouMod.id("tenshi_hisou_sword");
	private static final Identifier ITEM_MODEL = TouhouMod.id("tenshi_hisouten");
	/** 검을 휘두르는 틱과 균열이 벌어지는 소리를 내는 틱. */
	private static final int SLASH_TICK = 5;
	private static final int OPEN_TICK = 9;
	/** 방패에 닿는지 볼 때 단면을 나누는 수 (좌우, 위아래). 사거리 끝에서도 줄기 사이가 약 0.5블록이다. */
	private static final int RAYS_ACROSS = 24;
	private static final int RAYS_DOWN = 48;

	private final Stats stats;
	private final Effects fx;
	private final Cutscene cutscene;

	public RiftBeamSkill(Stats stats, Effects fx, Cutscene cutscene) {
		this.stats = stats;
		this.fx = fx;
		this.cutscene = cutscene;
		FxVisual.register(cutscene);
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
		Cast cast = new Cast(context);
		CASTING.put(player.getUUID(), cast);
		cast.begin();
		SkillTasks.add(cast);
		return true;
	}

	/** CC 사망 테스트용: 게이지 없이 시전한다. 텐시만. */
	public void startTest(ServerPlayer player) {
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (stack.getItem() instanceof SkillItem item && item.skill() == this) {
				use(new SkillContext(player, player.level(), stack, item.character(), item.stats(), 1.0));
				return;
			}
		}
	}

	private RiftBeam aim(ServerPlayer player) {
		Vec3 feet = player.position();
		RiftBeam s = stats.shape();
		Vec3 eye = player.getEyePosition();
		Vec3 top = feet.add(0.0, stats.riftHeight() + s.height() / 2.0, 0.0);
		BlockHitResult roof = player.level().clip(new ClipContext(eye, top, ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, player));
		return new RiftBeam(feet.add(0.0, stats.riftHeight(), 0.0),
				Vec3.directionFromRotation(0.0f, player.getYRot()).normalize(), s.downAngle(), s.length(), s.height(),
				s.width(), s.heightGrow(), s.widthGrow(),
				roof.getType() == HitResult.Type.MISS ? Double.POSITIVE_INFINITY : roof.getLocation().y);
	}

	private final class Cast implements SkillTasks.Task {
		private final SkillContext context;
		private final ServerPlayer player;
		private final ServerLevel level;
		private final int life;
		private final int castId = ModNetworking.nextCastId();
		private final RiftBeam beam;
		private final int windupTicks = Ticks.fromSecondsAtLeastOne(stats.windupSeconds());
		private final int visibleTicks = Ticks.fromSecondsAtLeastOne(stats.visibleSeconds());
		private int age;
		private boolean done;

		Cast(SkillContext context) {
			this.context = context;
			this.player = context.player();
			this.level = context.level();
			this.life = MotionGuard.life(player);
			this.beam = aim(player);
		}

		void begin() {
			DashManager.stop(player);
			int total = windupTicks + visibleTicks;
			// 고정됨을 먼저 건다: CC 면역이 걸린 뒤에는 스스로 거는 고정됨도 막힌다
			ModEffects.apply(player, ModEffects.ROOTED, (total + 10) / (double) Ticks.PER_SECOND);
			ModEffects.applyUntilRemoved(player, ModEffects.BREAKTHROUGH);
			ItemLocks.set(player, ITEM_LOCK, true);
			player.setNoGravity(true); // 공중이면 그 자리에 떠 있는다
			player.connection.teleport(new PositionMoveRotation(player.position(), Vec3.ZERO, 0.0f, 0.0f),
					Relative.ROTATION);
			player.resetFallDistance();
			context.stack().set(DataComponents.ITEM_MODEL, SWORD_MODEL);
			ModNetworking.sendAround(level, beam.center(), new RiftBeamPayload(castId, player.getId(), beam,
					windupTicks, visibleTicks));
			Cutscenes.play(context, cutscene, castId, total, beam.forward());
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
			age++;
			if (age == SLASH_TICK) {
				player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
				fx.slash().play(level, player.getEyePosition());
			} else if (age == OPEN_TICK) {
				fx.open().play(level, beam.center());
			}
			if (age == windupTicks) {
				fire();
			}
			if (age >= windupTicks + visibleTicks) {
				release();
				return true;
			}
			return false;
		}

		private void fire() {
			fx.fire().play(level, beam.center());
			List<ShieldCut> cuts = ProjectileShields.cutsFor(level, player, this::crosses);
			ProjectileShields.sendCuts(level, beam.center(), castId, cuts);
			double half = beam.heightAt(beam.length()) / 2.0;
			AABB area = new AABB(beam.center(), beam.point(0.0, 0.0, beam.length())).inflate(half);
			float damage = context.skillDamage();
			for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
					e -> SkillTargets.isValidTarget(e, player))) {
				if (ProjectileShields.anyPoint(target,
						p -> beam.contains(p) && beam.reaches(level, player, p, cuts))) {
					SkillTargets.hurt(context, target, damage);
				}
			}
		}

		/** 빔의 줄기 중 하나라도 이 방패 앞면을 뚫고 지나가는지 (바닥이나 벽에 먼저 막히는 줄기는 뺀다). */
		private boolean crosses(com.touhoumod.skill.shield.ShieldPlane plane) {
			for (int i = 0; i <= RAYS_DOWN; i++) {
				for (int j = 0; j <= RAYS_ACROSS; j++) {
					double v = -1.0 + 2.0 * i / RAYS_DOWN;
					double u = -1.0 + 2.0 * j / RAYS_ACROSS;
					double t = plane.cross(beam.point(u, v, 0.0), beam.point(u, v, beam.length()), 0.0);
					if (t >= 0.0 && beam.blockReach(level, player, u, v) >= t * beam.length() - 0.1) {
						return true;
					}
				}
			}
			return false;
		}

		void abort() {
			if (!done) {
				release();
				UltimateFx.run(() -> ModNetworking.sendAround(level, beam.center(), new FxCancelPayload(castId)));
			}
		}

		/** 고정, 무적, 아이템 고정을 풀고 중력과 아이템 모습을 되돌린다. */
		private void release() {
			done = true;
			CASTING.remove(player.getUUID(), this);
			player.removeEffect(ModEffects.ROOTED);
			player.removeEffect(ModEffects.BREAKTHROUGH);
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
