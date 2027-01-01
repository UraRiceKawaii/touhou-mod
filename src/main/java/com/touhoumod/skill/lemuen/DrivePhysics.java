package com.touhoumod.skill.lemuen;

import com.touhoumod.skill.lemuen.DriveTuning.Param;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 르무엔 휠체어의 주행 물리 (틱마다 한 번). 운전하는 본인 클라이언트가 계산하고, 블록 충돌은 바닐라 이동이 처리한다.
 *
 * <p>차체가 향하는 방향({@link #heading})과 실제로 가는 방향({@link #course})을 따로 둔다. 평소에는 붙어 있고, 드리프트 중에는
 * 가는 방향이 차체를 늦게 따라와서 옆으로 미끄러진다. 방향은 마인크래프트 yaw(도, 커지면 오른쪽)이고, 속도는 틱당 블록
 * (후진이면 음수)이다. 마우스 시야는 전혀 쓰지 않는다.
 */
public final class DrivePhysics {
	/** 이번 틱의 키. freshForward = 지난 틱 뒤로 앞 키를 뗐다가 새로 눌렀는지. */
	public record Controls(boolean forward, boolean back, boolean left, boolean right, boolean shift,
			boolean freshForward) {
		public static final Controls NONE = new Controls(false, false, false, false, false, false);
	}

	private static final double DT = 0.05;
	/** 이보다 느리면 멈춘 것으로 본다 (틱당 블록). */
	private static final double STOPPED = 0.002;
	/** 드리프트가 저절로 풀리는 속도 (시작할 수 있는 속도의 비율). */
	private static final double DRIFT_STALL = 0.7;
	/** 드리프트가 아닐 때 가는 방향이 차체에 붙는 세기 (틱마다 남은 각도의 비율). */
	private static final double GRIP = 0.6;
	/** 벽에 부딪힌 뒤 원래 속도의 이 비율보다 적게 남으면 정면으로 박은 것으로 보고 멈춘다. */
	private static final double HEAD_ON = 0.15;

	/** 벽에 비스듬히 닿아 있는 동안 차체가 벽 방향으로 돌아가는 비율 (틱마다). */
	private static final double WALL_ALIGN = 0.15;

	/** 이보다 느리면(최고 속도 비율) 브레이크를 밟아도 바퀴가 미끄러지지 않는다. */
	private static final double BRAKE_MARK_SPEED = 0.08;

	private boolean braking;
	private final double maxSpeed;
	private final double boostSpeed;
	private final int boostTicks;
	private final int boostWindowTicks;

	private double heading;
	private double course;
	private double speed;
	/** 핸들 (-1 왼쪽 ~ 1 오른쪽). */
	private double steer;
	/** 계속 꺾은 정도 (0~1): 최고 속도가 서서히 줄어든다. */
	private double corner;
	/** 브레이크를 밟고 있는 시간 (초). */
	private double brakeHeld;

	/** 드리프트 방향 (-1, 0 = 없음, 1). */
	private int drift;
	private double driftSteer;
	/** 쉬프트를 뗀 뒤 드리프트가 풀린 정도 (0~1). */
	private double driftRelease;
	/** 드리프트 중 이보다 느려지지 않는다. */
	private double driftFloor;
	/** 차체를 바로잡는 남은 시간 (초). */
	private double straighten;

	/** 순간부스트를 쓸 수 있는 남은 틱, 진행 중인 순간부스트의 남은 틱과 그 직전 속도. */
	private int boostWindow;
	private int boostLeft;
	private double beforeBoost;
	private boolean boostStarted;
	/** 다음 틱에 출발 부스트를 쓴다. */
	private boolean launch;

	/**
	 * @param maxSpeed         최고 속도 (틱당 블록)
	 * @param boost            순간부스트 속도 (최고 속도 배율)
	 * @param boostTicks       순간부스트가 원래 속도로 돌아오는 시간 (틱)
	 * @param boostWindowTicks 드리프트를 끝낸 뒤 순간부스트를 쓸 수 있는 시간 (틱)
	 * @param heading          처음 차체 방향 (도)
	 * @param speed            처음 속도 (틱당 블록)
	 */
	public DrivePhysics(double maxSpeed, double boost, int boostTicks, int boostWindowTicks, double heading,
			double speed) {
		this.maxSpeed = maxSpeed;
		this.boostSpeed = maxSpeed * boost;
		this.boostTicks = boostTicks;
		this.boostWindowTicks = boostWindowTicks;
		this.heading = heading;
		this.course = heading;
		this.speed = Math.clamp(speed, -maxSpeed, maxSpeed);
	}

	public double heading() {
		return heading;
	}

	/** 실제로 가는 방향 (도). */
	public double course() {
		return course;
	}

	public double speed() {
		return speed;
	}

	public boolean drifting() {
		return drift != 0;
	}

	public boolean boosting() {
		return boostLeft > 0;
	}

	/** 앞으로 달리다가 브레이크를 밟는 중인지 (거의 멈췄으면 아니다). */
	public boolean braking() {
		return braking && speed > maxSpeed * BRAKE_MARK_SPEED;
	}

	/** 이번 틱에 순간부스트가 시작됐는지. */
	public boolean boostStarted() {
		return boostStarted;
	}

	/** 차체가 기운 각도 (도, +면 오른쪽으로 기욺). 꺾는 쪽의 바깥으로 쏠린다. */
	public double tilt(DriveTuning t) {
		if (drift != 0) {
			return -drift * t.get(Param.DRIFT_TILT) * (1.0 - driftRelease) * (0.6 + 0.4 * driftSteer);
		}
		return -steer * t.get(Param.TURN_TILT) * Math.min(1.0, Math.abs(speed) / maxSpeed);
	}

	/** 이번 틱에 움직일 수평 속도 (틱당 블록). */
	public Vec3 velocity() {
		double rad = course * Mth.DEG_TO_RAD;
		return new Vec3(-Math.sin(rad) * speed, 0.0, Math.cos(rad) * speed);
	}

	/** 한 틱 진행한다. 공중(grounded = false)에서는 조작이 듣지 않고 관성만 남는다. */
	public void step(Controls c, boolean grounded, DriveTuning t) {
		boostStarted = false;
		braking = false;
		if (!grounded) {
			boostWindow = Math.max(0, boostWindow - 1);
			return;
		}
		int dir = (c.right() ? 1 : 0) - (c.left() ? 1 : 0);
		steer = approach(steer, dir, rate(t.get(Param.STEER_SECONDS)));

		if (drift == 0 && c.shift() && dir != 0 && boostLeft == 0
				&& speed >= maxSpeed * t.get(Param.DRIFT_MIN_SPEED)) {
			drift = dir;
			driftSteer = Math.abs(steer);
			driftRelease = 0.0;
			driftFloor = Math.min(speed, maxSpeed * t.get(Param.DRIFT_SPEED));
			straighten = 0.0;
			boostWindow = 0;
		}
		if (drift != 0) {
			updateDrift(c, dir, t);
		}
		if (drift != 0) {
			turnDrifting(dir, t);
		} else {
			turn(t);
		}
		if (boostWindow > 0 && c.freshForward()) { // 드리프트를 끝내고 앞 키를 새로 누름
			boostWindow = 0;
			beforeBoost = speed;
			boostLeft = boostTicks;
			boostStarted = true;
		} else if (launch) { // 멈춘 채 순간부스트: 끝나면 최고 속도로 이어진다
			beforeBoost = maxSpeed;
			boostLeft = boostTicks;
			boostStarted = true;
		} else if (boostWindow > 0) {
			boostWindow--;
		}
		launch = false;
		updateSpeed(c, t);
		if (Math.abs(speed) < STOPPED && !c.forward() && !c.back()) {
			speed = 0.0;
		}
		if (speed == 0.0) {
			course = heading;
		}
	}

	// ---------- 방향 ----------

	private void updateDrift(Controls c, int dir, DriveTuning t) {
		if (c.shift()) {
			driftRelease = 0.0;
		} else if (dir == -drift) { // 쉬프트를 떼고 반대 방향키: 차체를 바로잡고 순간부스트를 쓸 수 있게 된다
			drift = 0;
			straighten = t.get(Param.STRAIGHTEN_SECONDS);
			boostWindow = boostWindowTicks + 1; // 이번 틱 끝에 바로 하나 줄어든다
			if (straighten <= 0.0) {
				heading = course;
			}
			return;
		} else {
			driftRelease += rate(t.get(Param.DRIFT_RELEASE_SECONDS));
			if (driftRelease >= 1.0) {
				drift = 0;
				return;
			}
		}
		if (speed < maxSpeed * t.get(Param.DRIFT_MIN_SPEED) * DRIFT_STALL) {
			drift = 0;
		}
	}

	private void turnDrifting(int dir, DriveTuning t) {
		double target = dir == drift ? 1.0 : dir == 0 ? t.get(Param.DRIFT_NEUTRAL) : t.get(Param.DRIFT_COUNTER);
		driftSteer = approach(driftSteer, target, rate(t.get(Param.STEER_SECONDS)));
		double held = 1.0 - driftRelease;
		double turn = drift * driftSteer * t.get(Param.DRIFT_TURN_RATE) * held
				+ eased(steer) * t.get(Param.TURN_RATE) * driftRelease;
		heading += turn * DT;
		double slip = Mth.wrapDegrees(heading - course);
		double follow = Math.min(1.0, t.get(Param.DRIFT_GRIP) * DT + driftRelease * GRIP);
		course += slip * follow;
		slip = Mth.wrapDegrees(heading - course);
		double max = t.get(Param.DRIFT_MAX_SLIP);
		if (Math.abs(slip) > max) {
			course = heading - Math.copySign(max, slip);
		}
	}

	private void turn(DriveTuning t) {
		double grip = Math.min(1.0, Math.abs(speed) / (maxSpeed * t.get(Param.TURN_FULL_SPEED)));
		double slip = Mth.wrapDegrees(heading - course);
		if (straighten > 0.0) { // 차체가 가는 방향으로 돌아온다
			double part = Math.min(1.0, DT / straighten);
			heading -= slip * part;
			straighten -= DT;
		} else {
			course += slip * GRIP;
		}
		// 후진할 때는 실제 차처럼 반대로 돈다
		double turn = eased(steer) * t.get(Param.TURN_RATE) * grip * Math.signum(speed) * DT;
		heading += turn;
		course += turn;
	}

	// ---------- 속도 ----------

	private void updateSpeed(Controls c, DriveTuning t) {
		braking = drift == 0 && (c.shift() || c.back() && !c.forward() && speed > 0.0
				|| c.forward() && !c.back() && speed < 0.0);
		if (boostLeft > 0) {
			if (braking) {
				boostLeft = 0; // 브레이크를 밟으면 순간부스트는 끝난다
				speed = Math.min(speed, maxSpeed);
			} else {
				// 누른 순간 가장 빠르고, 부스트 직전 속도로 돌아온다
				double k = (double) (boostLeft - 1) / Math.max(1, boostTicks - 1);
				speed = Mth.lerp(k, beforeBoost, boostSpeed);
				boostLeft--;
				brakeHeld = 0.0;
				return;
			}
		}
		double wantedCorner = drift == 0
				? Math.abs(eased(steer)) * Math.min(1.0, Math.abs(speed) / (maxSpeed * t.get(Param.CORNER_SPEED))) : 0.0;
		corner = approach(corner, wantedCorner, rate(t.get(wantedCorner > corner ? Param.CORNER_SECONDS
				: Param.CORNER_RECOVER_SECONDS)));

		if (braking) {
			double ramp = t.get(Param.BRAKE_RAMP_SECONDS);
			double seconds = t.get(Param.BRAKE_SECONDS);
			ramp = Math.min(ramp, seconds); // 세게 들을 때까지의 시간이 전체보다 길 수는 없다
			brakeHeld += DT;
			double force = ramp <= 0.0 ? 1.0 : Math.min(1.0, (brakeHeld - DT / 2.0) / ramp);
			speed = approach(speed, 0.0, maxSpeed / (seconds - ramp / 2.0) * force * DT);
			return;
		}
		brakeHeld = 0.0;
		boolean forward = c.forward() && !c.back();
		if (drift != 0) {
			double cap = maxSpeed * t.get(Param.DRIFT_SPEED);
			if (speed > cap) {
				speed = Math.max(cap, speed - (maxSpeed - cap) * rate(t.get(Param.DRIFT_LOSS_SECONDS)));
			} else if (forward) {
				accelerate(cap, t);
			} else {
				speed = Math.max(Math.min(speed, driftFloor), coast(speed, t));
			}
		} else if (forward) {
			double cap = maxSpeed * (1.0 - (1.0 - t.get(Param.CORNER_SPEED)) * corner);
			if (speed > cap) {
				speed = Math.max(cap, coast(speed, t));
			} else {
				accelerate(cap, t);
			}
		} else if (c.back() && !c.forward()) {
			double reverse = maxSpeed * t.get(Param.REVERSE_SPEED);
			speed = speed < -reverse ? Math.min(-reverse, coast(speed, t))
					: Math.max(-reverse, speed - reverse * rate(t.get(Param.REVERSE_SECONDS)));
		} else {
			speed = coast(speed, t);
		}
	}

	/** 처음에는 빠르게, cap 근처에서는 천천히 붙는다. 0에서 최고 속도까지 정확히 ACCEL_SECONDS. */
	private void accelerate(double cap, DriveTuning t) {
		double left = Math.sqrt(Math.max(0.0, 1.0 - speed / cap));
		left = Math.max(0.0, left - maxSpeed / cap * rate(t.get(Param.ACCEL_SECONDS)));
		speed = cap * (1.0 - left * left);
	}

	/** 관성: 빠를수록 많이 줄고, 최고 속도에서 멈출 때까지 COAST_SECONDS. */
	private double coast(double v, DriveTuning t) {
		double drag = Math.log(3.0) * (0.5 + Math.abs(v) / maxSpeed) * maxSpeed * rate(t.get(Param.COAST_SECONDS));
		return approach(v, 0.0, drag);
	}

	/**
	 * 벽에 부딪혀 의도한 만큼 못 갔다. 비스듬하면 벽을 따라 미끄러지고(속도는 벽 방향 성분만 남음), 정면이면 멈춘다.
	 *
	 * @param dx 이번 틱에 실제로 움직인 거리
	 */
	public void collided(double dx, double dz) {
		double before = Math.abs(speed);
		double after = Math.sqrt(dx * dx + dz * dz);
		if (before <= 0.0 || after >= before * 0.999) {
			return;
		}
		boostLeft = 0;
		if (after < before * HEAD_ON) {
			speed = 0.0;
			course = heading;
			drift = 0;
			return;
		}
		boolean reversing = speed < 0.0;
		speed = reversing ? -after : after;
		course = Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG + (reversing ? 180.0 : 0.0);
		heading += Mth.wrapDegrees(course - heading) * WALL_ALIGN; // 차체도 벽을 따라 서서히 돌아간다
	}

	/** 출발 부스트 (레이싱): 다음 틱에 멈춘 상태에서 바로 순간부스트 속도로 튀어 나간다. */
	public void launch() {
		launch = true;
	}

	/** 다른 휠체어나 벽과 부딪혀 속도가 kept 비율만 남는다 (레이싱). 순간부스트는 끝난다. */
	public void bumped(double kept) {
		boostLeft = 0;
		speed *= kept;
	}

	// ---------- 도구 ----------

	/** seconds초에 1만큼 바뀌는 속도로 한 틱에 바뀌는 양. */
	private static double rate(double seconds) {
		return seconds <= DT ? 1.0 : DT / seconds;
	}

	private static double approach(double value, double target, double step) {
		return value < target ? Math.min(target, value + step) : Math.max(target, value - step);
	}

	/** 핸들이 들어가기 시작할 때와 끝까지 꺾일 때 부드럽게. */
	private static double eased(double steer) {
		return steer * (1.5 - 0.5 * steer * steer);
	}
}
