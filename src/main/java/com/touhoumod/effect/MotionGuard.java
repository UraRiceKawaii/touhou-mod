package com.touhoumod.effect;

import com.touhoumod.respawn.DeathCleanup;
import com.touhoumod.respawn.Respawns;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * 상태 효과(CC)와 강제 이동의 공통 안전 검사. 죽음, 부활과 겹쳐서 부활 위치를 덮어쓰지 않게 한다.
 *
 * <p>규칙 (새 CC, 강제 이동을 만들 때 모두 이것을 쓴다):
 * <ol>
 *   <li><b>걸기 전에</b> {@link #canAffect}: 죽었거나 이번 틱에 부활한 대상에게는 걸지 않는다.
 *       (그 공격으로 죽어 부활한 플레이어에게, 공격 뒤에 이어서 거는 기절, 속박, 끌어당기기 등이 부활 지점에서 걸리지 않게)
 *       모드 상태 효과({@code touhoumod:*})는 {@code StatusEffectHooksMixin}이 자동으로 막으므로 따로 검사하지 않아도 된다.</li>
 *   <li><b>CC와 강제 이동은</b> {@link #canCrowdControl}: 위 조건에 더해, 면역(슈퍼아머 등)인 대상에게는 걸지 않는다.</li>
 *   <li><b>위치를 고정하거나 옮길 때</b>: 시작할 때 {@link #life}를 기억해 두고, 매 틱 {@link #stillSameLife}가 false면
 *       아무것도 하지 않고(옮기지 않고) 그 고정, 이동을 버린다.</li>
 *   <li><b>죽을 때 풀기</b>: 고정 위치나 강제 이동 목록을 들고 있는 코드는 {@link DeathCleanup#EVENT}에 정리 동작을 등록한다.
 *       공통 사망 정리({@link DeathCleanup#run})는 부활 텔레포트 <b>전에</b> 그것들을 모두 부르고, 모든 상태 효과를 지우고,
 *       중력과 속도를 초기화한다.</li>
 * </ol>
 */
public final class MotionGuard {
	private MotionGuard() {
	}

	/** target에게 상태 효과, 강제 이동, 위치 고정을 새로 걸어도 되는지: 살아 있고, 이번 틱에 부활하지 않았음. */
	public static boolean canAffect(LivingEntity target) {
		return target.isAlive() && !target.isRemoved() && !Respawns.justRevived(target);
	}

	/**
	 * target에게 CC나 강제 이동을 걸어도 되는지: {@link #canAffect}이고, CC에 면역이 아님.
	 * CC를 거는 함수, 끌어당기기, 붙잡기는 모두 이것을 확인한다.
	 */
	public static boolean canCrowdControl(LivingEntity target) {
		return canAffect(target) && !isImmune(target);
	}

	/**
	 * CC, 슬로우(텐시의 눈), 강제 이동에 면역인지 (호시노: 방어태세 강화의 슈퍼아머, 집중 돌파의 준비부터 착륙까지, 텐시: 비상천 시전,
	 * 르무엔: 휠체어 주행의 슈퍼아머, 강제적인 추모 시전).
	 */
	public static boolean isImmune(LivingEntity target) {
		return target.hasEffect(ModEffects.SUPER_ARMOR) || target.hasEffect(ModEffects.BREAKTHROUGH);
	}

	/** 지금 생명 번호 (플레이어는 부활할 때마다 바뀐다, 몹은 항상 0). 위치 고정, 강제 이동을 시작할 때 기억해 둔다. */
	public static int life(LivingEntity target) {
		return target instanceof ServerPlayer player ? Respawns.life(player.getUUID()) : 0;
	}

	/**
	 * 고정, 강제 이동을 시작한 그 생명 그대로인지: 살아 있고, 그 사이 부활하지 않았고, 이번 틱에 부활하지도 않았음.
	 * false면 위치를 건드리지 말고 그 고정, 이동을 버린다.
	 */
	public static boolean stillSameLife(LivingEntity target, int life) {
		return canAffect(target) && life(target) == life;
	}
}
