package com.touhoumod.skill.fx;

import net.minecraft.resources.Identifier;

import java.util.Comparator;
import java.util.List;

/**
 * 궁극기 카메라 연출 (시전자 화면에서만 보이는 컷신). 캐릭터 파일에서 키프레임 몇 개로 정의한다.
 *
 * <p>좌표는 시전자 기준 로컬 좌표 (오른쪽, 위, 앞) 블록 단위다. 원점은 시전한 순간 시전자의 발 위치,
 * "앞"은 스킬 방향의 수평 성분 (위아래를 보고 쓴 빔이어도 수평 앞), "위"는 하늘 방향.
 * 예: Point(3, 2, -5) = 시전자 오른쪽 3, 위 2, 뒤 5.
 *
 * <ul>
 *   <li>{@link Shot}: 그 시간에 카메라가 있을 위치, 바라볼 지점, 시야각. 키프레임 사이는 자동으로 부드럽게 이어진다
 *       (속도가 끊기지 않는 곡선. 첫 키프레임에서 천천히 출발하고 마지막 키프레임에서 천천히 멈춘다).</li>
 *   <li>{@link Shot#firstPerson}: 시전자 1인칭 시점 (눈 위치, 보던 방향, 원래 시야각). 보통 0초에 둔다.</li>
 *   <li>{@link Shake}: 화면 흔들림. 연출 끝 시간에 두면 발사 순간 1인칭으로 돌아온 뒤에도 남은 시간만큼 흔들린다.</li>
 * </ul>
 *
 * <p>연출은 궁극기 시전 시간(고정됨 시간) 동안만 진행되고, 발사 순간 무조건 1인칭으로 돌아온다.
 * 마지막 키프레임 시간이 시전 시간과 다르면 모든 시간을 비율에 맞춰 늘이거나 줄인다.
 * 카메라가 블록 안으로 들어가려 하면 시전자 쪽으로 당겨진다. 연출 중에는 위아래 검은 띠와 궁극기 이름이 표시된다.
 * 플레이어는 /touhou settings cutscene off로 끌 수 있다.
 *
 * @param id     설정 이름 (서버와 클라이언트가 같은 설정을 찾는 데 쓴다)
 * @param shots  키프레임 목록 (시간 순서대로)
 * @param shakes 화면 흔들림 목록
 * @param dive   시전자 대신 에너지가 원점으로 떨어지는 모습 (없으면 null = 시전자가 실제 위치에 보임)
 * @param scene  도중에 다른 곳을 비추는 장면으로 바뀜 (없으면 null)
 */
public record Cutscene(Identifier id, List<Shot> shots, List<Shake> shakes, Dive dive, Scene scene)
		implements FxVisual {
	/** 시야각 칸에 이 값을 쓰면 플레이어의 원래 시야각. */
	public static final double PLAYER_FOV = 0.0;

	public Cutscene {
		if (shots.isEmpty()) {
			throw new IllegalArgumentException("Cutscene 키프레임이 없음: " + id);
		}
		shots = shots.stream().sorted(Comparator.comparingDouble(Shot::time)).toList();
		shakes = List.copyOf(shakes);
	}

	public Cutscene(Identifier id, List<Shot> shots, List<Shake> shakes, Dive dive) {
		this(id, shots, shakes, dive, null);
	}

	public Cutscene(Identifier id, List<Shot> shots, List<Shake> shakes) {
		this(id, shots, shakes, null, null);
	}

	/**
	 * time초부터 바로 바뀌는 둘째 장면. 좌표의 원점은 시전자가 아니라 서버가 정한 여러 지점({@code Cutscenes.playScene})의 가운데이고,
	 * 지점들이 흩어진 만큼 좌표가 함께 커져 모두 화면에 들어온다. 카메라는 벽에 당겨지지 않고, 가려지지 않는 쪽에서 비춘다.
	 *
	 * @param time  바뀌는 시간 (초)
	 * @param shots 키프레임 (시간은 연출 시작부터)
	 */
	public record Scene(double time, List<Shot> shots) {
	}

	/**
	 * 연출 화면에서만 시전자를 숨기고, 하늘에 모인 에너지가 원점으로 떨어지게 보인다 (다른 플레이어 화면은 그대로).
	 * 떨어지기 전에는 시작 자리에 에너지가 모이고, 연출이 끝나는 순간 원점에 닿는다. 그림은 스킬 이펙트가 그린다.
	 *
	 * @param time   떨어지기 시작하는 시간 (초)
	 * @param height 시작 높이 (블록)
	 * @param back   시작할 때 원점에서 뒤로 떨어진 거리 (블록)
	 */
	public record Dive(double time, double height, double back) {
	}

	/** 로컬 좌표 (오른쪽, 위, 앞). */
	public record Point(double right, double up, double forward) {
	}

	/**
	 * 키프레임.
	 *
	 * @param time        연출 시작 뒤 시간 (초)
	 * @param camera      카메라 위치 (로컬 좌표). firstPerson이면 무시
	 * @param lookAt      바라볼 지점 (로컬 좌표). firstPerson이면 무시
	 * @param fov         시야각 (도, 세로 기준. 마인크래프트 기본 70). {@link #PLAYER_FOV}면 플레이어 설정 시야각
	 * @param firstPerson 시전자 1인칭 시점인지
	 */
	public record Shot(double time, Point camera, Point lookAt, double fov, boolean firstPerson) {
		/** 1인칭 시점 키프레임. */
		public static Shot firstPerson(double time) {
			return new Shot(time, new Point(0, 0, 0), new Point(0, 0, 1), PLAYER_FOV, true);
		}

		/** 카메라 위치(오른쪽, 위, 앞), 바라볼 지점(오른쪽, 위, 앞), 시야각. */
		public static Shot at(double time, double camRight, double camUp, double camForward,
				double lookRight, double lookUp, double lookForward, double fov) {
			return new Shot(time, new Point(camRight, camUp, camForward), new Point(lookRight, lookUp, lookForward),
					fov, false);
		}
	}

	/**
	 * 화면 흔들림. 시작 순간 가장 세고 점점 약해진다.
	 *
	 * @param time     시작 시간 (연출 시작 뒤 초). 연출 끝 시간 = 발사 순간
	 * @param seconds  흔들리는 시간 (초)
	 * @param strength 세기 (시야가 흔들리는 최대 각도, 도)
	 */
	public record Shake(double time, double seconds, double strength) {
	}

	/** 정의된 연출 길이 (마지막 키프레임 시간, 초). */
	public double length() {
		return shots.getLast().time();
	}

	@Override
	public float casterAlpha() {
		return 1f;
	}
}
