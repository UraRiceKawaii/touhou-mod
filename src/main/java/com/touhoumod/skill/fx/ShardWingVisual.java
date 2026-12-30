package com.touhoumod.skill.fx;

import net.minecraft.resources.Identifier;

/**
 * 파편 폭발 날개 (클라이언트가 그림, 모두에게 보임). 엑시아 "발포 중독증".
 * 등 뒤 금빛 광원에서 붉은 결정 파편이 사방으로 터져 나오는 모양을 날개처럼 양옆으로 펼친다.
 *
 * <p>구성 (뒤에서 앞 순서로 그림):
 * <ol>
 *   <li>{@link Sun} 등 뒤 광원: 가운데가 하얗고 바깥으로 금빛, 주황으로 옅어지는 둥근 빛</li>
 *   <li>{@link Ghosts} 분홍 잔상: 가장 긴 파편 몇 개를 바깥으로 살짝 밀어 옅은 분홍으로 겹쳐 그린 그림자</li>
 *   <li>{@link Arc} 붉은 호: 날개를 감싸는 가늘게 빛나는 붉은 원호, 바깥으로 가시가 돋아 있음</li>
 *   <li>{@link Ring} 주황 고리: 날개 중심을 둘러싼 작은 원. 안쪽은 비어 있고 광원 빛만 보임</li>
 *   <li>{@link Flecks} 잔파편: 큰 파편 사이에 흩어진 작고 가는 파편</li>
 *   <li>{@link Shards} 큰 파편: 가운데가 굵고 양 끝이 날카로운 결정 바늘. 가운데 줄은 뜨거운 노란빛, 가장자리는 붉고
 *       끝은 분홍으로 투명해짐. 일부는 얕은 각도로 갈라진 곁가지가 있다</li>
 *   <li>{@link Lightning} 금빛 번개: 광원에서 지그재그로 뻗으며 나뭇가지처럼 갈라지는 가는 빛 줄기 (계속 일렁임)</li>
 * </ol>
 *
 * <p>모든 길이는 블록 단위. 파편 모양은 {@link Layout#seed}로 정해지는 고정된 무작위라 매번 같다 (번개만 계속 바뀜).
 * 날개 전체 크기는 {@link Layout}의 폭, 위·아래 높이로 정하고, 파편 길이는 그 안에 들어가는 비율로 정한다.
 *
 * @param id        설정 이름
 * @param layout    크기와 위치
 * @param shards    큰 파편
 * @param split     큰 파편이 불꽃처럼 갈라지는 모양
 * @param palette   큰 파편과 잔파편 색
 * @param flecks    잔파편
 * @param ghosts    분홍 잔상
 * @param lightning 금빛 번개
 * @param arc       붉은 호
 * @param ring      주황 고리 (안쪽에는 파편과 번개가 생기지 않음)
 * @param sun       등 뒤 광원
 * @param motion    움직임
 */
public record ShardWingVisual(Identifier id, Layout layout, Shards shards, Split split, Palette palette, Flecks flecks,
		Ghosts ghosts, Lightning lightning, Arc arc, Ring ring, Sun sun, Motion motion) implements FxVisual {

	/**
	 * 크기와 위치.
	 *
	 * @param width        날개 전체 폭 (양쪽 끝 사이)
	 * @param heightUp     중심에서 위로 뻗는 높이
	 * @param heightDown   중심에서 아래로 뻗는 높이 (위 + 아래 = 전체 높이)
	 * @param centerHeight 날개 중심 높이 (발에서, 키에 대한 비율. 0.6 ≈ 등 가운데)
	 * @param backOffset   등 뒤로 떨어진 거리
	 * @param sweepDegrees 날개 면이 옆에서 뒤로 젖혀진 각도 (도, 0 = 정확히 양옆)
	 * @param depthSpread  파편마다 앞뒤로 흩어진 거리 (입체감, 0이면 한 면)
	 * @param mirrored     true면 왼쪽 날개를 오른쪽과 똑같이 뒤집어 그림, false면 양쪽 모양이 다름
	 * @param seed         파편 모양을 정하는 수 (바꾸면 다른 모양)
	 */
	public record Layout(double width, double heightUp, double heightDown, double centerHeight, double backOffset,
			double sweepDegrees, double depthSpread, boolean mirrored, long seed) {
	}

	/**
	 * 큰 파편 (한쪽 날개 기준). 각도: 0 = 옆으로, 90 = 위로, 음수 = 아래로.
	 *
	 * @param count       개수
	 * @param angleFrom   맨 아래 파편 각도 (도)
	 * @param angleTo     맨 위 파편 각도 (도)
	 * @param angleJitter 각도 흔들림 (도, 고르게 놓지 않고 살짝 어긋나게)
	 * @param startFrom   중심에서 시작하는 거리 최소
	 * @param startTo     중심에서 시작하는 거리 최대
	 * @param reachFrom   끝이 닿는 거리 최소 (날개 크기에 대한 비율, 1 = 날개 끝)
	 * @param reachTo     끝이 닿는 거리 최대 (비율)
	 * @param widthFrom   가장 굵은 곳 폭 최소
	 * @param widthTo     가장 굵은 곳 폭 최대
	 * @param longEvery   몇 개마다 하나씩 날개 끝까지 닿는 긴 파편을 둘지 (0이면 없음)
	 * @param lateral     시작점이 옆으로 어긋난 거리 최대 (파편이 한 점에 모이지 않고 서로 엇갈리게)
	 * @param centerBias  가운데 각도로 몰리는 정도 (1 = 고르게, 클수록 옆으로 뻗는 파편이 많아 날개처럼 보임)
	 * @param spacing     파편 사이 간격이 들쭉날쭉한 정도 (0 = 모두 같은 간격, 1 = 넓은 곳과 좁은 곳이 크게 차이남)
	 */
	public record Shards(int count, double angleFrom, double angleTo, double angleJitter, double startFrom,
			double startTo, double reachFrom, double reachTo, double widthFrom, double widthTo, int longEvery,
			double lateral, double centerBias, double spacing) {
	}

	/**
	 * 큰 파편이 터져 나가는 불꽃처럼 갈라지는 모양. 파편은 뿌리 쪽 줄기에서 시작해 중간에 여러 갈래 끝으로 갈라지고
	 * (갈래 사이는 V자로 파임), 줄기 가장자리에서는 작은 불꽃 가시가 튀어나온다. 줄기와 갈래는 불꽃처럼 살짝 휘고,
	 * 갈래 끝과 가시는 계속 조금씩 늘었다 줄었다 하며 일렁인다.
	 *
	 * @param chance        갈라질 확률 (0~1, 안 갈라지면 뾰족한 한 덩어리)
	 * @param prongsMin     갈래 수 최소
	 * @param prongsMax     갈래 수 최대
	 * @param atFrom        갈라지는 위치 최소 (파편 길이 비율, 0 = 뿌리, 1 = 끝)
	 * @param atTo          갈라지는 위치 최대 (비율)
	 * @param spreadDegrees 갈래가 벌어지는 각도 (도, 가장 바깥 갈래 기준)
	 * @param sparksMax     줄기 가장자리 불꽃 가시 수 최대
	 * @param sparkLength   불꽃 가시 길이 (파편 길이 비율)
	 * @param bendDegrees   줄기와 갈래가 휘는 정도 (도)
	 * @param flicker       갈래 끝과 가시가 일렁이는 정도 (길이 비율, 0 = 안 움직임)
	 */
	public record Split(double chance, int prongsMin, int prongsMax, double atFrom, double atTo,
			double spreadDegrees, int sparksMax, double sparkLength, double bendDegrees, double flicker) {
	}

	/**
	 * 파편 색 (0xRRGGBB). 파편 단면: 가장자리 → 몸 → 가운데 뜨거운 줄. 끝으로 갈수록 끝 색으로 바뀌며 투명해진다.
	 *
	 * @param edgeColor 가장자리 색
	 * @param bodyColor 몸 색
	 * @param coreColor 가운데 뜨거운 줄 색
	 * @param tipColor  끝 색
	 * @param alpha     뿌리 쪽 불투명도 (0~1)
	 * @param tipAlpha  끝 불투명도 (0~1)
	 * @param coreAlpha 가운데 줄 불투명도 (0~1)
	 * @param glowAlpha 가장자리 바깥으로 번지는 빛 불투명도 (0~1)
	 * @param heat      파편마다 색이 달라지는 정도 (0 = 모두 같은 색, 클수록 노랗게 달아오른 파편과 짙은 붉은 파편이 섞임)
	 */
	public record Palette(int edgeColor, int bodyColor, int coreColor, int tipColor, float alpha, float tipAlpha,
			float coreAlpha, float glowAlpha, float heat) {
	}

	/**
	 * 잔파편 (한쪽 날개 기준). 큰 파편 사이 곳곳에 흩어진 작고 가는 파편. 색은 {@link Palette}.
	 *
	 * @param count      개수
	 * @param reachFrom  중심에서 떨어진 거리 최소 (날개 크기에 대한 비율)
	 * @param reachTo    중심에서 떨어진 거리 최대 (비율)
	 * @param lengthFrom 길이 최소
	 * @param lengthTo   길이 최대
	 * @param widthFrom  폭 최소
	 * @param widthTo    폭 최대
	 */
	public record Flecks(int count, double reachFrom, double reachTo, double lengthFrom, double lengthTo,
			double widthFrom, double widthTo) {
	}

	/**
	 * 분홍 잔상 (한쪽 날개 기준). 가장 긴 큰 파편 몇 개를 바깥으로 밀고 살짝 돌려 옅게 겹쳐 그린다.
	 *
	 * @param count       잔상을 둘 파편 수 (가장 긴 것부터)
	 * @param offset      바깥으로 밀린 거리
	 * @param angleOffset 돌아간 각도 (도)
	 * @param lengthScale 길이 배율
	 * @param color       색 (0xRRGGBB)
	 * @param alpha       불투명도 (0~1)
	 */
	public record Ghosts(int count, double offset, double angleOffset, double lengthScale, int color, float alpha) {
	}

	/**
	 * 금빛 번개 (한쪽 날개 기준). 광원에서 지그재그로 뻗고 나뭇가지처럼 갈라진다. 모양이 계속 바뀌며 일렁인다.
	 *
	 * @param bolts        줄기 수
	 * @param angleFrom    맨 아래 줄기 각도 (도)
	 * @param angleTo      맨 위 줄기 각도 (도)
	 * @param reachFrom    길이 최소 (날개 크기에 대한 비율)
	 * @param reachTo      길이 최대 (비율)
	 * @param segment      꺾이는 마디 하나 길이
	 * @param jagDegrees   마디마다 꺾이는 최대 각도 (도)
	 * @param branches     줄기 하나에서 갈라지는 가지 최대 수
	 * @param width        굵기
	 * @param coreColor    가운데 색 (0xRRGGBB)
	 * @param glowColor    둘레 빛 색 (0xRRGGBB)
	 * @param alpha        불투명도 (0~1)
	 * @param refreshTicks 모양이 바뀌는 간격 (틱, 총을 쏘는 동안은 두 배 빠름)
	 */
	public record Lightning(int bolts, double angleFrom, double angleTo, double reachFrom, double reachTo,
			double segment, double jagDegrees, int branches, double width, int coreColor, int glowColor, float alpha,
			int refreshTicks) {
	}

	/**
	 * 붉은 호 (한쪽 날개 기준). 날개 중심을 둘러싼 가는 원호와 바깥으로 돋은 가시.
	 *
	 * @param radius      반지름
	 * @param angleFrom   시작 각도 (도, 0 = 옆, 90 = 위)
	 * @param angleTo     끝 각도 (도)
	 * @param width       굵기 (가운데가 가장 굵고 양 끝으로 가늘어짐)
	 * @param spikes      가시 수
	 * @param spikeLength 가시 길이
	 * @param color       색 (0xRRGGBB)
	 * @param coreColor   가운데 줄 색 (0xRRGGBB)
	 * @param alpha       불투명도 (0~1)
	 */
	public record Arc(double radius, double angleFrom, double angleTo, double width, int spikes, double spikeLength,
			int color, int coreColor, float alpha) {
	}

	/**
	 * 주황 고리. 붉은 호 안쪽에서 날개 중심을 둘러싼 작은 원 (등 바로 뒤 면, 양쪽 날개가 공유).
	 * 고리 안쪽에는 파편과 번개가 생기지 않는다 (광원 빛만 보임).
	 *
	 * @param radius    반지름
	 * @param width     굵기
	 * @param color     색 (0xRRGGBB)
	 * @param coreColor 가운데 줄 색 (0xRRGGBB)
	 * @param alpha     불투명도 (0~1, 0이면 안 그림. 그래도 안쪽은 비워 둔다)
	 * @param clearance 고리 바깥으로 파편이 시작하기 전 비워 두는 거리
	 */
	public record Ring(double radius, double width, int color, int coreColor, float alpha, double clearance) {
	}

	/**
	 * 등 뒤 광원. 등 바로 뒤 면에 놓인 둥근 빛 (양쪽 날개가 공유).
	 *
	 * @param radius       반지름
	 * @param innerColor   가운데 색 (0xRRGGBB)
	 * @param midColor     중간 색 (0xRRGGBB)
	 * @param outerColor   바깥 색 (0xRRGGBB, 끝은 투명)
	 * @param alpha        불투명도 (0~1)
	 * @param pulse        크기가 숨 쉬는 정도 (반지름 비율)
	 * @param pulseSeconds 한 번 숨 쉬는 시간 (초)
	 */
	public record Sun(double radius, int innerColor, int midColor, int outerColor, float alpha, double pulse,
			double pulseSeconds) {
	}

	/**
	 * 움직임.
	 *
	 * @param openSeconds    펼쳐지는 시간 (초)
	 * @param shatterSeconds 부서지며 사라지는 시간 (초)
	 * @param bobAmplitude   파편이 떠다니는 높이
	 * @param bobSeconds     한 번 위아래로 떠다니는 시간 (초)
	 * @param firingBoost    총을 쏘는 동안 밝아지는 정도 (0~1)
	 */
	public record Motion(double openSeconds, double shatterSeconds, double bobAmplitude, double bobSeconds,
			float firingBoost) {
	}

	@Override
	public float casterAlpha() {
		return 0f; // 주인 1인칭 화면에서는 그리지 않는다
	}
}
