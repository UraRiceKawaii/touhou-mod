package com.touhoumod.match;

import com.touhoumod.skill.fx.SoundFx;
import net.minecraft.sounds.SoundEvents;

/** 점령전 게임 수치를 한곳에 모은 설정. */
public final class MatchConfig {
	private MatchConfig() {
	}

	/** 총 게임 시간 (초). */
	public static final int DURATION_SECONDS = 180;

	/** 게임 중에만 점령 시도와 바닥 확장이 진행되는지. false면 게임 밖에서도 점령할 수 있다 (연습용). */
	public static final boolean CAPTURE_ONLY_DURING_MATCH = true;

	/** 게임을 시작할 때 모든 점령지를 중립으로 초기화하는지. */
	public static final boolean RESET_ZONES_ON_START = true;

	/** 남은 시간이 이 초 이하가 되면 현황판 시간이 빨갛게 바뀌고, 매초 소리가 난다. */
	public static final int WARNING_SECONDS = 10;

	/** 클라이언트에 남은 시간을 다시 맞춰 보내는 간격 (틱). 사이에는 클라이언트가 이어서 센다. */
	public static final int SYNC_INTERVAL_TICKS = 100;

	public static final SoundFx START_SOUND = SoundFx.of(SoundEvents.RAID_HORN, 0.6f, 1.0f);
	public static final SoundFx WARNING_SOUND = SoundFx.of(SoundEvents.NOTE_BLOCK_PLING, 0.5f, 1.0f);
	public static final SoundFx END_SOUND = SoundFx.of(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 0.8f);
}
