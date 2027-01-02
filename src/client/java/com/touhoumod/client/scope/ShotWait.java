package com.touhoumod.client.scope;

import com.touhoumod.network.GunStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;

/**
 * 내 조준경 총의 다음 발사까지 남은 시간 (발사 간격 또는 장전). 핫바의 총 아이템과 조준경 아래 막대가 쓴다.
 *
 * <p>서버가 발사 판정과 같은 계산으로 매 틱 보내는 값({@link GunStatePayload#waitLeft})을 쓰고, 여기서는 틱 사이만 부드럽게 잇는다.
 * 서버가 0을 보낸 순간이 곧 쏠 수 있는 순간이라, 서버가 느려지거나 다른 아이템을 들었다 와도 어긋나지 않는다.
 */
public final class ShotWait {
	private static final double TICK_MILLIS = 50.0;
	/** 다 찬 뒤 막대가 밝은 시간 (밀리초). */
	private static final double FLASH_MILLIS = 300.0;

	private static GunStatePayload state = GunStatePayload.hidden(false);
	private static long receivedAt;
	private static long readyAt = Long.MIN_VALUE / 2;

	private ShotWait() {
	}

	/** 새 탄창 상태를 받았다. 조준 중에 발사 간격이 끝났으면 밝아지고 찰칵 소리가 난다 (본인에게만). */
	public static void update(GunStatePayload previous, GunStatePayload next) {
		state = next;
		receivedAt = Util.getMillis();
		// 마지막 한 틱이 지나 끝난 것만: 죽음, 캐릭터 변경 등으로 초기화된 것은 아니다
		boolean finished = previous.waitLeft() > 0f && !previous.reloading() && previous.waitLeft() <= previous.waitStep() * 1.5f;
		if (finished && next.visible() && next.waitLeft() <= 0f && ScopeClient.aiming()) {
			readyAt = receivedAt;
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.LEVER_CLICK, 1.7f, 0.35f));
		}
	}

	/** 남은 비율 (1 → 0). 0이면 지금 쏠 수 있다. */
	public static double left() {
		if (!state.visible() || state.waitLeft() <= 0f) {
			return 0.0;
		}
		double ticks = Math.min(1.0, (Util.getMillis() - receivedAt) / TICK_MILLIS);
		return Math.clamp(state.waitLeft() - state.waitStep() * ticks, 1.0E-4, 1.0);
	}

	/** 남은 시간이 장전 때문인지 (아니면 발사 간격). */
	public static boolean reloading() {
		return state.reloading();
	}

	/** 다 찬 직후 밝은 정도 (1 → 0). */
	public static double flash() {
		return Math.max(0.0, 1.0 - (Util.getMillis() - readyAt) / FLASH_MILLIS);
	}
}
