package com.touhoumod.skill;

import com.touhoumod.effect.ModEffects;
import com.touhoumod.skill.fx.BladeFx;
import com.touhoumod.skill.fx.FxShapes;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.util.Ticks;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 거대한 검기: 시전(사용자 고정됨 + 스킬 봉인) → 바라보는 수평 방향으로 발사 → 일정 거리 비행 후 소멸.
 * 검기 모습은 파티클로 그린 칼날({@link BladeFx})이며, 시전 동안 바닥에서부터 솟아오른다.
 * 블록을 뚫고 지나가고, 같은 대상은 검기 하나에 한 번만 맞는다. 나 자신은 제외.
 * 판정은 서버가 Shape의 상자로 하고, 파티클은 보이기만 한다.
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
	 * @param blade       칼날 모양과 빛. 입체 바닥의 앞쪽 끝이 판정 상자의 앞면에 오도록 놓인다
	 * @param speedLines  비행 중 검기 뒤쪽에 따라오는 짧은 직선 속도선
	 * @param charge      시전 중 검기로 모여드는 입자 (density = 틱당 개수)
	 */
	public record Effects(BladeFx blade, BladeFx.SpeedLines speedLines, ParticleFx charge, SoundFx chargeSound,
			SoundFx fireSound, SoundFx hitSound) {
		public static final Effects DEFAULT = new Effects(
				new BladeFx(new BladeFx.Settings(3.0, 5.0, 10.0, 4.0, 1.5, 0.35, 0xFFFFFF, 0x9FB3C8, 750, 0.36, 0.5, 2.0)),
				new BladeFx.SpeedLines(5, 2.5, 0.25, 4, 0xFFFFFF, 0x8C9AAA),
				ParticleFx.of(ParticleTypes.END_ROD, 4.0),
				SoundFx.of(SoundEvents.WARDEN_SONIC_CHARGE, 1.0f, 1.6f),
				SoundFx.of(SoundEvents.WARDEN_SONIC_BOOM, 1.0f, 1.4f),
				SoundFx.of(SoundEvents.PLAYER_ATTACK_STRONG, 1.0f, 1.0f));
	}

	/**
	 * 비행 중 칼날을 다시 그리는 간격(틱). 점들은 그 사이 칼날과 함께 움직이므로 끊겨 보이지 않는다.
	 * 클수록 패킷이 줄고, 작을수록 서버 위치와 더 자주 맞춘다.
	 */
	private static final int FLY_DRAW_INTERVAL = 16;
	/** 비행 중 속도선을 새로 그리는 간격(틱). */
	private static final int SPEED_LINE_INTERVAL = 2;

	private final Shape shape;
	private final Effects effects;

	public SwordWaveSkill(Shape shape) {
		this(shape, Effects.DEFAULT);
	}

	public SwordWaveSkill(Shape shape, Effects effects) {
		this.shape = shape;
		this.effects = effects;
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
		SkillTasks.add(new WaveTask(context, player.getUUID(), forward, bottomCenter));
		return true;
	}

	private final class WaveTask implements SkillTasks.Task {
		private final SkillContext context;
		private final UUID ownerId;
		private final ServerLevel level;
		private final Vec3 forward;
		private final int chargeTicks;
		private final double stepPerTick;
		private final Set<UUID> alreadyHit = new HashSet<>();
		/** 판정 상자의 바닥 중심 (서버 기준 위치) */
		private Vec3 bottomCenter;
		private int age;
		private double traveled;

		WaveTask(SkillContext context, UUID ownerId, Vec3 forward, Vec3 bottomCenter) {
			this.context = context;
			this.ownerId = ownerId;
			this.level = context.level();
			this.forward = forward;
			this.bottomCenter = bottomCenter;
			this.chargeTicks = Ticks.fromSecondsAtLeastOne(shape.chargeSeconds());
			this.stepPerTick = shape.speed() / Ticks.PER_SECOND;
		}

		/** 칼날 중심선 바닥 위치. 입체 바닥(앞뒤 bottomDepth)의 앞쪽 끝이 판정 상자 앞면에 오도록 놓는다. */
		private Vec3 bladeOrigin() {
			return bottomCenter.add(forward.scale((shape.thickness() - effects.blade().settings().bottomDepth()) / 2.0));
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

		/** 1단계: 시전 중. 칼날이 바닥에서부터 솟아오르고 입자가 모여든다. 데미지 없음. */
		private boolean chargeTick(MinecraftServer server) {
			ServerPlayer owner = server.getPlayerList().getPlayer(ownerId);
			if (owner == null || !owner.isAlive() || owner.level() != level) {
				return true; // 시전 중 사용자가 죽거나 나가면 취소 (남은 파티클은 몇 틱 안에 저절로 사라짐)
			}
			// 이번 틱에 새로 드러난 높이 구간만 보낸다. 제자리에 떠 있는 점이라 발사 순간까지 수명을 주면
			// 같은 점을 다시 보낼 필요가 없다 (파티클 수 절약). 발사 순간에 정확히 사라진다.
			double revealFrom = age == 0 ? -1.0 : age / (double) chargeTicks;
			double revealTo = (age + 1) / (double) chargeTicks;
			effects.blade().draw(level, bladeOrigin(), forward, revealFrom, revealTo, Vec3.ZERO, chargeTicks - age);
			FxShapes.converge(level, effects.charge(), bottomCenter, forward,
					shape.width(), shape.thickness(), shape.height(),
					(int) Math.ceil(effects.charge().density()), 2.5, 10);
			age++;
			return false;
		}

		/** 2단계: 비행. 블록을 뚫고 지나가며 판정 범위 안의 대상에게 한 번씩 데미지. */
		private boolean flyTick() {
			int flyAge = age - chargeTicks;
			if (flyAge % FLY_DRAW_INTERVAL == 0) {
				drawFlying();
			}

			double step = Math.min(stepPerTick, shape.range() - traveled);
			bottomCenter = bottomCenter.add(forward.scale(step));
			traveled += step;
			spawnSpeedLines();

			float damage = context.skillDamage();
			for (LivingEntity target : SkillTargets.inOrientedBox(level, context.player(), bottomCenter, forward,
					shape.width(), shape.thickness(), shape.height())) {
				if (alreadyHit.add(target.getUUID()) && SkillTargets.hurt(context, target, damage)) {
					effects.hitSound().play(level, target.position());
				}
			}

			age++;
			return traveled >= shape.range() - 1.0E-6;
		}

		/**
		 * 지금 위치에 칼날을 그리고, 점들이 다음 그리기(또는 사거리 끝)까지 칼날과 같은 속도로 움직이게 한다.
		 * 1틱 겹치게 수명을 줘서 다시 그릴 때 깜빡이지 않게 한다.
		 */
		private void drawFlying() {
			double remaining = shape.range() - traveled;
			int ticksLeft = (int) Math.ceil(remaining / stepPerTick - 1.0E-6);
			if (ticksLeft <= 0) {
				return;
			}
			int duration = Math.min(FLY_DRAW_INTERVAL + 1, ticksLeft);
			double distance = Math.min(stepPerTick * duration, remaining);
			effects.blade().draw(level, bladeOrigin(), forward, -1.0, 1.0, forward.scale(distance), duration);
		}

		/** 검기 뒤쪽에 짧은 직선 속도선을 남긴다. */
		private void spawnSpeedLines() {
			if ((age - chargeTicks) % SPEED_LINE_INTERVAL == 0) {
				effects.blade().drawSpeedLines(level, level.getRandom(), bladeOrigin(), forward, effects.speedLines());
			}
		}
	}
}
