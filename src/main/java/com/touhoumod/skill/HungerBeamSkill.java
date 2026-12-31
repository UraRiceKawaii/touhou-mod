package com.touhoumod.skill;

import com.touhoumod.effect.ModEffects;
import com.touhoumod.network.BeamCastPayload;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.respawn.Respawns;
import com.touhoumod.skill.fx.BeamVisual;
import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.skill.shield.ProjectileShields;
import com.touhoumod.skill.tenshi.KeystonePillars;
import com.touhoumod.skill.shield.ShieldCut;
import com.touhoumod.util.Ticks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 공복의 분노 (궁극기, 컷신 없음): 체력을 절반으로 깎고, 잠깐 뒤 누른 자리에서 바라보던 방향으로 굵은 레이저를 쏜다.
 *
 * <ul>
 *   <li>누르는 순간: 현재 체력 × healthRatio (1보다 낮아지지 않음). 데미지가 아니라 체력을 바로 바꾸므로
 *       방어, 회피, 불사와 상관없다. 위치와 방향을 고정한다. 시전자는 움직일 수 있다.</li>
 *   <li>windupSeconds 뒤: 원기둥 범위 안의 모든 적에게 한 번씩 데미지. 적은 관통하고, 중심선이 블록에 막히는 곳에서 끝난다.
 *       굵은 빔이 벽 모서리 너머까지 닿지 않게, 쏜 자리에서 대상까지 막혀 있으면 맞지 않는다.</li>
 *   <li>그 전에 죽거나 스킬을 막는 CC(기절, 침묵, 행동 불가)에 걸리면 취소된다. 게이지와 체력은 돌아오지 않는다.</li>
 * </ul>
 * 빔 모습은 마스터 스파크와 같은 {@link BeamVisual}을 쓴다.
 */
public final class HungerBeamSkill implements Skill {
	/**
	 * 수치.
	 *
	 * @param windupSeconds  누른 뒤 발사까지 (초)
	 * @param length         길이 (블록)
	 * @param diameter       폭 (블록)
	 * @param healthRatio    누르는 순간 남는 체력 비율
	 * @param visualGap      빔 모습이 시작되는 곳 (눈에서 앞으로, 블록). 판정은 눈 위치부터
	 * @param visibleSeconds 빔이 보이는 시간 (초)
	 */
	public record Stats(double windupSeconds, double length, double diameter, double healthRatio, double visualGap,
			double visibleSeconds) {
	}

	/** 이펙트: 빔, 누르는 순간 소리, 발사 소리. */
	public record Effects(BeamVisual beam, SoundLayers windupSound, SoundLayers fireSound) {
	}

	private final Stats stats;
	private final Effects fx;

	public HungerBeamSkill(Stats stats, Effects fx) {
		this.stats = stats;
		this.fx = fx;
		FxVisual.register(fx.beam());
	}

	@Override
	public void describe(SkillDescription description) {
		description.text(stats.healthRatio() * 100.0);
		description.damage();
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		float health = player.getHealth();
		player.setHealth(Math.min(health, Math.max(1.0f, (float) (health * stats.healthRatio()))));

		Vec3 eye = player.getEyePosition();
		Vec3 direction = player.getLookAngle().normalize();
		fx.windupSound().play(context.level(), eye);
		SkillTasks.add(new Shot(context, eye, direction));
		return true;
	}

	/** 누른 뒤 발사를 기다리는 한 발. */
	private final class Shot implements SkillTasks.Task {
		private final SkillContext context;
		private final ServerLevel level;
		private final Vec3 eye;
		private final Vec3 direction;
		private final int ownerLife;
		private final int fireAt;

		Shot(SkillContext context, Vec3 eye, Vec3 direction) {
			this.context = context;
			this.level = context.level();
			this.eye = eye;
			this.direction = direction;
			this.ownerLife = Respawns.life(context.player().getUUID());
			this.fireAt = level.getServer().getTickCount() + Ticks.fromSecondsAtLeastOne(stats.windupSeconds());
		}

		@Override
		public boolean tick(MinecraftServer server) {
			ServerPlayer owner = server.getPlayerList().getPlayer(context.player().getUUID());
			if (owner != context.player() || !owner.isAlive() || owner.level() != level
					|| Respawns.life(owner.getUUID()) != ownerLife || blocked(owner)) {
				return true;
			}
			if (server.getTickCount() < fireAt) {
				return false;
			}
			fire(owner);
			return true;
		}

		private void fire(ServerPlayer owner) {
			double reach = reach();
			double gap = Math.min(stats.visualGap(), reach * 0.5);
			double radius = stats.diameter() / 2.0;
			int castId = ModNetworking.nextCastId();
			ModNetworking.sendAround(level, eye, new BeamCastPayload(castId, owner.getId(),
					fx.beam().id(), eye.add(direction.scale(gap)), direction, (float) (stats.diameter() / 2.0),
					(float) (reach - gap), 0, Ticks.fromSecondsAtLeastOne(stats.visibleSeconds())));
			fx.fireSound().play(level, eye);
			float damage = context.skillDamage();
			// 방패에 가려진 부분은 이펙트와 판정 모두 사라진다
			List<ShieldCut> cuts = ProjectileShields.cutsFor(level, owner, eye, direction, radius, reach);
			ProjectileShields.sendCuts(level, eye, castId, cuts);
			for (LivingEntity target : SkillTargets.inCylinder(level, owner, eye, direction, radius, reach)) {
				if (exposed(target) && SkillTargets.beamReaches(target, eye, direction, radius, reach, cuts)) {
					SkillTargets.hurt(context, target, damage);
				}
			}
		}

		/** 중심선이 블록에 막히는 곳까지의 거리. */
		double reach() {
			HitResult hit = clip(eye, eye.add(direction.scale(stats.length())));
			return hit.getType() == HitResult.Type.MISS ? stats.length() : eye.distanceTo(hit.getLocation());
		}

		/**
		 * 쏜 자리에서 대상까지 블록에 막히지 않았는지 (빔이 굵어서, 벽 모서리 뒤에 숨은 대상까지 닿지 않게).
		 * 눈에서 몸의 여러 곳을 향한 직선, 또는 빔 옆면을 따라 나란히 가는 직선 중 하나라도 트여 있으면 맞는다.
		 */
		private boolean exposed(LivingEntity target) {
			AABB box = target.getBoundingBox();
			double along = Math.max(0.0, box.getCenter().subtract(eye).dot(direction));
			Vec3 axisPoint = eye.add(direction.scale(along));
			Vec3 nearest = new Vec3(Math.clamp(axisPoint.x, box.minX, box.maxX),
					Math.clamp(axisPoint.y, box.minY, box.maxY), Math.clamp(axisPoint.z, box.minZ, box.maxZ));
			for (Vec3 point : new Vec3[] {nearest, box.getCenter(), target.getEyePosition()}) {
				if (clear(eye, point)) {
					return true;
				}
			}
			Vec3 side = nearest.subtract(direction.scale(nearest.subtract(eye).dot(direction)));
			return clear(eye, side) && clear(side, nearest);
		}

		private boolean clear(Vec3 from, Vec3 to) {
			return from.distanceToSqr(to) < 1.0E-6 || clip(from, to).getType() == HitResult.Type.MISS;
		}

		private HitResult clip(Vec3 from, Vec3 to) {
			return KeystonePillars.clip(level, new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
					context.player()));
		}
	}

	/** 스킬을 막는 CC에 걸렸는지 (속박, 고정됨은 아님). */
	private static boolean blocked(ServerPlayer player) {
		return player.hasEffect(ModEffects.SILENCED) || player.hasEffect(ModEffects.SKILL_LOCK)
				|| ModEffects.blocksActions(player);
	}
}
