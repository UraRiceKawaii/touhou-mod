package com.touhoumod.client.breakthrough;

import com.touhoumod.character.roster.Hoshino;
import com.touhoumod.client.view.ViewReset;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.network.BreakthroughInputPayload;
import com.touhoumod.network.BreakthroughPayload.Phase;
import com.touhoumod.network.BreakthroughPayload;
import com.touhoumod.skill.hoshino.BreakthroughPath;
import com.touhoumod.util.Ticks;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * 내가 쓰는 집중 돌파의 조작: 이동 키와 화면 방향을 틱마다 서버에 보내고, 서버와 같은 계산({@link BreakthroughPath})으로 표시를 바로 움직인다.
 * 서버가 알려 준 위치에서 아직 반영되지 않은 입력을 다시 계산해 맞추고, 어긋난 만큼은 부드럽게 좁힌다.
 *
 * <p>끝나는 경우: 착륙, 취소 패킷, 돌파 효과가 사라짐(죽음, 게임 끝), 월드 이동, 접속 끊김. 플레이어의 시선은 건드리지 않으므로
 * 끝난 뒤에 남는 회전 값이 없고, 쌓인 마우스 이동량도 시작과 끝에 비운다.
 */
public final class BreakthroughClient {
	private record Move(int sequence, int keys, float yaw) {
	}

	/** 한 틱에 표시의 높이 차이와 어긋난 거리를 좁히는 비율. */
	private static final double CLIMB_RATE = 0.45;
	private static final double CORRECTION_RATE = 0.4;
	private static final float DEGREES_PER_MOUSE = 0.15f;

	/** 진행 중인 단계 (쓰는 중이 아니면 null). */
	private static Phase phase;
	private static int castId;
	private static ClientLevel level;
	private static int airTicks;
	private static int sequence;
	private static boolean fixing;
	private static float yaw;
	private static final Deque<Move> PENDING = new ArrayDeque<>();

	/** 지금 계산된 위치와, 서버와 맞추느라 생긴 차이. */
	private static Vec3 position = Vec3.ZERO;
	private static Vec3 error = Vec3.ZERO;
	/** 지난 틱의 실제 높이 (높은 곳에서 막 내려오는 프레임의 카메라용). */
	private static double lastY;
	/** 화면에 보이는 위치: 지난 틱, 이번 틱. */
	private static Vec3 shownBefore = Vec3.ZERO;
	private static Vec3 shown = Vec3.ZERO;

	private BreakthroughClient() {
	}

	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(BreakthroughClient::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> phase = null));
	}

	/** 쓰는 중인지 (준비부터 착륙까지). 좌클릭과 우클릭을 가로챈다. */
	public static boolean active() {
		return phase != null;
	}

	/** 착륙 지점이 고정됐는지 (떨어지는 컷신이 나오는 동안). */
	public static boolean fixed() {
		return phase == Phase.FIXED;
	}

	/** 하늘에 떠 있는 중인지. 카메라가 표시를 따라간다. */
	public static boolean flying() {
		return phase == Phase.AIR || phase == Phase.FIXED;
	}

	public static boolean owns(int id) {
		return flying() && castId == id;
	}

	public static float yaw() {
		return yaw;
	}

	/** 화면 복구: 카메라 방향을 몸이 보는 방향으로. 궁극기는 이어진다. */
	public static void resetYaw() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null) {
			yaw = player.getYRot();
		}
	}

	/** 표시의 실제 위치 (발). */
	public static Vec3 position() {
		return position;
	}

	/** 화면에 보이는 표시의 위치 (높이 변화가 부드럽다). */
	public static Vec3 shown(float partialTick) {
		return shownBefore.lerp(shown, partialTick);
	}

	/** 카메라가 막힘을 검사할 기준 위치: 가로는 보이는 대로, 높이는 벽 안에 들어가지 않는 실제 높이. */
	public static Vec3 clearPosition(float partialTick) {
		Vec3 at = shown(partialTick);
		return new Vec3(at.x, Math.max(lastY, position.y), at.z);
	}

	/** 남은 시간 (초). 움직이는 중이 아니면 음수. */
	static double secondsLeft(float partialTick) {
		return phase != Phase.AIR || fixing ? -1.0
				: Math.max(0.0, airTicks - sequence - partialTick) / Ticks.PER_SECOND;
	}

	static double airSeconds() {
		return (double) airTicks / Ticks.PER_SECOND;
	}

	// ===================== 서버에서 온 것 =====================

	public static void phase(Minecraft mc, BreakthroughPayload payload) {
		switch (payload.phase()) {
			case WINDUP -> {
				phase = Phase.WINDUP;
				castId = payload.castId();
				level = mc.level;
			}
			case AIR -> {
				phase = Phase.AIR;
				castId = payload.castId();
				level = mc.level;
				airTicks = payload.ticks();
				sequence = 0;
				fixing = false;
				PENDING.clear();
				position = shown = shownBefore = payload.position();
				lastY = position.y;
				error = Vec3.ZERO;
				resetYaw();
				ViewReset.flushMouse(mc);
			}
			case FIXED -> {
				if (castId == payload.castId() && flying()) {
					phase = Phase.FIXED;
					PENDING.clear();
					moveTo(payload.position());
				}
			}
			case LAND -> cancel(payload.castId());
		}
	}

	/** 서버가 sequence번 입력까지 반영한 위치. */
	public static void correct(int id, int applied, Vec3 at) {
		if (phase != Phase.AIR || id != castId) {
			return;
		}
		while (!PENDING.isEmpty() && PENDING.peek().sequence() <= applied) {
			PENDING.poll();
		}
		LocalPlayer player = Minecraft.getInstance().player;
		for (Move move : PENDING) {
			at = BreakthroughPath.step(level, player, at, move.keys(), move.yaw(), speed());
		}
		moveTo(at);
	}

	public static void cancel(int id) {
		if (phase != null && castId == id) {
			stop();
		}
	}

	/** 위치를 바로잡고, 화면에서는 차이를 천천히 없앤다. */
	private static void moveTo(Vec3 at) {
		error = error.add(position.x - at.x, 0.0, position.z - at.z);
		position = at;
	}

	private static void stop() {
		if (flying()) {
			ViewReset.flushMouse(Minecraft.getInstance());
		}
		phase = null;
		PENDING.clear();
	}

	// ===================== 조작 =====================

	/** 마우스 이동: 떠 있는 동안에는 몸 대신 이 시점의 좌우 방향만 돌린다. 처리했으면 true. */
	public static boolean turn(double mouseYaw) {
		if (!flying()) {
			return false;
		}
		yaw = Mth.wrapDegrees(yaw + (float) mouseYaw * DEGREES_PER_MOUSE);
		return true;
	}

	/** 우클릭: 지금 자리에 고정한다. 다음 입력에 실어 보낸다. */
	public static void requestFix() {
		if (phase == Phase.AIR && !fixing) {
			fixing = true;
		}
	}

	private static double speed() {
		return Hoshino.BREAKTHROUGH.stats().distancePerTick();
	}

	private static void tick(Minecraft mc) {
		if (phase == null) {
			return;
		}
		LocalPlayer player = mc.player;
		if (player == null || mc.level != level || player.isDeadOrDying() || !player.hasEffect(ModEffects.BREAKTHROUGH)) {
			stop();
			return;
		}
		if (!flying()) {
			return;
		}
		lastY = position.y;
		if (phase == Phase.AIR && sequence < airTicks) {
			sequence++;
			int keys = keys(mc);
			position = BreakthroughPath.step(level, player, position, keys, yaw, speed());
			PENDING.add(new Move(sequence, keys, yaw));
			ClientPlayNetworking.send(new BreakthroughInputPayload(castId, sequence, keys, yaw, fixing));
			if (fixing) {
				sequence = airTicks; // 더 움직이지 않고 서버가 고정해 주기를 기다린다
			}
		}
		error = error.scale(1.0 - CORRECTION_RATE);
		shownBefore = shown;
		shown = new Vec3(position.x + error.x, shown.y + (position.y - shown.y) * CLIMB_RATE, position.z + error.z);
	}

	private static int keys(Minecraft mc) {
		return (mc.options.keyUp.isDown() ? BreakthroughPath.FORWARD : 0)
				| (mc.options.keyDown.isDown() ? BreakthroughPath.BACK : 0)
				| (mc.options.keyLeft.isDown() ? BreakthroughPath.LEFT : 0)
				| (mc.options.keyRight.isDown() ? BreakthroughPath.RIGHT : 0);
	}
}
