package com.touhoumod.effect;

import com.touhoumod.match.MatchEvents;
import com.touhoumod.respawn.DeathCleanup;
import com.touhoumod.skill.DashManager;
import com.touhoumod.skill.GroundWingSkill;
import com.touhoumod.skill.PanoramaShotSkill;
import com.touhoumod.skill.SkillCasts;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * 띄워짐({@link ModEffects#LAUNCHED}) 걸기. 여러 캐릭터의 스킬이 같이 쓸 수 있다.
 *
 * <p>위로 솟구쳤다가 떨어져 <b>땅에 닿을 때까지</b> 스킬과 궁극기를 쓸 수 없다. 평타와 시야 전환은 되고, 공중 이동은 평소의
 * {@link ModEffects#LAUNCHED_AIR_SPEED}배다. 걸리는 순간 충전, 유지형 스킬, 돌진, 점령 시도가 끊긴다.
 * 위치를 옮기지 않고 속도만 한 번 주므로 천장과 벽에는 자연스럽게 막힌다.
 */
public final class Launches {
	/** 땅을 떠난 적이 없을 때(천장이 바로 위 등) 착지로 보기까지의 틱. */
	private static final int STUCK_TICKS = 20;
	/** 안전장치: 이 틱이 지나면 무조건 푼다. */
	private static final int MAX_TICKS = 200;

	private static final class Flight {
		final int life;
		int age;
		boolean airborne;

		Flight(int life) {
			this.life = life;
		}
	}

	private static final Map<LivingEntity, Flight> FLIGHTS = new HashMap<>();

	private Launches() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> tick());
		DeathCleanup.EVENT.register(FLIGHTS::remove);
		ServerPlayerEvents.LEAVE.register(FLIGHTS::remove);
		ServerPlayerEvents.JOIN.register(player -> player.removeEffect(ModEffects.LAUNCHED)); // 효과는 저장되므로
		MatchEvents.STARTED.register(server -> releaseAll());
		MatchEvents.ENDED.register((server, winner, forced) -> releaseAll());
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> releaseAll());
	}

	/**
	 * height블록 높이까지 띄운다. 면역(슈퍼아머 등)이거나 고정된 대상(궁극기 시전, 방어 자세 등)은 뜨지 않는다.
	 * 속박된 대상은 뜨고, 속박은 남은 시간만큼 유지된다.
	 */
	public static boolean apply(LivingEntity target, double height) {
		if (!MotionGuard.canCrowdControl(target) || target.hasEffect(ModEffects.ROOTED)
				|| target.hasEffect(ModEffects.PHOTO_FREEZE) || target.hasEffect(ModEffects.REVIVING)
				|| target.isPassenger()) {
			return false;
		}
		if (target instanceof ServerPlayer player) {
			SkillCasts.cancelCharge(player);
			SkillCasts.interruptChannel(player);
			DashManager.stop(player);
			GroundWingSkill.interrupt(player);
			PanoramaShotSkill.cancelCameraMode(player);
		}
		ModEffects.applyUntilRemoved(target, ModEffects.LAUNCHED);
		if (!target.hasEffect(ModEffects.LAUNCHED)) {
			return false;
		}
		FLIGHTS.put(target, new Flight(MotionGuard.life(target)));
		target.setDeltaMovement(0.0, speedFor(height), 0.0);
		target.resetFallDistance();
		target.needsSync = true;
		target.syncVelocity = true; // 플레이어의 움직임은 클라이언트가 계산하므로 속도를 보내 준다
		return true;
	}

	/** 처음 속도 v로 뛰어오르면 닿는 높이 (바닐라 중력 0.08, 공기 저항 0.98). */
	private static double reach(double v) {
		double height = 0.0;
		while (v > 0.0) {
			height += v;
			v = (v - 0.08) * 0.98;
		}
		return height;
	}

	private static double speedFor(double height) {
		double low = 0.0;
		double high = 10.0;
		for (int i = 0; i < 40; i++) {
			double middle = (low + high) / 2.0;
			if (reach(middle) < height) {
				low = middle;
			} else {
				high = middle;
			}
		}
		return high;
	}

	private static void tick() {
		FLIGHTS.entrySet().removeIf(entry -> {
			LivingEntity target = entry.getKey();
			Flight flight = entry.getValue();
			if (target.isRemoved() || !target.hasEffect(ModEffects.LAUNCHED)) {
				return true;
			}
			flight.age++;
			flight.airborne |= !target.onGround();
			boolean landed = target.onGround() && (flight.airborne || flight.age >= STUCK_TICKS);
			boolean floating = flight.age > 5 && (target.isInWater() || target.onClimbable() || target.isPassenger());
			if (landed || floating || flight.age >= MAX_TICKS || !MotionGuard.stillSameLife(target, flight.life)) {
				target.removeEffect(ModEffects.LAUNCHED);
				return true;
			}
			return false;
		});
	}

	private static void releaseAll() {
		for (LivingEntity target : List.copyOf(FLIGHTS.keySet())) {
			target.removeEffect(ModEffects.LAUNCHED);
		}
		FLIGHTS.clear();
	}
}
