package com.touhoumod.client.drive;

import com.touhoumod.client.race.RaceClient;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.network.DriveControlPayload;
import com.touhoumod.network.DriveTuningPayload;
import com.touhoumod.network.DriveView;
import com.touhoumod.skill.lemuen.DrivePhysics;
import com.touhoumod.skill.lemuen.DriveSkill;
import com.touhoumod.skill.lemuen.DriveTuning;
import com.touhoumod.util.Ticks;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 내가 모는 휠체어 (르무엔 "무인 조종 휠체어"). 서버가 {@link ModEffects#DRIVING}을 걸어 준 동안 이동 키를 {@link DrivePhysics}에 넘기고,
 * 바닐라 걷기 대신 그 속도로 움직인다. 블록 충돌, 턱 오르기, 서버에 위치 알리기는 바닐라 이동이 그대로 한다.
 *
 * <ul>
 *   <li>주행이 끝나면 관성을 남기지 않고 바로 평소 이동으로 돌아간다. 쉬프트를 누른 채 끝나면 한 번 뗄 때까지 쉬프트를 무시해서
 *       점령이 저절로 시작되지 않는다.</li>
 *   <li>턱과 계단: 몸은 한 번에 올라가지만 카메라와 모습은 부드럽게 따라간다 ({@link #stepOffset}).</li>
 * </ul>
 */
public final class DriveClient {
	/** 내리막과 계단에서 바닥에 붙어 내려가는 최대 높이 (블록). */
	private static final double SNAP_DOWN = 1.05;
	/** 턱을 넘은 높이 차이가 한 틱 뒤 남는 비율. */
	private static final double STEP_SMOOTH = 0.6;
	private static final double GRAVITY = 0.08;
	private static final double AIR_DRAG = 0.98;
	/** 물속에서의 속도 배율. */
	private static final double WATER_SPEED = 0.5;

	private static DrivePhysics physics;
	/** 지금 몰고 있는 플레이어 (부활, 월드 이동으로 바뀌면 끝난다). */
	private static LocalPlayer driver;
	private static DrivePhysics.Controls controls = DrivePhysics.Controls.NONE;
	/** 주행을 시작하며 1인칭에서 3인칭으로 바꿨는지. */
	private static boolean switchedCamera;
	private static boolean endSent;
	/** 주행이 끝난 뒤 쉬프트를 한 번 뗄 때까지 무시한다. */
	private static boolean ignoreShift;
	private static boolean shiftHeld;

	/** 앞 키를 새로 눌렀는지: 틱 사이에 뗐다 눌러도 놓치지 않게 매 프레임 본다. */
	private static boolean forwardDown;
	private static boolean freshForward;

	private static double step;
	private static double previousStep;

	/** 레이싱에서 놓인 방향 (yaw). 다음에 주행을 시작할 때 이 방향으로 멈춘 채 시작한다. 없으면 NaN. */
	private static double placedHeading = Double.NaN;

	private DriveClient() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(DriveTuningPayload.TYPE,
				(payload, context) -> DriveTuning.accept(payload.values()));
		ClientTickEvents.START_CLIENT_TICK.register(DriveClient::update);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			physics = null;
			driver = null;
			ignoreShift = false;
			restoreCamera(client);
		}));
	}

	/** 주행을 시작하며 바꾼 시점을 1인칭으로 되돌린다. 주행 중에 직접 시점을 바꿨으면 그대로 둔다. */
	private static void restoreCamera(Minecraft mc) {
		if (switchedCamera && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
			mc.options.setCameraType(CameraType.FIRST_PERSON);
		}
		switchedCamera = false;
	}

	/** 화면 복구: 주행이 바꾼 시점을 잊는다 (주행이 끝나도 시점을 건드리지 않는다). */
	public static void keepCamera() {
		switchedCamera = false;
	}

	/** 내 지금 속도 (최고 속도 비율, 순간부스트 중에는 1을 넘는다). 주행 중이 아니면 0. */
	static double pace() {
		return physics == null ? 0.0 : Math.abs(physics.speed()) / DriveSkill.stats().maxSpeed();
	}

	/** 차체가 향하는 방향 (yaw, 도). 주행 중이 아니면 0. */
	public static double heading() {
		return physics == null ? 0.0 : physics.heading();
	}

	/** 내 지금 속도 (초당 블록). 주행 중이 아니면 0. */
	public static double speed() {
		return physics == null ? 0.0 : Math.abs(physics.speed()) * Ticks.PER_SECOND;
	}

	public static boolean boosting() {
		return physics != null && physics.boosting();
	}

	/** 레이싱: 출발 자리나 체크포인트에 놓였다. 멈춘 채 heading을 향하도록 주행을 새로 시작한다. */
	public static void place(float heading) {
		placedHeading = heading;
		if (physics != null) {
			physics = newPhysics(heading, 0.0);
			step = previousStep = 0.0;
			placedHeading = Double.NaN;
		}
	}

	/** 레이싱: 몸싸움으로 속도가 kept 비율만 남는다. */
	public static void bumped(double kept) {
		if (physics != null) {
			physics.bumped(kept);
		}
	}

	private static DrivePhysics newPhysics(double heading, double speed) {
		DriveSkill.Stats stats = DriveSkill.stats();
		return new DrivePhysics(stats.maxSpeed(), stats.boostMultiplier(),
				Ticks.fromSecondsAtLeastOne(stats.boostSeconds()),
				Ticks.fromSecondsAtLeastOne(stats.boostWindowSeconds()), heading, speed);
	}

	/** 지금 내가 휠체어를 몰고 있는지. */
	public static boolean driving() {
		return physics != null;
	}

	private static void update(Minecraft mc) {
		LocalPlayer player = mc.player;
		boolean wanted = player != null && player.isAlive() && player.hasEffect(ModEffects.DRIVING);
		if (physics != null && (!wanted || player != driver)) {
			physics = null;
			controls = DrivePhysics.Controls.NONE;
			step = previousStep = 0.0;
			ignoreShift = shiftHeld;
			if (player != null && player == driver) {
				player.setDeltaMovement(0.0, player.getDeltaMovement().y, 0.0); // 관성을 남기지 않는다
			}
			driver = null;
			restoreCamera(mc);
		}
		if (wanted && physics == null) {
			double heading = player.getYRot();
			double rad = heading * Mth.DEG_TO_RAD;
			Vec3 motion = player.position().subtract(player.xo, player.yo, player.zo);
			double speed = -Math.sin(rad) * motion.x + Math.cos(rad) * motion.z;
			if (!Double.isNaN(placedHeading) && RaceClient.active()) {
				heading = placedHeading;
				speed = 0.0;
			}
			placedHeading = Double.NaN;
			physics = newPhysics(heading, speed);
			driver = player;
			if (mc.options.getCameraType().isFirstPerson()) { // 주행은 3인칭으로 본다 (원래 3인칭이면 그대로)
				switchedCamera = true;
				mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
			}
			endSent = false;
			ignoreShift = false;
			forwardDown = mc.options.keyUp.isDown();
			freshForward = false;
			DriveViews.startLocal(player.getId(), view());
		}
	}

	/** 매 프레임: 앞 키를 뗐다 새로 누른 순간을 잡는다. */
	public static void frame() {
		boolean down = Minecraft.getInstance().options.keyUp.isDown();
		freshForward |= down && !forwardDown;
		forwardDown = down;
	}

	/** 우클릭: 주행을 끝내 달라고 서버에 알린다. */
	public static void requestEnd() {
		if (physics != null && !endSent && !RaceClient.active() && ClientPlayNetworking.canSend(DriveControlPayload.TYPE)) {
			endSent = true;
			ClientPlayNetworking.send(new DriveControlPayload(true, DriveView.NONE));
		}
	}

	/**
	 * 키 입력을 읽은 직후 부른다.
	 *
	 * @return 바꿔 쓸 입력 (그대로 둘 것이면 null)
	 */
	public static Input takeInput(LocalPlayer player, Input keys) {
		shiftHeld = keys.shift();
		if (physics != null && player == driver) {
			frame();
			controls = new DrivePhysics.Controls(keys.forward(), keys.backward(), keys.left(), keys.right(),
					keys.shift(), freshForward);
			freshForward = false;
			return Input.EMPTY;
		}
		if (ignoreShift) {
			if (!keys.shift()) {
				ignoreShift = false;
				return null;
			}
			return new Input(keys.forward(), keys.backward(), keys.left(), keys.right(), keys.jump(), false,
					keys.sprint());
		}
		return null;
	}

	/** 바닐라 이동 대신 한 틱 움직인다. 주행 중이 아니면 false. */
	public static boolean travel(LocalPlayer player) {
		if (physics == null || player != driver) {
			return false;
		}
		player.setSprinting(false);
		boolean grounded = player.onGround();
		boolean racing = RaceClient.active();
		if (racing && RaceClient.launches(controls.freshForward(), controls.forward())) {
			physics.launch();
		}
		physics.step(racing && RaceClient.holding() ? DrivePhysics.Controls.NONE : controls, grounded, DriveTuning.current());

		Vec3 velocity = physics.velocity();
		boolean pushed = false;
		if (racing) { // 레이싱: 매끄러운 곡선 벽을 따라 미끄러지고, 몸싸움에 밀린다
			Vec3 limited = RaceClient.limit(player.position(), velocity);
			if (limited != velocity) {
				physics.collided(limited.x, limited.z);
				physics.bumped(RaceClient.wallKept(velocity, limited, pace()));
				velocity = limited;
			} else {
				RaceClient.clearOfWall();
			}
			Vec3 push = RaceClient.takePush();
			if (push != Vec3.ZERO) {
				pushed = true;
				velocity = RaceClient.limit(player.position(), velocity.add(push));
			}
		}
		double fall = player.getDeltaMovement().y;
		boolean water = player.isInWater();
		if (water) {
			velocity = velocity.scale(WATER_SPEED);
		}
		Vec3 before = player.position();
		player.setDeltaMovement(velocity.x, fall, velocity.z);
		player.move(MoverType.SELF, player.getDeltaMovement());
		if (grounded && !player.onGround() && fall <= 0.0) {
			snapDown(player);
		}
		Vec3 moved = player.position().subtract(before);
		if (player.horizontalCollision && !pushed) {
			physics.collided(moved.x / (water ? WATER_SPEED : 1.0), moved.z / (water ? WATER_SPEED : 1.0));
		}
		previousStep = step;
		step *= STEP_SMOOTH;
		if (grounded && player.onGround()) {
			step = Mth.clamp(step - moved.y, -SNAP_DOWN * 1.5, SNAP_DOWN * 1.5);
		}

		double next = player.getDeltaMovement().y;
		next = water ? next * 0.8 - 0.02 : (next - GRAVITY) * AIR_DRAG;
		velocity = physics.velocity();
		player.setDeltaMovement(velocity.x, next, velocity.z);

		DriveView view = view();
		DriveViews.accept(player.getId(), view);
		if (physics.boostStarted()) {
			DriveFx.boost(player, view);
		}
		if (ClientPlayNetworking.canSend(DriveControlPayload.TYPE)) {
			ClientPlayNetworking.send(new DriveControlPayload(false, view));
		}
		return true;
	}

	/** 땅 위를 달리다 한 칸 아래로 이어지면 떨어지지 않고 바닥에 붙어 내려간다. */
	private static void snapDown(LocalPlayer player) {
		AABB below = player.getBoundingBox().move(0.0, -SNAP_DOWN, 0.0);
		if (!player.level().noCollision(player, below)) {
			player.move(MoverType.SELF, new Vec3(0.0, -SNAP_DOWN, 0.0));
		}
	}

	private static DriveView view() {
		return new DriveView((float) physics.heading(), (float) physics.course(),
				(float) physics.tilt(DriveTuning.current()), physics.drifting(), physics.boosting(), physics.braking());
	}

	/** 턱을 넘은 뒤 카메라와 내 모습에 더할 높이 (블록). */
	public static double stepOffset(float partialTick) {
		return physics == null ? 0.0 : Mth.lerp(partialTick, previousStep, step);
	}
}
