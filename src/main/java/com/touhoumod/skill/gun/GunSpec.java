package com.touhoumod.skill.gun;

/**
 * 총 하나의 성능 ({@link GunSkill}). 캐릭터 파일에서 숫자만 바꾸면 된다.
 *
 * @param fireIntervalSeconds 발사 간격 (초). 틱(0.05초)으로 나누어떨어지지 않아도 남는 시간을 누적해 평균 속도가 정확히 맞는다
 * @param range               사거리 (블록)
 * @param speed               총알 속도 (초당 블록)
 * @param spreadWidth         사거리 끝 지점에서 총알이 퍼지는 가로 폭 (블록). 거리에 비례해 퍼진다
 * @param spreadHeight        사거리 끝 지점에서 총알이 퍼지는 세로 폭 (블록)
 * @param bulletSize          총알 판정 상자 한 변 (블록)
 * @param magazine            탄창 크기 (발)
 * @param reloadSeconds       장전 시간 (초, 장전 속도 배율이 있으면 그만큼 빨라짐)
 * @param autoReloadSeconds   총을 든 채 이 시간(초) 동안 쏘지 않으면 모션과 시간 없이 탄창이 가득 찬다 (0 이하면 없음)
 */
public record GunSpec(double fireIntervalSeconds, double range, double speed, double spreadWidth, double spreadHeight,
		double bulletSize, int magazine, double reloadSeconds, double autoReloadSeconds) {
	public GunSpec {
		if (fireIntervalSeconds <= 0.0 || speed <= 0.0 || range <= 0.0 || magazine <= 0) {
			throw new IllegalArgumentException("총 설정 오류");
		}
	}
}
