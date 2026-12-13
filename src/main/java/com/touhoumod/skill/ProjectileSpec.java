package com.touhoumod.skill;

/**
 * 투사체 하나의 판정 설정. 데미지는 쏠 때 따로 넘긴다 ({@link Projectiles#launch}).
 *
 * <p>판정 상자는 투사체 위치를 중심으로 하는 축 정렬 상자다 (가로 width × 세로 depth × 높이 height).
 * 벽(블록)에는 항상 막혀서 사라진다. 블록 판정은 투사체 중심이 지나간 선으로 한다 (화살과 같은 방식).
 *
 * @param speed     속도 (초당 블록)
 * @param range     사거리 (블록). 이만큼 날아가면 사라진다
 * @param width     판정 가로 (x, 블록)
 * @param depth     판정 세로 (z, 블록)
 * @param height    판정 높이 (y, 블록)
 * @param stopOnHit true면 가장 먼저 맞은 대상 하나에게만 데미지를 주고 사라진다.
 *                  false면 대상을 관통하며, 같은 대상은 한 번만 맞는다
 */
public record ProjectileSpec(double speed, double range, double width, double depth, double height,
		boolean stopOnHit) {
	public ProjectileSpec {
		if (speed <= 0 || range <= 0 || width < 0 || depth < 0 || height < 0) {
			throw new IllegalArgumentException("ProjectileSpec: 속도, 사거리는 0보다 커야 하고 크기는 음수일 수 없습니다");
		}
	}
}
