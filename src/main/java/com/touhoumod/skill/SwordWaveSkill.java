package com.touhoumod.skill;

import com.touhoumod.respawn.Respawns;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.network.BladeCastPayload;
import com.touhoumod.network.FxCancelPayload;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.skill.fx.BladeVisual;
import com.touhoumod.skill.fx.Cutscene;
import com.touhoumod.skill.fx.Cutscenes;
import com.touhoumod.skill.fx.FxShapes;
import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.skill.fx.SpeedLineFx;
import com.touhoumod.skill.shield.ProjectileShields;
import com.touhoumod.skill.shield.ShieldCut;
import com.touhoumod.util.Ticks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 거대한 검기: 시전(사용자 고정됨 + 스킬 봉인) → 바라보는 수평 방향으로 발사 → 일정 거리 비행 후 소멸.
 * 블록을 뚫고 지나가고, 같은 대상은 검기 하나에 한 번만 맞는다. 나 자신은 제외.
 *
 * <p>판정은 서버가 Shape의 상자로 한다. 칼날 모습은 클라이언트가 직접 그린다: 서버는 시전 시작 때 주변 플레이어에게
 * 작은 패킷({@link BladeCastPayload}) 하나만 보내고, 모습 설정은 {@link BladeVisual}에 있다.
 * 시전 순간 칼날이 완성된 모습으로 한 번에 나타나 (짧게 번쩍임) 시전 동안 머물고, 비행 중에는 진행 방향으로 날아간다.
 * 모여드는 입자와 비행 중 속도선은 서버가 파티클로 보낸다.
 */
public class SwordWaveSkill implements Skill {
	/**
	 * 검기 판정 크기와 움직임 설정.
	 *
	 * @param chargeSeconds 시전 시간(초). 이 동안 사용자는 고정됨 + 스킬 봉인
	 * @param gap           사용자 위치에서 검기 판정 뒤쪽 끝까지의 거리(블록)
	 * @param width         판정 좌우 폭
	 * @param thickness     판정 앞뒤 두께
	 * @param height        판정 높이 (사용자 발 높이부터 위로)
	 * @param speed         비행 속도 (초당 블록)
	 * @param range         비행 거리 (블록)
	 */
	public record Shape(double chargeSeconds, double gap, double width, double thickness, double height,
			double speed, double range) {
		/** 사용자 위치에서 검기 판정 중심까지의 거리. */
		double centerDistance() {
			return gap + thickness / 2.0;
		}
	}

	/**
	 * 검기 이펙트 설정.
	 *
	 * @param blade      클라이언트가 그리는 칼날 모습. 입체 바닥의 앞쪽 끝이 판정 상자의 앞면에 오도록 놓인다
	 * @param speedLines 비행 중 검기 뒤쪽에 따라오는 짧은 직선 속도선 (파티클)
	 * @param charge     시전 중 검기로 모여드는 입자 (density = 틱당 개수)
	 */
	public record Effects(BladeVisual blade, SpeedLineFx speedLines, ParticleFx charge, SoundFx chargeSound,
			SoundFx fireSound, SoundFx hitSound) {
	}

	/** 비행 중 속도선을 새로 그리는 간격(틱). */
	private static final int SPEED_LINE_INTERVAL = 2;

	private final Shape shape;
	private final Effects effects;
	/** 시전자 화면 카메라 연출 (없으면 null). */
	private Cutscene cutscene;

	public SwordWaveSkill(Shape shape, Effects effects) {
		this.shape = shape;
		this.effects = effects;
		FxVisual.register(effects.blade());
	}

	/** 시전 시간 동안 시전자 화면에서만 보이는 카메라 연출을 붙인다. */
	public SwordWaveSkill cutscene(Cutscene cutscene) {
		FxVisual.register(cutscene);
		this.cutscene = cutscene;
		return this;
	}

	@Override
	public void describe(SkillDescription description) {
		description.text(shape.chargeSeconds());
		description.damage();
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		DashManager.stop(player);

		float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
		Vec3 forward = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		Vec3 bottomCenter = player.position().add(forward.scale(shape.centerDistance()));

		ModEffects.apply(player, ModEffects.ROOTED, shape.chargeSeconds());
		ModEffects.apply(player, ModEffects.SKILL_LOCK, shape.chargeSeconds());
		effects.chargeSound().play(context.level(), bottomCenter);

		WaveTask task = new WaveTask(context, player.getUUID(), forward, bottomCenter);
		ModNetworking.sendAround(context.level(), bottomCenter, new BladeCastPayload(task.castId, player.getId(),
				effects.blade().id(), task.bladeOrigin(), forward, task.chargeTicks, (float) task.stepPerTick,
				(float) shape.range()));
		Cutscenes.play(context, cutscene, task.castId, task.chargeTicks, forward);
		if (!task.tick(context.level().getServer())) { // 사용한 바로 그 틱부터 시작 (클라이언트 칼날과 시간을 맞춘다)
			SkillTasks.add(task);
		}
		return true;
	}

	private final class WaveTask implements SkillTasks.Task {
		private final int castId = ModNetworking.nextCastId();
		private final SkillContext context;
		private final UUID ownerId;
		/** 시전할 때의 부활 횟수. 시전 중 사용자가 죽었다 즉시 부활하면 달라져서 취소된다. */
		private final int ownerLife;
		private final ServerLevel level;
		private final Vec3 forward;
		private final int chargeTicks;
		private final double stepPerTick;
		private final Set<UUID> alreadyHit = new HashSet<>();
		/** 지나오면서 막힌 방패들. 가려진 부분은 이펙트와 판정 모두 사라진다. */
		private final List<ShieldCut> cuts = new ArrayList<>();
		/** 판정 상자의 바닥 중심 (서버 기준 위치) */
		private Vec3 bottomCenter;
		private int age;
		private double traveled;

		WaveTask(SkillContext context, UUID ownerId, Vec3 forward, Vec3 bottomCenter) {
			this.context = context;
			this.ownerId = ownerId;
			this.ownerLife = Respawns.life(ownerId);
			this.level = context.level();
			this.forward = forward;
			this.bottomCenter = bottomCenter;
			this.chargeTicks = Ticks.fromSecondsAtLeastOne(shape.chargeSeconds());
			this.stepPerTick = shape.speed() / Ticks.PER_SECOND;
		}

		/** 칼날 중심선 바닥 위치. 입체 바닥(앞뒤 bottomDepth)의 앞쪽 끝이 판정 상자 앞면에 오도록 놓는다. */
		Vec3 bladeOrigin() {
			return bottomCenter.add(forward.scale((shape.thickness() - effects.blade().shape().bottomDepth()) / 2.0));
		}

		@Override
		public boolean tick(MinecraftServer server) {
			if (age < chargeTicks) {
				return chargeTick(server);
			}
			if (age == chargeTicks) {
				effects.fireSound().play(level, bottomCenter);
			}
			return flyTick();
		}

		/** 시전 중 사용자가 죽거나 나가거나 서버가 꺼지면: 클라이언트의 칼날을 지운다. */
		@Override
		public void cancel() {
			ModNetworking.sendAround(level, bottomCenter, new FxCancelPayload(castId));
		}

		/** 1단계: 시전 중. 칼날은 클라이언트가 그 자리에 그리고, 서버는 모여드는 입자만 보낸다 (설정이 있을 때). 데미지 없음. */
		private boolean chargeTick(MinecraftServer server) {
			ServerPlayer owner = server.getPlayerList().getPlayer(ownerId);
			if (owner == null || !owner.isAlive() || owner.level() != level || Respawns.life(ownerId) != ownerLife) {
				cancel(); // 시전 중 사용자가 죽거나 나가면 취소
				return true;
			}
			FxShapes.converge(level, effects.charge(), bottomCenter, forward,
					shape.width(), shape.thickness(), shape.height(),
					(int) Math.ceil(effects.charge().density()), 2.5, 10);
			age++;
			return false;
		}

		/** 2단계: 비행. 블록을 뚫고 지나가며 판정 범위 안의 대상에게 한 번씩 데미지. */
		private boolean flyTick() {
			double step = Math.min(stepPerTick, shape.range() - traveled);
			ProjectileShields.sendCuts(level, bottomCenter, castId, ProjectileShields.approaching(level,
					context.player(), forward, sweepBounds(step * 2.0), traveled, cuts));
			bottomCenter = bottomCenter.add(forward.scale(step));
			traveled += step;
			if ((age - chargeTicks) % SPEED_LINE_INTERVAL == 0) {
				effects.speedLines().draw(level, effects.blade().shape(), bladeOrigin(), forward,
						p -> ShieldCut.hidden(cuts, p, forward, traveled));
			}

			float damage = context.skillDamage();
			for (LivingEntity target : SkillTargets.inOrientedBox(level, context.player(), bottomCenter, forward,
					shape.width(), shape.thickness(), shape.height())) {
				if (reaches(target) && alreadyHit.add(target.getUUID()) && SkillTargets.hurt(context, target, damage)) {
					effects.hitSound().play(level, target.position());
				}
			}

			age++;
			return traveled >= shape.range() - 1.0E-6;
		}

		/** 지금 판정 상자와, 앞으로 ahead만큼 나아가며 지나갈 자리를 감싸는 상자. */
		private AABB sweepBounds(double ahead) {
			Vec3 side = new Vec3(-forward.z, 0.0, forward.x).scale(shape.width() / 2.0);
			Vec3 back = bottomCenter.subtract(forward.scale(shape.thickness() / 2.0));
			Vec3 front = bottomCenter.add(forward.scale(shape.thickness() / 2.0 + ahead));
			return new AABB(back.subtract(side), back.add(side)).minmax(new AABB(front.subtract(side), front.add(side)))
					.expandTowards(0.0, shape.height(), 0.0);
		}

		/** 방패에 가려지지 않은 부분에 닿는지. */
		private boolean reaches(LivingEntity target) {
			return cuts.isEmpty() || ProjectileShields.exposed(target, p -> {
				Vec3 d = p.subtract(bottomCenter);
				return Math.abs(d.dot(forward)) <= shape.thickness() / 2.0 && d.y >= 0.0 && d.y <= shape.height()
						&& Math.abs(d.x * -forward.z + d.z * forward.x) <= shape.width() / 2.0;
			}, p -> ShieldCut.hidden(cuts, p, forward, traveled));
		}
	}
}
