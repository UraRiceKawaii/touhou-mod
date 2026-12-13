package com.touhoumod.skill.fx;

/**
 * 빛나는 구체 (클라이언트가 그림). 항상 보는 사람을 향하는 둥근 빛으로, 가운데는 꽉 찬 색이고
 * 바깥 테두리(halo)는 바깥으로 갈수록 부드럽게 투명해진다.
 * 빔에서는 시전하는 동안 마법진 중심에서 점점 커지고(충전), 발사 순간 커졌다가 빔이 가늘어질 때 같이 줄어든다.
 *
 * @param coreColor    가운데 색 (0xRRGGBB)
 * @param haloColor    테두리 빛 색 (0xRRGGBB)
 * @param chargeRadius 충전이 끝날 때의 가운데 반경 (블록)
 * @param fireRadius   발사 뒤 가운데 반경 (블록)
 * @param haloScale    가운데 반경 대비 테두리 빛 바깥 반경 (1보다 커야 보인다)
 * @param popTicks     발사 순간 커지는 데 걸리는 시간 (틱)
 */
public record GlowOrb(int coreColor, int haloColor, double chargeRadius, double fireRadius, double haloScale,
		int popTicks) {
	/** 구체 없음. */
	public static final GlowOrb NONE = new GlowOrb(0, 0, 0, 0, 1, 1);
}
