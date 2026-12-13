package com.touhoumod.skill.fx;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * 파티클로 그리는 원기둥 레이저. 요우무 검기({@link BladeFx})와 같은 방식으로,
 * 단면 중심이 가장 촘촘하고 밝으며 바깥으로 갈수록 점이 (1 - 거리)^edgeFalloff 비율로 줄어들고 색도 바뀐다.
 * 중심축에는 일정 간격의 빛 줄기(core)를 따로 그어 가장 밝게 보이게 한다.
 * 모든 점을 한 번에 보내고 수명을 정해 두므로, 정해진 시간이 지나면 정확히 사라진다.
 */
public final class BeamFx {
	/**
	 * 레이저 모습 설정.
	 *
	 * @param centerColor 중심 색 (0xRRGGBB)
	 * @param edgeColor   바깥 끝 색. 중심에서 바깥으로 갈수록 이 색으로 바뀐다
	 * @param points      단면 전체에 뿌리는 기본 점 수 (레이저 전체 기준). 바깥쪽 파티클 양은 주로 이 값으로 정해진다
	 * @param centerBoost 중심 강조로 더 넣는 점 비율 (0.5 = points의 50%만큼 추가)
	 * @param centerReach 중심 강조 점이 퍼지는 범위 (단면 반경 대비 0~1)
	 * @param edgeFalloff 기본 분포가 바깥으로 줄어드는 정도. 클수록 바깥이 듬성듬성하다
	 * @param coreSpacing 중심축 빛 줄기의 점 간격 (블록). 0 이하면 그리지 않는다
	 * @param drift       점들이 수명 동안 앞으로 흘러가는 거리 (블록). 0이면 제자리
	 */
	public record Settings(int centerColor, int edgeColor, int points, double centerBoost, double centerReach,
			double edgeFalloff, double coreSpacing, double drift) {
	}

	private final Settings settings;

	public BeamFx(Settings settings) {
		this.settings = settings;
	}

	public Settings settings() {
		return settings;
	}

	/** 한 번 그릴 때 보내는 대략적인 파티클 수. */
	public int particleCount(double length) {
		int core = settings.coreSpacing() > 0 ? (int) (length / settings.coreSpacing()) + 1 : 0;
		return settings.points() + (int) Math.round(settings.points() * settings.centerBoost()) + core;
	}

	/**
	 * 레이저를 한 번 그린다.
	 *
	 * @param start    레이저 시작면 중심
	 * @param axis     레이저 방향 (단위 벡터)
	 * @param radius   반경 (판정 반경과 같게 넘기면 모습이 판정과 일치한다)
	 * @param length   길이
	 * @param duration 점 수명 (틱). 이 시간이 지나면 레이저가 사라진다
	 */
	public void draw(ServerLevel level, Vec3 start, Vec3 axis, double radius, double length, int duration) {
		RandomSource random = level.getRandom();
		Vec3[] basis = FxShapes.perpendicularBasis(axis);
		Vec3 motion = axis.scale(settings.drift());

		if (settings.coreSpacing() > 0) {
			for (double s = 0.0; s <= length; s += settings.coreSpacing()) {
				Vec3 pos = start.add(axis.scale(s));
				FxShapes.glow(level, pos, pos.add(motion), settings.centerColor(), duration, true);
			}
		}
		// 1) 기본 분포: 단면 전체, 바깥으로 갈수록 (1 - r)^edgeFalloff 비율로 줄어든다.
		scatter(level, random, basis, start, axis, radius, length, motion, duration,
				settings.points(), 1.0, settings.edgeFalloff());
		// 2) 중심 강조: 안쪽(centerReach)에만 조금 더, 이 안에서도 선형으로 줄어 끊김이 없다.
		scatter(level, random, basis, start, axis, radius, length, motion, duration,
				(int) Math.round(settings.points() * settings.centerBoost()), settings.centerReach(), 1.0);
	}

	private void scatter(ServerLevel level, RandomSource random, Vec3[] basis, Vec3 start, Vec3 axis, double radius,
			double length, Vec3 motion, int duration, int count, double reach, double falloff) {
		int placed = 0;
		int attempts = 0;
		while (placed < count && attempts++ < count * 50) {
			double k = Math.sqrt(random.nextDouble()); // reach 안에서의 거리 비율 (넓이 기준 고르게)
			if (random.nextDouble() > Math.pow(1.0 - k, falloff)) {
				continue;
			}
			double r = k * reach; // 단면 전체 기준 거리 비율 (0 = 중심, 1 = 바깥 끝)
			double angle = random.nextDouble() * Math.PI * 2.0;
			double s = random.nextDouble() * length;
			Vec3 pos = start.add(axis.scale(s))
					.add(basis[0].scale(Math.cos(angle) * r * radius))
					.add(basis[1].scale(Math.sin(angle) * r * radius));
			int color = FxShapes.lerpColor(settings.centerColor(), settings.edgeColor(), r);
			FxShapes.glow(level, pos, pos.add(motion), color, duration, true);
			placed++;
		}
	}
}
