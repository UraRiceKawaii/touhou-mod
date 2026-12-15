package com.touhoumod.skill.fx;

import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * 클라이언트가 직접 그리는 빛나는 칼날(검기)의 모습 설정 ({@link FxVisual}).
 *
 * <ul>
 *   <li>몸통: 같은 모양({@link BladeShape})을 크기만 줄인 껍질 여러 겹을 반투명하게 겹친다.
 *       바깥 껍질은 옅고 안쪽 껍질일수록 진해서, 중심은 밝고 진하며 가장자리로 갈수록 부드럽게 흐려진다.</li>
 *   <li>결(fringe): 몸통 표면에서 바깥으로 삐죽삐죽 뻗는 가는 줄무늬. 길이가 제각각이고 끝으로 갈수록 투명해져
 *       가장자리가 붓으로 그은 듯 거칠게 퍼진다. 여러 겹을 둘 수 있고, 목록 순서대로(앞 = 아래) 그려진다.
 *       줄무늬의 모양은 고정이라 날아가는 동안 흔들리지 않는다.</li>
 * </ul>
 *
 * @param id          설정 이름
 * @param casterAlpha 시전자 화면에서의 불투명도 비율
 * @param shape       칼날 모양
 * @param fringes     결 목록 (먼저 그릴 것부터). 비우면 결 없음
 * @param shells      몸통 껍질 목록 (바깥부터 안쪽 순서를 권장). 결 위에 그려진다
 * @param flash       나타나는 순간 짧게 번쩍이는 빛 (없으면 {@link Flash#NONE})
 */
public record BladeVisual(Identifier id, float casterAlpha, BladeShape shape, List<Fringe> fringes,
		List<Shell> shells, Flash flash) implements FxVisual {

	/**
	 * 검기가 나타나는 순간의 번쩍임: 칼날 전체가 하얗게 한 번 더 겹쳐 빛나고, 칼날 가운데에서 빛 덩어리가 터졌다 사라진다.
	 * 시작 순간 가장 밝고 ticks 동안 빠르게 사라진다.
	 *
	 * @param ticks     번쩍이는 시간 (틱)
	 * @param bladeGlow 칼날 위에 겹쳐 그리는 빛의 세기 (0 = 없음, 1 = 칼날을 한 번 더 겹친 만큼)
	 * @param coreColor 빛 덩어리 가운데 색 (0xRRGGBB)
	 * @param haloColor 빛 덩어리 바깥 빛 색
	 * @param radius    빛 덩어리 반경 (블록). 바깥 빛은 이 크기의 3배까지 퍼진다
	 * @param height    빛 덩어리 높이 (칼날 높이 대비 비율, 0 = 바닥, 1 = 꼭대기)
	 */
	public record Flash(int ticks, float bladeGlow, int coreColor, int haloColor, double radius, double height) {
		public static final Flash NONE = new Flash(0, 0f, 0xFFFFFF, 0xFFFFFF, 0.0, 0.0);
	}

	/**
	 * 몸통 껍질 하나.
	 *
	 * @param scale 모양 대비 단면 크기 (1 = 칼날 바깥 테두리, 작을수록 안쪽). 높이는 그대로다
	 * @param alpha 불투명도 (0~1). 시선이 껍질을 지날 때 앞뒷면 두 번 겹쳐 보인다
	 * @param color 색 (0xRRGGBB)
	 */
	public record Shell(double scale, float alpha, int color) {
	}

	/**
	 * 결 한 겹: 몸통 표면에서 바깥으로 뻗는 줄무늬들.
	 *
	 * @param color      색 (0xRRGGBB)
	 * @param alpha      뿌리 쪽 불투명도 (0~1). 끝으로 갈수록 0이 된다
	 * @param length     줄무늬 길이 (그 자리 단면 반경 대비 비율). 단면이 작은 꼭대기로 갈수록 짧아져 끝이 뾰족하게 유지된다
	 * @param randomness 길이가 제각각인 정도 (0 = 모두 같음, 1 = 0~length 사이에서 제각각)
	 * @param width      줄무늬 뿌리 굵기 (블록)
	 * @param perRing    단면 한 바퀴에 놓는 줄무늬 수
	 * @param heightRows 높이 방향 줄 수
	 */
	public record Fringe(int color, float alpha, double length, double randomness, double width, int perRing,
			int heightRows) {
	}

	public BladeVisual {
		fringes = List.copyOf(fringes);
		shells = List.copyOf(shells);
	}
}
