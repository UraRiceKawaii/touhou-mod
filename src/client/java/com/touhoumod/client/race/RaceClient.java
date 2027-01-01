package com.touhoumod.client.race;

import com.touhoumod.client.drive.DriveClient;
import com.touhoumod.network.RaceEventPayload;
import com.touhoumod.network.RaceStatePayload;
import com.touhoumod.network.RaceStatePayload.Phase;
import com.touhoumod.race.RaceConfig;
import com.touhoumod.race.RaceTrack;
import com.touhoumod.util.Ticks;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 내가 나간 레이싱의 상황 ({@link RaceStatePayload})과, 내 휠체어에 주는 영향: 출발 전 멈춤, 매끄러운 벽, 몸싸움.
 *
 * <p>벽은 블록이 아니라 {@link RaceTrack}의 곡선으로 막는다: 블록으로 만든 곡선 벽은 계단 모양이라 걸리기 때문이다.
 * 휠체어는 벽 블록 바로 앞에서 곡선을 따라 미끄러진다.
 */
public final class RaceClient {
	/** 직전 위치에서 앞뒤로 이만큼만 길을 찾는다 (블록). */
	private static final double SEARCH = 8.0;
	/** 밀려나는 거리를 나누어 움직이는 틱 수. */
	private static final int BUMP_TICKS = 4;

	private static final int LONG_AGO = 1000;

	private static RaceStatePayload state = RaceStatePayload.NONE;
	/** 마지막 상태를 받은 뒤 지난 틱. */
	private static int since;
	/** 마지막으로 찾은 내 위치 (길을 따라 나아간 거리), 모르면 NaN. */
	private static double spot = Double.NaN;

	private static Vec3 push = Vec3.ZERO;
	private static int pushTicks;

	/** 마지막으로 벽에 닿은 뒤 지난 틱. */
	private static int sinceWall = RaceConfig.WALL_HIT_GAP_TICKS;

	/** 출발 부스트: 마지막으로 앞 키를 새로 누른 뒤 지난 틱, 그 누름이 연타가 아닌지, GO 뒤 지난 틱, 이미 썼는지. */
	private static int sincePress = LONG_AGO;
	private static boolean singlePress;
	private static int sinceGo;
	private static boolean launched;
	private static int launchTicks;

	/** 화면 가운데 위 알림: 마지막 랩 시간과 최고 기록인지, 마지막 바퀴. */
	private static int lapTime = -1;
	private static boolean lapBest;
	private static int lapTicks;
	private static int finalLapTicks;
	private static int goTicks;

	private RaceClient() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(RaceStatePayload.TYPE, (payload, context) -> accept(payload));
		ClientPlayNetworking.registerGlobalReceiver(RaceEventPayload.TYPE, (payload, context) -> accept(payload));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			since++;
			lapTicks = Math.max(0, lapTicks - 1);
			finalLapTicks = Math.max(0, finalLapTicks - 1);
			goTicks = Math.max(0, goTicks - 1);
			launchTicks = Math.max(0, launchTicks - 1);
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(
				() -> accept(RaceStatePayload.NONE)));
	}

	private static void accept(RaceStatePayload payload) {
		if (state.phase() == Phase.COUNTDOWN && payload.phase() == Phase.RUNNING) {
			goTicks = 20;
			RaceMusic.start();
		}
		state = payload;
		since = 0;
		if (payload.phase() == Phase.NONE) {
			spot = Double.NaN;
			push = Vec3.ZERO;
			pushTicks = lapTicks = finalLapTicks = goTicks = launchTicks = sinceGo = 0;
			sincePress = LONG_AGO;
			launched = false;
			sinceWall = RaceConfig.WALL_HIT_GAP_TICKS;
			RaceMusic.stopMusic();
		}
	}

	private static void accept(RaceEventPayload event) {
		switch (event.kind()) {
			case PLACE -> {
				spot = Double.NaN;
				pushTicks = 0;
				DriveClient.place(event.a());
			}
			case BUMP -> {
				if (DriveClient.driving()) {
					push = new Vec3(event.a() / BUMP_TICKS, 0.0, event.b() / BUMP_TICKS);
					pushTicks = BUMP_TICKS;
					DriveClient.bumped(RaceConfig.BUMP_SPEED_KEPT);
				}
			}
			case LAP -> {
				lapTime = Math.round(event.a());
				lapBest = event.b() > 0f;
				lapTicks = 70;
			}
			case FINAL_LAP -> finalLapTicks = 60;
		}
	}

	// ===================== 주행 =====================

	/** 내가 경기에 나가 있는지 (완주하고 관전하는 동안 포함). */
	public static boolean active() {
		return state.phase() != Phase.NONE;
	}

	/** GO 전이라 움직일 수 없는지. */
	public static boolean holding() {
		return state.phase() == Phase.COUNTDOWN;
	}

	/**
	 * 출발 부스트를 쓸 때인지. 경기 중 매 틱 한 번 부른다.
	 *
	 * @param pressed 이번 틱에 앞 키를 새로 눌렀는지
	 * @param held    앞 키를 누르고 있는지
	 */
	public static boolean launches(boolean pressed, boolean held) {
		sincePress = Math.min(LONG_AGO, sincePress + 1);
		if (pressed) {
			singlePress = sincePress > Ticks.fromSeconds(RaceConfig.LAUNCH_SINGLE_PRESS_SECONDS);
			sincePress = 0;
		}
		if (holding() || launched) {
			return false;
		}
		int window = Ticks.fromSeconds(RaceConfig.LAUNCH_WINDOW_SECONDS);
		// GO 전에 눌렀으면 GO가 된 틱에, 뒤에 눌렀으면 누른 틱에 나간다
		boolean go = held && singlePress && (sinceGo == 0 ? sincePress <= window : pressed && sinceGo <= window);
		sinceGo++;
		if (go) {
			launched = true;
			launchTicks = 30;
		}
		return go;
	}

	/** 이번 틱에 몸싸움으로 밀릴 거리. 부를 때마다 한 틱씩 줄어든다. */
	public static Vec3 takePush() {
		if (pushTicks <= 0) {
			return Vec3.ZERO;
		}
		pushTicks--;
		return push;
	}

	/**
	 * 벽에 닿은 틱에 남을 속도 비율. 새로 부딪히면 벽 쪽으로 향한 만큼 크게, 계속 긁으면 조금씩 줄어든다.
	 *
	 * @param wanted 가려던 이동
	 * @param moved  벽에 막혀 줄어든 이동
	 * @param pace   지금 속도 (최고 속도 비율)
	 */
	public static double wallKept(Vec3 wanted, Vec3 moved, double pace) {
		boolean hit = sinceWall >= RaceConfig.WALL_HIT_GAP_TICKS;
		sinceWall = 0;
		if (hit) {
			double length = wanted.horizontalDistance();
			double depth = length < 1.0E-6 ? 0.0 : Math.min(1.0, wanted.subtract(moved).horizontalDistance() / length);
			return Mth.lerp(depth, RaceConfig.WALL_KEPT_GRAZE, RaceConfig.WALL_KEPT_HARD);
		}
		return pace > RaceConfig.WALL_SCRAPE_SPEED
				? Math.max(RaceConfig.WALL_SCRAPE_KEPT, RaceConfig.WALL_SCRAPE_SPEED / pace) : 1.0;
	}

	/** 벽에 닿지 않은 틱. */
	public static void clearOfWall() {
		sinceWall++;
	}

	/** pos에서 move만큼 갈 때 벽을 넘지 않게 줄인 이동. 벽에 닿지 않으면 move 그대로. */
	public static Vec3 limit(Vec3 pos, Vec3 move) {
		RaceTrack track = RaceTrack.get();
		double x = pos.x - state.originX() - 0.5;
		double z = pos.z - state.originZ() - 0.5;
		if (Double.isNaN(spot)) {
			spot = track.locate(x, pos.y - state.originY(), z).s();
		}
		RaceTrack.Spot next = track.project(x + move.x, z + move.z, spot, SEARCH);
		spot = next.s();
		if (Math.abs(next.side()) <= RaceTrack.DRIVE_LIMIT) {
			return move;
		}
		double side = Math.copySign(RaceTrack.DRIVE_LIMIT, next.side());
		return new Vec3(track.x(spot, side) - x, move.y, track.z(spot, side) - z);
	}

	// ===================== 화면 표시 =====================

	/** 내가 길을 따라 나아간 거리, 모르면 NaN. */
	static double spot() {
		return spot;
	}

	static RaceStatePayload state() {
		return state;
	}

	/** GO까지 남은 틱 (카운트다운 중). */
	static double countdownTicks(float partialTick) {
		return Math.max(0.0, state.ticks() - since - partialTick);
	}

	/** GO부터 지난 시간 (밀리초). */
	static int elapsed(float partialTick) {
		return state.phase() == Phase.RUNNING ? (int) ((state.ticks() + since + partialTick) * 50.0) : 0;
	}

	/** 끝날 때까지 남은 틱, 아직 1등이 들어오지 않았으면 -1. */
	static double endingTicks(float partialTick) {
		return state.endingTicks() < 0 ? -1.0 : Math.max(0.0, state.endingTicks() - since - partialTick);
	}

	static int lapTime() {
		return lapTicks > 0 ? lapTime : -1;
	}

	static boolean lapBest() {
		return lapBest;
	}

	static boolean finalLap() {
		return finalLapTicks > 0;
	}

	static boolean showLaunch() {
		return launchTicks > 0;
	}

	static boolean showGo() {
		return goTicks > 0;
	}
}
