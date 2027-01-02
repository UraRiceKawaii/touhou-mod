package com.touhoumod.skill;

import com.touhoumod.util.Ticks;

import java.util.function.DoubleSupplier;

/**
 * 궁극기가 아닌 스킬의 사용 방식: 일반 / 충전, 내부 쿨타임. 캐릭터 정의에서 스킬마다 이것만 정하면 된다.
 * 진행은 {@link SkillCasts}가 맡는다.
 *
 * <ul>
 *   <li>일반 스킬 ({@link #normal}): 우클릭하면 바로 발동.</li>
 *   <li>충전 스킬 ({@link #charge}): 우클릭을 누르고 있는 동안 충전, 떼는 순간 발동.
 *       최대 충전 시간이 지나도 계속 누르고 있을 수 있다. 스킬은 충전 정도(0~1)를 {@link SkillContext#charge()}로 받는다.
 *       충전 중: 이동, 점프 불가, 시야는 돌릴 수 있음, 상대 팀에게 맞으면 취소. 이펙트와 소리({@link CastFx})가 모두에게 보인다.</li>
 *   <li>유지형 스킬 ({@link #channel}): 우클릭을 누르고 있는 동안 효과가 계속되고 ({@link Skill#channelTick}), 떼면 끝난다.
 *       유지 중: 이동, 점프 불가 ({@link #movable()}이면 가능, {@link #walkable}이면 느리게 걷기만), 시야는 돌릴 수 있음. 일반 데미지로는 끊기지 않고, CC({@code StatusDisplay#isCrowdControl})에
 *       걸리면 바로 끊긴다. 내부 쿨타임은 유지가 끝난 순간(끊긴 경우 포함)부터 센다.</li>
 * </ul>
 * 내부 쿨타임: 스킬을 쓴 뒤(충전 스킬은 발동한 동작이 끝난 뒤) 이 시간이 지나기 전에는 같은 스킬을 다시 쓸 수 없다.
 * 그동안 이동, 점프, 평타, 다른 스킬은 자유롭다. {@link #COOLDOWN_DISPLAY_SECONDS}초 이상이면 핫바 아이템 위에 바닐라 아이템
 * 쿨타임처럼 표시하고, 그보다 짧으면 표시하지 않는다.
 * 이동 스킬({@link #movement()}): 속박 중에는 쓸 수 없다.
 * 기본값은 {@link #DEFAULT_INTERNAL_COOLDOWN}초이고, 스킬마다 {@link #internalCooldown(double)}으로 바꿀 수 있다.
 *
 * @param kind                    일반 / 충전
 * @param fullCharge              충전 스킬이 최대로 충전되는 시간 (초). 일반 스킬은 0. 수치 파일에서 읽는 스킬은 바뀔 수 있다
 * @param fx                      충전 이펙트와 소리 (충전 스킬만)
 * @param internalCooldownSeconds 내부 쿨타임 (초). 0이면 없음.
 * @param movementSkill           이동 스킬인지 (돌진, 순간이동 등). 속박 중에는 쓸 수 없다
 * @param movableWhileHeld        유지형 스킬을 유지하는 중에도 이동, 점프할 수 있는지 ({@link #movable()})
 * @param heldWalkSpeed           유지 중 걷기만 할 수 있을 때의 이동 속도 배율 ({@link #walkable}). 0이면 걸을 수 없음
 */
public record SkillTiming(Kind kind, DoubleSupplier fullCharge, CastFx fx, double internalCooldownSeconds,
		boolean movementSkill, boolean movableWhileHeld, double heldWalkSpeed) {
	/** 궁극기가 아닌 스킬의 기본 내부 쿨타임 (초). */
	public static final double DEFAULT_INTERNAL_COOLDOWN = 0.8;
	/** 내부 쿨타임이 이 시간(초) 이상이면 핫바에 표시한다. */
	public static final double COOLDOWN_DISPLAY_SECONDS = 1.0;

	public enum Kind {
		NORMAL,
		CHARGE,
		CHANNEL
	}

	public SkillTiming {
		if (fullCharge.getAsDouble() < 0 || internalCooldownSeconds < 0 || heldWalkSpeed < 0) {
			throw new IllegalArgumentException("SkillTiming 값은 음수일 수 없습니다");
		}
	}

	/** 일반 스킬: 우클릭하면 바로 발동. 내부 쿨타임은 기본값. */
	public static SkillTiming normal() {
		return new SkillTiming(Kind.NORMAL, () -> 0.0, CastFx.DEFAULT, DEFAULT_INTERNAL_COOLDOWN, false, false, 0.0);
	}

	/** 충전 스킬: 누르고 있는 동안 충전 (fullCharge초에 최대), 떼면 발동. 내부 쿨타임은 기본값. */
	public static SkillTiming charge(double fullChargeSeconds) {
		return charge(() -> fullChargeSeconds);
	}

	/** 충전 시간이 게임 중에 바뀔 수 있는 충전 스킬 (수치 파일 {@code TuningFile}에서 읽음). 충전을 시작할 때의 값을 쓴다. */
	public static SkillTiming charge(DoubleSupplier fullChargeSeconds) {
		return new SkillTiming(Kind.CHARGE, fullChargeSeconds, CastFx.DEFAULT, DEFAULT_INTERNAL_COOLDOWN, false, false, 0.0);
	}

	/**
	 * 유지형 스킬: 우클릭을 누르고 있는 동안 효과가 계속되고, 떼면 끝난다. 내부 쿨타임은 기본값 (끝난 순간부터 센다).
	 * 유지 중에는 이동, 점프 불가 (시야는 돌릴 수 있음). 일반 데미지로는 끊기지 않고, CC에 걸리면 바로 끊긴다.
	 */
	public static SkillTiming channel() {
		return new SkillTiming(Kind.CHANNEL, () -> 0.0, CastFx.DEFAULT, DEFAULT_INTERNAL_COOLDOWN, false, false, 0.0);
	}

	/** 충전 이펙트를 바꾼다. */
	public SkillTiming fx(CastFx fx) {
		return new SkillTiming(kind, fullCharge, fx, internalCooldownSeconds, movementSkill, movableWhileHeld, heldWalkSpeed);
	}

	/** 이동 스킬로 정한다 (돌진, 순간이동 등). 속박 중에는 쓸 수 없고, 쓰는 도중 속박에 걸리면 바로 멈춘다. */
	public SkillTiming movement() {
		return new SkillTiming(kind, fullCharge, fx, internalCooldownSeconds, true, movableWhileHeld, heldWalkSpeed);
	}

	/**
	 * 유지형 스킬을 "유지 중 이동 가능"으로 정한다: 유지 중에도 이동, 점프, 달리기를 할 수 있다 (행동 제한을 걸지 않고,
	 * 아이템 사용 중 느려지는 바닐라 감속도 없앤다 ({@code ModItems})). 평타와 다른 스킬은 여전히 쓸 수 없다.
	 * 끊기는 규칙(일반 데미지로는 안 끊김, CC는 끊음, 속박은 안 끊음)은 그대로다. 유지형 스킬이 아니면 쓸 수 없다.
	 */
	public SkillTiming movable() {
		if (kind != Kind.CHANNEL) {
			throw new IllegalStateException("유지 중 이동 가능은 유지형 스킬에만 쓸 수 있음");
		}
		return new SkillTiming(kind, fullCharge, fx, internalCooldownSeconds, movementSkill, true, 0.0);
	}

	/**
	 * 유지형 스킬을 "유지 중 걷기만 가능"으로 정한다: 원래 이동 속도의 speed배(0.4 = 40%)로 걸을 수 있고, 점프, 달리기, 평타,
	 * 다른 스킬은 쓸 수 없다. 끊기는 규칙은 그대로다. 유지형 스킬이 아니면 쓸 수 없다.
	 */
	public SkillTiming walkable(double speed) {
		if (kind != Kind.CHANNEL) {
			throw new IllegalStateException("유지 중 걷기는 유지형 스킬에만 쓸 수 있음");
		}
		return new SkillTiming(kind, fullCharge, fx, internalCooldownSeconds, movementSkill, false, speed);
	}

	/** 유지 중 걷기만 가능한지 ({@link #walkable}). */
	public boolean walkableWhileHeld() {
		return heldWalkSpeed > 0.0;
	}

	/** 내부 쿨타임을 바꾼다 (초). 1초 이상이면 핫바 아이템 위에 쿨타임이 표시된다. */
	public SkillTiming internalCooldown(double seconds) {
		return new SkillTiming(kind, fullCharge, fx, seconds, movementSkill, movableWhileHeld, heldWalkSpeed);
	}

	public boolean isCharge() {
		return kind == Kind.CHARGE;
	}

	public boolean isChannel() {
		return kind == Kind.CHANNEL;
	}

	/** 누르고 있는 동안 아이템 사용 상태를 유지해야 하는지 (충전, 유지형). */
	public boolean isHeld() {
		return kind != Kind.NORMAL;
	}

	public int fullChargeTicks() {
		return Ticks.fromSeconds(fullCharge.getAsDouble());
	}

	public int internalCooldownTicks() {
		return Ticks.fromSeconds(internalCooldownSeconds);
	}
}
