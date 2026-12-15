package com.touhoumod.skill;

import com.touhoumod.util.Ticks;

/**
 * 궁극기가 아닌 스킬의 발동 방식: 일반 / 충전, 선딜, 후딜. 캐릭터 정의에서 스킬마다 이것만 정하면 된다.
 * 진행은 {@link SkillCasts}가 맡는다.
 *
 * <ul>
 *   <li>일반 스킬 ({@link #normal}): 우클릭 한 번. 선딜이 지나면 스킬이 나간다.</li>
 *   <li>충전 스킬 ({@link #charge}): 우클릭을 누르고 있는 동안 충전(= 선딜), 떼는 순간 발동.
 *       최대 충전 시간이 지나도 계속 누르고 있을 수 있다. 스킬은 충전 정도(0~1)를 {@link SkillContext#charge()}로 받는다.</li>
 * </ul>
 * 선딜(충전) 중: 이동, 점프 불가, 시야는 돌릴 수 있음, 상대 팀에게 맞으면 취소. 이펙트와 소리({@link CastFx})가 모두에게 보인다.
 * 후딜 중: 이동, 점프, 평타, 다른 스킬 불가, 시야는 돌릴 수 있음, 맞아도 끊기지 않음.
 * 후딜은 스킬 동작(돌진, 방어 자세 등, {@link Skill#busy})이 끝난 뒤부터 센다.
 *
 * @param kind              일반 / 충전
 * @param startupSeconds    일반 스킬의 선딜 (초). 충전 스킬은 0.
 * @param fullChargeSeconds 충전 스킬이 최대로 충전되는 시간 (초). 일반 스킬은 0.
 * @param recoverySeconds   후딜 (초)
 * @param fx                선딜, 충전 이펙트와 소리
 */
public record SkillTiming(Kind kind, double startupSeconds, double fullChargeSeconds, double recoverySeconds, CastFx fx) {
	public enum Kind {
		NORMAL,
		CHARGE
	}

	public SkillTiming {
		if (startupSeconds < 0 || fullChargeSeconds < 0 || recoverySeconds < 0) {
			throw new IllegalArgumentException("SkillTiming 값은 음수일 수 없습니다");
		}
	}

	/** 일반 스킬: 선딜 startup초 뒤 발동, 후딜 recovery초. */
	public static SkillTiming normal(double startupSeconds, double recoverySeconds) {
		return new SkillTiming(Kind.NORMAL, startupSeconds, 0.0, recoverySeconds, CastFx.DEFAULT);
	}

	/** 충전 스킬: 누르고 있는 동안 충전 (fullCharge초에 최대), 떼면 발동, 후딜 recovery초. */
	public static SkillTiming charge(double fullChargeSeconds, double recoverySeconds) {
		return new SkillTiming(Kind.CHARGE, 0.0, fullChargeSeconds, recoverySeconds, CastFx.DEFAULT);
	}

	/** 선딜, 충전 이펙트를 바꾼다. */
	public SkillTiming fx(CastFx fx) {
		return new SkillTiming(kind, startupSeconds, fullChargeSeconds, recoverySeconds, fx);
	}

	public boolean isCharge() {
		return kind == Kind.CHARGE;
	}

	public int startupTicks() {
		return Ticks.fromSeconds(startupSeconds);
	}

	public int fullChargeTicks() {
		return Ticks.fromSeconds(fullChargeSeconds);
	}

	public int recoveryTicks() {
		return Ticks.fromSeconds(recoverySeconds);
	}
}
