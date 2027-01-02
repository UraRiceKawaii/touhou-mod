package com.touhoumod.client.fx;

import com.touhoumod.effect.HiddenBodies;
import com.touhoumod.team.Relations;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.team.Teams;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * 투명화({@link ModEffects#INVISIBLE}) 클라이언트 판정. 누가 투명화 중인지는 서버가 {@code StatusMarkers}로 알려 준다.
 * <ul>
 *   <li>상대 팀(같은 팀이 아닌 플레이어) 화면: 통째로 그리지 않는다 (몸, 들고 있는 아이템, 이름표, 그림자, 몸 주변 표시).
 *       질주 파티클도 나오지 않는다. ({@code EntityInvisibilityMixin}, {@code EntityRenderHideMixin})</li>
 *   <li>같은 팀과 본인 화면: 바닐라 "투명한 팀원 보기"처럼 반투명.</li>
 *   <li>관전자는 다 보인다.</li>
 *   <li>몸이 사라진 상태({@link HiddenBodies}, 집중 돌파)는 본인, 같은 팀, 관전자까지 모두에게 숨긴다.</li>
 * </ul>
 */
public final class InvisibleClient {
	private InvisibleClient() {
	}

	/** 클라이언트에서 이 엔티티가 투명화 중인지. */
	public static boolean isMarked(Entity entity) {
		return entity instanceof LivingEntity && entity.level().isClientSide()
				&& (HiddenBodies.hidden(entity) || StatusMarkersClient.holders(ModEffects.INVISIBLE).contains(entity.getId()));
	}

	/** viewer 화면에서 숨겨야 하는지 (투명화 중이고 viewer가 같은 팀이 아님). */
	public static boolean hiddenFrom(Entity entity, Player viewer) {
		if (HiddenBodies.hidden(entity)) {
			return true;
		}
		return viewer != null && viewer != entity && !viewer.isSpectator() && isMarked(entity)
				&& !Relations.isAlly(entity, viewer);
	}

	/** 내 화면에서 숨겨야 하는지. */
	public static boolean hiddenFromMe(Entity entity) {
		return hiddenFrom(entity, Minecraft.getInstance().player);
	}
}
