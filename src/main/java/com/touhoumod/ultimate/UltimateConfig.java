package com.touhoumod.ultimate;

import com.touhoumod.skill.fx.SoundFx;
import net.minecraft.sounds.SoundEvents;

/**
 * 궁극기 게이지 수치를 한곳에 모아 둔 설정. 숫자만 바꾸면 된다.
 * 캐릭터별 최대치는 캐릭터 정의의 {@code .ultimateGauge(...)}로 정한다 (없으면 {@link #DEFAULT_MAX_GAUGE}).
 */
public final class UltimateConfig {
	/** 캐릭터 정의에서 따로 정하지 않았을 때의 게이지 최대치. */
	public static final int DEFAULT_MAX_GAUGE = 100;

	/** 우리 팀이 소유한 점령지 바닥 원 안에 서 있을 때 1초에 차는 양. */
	public static final double CHARGE_PER_SECOND = 5.0;

	/** 게이지가 가득 찼을 때 그 플레이어에게만 들리는 짧은 효과음. */
	public static final SoundFx READY_SOUND = SoundFx.of(SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 1.4f);
	public static final SoundFx READY_SOUND_2 = SoundFx.of(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f, 1.2f);

	/** 아이템 내구도 바 자리에 그리는 게이지 색 (차는 중 / 가득 참). */
	public static final int ITEM_BAR_COLOR = 0x5AC8FF;
	public static final int ITEM_BAR_READY_COLOR = 0xFFD84A;

	private UltimateConfig() {
	}
}
