package com.touhoumod.respawn;

import com.touhoumod.effect.ModEffects;
import com.touhoumod.skill.DashManager;
import com.touhoumod.skill.GroundWingSkill;
import com.touhoumod.skill.GuardSkill;
import com.touhoumod.skill.SkillCasts;
import com.touhoumod.zone.ZoneCapture;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 공통 사망 정리. 생명체(플레이어, 몹)가 죽는 순간 걸려 있던 모든 상태와 강제 이동, 진행 중인 스킬을 끝낸다.
 *
 * <ul>
 *   <li>즉시 부활하는 플레이어: {@link Respawns}가 부활 텔레포트를 하기 <b>전에</b> 부른다.
 *       (스킬의 강제 이동이 부활 위치를 덮어써서 죽은 자리로 되돌려 놓지 않게)</li>
 *   <li>그 밖에 실제로 죽는 생명체(팀 없는 플레이어, 몹): 죽은 직후에 부른다.</li>
 * </ul>
 * 정리하는 것: 모드 상태 효과(행동 불가, 고정됨 등)와 모든 효과, 돌진, 충전과 내부 쿨타임, 방어 자세,
 * 그라운드 윙 같은 강제 이동(시전 중이면 중단, 끌려가거나 날아가는 중이면 그 목록에서 빠짐), 점령 시도,
 * 중력 끄기, 움직이던 속도.
 *
 * <p>새 상태 효과나 강제 이동을 만들 때의 규칙은 {@link com.touhoumod.effect.MotionGuard}에 있다:
 * <ul>
 *   <li>모드 상태 효과({@code touhoumod:*})는 여기서 모두 지워지고, 죽었거나 이번 틱에 부활한 대상에게는 다시 걸리지 않는다
 *       (StatusEffectHooksMixin). 새 효과는 따로 할 일이 없다.</li>
 *   <li>위치 고정이나 강제 이동 목록을 들고 있는 코드는 {@link #EVENT}에 정리 동작을 등록하고,
 *       위치를 옮기기 전마다 {@code MotionGuard.stillSameLife}를 확인한다.</li>
 * </ul>
 * 확인: {@code /touhou cctest <CC>|all} (CC에 걸린 채 죽어서 부활 포인트로 가는지).
 */
public final class DeathCleanup {
	@FunctionalInterface
	public interface Listener {
		/** entity가 죽었다 (즉시 부활하는 플레이어는 부활 텔레포트 직전). */
		void onDeath(LivingEntity entity);
	}

	/** 사망 정리 때 추가로 실행할 동작. */
	public static final Event<Listener> EVENT = EventFactory.createArrayBacked(Listener.class,
			listeners -> entity -> {
				for (Listener listener : listeners) {
					listener.onDeath(entity);
				}
			});

	private DeathCleanup() {
	}

	public static void register() {
		// 즉시 부활하지 않고 실제로 죽는 경우 (즉시 부활은 Respawns가 직접 부른다)
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> run(entity));
	}

	/** entity에게 걸린 상태와 강제 이동, 스킬 진행을 모두 정리한다. */
	public static void run(LivingEntity entity) {
		// 강제 이동부터 끊는다: 이후 어떤 작업도 이 대상을 옮기지 않게
		GroundWingSkill.forget(entity);
		if (entity instanceof ServerPlayer player) {
			DashManager.stop(player);
			SkillCasts.reset(player); // 충전 취소 + 내부 쿨타임 초기화
			GuardSkill.cancel(player);
			ZoneCapture.interrupt(player);
			if (player.isUsingItem()) {
				player.stopUsingItem();
			}
		}
		EVENT.invoker().onDeath(entity);

		ModEffects.clearAll(entity); // 행동 불가, 고정됨, 피해 상한, 스킬 봉인 등
		entity.removeAllEffects();
		entity.setNoGravity(false);
		entity.setDeltaMovement(Vec3.ZERO);
		entity.resetFallDistance();
	}
}
