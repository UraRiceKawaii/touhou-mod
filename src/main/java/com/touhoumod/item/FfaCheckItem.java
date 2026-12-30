package com.touhoumod.item;

import com.touhoumod.ffa.FfaPoint;
import com.touhoumod.ffa.FfaTools;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/**
 * "개인전 거점 확인" / "개인전 부활 지점 확인" 아이템 (관리자). 우클릭하면 다음 위치로, 웅크리고 우클릭하면 이전 위치로
 * 순간이동한다 ({@link FfaTools#cycle}). 허공, 블록, 플레이어 어디를 보고 눌러도 된다 (블록, 엔티티 우클릭이 처리되지
 * 않으면 아이템 사용으로 이어진다). 들고 있으면 이 종류의 위치가 벽 너머로 번호와 함께 보인다 (클라이언트).
 */
public class FfaCheckItem extends Item {
	private final FfaPoint.Kind kind;

	public FfaCheckItem(Properties properties, FfaPoint.Kind kind) {
		super(properties);
		this.kind = kind;
	}

	public FfaPoint.Kind kind() {
		return kind;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer serverPlayer) {
			FfaTools.cycle(serverPlayer, kind, serverPlayer.isShiftKeyDown() ? -1 : 1);
		}
		return InteractionResult.SUCCESS;
	}
}
