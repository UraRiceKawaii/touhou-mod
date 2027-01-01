package com.touhoumod.skill.gun;

/**
 * 총 캐릭터의 조준점 모습 (클라이언트가 그림, 그 캐릭터를 고른 플레이어 본인 화면에만). 캐릭터 파일에서 숫자만 바꾸면 된다.
 * 크기는 GUI 픽셀 단위 (화면 배율이 커지면 같이 커진다). 선 안쪽 간격과 궁극기 원 크기는 크기 설정이 아니라
 * 총의 실제 탄퍼짐({@link GunSpec#spreadWidth()}, {@link GunSpec#spreadHeight()})과 지금 시야각으로 계산한다.
 *
 * @param normal   평소 조준점
 * @param hit      적중 표시 (X자)
 * @param reload   장전 진행 표시
 * @param ultimate 궁극기 중 화려한 조준점 (없으면 null)
 * @param ring     평소 조준점의 선 4개 대신 쓰는 고리 모양 (산탄총용, 없으면 null)
 * @param sidearm  왼손 권총을 쏠 수 있는 동안 함께 보이는 조준점 (없으면 null)
 * @param crystal  평소 조준점의 선 4개 대신 쓰는 수정 조각 모양 (저격총용, 없으면 null)
 */
public record GunCrosshair(Normal normal, Hit hit, Reload reload, Ultimate ultimate, Ring ring, Sidearm sidearm,
		Crystal crystal) {
	public GunCrosshair(Normal normal, Hit hit, Reload reload, Ultimate ultimate) {
		this(normal, hit, reload, ultimate, null, null, null);
	}

	public GunCrosshair crystal(Crystal crystal) {
		return new GunCrosshair(normal, hit, reload, ultimate, ring, sidearm, crystal);
	}

	public GunCrosshair ring(Ring ring) {
		return new GunCrosshair(normal, hit, reload, ultimate, ring, sidearm, crystal);
	}

	public GunCrosshair sidearm(Sidearm sidearm) {
		return new GunCrosshair(normal, hit, reload, ultimate, ring, sidearm, crystal);
	}

	/**
	 * 저격총 조준점: 가운데 작은 마름모, 상하좌우의 뾰족한 수정 조각, 그 사이 대각선의 가는 고리 조각.
	 * 조각의 안쪽 끝이 실제 탄퍼짐이다. 쏘면 조각이 벌어졌다 돌아오고, 장전 중에는 고리가 차오른다.
	 *
	 * @param color     조각과 점 색 (0xRRGGBB)
	 * @param glowColor 둘레 빛과 고리 색 (0xRRGGBB)
	 * @param dotSize   가운데 마름모 한 변
	 * @param length    옆과 위 조각 길이 (아래 조각은 1.5배)
	 * @param width     조각의 가장 굵은 곳
	 * @param arcWidth  고리 조각 굵기
	 * @param arc       고리 조각 하나의 길이 (도)
	 * @param arcAlpha  고리 조각 불투명도
	 * @param kick      쏠 때 벌어지는 최대 거리
	 */
	public record Crystal(int color, int glowColor, double dotSize, double length, double width, double arcWidth,
			double arc, float arcAlpha, double kick) {
	}

	/**
	 * 산탄총 조준점: 가운데 점, 네 조각으로 끊긴 빛나는 고리, 산탄이 벌어지는 양 끝의 괄호.
	 * 장전 중에는 고리가 위에서부터 시계 방향으로 차오른다. 적중 X자는 고리의 끊긴 틈에 뜬다.
	 *
	 * @param color          고리와 점 색 (0xRRGGBB)
	 * @param glowColor      고리 둘레 빛 색 (0xRRGGBB)
	 * @param radius         고리 반지름 (권총 조준점이 함께 보이면 그 바깥까지 커진다)
	 * @param width          고리 굵기
	 * @param glowWidth      둘레 빛 굵기
	 * @param arc            고리 네 조각의 길이 비율 (1 = 틈 없음)
	 * @param dotSize        가운데 점 크기
	 * @param kick           쏠 때 고리가 커지는 최대 거리
	 * @param bracketDegrees 양옆 괄호의 길이 (도)
	 * @param bracketAlpha   양옆 괄호 불투명도
	 */
	public record Ring(int color, int glowColor, double radius, double width, double glowWidth, double arc,
			double dotSize, double kick, double bracketDegrees, float bracketAlpha) {
	}

	/**
	 * 왼손 권총 조준점: 네모의 네 모서리. 반폭은 권총의 실제 탄퍼짐.
	 *
	 * @param color      색 (0xRRGGBB)
	 * @param emptyColor 탄이 없을 때 색 (0xRRGGBB)
	 * @param length     모서리 선 길이
	 * @param width      굵기
	 * @param minHalf    반폭 최솟값
	 * @param kick       쏠 때 벌어지는 거리
	 */
	public record Sidearm(int color, int emptyColor, double length, double width, double minHalf, double kick) {
	}

	/**
	 * 평소 조준점: 가운데 점 + 상하좌우 짧은 선 4개, 테두리를 둘러 밝은 곳과 어두운 곳 모두에서 보이게.
	 *
	 * @param color        선과 점 색 (0xRRGGBB)
	 * @param outlineColor 테두리 색 (0xRRGGBB)
	 * @param alpha        불투명도
	 * @param outline      테두리 두께 (GUI 픽셀)
	 * @param dotSize      가운데 점 한 변
	 * @param lineLength   선 길이
	 * @param lineWidth    선 굵기
	 * @param minGap       선 안쪽 간격 최솟값 (탄퍼짐이 아주 작을 때도 점과 선이 붙지 않게)
	 * @param kick         쏘는 동안 선이 바깥으로 벌어지는 최대 거리 (보여 주는 연출일 뿐, 실제 탄퍼짐은 그대로)
	 * @param kickPerShot  한 발마다 벌어지는 정도 (0~1, 최대 거리 비율)
	 * @param kickRecover  멈추면 초당 돌아오는 정도 (최대 거리 비율)
	 */
	public record Normal(int color, int outlineColor, float alpha, double outline, double dotSize, double lineLength,
			double lineWidth, double minGap, double kick, double kickPerShot, double kickRecover) {
	}

	/**
	 * 적중 표시: 조준점 둘레 대각선 4개로 된 작은 X자. 처치하면 다른 색으로 조금 더 오래.
	 *
	 * @param color      맞혔을 때 색 (0xRRGGBB)
	 * @param killColor  처치했을 때 색 (0xRRGGBB)
	 * @param inner      가운데서 X자 선이 시작하는 거리
	 * @param length     X자 선 하나 길이
	 * @param width      X자 선 굵기
	 * @param seconds    맞혔을 때 보이는 시간 (초)
	 * @param killSeconds 처치했을 때 보이는 시간 (초)
	 */
	public record Hit(int color, int killColor, double inner, double length, double width, double seconds,
			double killSeconds) {
	}

	/**
	 * 장전 진행 표시: 장전 중에는 선 대신 가운데 점 둘레로 동그란 표시가 위에서부터 시계 방향으로 차오른다.
	 *
	 * @param color      차오른 부분 색 (0xRRGGBB)
	 * @param trackColor 아직 안 찬 부분 색 (0xRRGGBB)
	 * @param trackAlpha 아직 안 찬 부분 불투명도
	 * @param radius     반지름
	 * @param width      굵기
	 */
	public record Reload(int color, int trackColor, float trackAlpha, double radius, double width) {
	}

	/**
	 * 궁극기 중 조준점: 가운데 점과 빛나는 원(크기 = 실제 탄퍼짐), 원 위의 얇은 고리, 좌우의 빛 조각 날개,
	 * 원 테두리를 따라 줄어드는 남은 탄 게이지. 발동하면 날개가 촤악 펼쳐지고 끝나면 접히며 평소 조준점으로 돌아간다.
	 *
	 * @param color         원, 점, 고리, 날개 색 (0xRRGGBB)
	 * @param glowColor     원과 날개 둘레로 번지는 빛 색 (0xRRGGBB)
	 * @param hitColor      적중 순간 원이 반짝이는 색 (0xRRGGBB)
	 * @param transitionSeconds 평소 조준점 ↔ 궁극기 조준점이 바뀌는 시간 (초, 날개가 펼쳐지고 접히는 시간)
	 * @param minRadius     원 반지름 최솟값 (탄퍼짐이 아주 작을 때도 안쪽이 보이게)
	 * @param ringWidth     원 굵기
	 * @param glowWidth     원 둘레 빛 굵기
	 * @param dotSize       가운데 점 한 변
	 * @param halo          원 위의 얇은 고리
	 * @param wings         좌우 날개
	 * @param ammo          남은 탄 게이지
	 * @param hitFlashSeconds 적중 시 원이 붉게 반짝이는 시간 (초)
	 * @param maxScreenWidth 날개를 포함한 전체 폭 최대 (화면 폭 비율). 넘으면 날개를 줄인다
	 */
	public record Ultimate(int color, int glowColor, int hitColor, double transitionSeconds, double minRadius,
			double ringWidth, double glowWidth, double dotSize, Halo halo, Wings wings, Ammo ammo,
			double hitFlashSeconds, double maxScreenWidth) {
	}

	/**
	 * 원 위에 떠 있는 얇은 고리 (납작한 타원).
	 *
	 * @param lift    원 꼭대기에서 고리 중심까지 높이
	 * @param radius  고리 가로 반지름 (원 반지름 배율)
	 * @param flatten 세로/가로 비율 (작을수록 납작)
	 * @param width   굵기
	 * @param alpha   불투명도
	 */
	public record Halo(double lift, double radius, double flatten, double width, float alpha) {
	}

	/**
	 * 좌우 날개: 길고 뾰족한 빛 조각이 원 바깥에서 부채꼴로 퍼진다 (궁극기 날개와 같은 모양).
	 *
	 * @param shards      한쪽 조각 수
	 * @param angleFrom   가장 아래 조각 각도 (도, 0 = 수평 바깥, 위가 +)
	 * @param angleTo     가장 위 조각 각도
	 * @param gap         원 바깥에서 조각이 시작하는 거리
	 * @param lengthFrom  가장 짧은 조각 길이
	 * @param lengthTo    가장 긴 조각 길이
	 * @param width       조각 가장 굵은 곳 굵기
	 * @param alpha       불투명도 (살짝 반투명)
	 * @param glowAlpha   조각 둘레 빛 불투명도
	 * @param shotFlashSeconds 쏠 때마다 끝이 밝아지며 떨리는 시간 (초)
	 * @param jitter      쏠 때 끝이 떨리는 정도 (GUI 픽셀)
	 * @param flapDegrees 궁극기 동안 날개가 천천히 위아래로 파닥이는 각도 (도, 0 = 안 파닥임). 총 발사와 상관없다
	 * @param flapSeconds 한 번 파닥이는 데 걸리는 시간 (초)
	 */
	public record Wings(int shards, double angleFrom, double angleTo, double gap, double lengthFrom, double lengthTo,
			double width, float alpha, float glowAlpha, double shotFlashSeconds, double jitter, double flapDegrees,
			double flapSeconds) {
	}

	/**
	 * 남은 탄 게이지: 원 바깥 테두리를 따라 위에서부터 시계 방향으로, 쏠수록 줄어든다.
	 *
	 * @param color      게이지 색 (0xRRGGBB)
	 * @param lowColor   탄이 적을 때 색 (0xRRGGBB)
	 * @param lowAmmo    이 발 수 이하면 lowColor
	 * @param trackAlpha 빈 부분 불투명도
	 * @param offset     원 바깥으로 떨어진 거리
	 * @param width      굵기
	 */
	public record Ammo(int color, int lowColor, int lowAmmo, float trackAlpha, double offset, double width) {
	}
}
