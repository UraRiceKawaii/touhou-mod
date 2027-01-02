package com.touhoumod.effect;

import com.touhoumod.team.Relations;
import com.touhoumod.team.Teams;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * 투명화({@link ModEffects#INVISIBLE}) 걸기와 풀기. 여러 캐릭터의 스킬이 같이 쓴다.
 *
 * <ul>
 *   <li>상대 팀(같은 팀이 아닌 모든 플레이어) 화면: 몸, 들고 있는 아이템, 이름표, 몸 주변 표시, 질주 파티클이 보이지 않는다
 *       (클라이언트 {@code EntityInvisibilityMixin}, {@code EntityRenderHideMixin}). 발소리도 들리지 않는다
 *       ({@code InvisibleStepsMixin}). 위치 표시 바(바닐라 로케이터 바)에도 나오지 않는다 ({@code InvisibleTraceMixin}).</li>
 *   <li>같은 팀 화면과 본인 화면: 바닐라 "투명한 팀원 보기"처럼 반투명하게 보인다.</li>
 *   <li>상대가 가까이 오면 그 상대 화면에만 아주 희미한 아지랑이가 보인다 (클라이언트 {@code InvisibleHaze}).</li>
 *   <li>몸이 안 보일 뿐 맞기는 한다 (감으로 그 자리를 때리면 맞음).</li>
 * </ul>
 * 누가 투명화 중인지는 {@link StatusMarkers}가 모든 클라이언트에 알린다. 죽으면 공통 사망 정리로 풀린다.
 */
public final class Invisibility {
	private Invisibility() {
	}

	/** 풀 때까지({@link #release}) 투명화한다. */
	public static void apply(ServerPlayer player) {
		if (player.hasEffect(ModEffects.INVISIBLE)) {
			return;
		}
		ModEffects.applyUntilRemoved(player, ModEffects.INVISIBLE);
		refreshWaypoint(player);
	}

	/** 투명화를 푼다. */
	public static void release(ServerPlayer player) {
		if (player.removeEffect(ModEffects.INVISIBLE)) {
			refreshWaypoint(player);
		}
	}

	public static boolean isInvisible(LivingEntity entity) {
		return entity.hasEffect(ModEffects.INVISIBLE);
	}

	/**
	 * viewer에게 숨겨야 하는지 (서버 판정: 투명화 중이고 viewer가 같은 팀이 아님, 관전자는 다 보임).
	 * 클라이언트 판정은 StatusMarkers 목록으로 따로 한다.
	 */
	public static boolean hiddenFrom(LivingEntity entity, Entity viewer) {
		if (HiddenBodies.hidden(entity)) {
			return viewer != entity; // 몸이 사라진 상태: 같은 팀과 관전자에게도
		}
		return isInvisible(entity) && viewer != entity && !Relations.isAlly(entity, viewer)
				&& !(viewer instanceof Player p && p.isSpectator());
	}

	/** 서버에서, 투명화 중이라 발소리를 내지 않아야 하는지 (InvisibleStepsMixin). */
	public static boolean silentOnServer(Entity entity) {
		return !entity.level().isClientSide() && entity instanceof LivingEntity living
				&& (isInvisible(living) || HiddenBodies.hidden(living));
	}

	/** 위치 표시 바 연결을 다시 만든다 (투명화가 바뀌면 상대에게 보이고 안 보이게). */
	static void refreshWaypoint(ServerPlayer player) {
		if (player.level() instanceof ServerLevel level) {
			level.getWaypointManager().remakeConnections(player);
		}
	}
}
