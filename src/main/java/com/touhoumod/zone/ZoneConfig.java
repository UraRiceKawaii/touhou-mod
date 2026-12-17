package com.touhoumod.zone;

import com.touhoumod.skill.fx.SoundFx;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 점령지 수치를 한곳에 모은 설정. 점령 시간, 보너스, 확장 속도, 게이지 모양, 소리를 여기서 바꾼다.
 * (서버 판정과 클라이언트 게이지가 모두 이 값을 쓴다.)
 */
public final class ZoneConfig {
	private ZoneConfig() {
	}

	// ===================== 모양 =====================

	// 바닥 원 반지름과 기본 점령 시간은 점령지 종류마다 다르다: {@link ZoneType} (기본 9 / 5초, 작은 6 / 4초).
	// 중심 거리(반올림) 0~반지름인 블록이 원이다 → 지름 2*반지름+1, 겹 수 반지름+1.

	/** 기둥 높이 (블록). */
	public static final int PILLAR_HEIGHT = 3;
	/** 중립 바닥, 기둥 블록. */
	public static final BlockState NEUTRAL_BLOCK = Blocks.CONCRETE.gray().defaultBlockState();

	// ===================== 점령 시도 =====================

	/**
	 * 점령 시도 가능 거리 (블록): 기둥 옆면에서 플레이어 몸 가장자리까지의 수평 거리. 기본 점령지, 작은 점령지 모두 같다.
	 * 시도를 시작할 때와, 시도 중 범위를 벗어나 취소되는 판정 모두 이 값을 쓴다 ({@link CaptureZone#inCaptureRange}).
	 */
	public static final double CAPTURE_RANGE = 2.0;
	/** 원 안 / 점령 범위로 치는 높이: 바닥 윗면에서 발까지 이 높이 이내 (블록). */
	public static final double PRESENCE_HEIGHT = 4.0;
	// 1명 기준 점령 시간: 중립 점령지는 그 점령지의 기본 점령 시간 ({@link ZoneType}), 상대 팀 점령지는 여기에 바뀐 겹당
	// {@link #CAPTURE_SECONDS_PER_ENEMY_RING}초가 더해진다 (기본 점령지 10겹 모두면 5 + 5 = 10초).
	// 여러 명이면 {@link #crowdSpeed} 배율만큼 빨라진다.

	/** 상대 팀 점령지일 때, 상대 팀 색으로 바뀐 바닥 한 겹당 추가 시간 (초). */
	public static final double CAPTURE_SECONDS_PER_ENEMY_RING = 0.5;

	/** 인원 수에 따른 속도 배율. [0] = 1명, [1] = 2명, 마지막 값 = 그 이상. 점령 시도와 바닥 확장에 같이 쓴다. */
	private static final double[] CROWD_SPEED = {1.0, 1.3, 1.5};

	public static double crowdSpeed(int players) {
		if (players <= 0) {
			return 0.0;
		}
		return CROWD_SPEED[Math.min(players, CROWD_SPEED.length) - 1];
	}

	// ===================== 바닥 확장 =====================

	/** 1명 기준 한 겹이 바뀌는 시간 (초). */
	public static final double RING_SECONDS = 1.5;

	// ===================== 표시 =====================

	/** 클라이언트에 진행률을 다시 맞춰 보내는 간격 (틱). 사이에는 클라이언트가 속도로 이어서 그린다. */
	public static final int SYNC_INTERVAL_TICKS = 10;
	/** 게이지 바닥이 기둥 꼭대기에서 떠 있는 높이 (블록). */
	public static final double GAUGE_ABOVE_PILLAR = 1.5;
	public static final double GAUGE_WIDTH = 3.0;
	public static final double GAUGE_HEIGHT = 0.3;
	/** 게이지 테두리 굵기 (블록). */
	public static final double GAUGE_BORDER = 0.035;
	/** 게이지 배경 (0xAARRGGBB, 어두운 회색 반투명). */
	public static final int GAUGE_BACKGROUND = 0xA0202020;
	/** 게이지 채움 불투명도 (0~1). 색은 점령 시도 팀 색. */
	public static final float GAUGE_FILL_ALPHA = 0.95f;
	/** 게이지 테두리 (0xAARRGGBB). */
	public static final int GAUGE_BORDER_COLOR = 0xFFFFFFFF;
	/** 게이지, 소유 표시, 빛기둥이 보이는 거리 (블록). */
	public static final double VIEW_DISTANCE = 150.0;
	/**
	 * 이 거리(블록)보다 멀면 게이지와 소유 표시를 거리에 비례해 키워서, 화면에 보이는 크기가 이 거리에서 본 크기로 유지된다.
	 */
	public static final double GAUGE_FIXED_SIZE_DISTANCE = 16.0;
	/** 점령 시도가 없을 때 띄우는 소유 표시(마름모)의 크기 (블록, 중심에서 꼭짓점까지). */
	public static final double MARKER_SIZE = 0.25;
	/** 중립 점령지 표시 색 (0xRRGGBB). */
	public static final int NEUTRAL_RGB = 0x9A9A9A;

	/** 빛기둥 가운데 굵기 (블록). 바깥 빛은 이 굵기의 BEAM_GLOW_SCALE배까지 부드럽게 퍼진다. */
	public static final double BEAM_WIDTH = 0.18;
	public static final double BEAM_GLOW_SCALE = 3.0;
	/** 멀리서도 보이도록, 거리 1블록당 늘어나는 최소 굵기 (블록). */
	public static final double BEAM_WIDTH_PER_DISTANCE = 0.004;
	/** 빛기둥 가운데 / 바깥 빛 불투명도 (0~1). */
	public static final float BEAM_CORE_ALPHA = 0.85f;
	public static final float BEAM_GLOW_ALPHA = 0.35f;
	/**
	 * 점령 시도 중 깜빡이는 주기 (틱, 20 = 1초에 한 번). 소유 색 → 시도 팀 색 → 소유 색을 부드럽게 한 번 오간다.
	 * 빛기둥, 기둥 위 이름 글자, 화면 거점 아이콘, 위쪽 현황판 아이콘이 모두 이 값을 같이 쓴다.
	 */
	public static final double BLINK_PERIOD_TICKS = 20.0;

	/**
	 * 점령 시도 중일 때 소유 색과 시도 팀 색 사이를 오가는 정도 (0 = 소유 색, 1 = 시도 팀 색).
	 * 코사인 곡선이라 끝에서 천천히 멈췄다 돌아오며, 뚝뚝 끊기지 않고 부드럽게 오간다.
	 */
	public static double blink(double gameTime) {
		return 0.5 - 0.5 * Math.cos(Math.PI * 2.0 * gameTime / BLINK_PERIOD_TICKS);
	}

	// ---------- 기둥 위 이름 글자 (A, B, C) ----------

	/** 이름 글자 가운데가 기둥 꼭대기에서 떠 있는 높이 (블록). 게이지 바는 따로 {@link #GAUGE_ABOVE_PILLAR}. */
	public static final double LABEL_ABOVE_PILLAR = 20.0;
	/** 가까이서 본 이름 글자 높이 (블록). */
	public static final double LABEL_HEIGHT = 3.0;
	/**
	 * 이 거리(블록)보다 멀면 글자를 거리에 비례해 키워서, 화면에 보이는 크기가 이 거리에서 본 크기로 유지된다
	 * (멀어져도 너무 작아지지 않게).
	 */
	public static final double LABEL_FIXED_SIZE_DISTANCE = 32.0;
	/** 이름 글자가 보이는 거리 (블록). 벽이나 블록 뒤에 있으면 가려진다. */
	public static final double LABEL_VIEW_DISTANCE = 220.0;

	// ---------- 화면 거점 아이콘 ----------

	/** 화면 위쪽에서 비워 두는 높이 (점령 현황판 자리, GUI 좌표). 아이콘은 이 아래에만 뜬다. */
	public static final int WAYPOINT_TOP_MARGIN = 38;
	/** 화면 아래쪽에서 비워 두는 높이 (핫바, 체력, 액션바, 레벨 표시 자리). */
	public static final int WAYPOINT_BOTTOM_MARGIN = 78;
	/** 화면 양옆에서 비워 두는 너비. */
	public static final int WAYPOINT_SIDE_MARGIN = 10;
	/** 아이콘 한 변 (GUI 좌표). */
	public static final int WAYPOINT_ICON_SIZE = 11;

	/** 점령지 이름 최대 글자 수 (현황 아이콘에 들어가야 하므로 짧게). */
	public static final int MAX_NAME_LENGTH = 4;

	// ===================== 소리, 이펙트 =====================

	public static final SoundFx START_SOUND = SoundFx.of(SoundEvents.NOTE_BLOCK_HAT, 0.5f, 1.6f);
	public static final SoundFx CANCEL_SOUND = SoundFx.of(SoundEvents.NOTE_BLOCK_BASS, 0.5f, 0.6f);
	/**
	 * 점령 성공음. 기둥에서 SUCCESS_SOUND_RANGE 안의 플레이어 모두에게 같은 크기로 들린다.
	 * (마인크래프트 음량은 1 이하만 실제 크기에 영향을 준다. 1보다 크면 들리는 거리만 늘어난다.)
	 */
	public static final SoundFx SUCCESS_SOUND = SoundFx.of(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.45f, 1.0f);
	public static final SoundFx SUCCESS_SOUND_2 = SoundFx.of(SoundEvents.BEACON_POWER_SELECT, 0.5f, 1.2f);
	public static final double SUCCESS_SOUND_RANGE = 48.0;
	/** 점령 성공 때 기둥 주변에 터지는 빛 줄기 수. */
	public static final int SUCCESS_PARTICLES = 140;
	/** 바닥 한 겹이 바뀔 때 올라오는 빛의 높이 (블록)와 수명 (틱). */
	public static final double RING_PARTICLE_RISE = 1.4;
	public static final int RING_PARTICLE_TICKS = 10;
	/** 상대 팀에게 뺏기며 한 겹이 회색으로 돌아갈 때: 위에서 내려앉는 빛의 색, 시작 높이 (블록), 수명 (틱). */
	public static final int RING_RELEASE_PARTICLE_RGB = 0x9A9A9A;
	public static final double RING_RELEASE_PARTICLE_DROP = 1.2;
	public static final int RING_RELEASE_PARTICLE_TICKS = 10;
}
