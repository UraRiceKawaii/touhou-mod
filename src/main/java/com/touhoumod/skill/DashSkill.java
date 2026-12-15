package com.touhoumod.skill;

import com.touhoumod.network.LandingPreviewPayload;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.util.Ticks;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/**
 * 모든 캐릭터가 같이 쓰는 공통 돌진.
 * 방향과 거리는 {@link DashTargeting} 규칙(땅/공중, 시선, 커서가 가리키는 지점)으로 정하고,
 * 이동 중 벽이나 땅에 막히면 그 자리에서 멈춘다. 이동 중에는 중력이 없다.
 * 공중 돌진은 땅에 닿기 전까지 한 번만 쓸 수 있다 ({@link DashManager#canDash}).
 * {@link #then(AreaDamageSkill)}으로 도착 지점 효과를 이어 붙일 수 있다.
 * 충전 스킬로 쓰면 {@link #charged(double)}로 충전 정도에 따라 사거리가 늘어난다.
 */
public class DashSkill implements Skill {
	/** 바닐라 걷기 속도 (초당 블록). 속도 배율 1.0 = 이 속도. */
	public static final double VANILLA_WALK_SPEED = 4.317;
	/** 이보다 짧은 돌진은 발동하지 않는다 (후딜도 없음). */
	private static final double MIN_DISTANCE = 0.1;

	/** 돌진 이펙트 설정. */
	public record Effects(SoundFx startSound, ParticleFx trail) {
		public static final Effects DEFAULT = new Effects(
				SoundFx.of(SoundEvents.BREEZE_JUMP, 0.8f, 1.2f),
				ParticleFx.of(ParticleTypes.CLOUD, 3.0));
	}

	/** 돌진이 끝난 뒤 이어지는 동작. bodyCenter는 도착 시 몸 중심 위치. */
	@FunctionalInterface
	public interface Followup {
		void run(SkillContext context, Vec3 bodyCenter);
	}

	private final double maxRange;
	/** 충전 0일 때 사거리. 충전 스킬이 아니면 maxRange와 같다. */
	private final double minRange;
	private final double speedMultiplier;
	private final DashTargeting.EntityMode entityMode;
	private final Effects effects;
	private final Followup followup;
	/** 도착 후 범위 공격 반경 (충전 중 미리보기에 쓴다). 없으면 0. */
	private final double areaRadius;

	/**
	 * @param maxRange        최대 사거리(블록)
	 * @param speedMultiplier 속도 배율 (1.0 = 바닐라 걷기 속도)
	 * @param entityMode      커서가 생명체를 가리킬 때: 앞에서 멈춤 / 통과 / 무시
	 */
	public DashSkill(double maxRange, double speedMultiplier, DashTargeting.EntityMode entityMode) {
		this(maxRange, speedMultiplier, entityMode, Effects.DEFAULT);
	}

	public DashSkill(double maxRange, double speedMultiplier, DashTargeting.EntityMode entityMode, Effects effects) {
		this(maxRange, maxRange, speedMultiplier, entityMode, effects, null, 0.0);
	}

	private DashSkill(double maxRange, double minRange, double speedMultiplier, DashTargeting.EntityMode entityMode,
			Effects effects, Followup followup, double areaRadius) {
		this.maxRange = maxRange;
		this.minRange = minRange;
		this.speedMultiplier = speedMultiplier;
		this.entityMode = entityMode;
		this.effects = effects;
		this.followup = followup;
		this.areaRadius = areaRadius;
	}

	/** 돌진이 끝난 지점(몸 중심)에서 범위 공격을 한다. */
	public DashSkill then(AreaDamageSkill area) {
		return new DashSkill(maxRange, minRange, speedMultiplier, entityMode, effects, area::strike, area.radius());
	}

	/** 돌진이 끝난 뒤 임의의 동작을 실행한다. */
	public DashSkill then(Followup next) {
		return new DashSkill(maxRange, minRange, speedMultiplier, entityMode, effects, next, 0.0);
	}

	/**
	 * 충전 스킬용: 바로 떼면 minRange, 최대 충전이면 maxRange 블록까지 (사이는 충전 정도에 비례).
	 * 충전 중에는 시전자 화면에만 실제로 도착할 위치와 범위 공격 범위가 바닥에 보인다.
	 */
	public DashSkill charged(double minRange) {
		return new DashSkill(maxRange, minRange, speedMultiplier, entityMode, effects, followup, areaRadius);
	}

	/** 충전 정도(0~1)에 따른 사거리. */
	public double range(double charge) {
		double t = Math.max(0.0, Math.min(1.0, charge));
		return minRange + (maxRange - minRange) * t;
	}

	@Override
	public boolean canStart(ServerPlayer player) {
		return !player.isPassenger() && DashManager.canDash(player);
	}

	@Override
	public boolean busy(ServerPlayer player) {
		return DashManager.isDashing(player);
	}

	@Override
	public void preview(SkillContext context) {
		ServerPlayer player = context.player();
		if (!ServerPlayNetworking.canSend(player, LandingPreviewPayload.TYPE)) {
			return;
		}
		DashTargeting.Plan plan = DashTargeting.plan(player, range(context.charge()), entityMode);
		Vec3 landing = DashManager.landing(player, plan.direction(), plan.distance());
		// 범위가 없는 돌진은 도착 지점만 작게 표시
		double radius = areaRadius > 0.0 ? areaRadius : 0.5;
		ServerPlayNetworking.send(player, new LandingPreviewPayload(landing, radius));
	}

	@Override
	public void endPreview(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, LandingPreviewPayload.TYPE)) {
			ServerPlayNetworking.send(player, LandingPreviewPayload.hide());
		}
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		DashTargeting.Plan plan = DashTargeting.plan(player, range(context.charge()), entityMode);
		if (plan.distance() < MIN_DISTANCE) {
			return false;
		}

		double blocksPerTick = VANILLA_WALK_SPEED * speedMultiplier / Ticks.PER_SECOND;
		DashManager.Request request = new DashManager.Request(plan.direction(), plan.distance(), blocksPerTick,
				effects.trail(),
				followup == null ? null : feet -> followup.run(context,
						feet.add(0.0, player.getBbHeight() / 2.0, 0.0)));

		if (!DashManager.start(player, request)) {
			return false; // 바로 앞이 막혀 있거나 공중 돌진을 이미 썼으면 발동하지 않음 (후딜도 없음)
		}
		effects.startSound().play(context.level(), player.position());
		return true;
	}
}
