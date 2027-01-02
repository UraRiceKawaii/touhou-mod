package com.touhoumod.client.view;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraEntityRenderState;
import net.minecraft.world.entity.LivingEntity;

/**
 * 맞았을 때의 화면 흔들림을 0.5초에 한 번으로 줄인다. 바닐라는 맞을 때마다 처음부터 다시 흔들어서, 총알을 연속으로 맞으면
 * 화면이 계속 떨린다. 피격 소리와 몸이 빨개지는 표시({@code hurtTime})는 건드리지 않는다.
 */
public final class HurtShake {
	/** 한 번 흔들리는 시간이자 다시 흔들리기까지의 간격 (틱, 0.5초). */
	private static final int TICKS = 10;

	/** 지금 흔들리는 카메라의 주인과, 흔들리기 시작한 그 엔티티의 틱. */
	private static LivingEntity shaken;
	private static int startedAt;

	private HurtShake() {
	}

	/** entity가 맞았다. 화면의 주인이고 지난번 흔들림이 끝났으면 새로 흔든다. */
	public static void hit(LivingEntity entity) {
		if (entity == Minecraft.getInstance().getCameraEntity() && remaining(entity) <= 0) {
			shaken = entity;
			startedAt = entity.tickCount;
		}
	}

	/** 바닐라가 정한 흔들림 시간을 이 규칙의 시간으로 바꾼다. */
	public static void apply(LivingEntity entity, CameraEntityRenderState state, float partialTick) {
		state.hurtDuration = TICKS;
		state.hurtTime = remaining(entity) - partialTick;
	}

	private static int remaining(LivingEntity entity) {
		int age = entity.tickCount - startedAt;
		return entity == shaken && age >= 0 ? Math.max(0, TICKS - age) : 0;
	}
}
