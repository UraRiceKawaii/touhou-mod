package com.touhoumod.skill;

import com.touhoumod.util.Ticks;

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
 *       유지 중: 이동, 점프 불가, 시야는 돌릴 수 있음. 일반 데미지로는 끊기지 않고, CC({@code StatusDisplay#isCrowdControl})에
 *       걸리면 바로 끊긴다. 내부 쿨타임은 유지가 끝난 순간(끊긴 경우 포함)부터 센다.</li>
 * </ul>
 * 내부 쿨타임: 스킬을 쓴 뒤(충전 스킬은 발동한 동작이 끝난 뒤) 이 시간이 지나기 전에는 같은 스킬을 다시 쓸 수 없다.
 * 그동안 이동, 점프, 평타, 다른 스킬은 자유롭다. 화면이나 아이템에는 표시하지 않는다.
 * 기본값은 {@link #DEFAULT_INTERNAL_COOLDOWN}초이고, 스킬마다 {@link #internalCooldown(double)}으로 바꿀 수 있다.
 *
 * @param kind                    일반 / 충전
 * @param fullChargeSeconds       충전 스킬이 최대로 충전되는 시간 (초). 일반 스킬은 0.
 * @param fx                      충전 이펙트와 소리 (충전 스킬만)
 * @param internalCooldownSeconds 내부 쿨타임 (초). 0이면 없음.
 */
public record SkillTiming(Kind kind, double fullChargeSeconds, CastFx fx, double internalCooldownSeconds) {
	/** 궁극기가 아닌 스킬의 기본 내부 쿨타임 (초). */
	public static final double DEFAULT_INTERNAL_COOLDOWN = 0.8;

	public enum Kind {
		NORMAL,
		CHARGE,
		CHANNEL
	}

	public SkillTiming {
		if (fullChargeSeconds < 0 || internalCooldownSeconds < 0) {
			throw new IllegalArgumentException("SkillTiming 값은 음수일 수 없습니다");
		}
	}

	/** 일반 스킬: 우클릭하면 바로 발동. 내부 쿨타임은 기본값. */
	public static SkillTiming normal() {
		return new SkillTiming(Kind.NORMAL, 0.0, CastFx.DEFAULT, DEFAULT_INTERNAL_COOLDOWN);
	}

	/** 충전 스킬: 누르고 있는 동안 충전 (fullCharge초에 최대), 떼면 발동. 내부 쿨타임은 기본값. */
	public static SkillTiming charge(double fullChargeSeconds) {
		return new SkillTiming(Kind.CHARGE, fullChargeSeconds, CastFx.DEFAULT, DEFAULT_INTERNAL_COOLDOWN);
	}

	/**
	 * 유지형 스킬: 우클릭을 누르고 있는 동안 효과가 계속되고, 떼면 끝난다. 내부 쿨타임은 기본값 (끝난 순간부터 센다).
	 * 유지 중에는 이동, 점프 불가 (시야는 돌릴 수 있음). 일반 데미지로는 끊기지 않고, CC에 걸리면 바로 끊긴다.
	 */
	public static SkillTiming channel() {
		return new SkillTiming(Kind.CHANNEL, 0.0, CastFx.DEFAULT, DEFAULT_INTERNAL_COOLDOWN);
	}

	/** 충전 이펙트를 바꾼다. */
	public SkillTiming fx(CastFx fx) {
		return new SkillTiming(kind, fullChargeSeconds, fx, internalCooldownSeconds);
	}

	/** 내부 쿨타임을 바꾼다 (초, 표시 없음). */
	public SkillTiming internalCooldown(double seconds) {
		return new SkillTiming(kind, fullChargeSeconds, fx, seconds);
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
		return Ticks.fromSeconds(fullChargeSeconds);
	}

	public int internalCooldownTicks() {
		return Ticks.fromSeconds(internalCooldownSeconds);
	}
}
