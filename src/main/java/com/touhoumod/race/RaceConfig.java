package com.touhoumod.race;

import com.touhoumod.skill.fx.SoundFx;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** 르무엔 레이싱 수치와 소리를 모아 둔 곳. 주행 수치는 르무엔 것을 그대로 쓴다 ({@code roster/Lemuen}, {@code DriveTuning}). */
public final class RaceConfig {
	private RaceConfig() {
	}

	/** 먼저 이만큼 돌면 완주. */
	public static final int LAPS = 3;
	/** 카운트다운: 화면에 숫자가 뜨기 전 준비 시간, 숫자 (초). */
	public static final int READY_SECONDS = 2;
	public static final int COUNTDOWN_SECONDS = 3;
	/** 1등이 완주한 뒤 끝날 때까지 (초), 빨갛게 강조하고 소리가 나는 마지막 시간 (초). */
	public static final int ENDING_SECONDS = 20;
	public static final int ENDING_WARNING_SECONDS = 10;

	/** 출발 자리: 한 줄 인원, 옆과 앞뒤 간격 (블록), 출발선에서 첫 줄까지 (블록). */
	public static final int GRID_COLUMNS = 3;
	public static final double GRID_SPACING = 2.0;
	public static final double GRID_FIRST = 2.0;

	/** 몸싸움: 닿은 것으로 보는 가운데 사이 거리, 밀려나는 거리 (블록), 남는 속도 비율, 같은 상대와 다시 부딪힐 때까지 (초). */
	public static final double BUMP_RANGE = 1.3;
	public static final double BUMP_DISTANCE = 1.0;
	public static final double BUMP_SPEED_KEPT = 0.9;
	public static final double BUMP_INTERVAL_SECONDS = 1.0;

	/** 출발 부스트: GO 앞뒤로 이 시간(초) 안에 앞 키를 새로 누르면 나간다. */
	public static final double LAUNCH_WINDOW_SECONDS = 0.3;
	/** 이 시간(초) 안에 앞 키를 또 누른 것은 치지 않는다 (연타로는 나가지 않게). */
	public static final double LAUNCH_SINGLE_PRESS_SECONDS = 1.0;

	/** 벽에 새로 부딪히면 남는 속도 비율: 스치면 WALL_KEPT_GRAZE, 깊게 박을수록 WALL_KEPT_HARD에 가까워진다. */
	public static final double WALL_KEPT_GRAZE = 0.85;
	public static final double WALL_KEPT_HARD = 0.5;
	/** 벽을 계속 긁는 동안 이 속도(최고 속도 비율)까지 느려진다 (한 틱에 남는 비율은 WALL_SCRAPE_KEPT 이상). */
	public static final double WALL_SCRAPE_SPEED = 0.6;
	public static final double WALL_SCRAPE_KEPT = 0.9;
	/** 벽에서 이만큼 떨어져 있다가 닿아야 새로 부딪힌 것으로 본다 (틱). */
	public static final int WALL_HIT_GAP_TICKS = 10;

	/** 길 가운데에서 이보다 멀거나, 길바닥보다 이만큼 낮거나 높으면 트랙 밖 (블록). */
	public static final double OFF_TRACK_SIDE = 5.0;
	public static final double OFF_TRACK_BELOW = 1.5;
	public static final double OFF_TRACK_ABOVE = 3.0;
	/** 이 시간 동안 계속 거꾸로 가면 경고 (초). */
	public static final double WRONG_WAY_SECONDS = 0.75;

	/** 기록 명령어에 보여 줄 순위 수, 결과 화면이 떠 있는 시간 (초), 상태를 보내는 간격 (틱). */
	public static final int RECORD_TOP = 10;
	public static final int RESULT_SCREEN_SECONDS = 15;
	public static final int SYNC_TICKS = 4;

	/** GO부터 경기가 끝날 때까지 나오는 음악 (바닐라 음반)과 크기. */
	public static final Holder<SoundEvent> MUSIC = SoundEvents.MUSIC_DISC_PIGSTEP;
	public static final float MUSIC_VOLUME = 0.7f;

	public static final SoundFx COUNT_SOUND = SoundFx.of(SoundEvents.NOTE_BLOCK_PLING, 1.0f, 1.0f);
	public static final SoundFx GO_SOUND = SoundFx.of(SoundEvents.NOTE_BLOCK_PLING, 1.0f, 2.0f);
	public static final SoundFx LAP_SOUND = SoundFx.of(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
	public static final SoundFx BEST_LAP_SOUND = SoundFx.of(SoundEvents.PLAYER_LEVELUP, 0.8f, 1.5f);
	public static final SoundFx FINAL_LAP_SOUND = SoundFx.of(SoundEvents.BELL_BLOCK, 1.5f, 1.2f);
	public static final SoundFx FINISH_SOUND = SoundFx.of(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
	public static final SoundFx ENDING_SOUND = SoundFx.of(SoundEvents.NOTE_BLOCK_HAT, 1.0f, 1.0f);
	public static final SoundFx BUMP_SOUND = SoundFx.of(SoundEvents.ANVIL_LAND, 0.25f, 1.7f);
}
