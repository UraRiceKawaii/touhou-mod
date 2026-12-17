package com.touhoumod.skill;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 바닥 조준 (하타테 포커스 샷, 캡처 샷 등): 커서 방향으로 블록만 맞는 광선을 쏴서 바닥(블록 윗면)을 찾는다.
 * 플레이어와 몹은 무시하고 그 뒤의 블록까지 찍는다 (상대 발밑을 조준할 수 있게).
 */
public final class FloorAim {
	private FloorAim() {
	}

	/**
	 * 조준한 바닥 위치 (블록 윗면 위의 점). 사거리 안에 블록이 없거나, 맞은 면이 윗면이 아니면(벽, 천장) null.
	 *
	 * @param range 사거리 (블록, 눈에서)
	 */
	public static Vec3 aim(ServerPlayer player, double range) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getViewVector(1.0f).normalize().scale(range));
		BlockHitResult hit = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, player));
		if (hit.getType() != HitResult.Type.BLOCK || hit.getDirection() != Direction.UP) {
			return null;
		}
		return hit.getLocation();
	}
}
