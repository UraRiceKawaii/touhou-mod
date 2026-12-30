package com.touhoumod.team;

import com.touhoumod.match.ModeState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * 적, 아군 판정. <b>모든 스킬, 투사체, CC, 투명화, 효과음, UI는 이 클래스로만 적과 아군을 가른다.</b>
 * 서버와 클라이언트 모두에서 쓸 수 있다 (클라이언트는 서버가 보낸 게임 방식과 참가자로 판정).
 *
 * <ul>
 *   <li><b>팀전</b>: 같은 팀이면 아군, 서로 다른 팀이면 적 ({@link Teams}). 팀이 없으면 누구와도 적도 아군도 아니다.</li>
 *   <li><b>개인전</b>: 참가자끼리는 모두 적. 아군은 자기 자신뿐. 참가하지 않은 사람은 누구와도 적도 아군도 아니다.</li>
 *   <li>플레이어가 아닌 엔티티(몹 등)는 누구와도 적도 아군도 아니다.</li>
 * </ul>
 */
public final class Relations {
	private Relations() {
	}

	/** 지금 게임에 참가 중인지 (팀전: 팀이 있음, 개인전: 참가자). 관전 여부는 따로 본다. */
	public static boolean isPlaying(Entity entity) {
		if (!(entity instanceof Player player)) {
			return false;
		}
		ModeState state = ModeState.of(entity.level().isClientSide());
		return state.isFfa() ? state.participates(player.getUUID()) : Teams.get(player) != null;
	}

	/**
	 * 같은 편인지 (아군끼리는 평타, 스킬, 궁극기가 맞지 않고, 회복, 보호, 버프 공유를 받는다).
	 * 팀전: 둘 다 팀이 있고 같은 팀 (자기 자신도 팀이 있으면 아군). 개인전: 참가자 자기 자신만.
	 */
	public static boolean isAlly(Entity a, Entity b) {
		if (a == null || b == null) {
			return false;
		}
		if (ModeState.of(a.level().isClientSide()).isFfa()) {
			return same(a, b) && isPlaying(a);
		}
		return Teams.allied(a, b);
	}

	/** 서로 적인지 (킬, 어시스트, 기여도, 점수가 쌓이는 상대). */
	public static boolean isEnemy(Entity a, Entity b) {
		if (a == null || b == null) {
			return false;
		}
		if (ModeState.of(a.level().isClientSide()).isFfa()) {
			return !same(a, b) && isPlaying(a) && isPlaying(b);
		}
		return Teams.enemies(a, b);
	}

	private static boolean same(Entity a, Entity b) {
		return a == b || a.getUUID().equals(b.getUUID());
	}
}
