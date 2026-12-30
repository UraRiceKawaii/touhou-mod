package com.touhoumod.skill.fx;

import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * 클라이언트가 직접 그리는 빔 + 원형 마법진 + 룬 고리 + 빛나는 구체의 모습 설정 ({@link FxVisual}).
 *
 * <h2>빔</h2>
 * 중심축을 감싸는 원통 여러 겹(층)으로 그린다. 어느 방향에서 보든 각 층이 섞이지 않고 또렷한 색 띠로 보이며,
 * 가장 바깥 층의 테두리에서 또렷하게 끊긴다. 굵기는 전체 길이에서 일정하다.
 * 보이는 시간의 마지막 shrinkTicks 동안 굵기가 줄어들며 사라진다.
 *
 * <h2>마법진</h2>
 * 빔 시작면에 빔 방향을 정면으로 마주 보게 세워지고, 빔이 끝날 때까지 남아 있다.
 *
 * <h2>룬 고리, 구체</h2>
 * 룬 고리는 빔을 따라 놓여 빔을 감싸고({@link RuneRings}), 구체는 빔 시작점(마법진 중심)에서 빛난다({@link GlowOrb}).
 *
 * <h2>시전자 화면</h2>
 * 빔, 룬 고리, 구체는 시전자의 시야를 가리므로 casterAlpha 비율로 반투명하게 그린다. 마법진은 항상 선명하다.
 *
 * @param id          설정 이름
 * @param casterAlpha 시전자 화면에서 빔, 룬 고리, 구체의 불투명도 비율
 * @param layers      빔 층 목록 (안쪽부터 바깥쪽 순서)
 * @param shrinkTicks 빔이 줄어들며 사라지는 시간 (틱)
 * @param circle      마법진 모습
 * @param runeRings   빔을 감싸는 룬 고리 ({@link RuneRings#NONE}이면 없음)
 * @param orb         빔 시작점의 빛나는 구체 ({@link GlowOrb#NONE}이면 없음)
 * @param scope       발사할 때 시전자 앞에 나타나는 악마 조준경 문양 ({@link DevilScope#NONE}이면 없음)
 */
public record BeamVisual(Identifier id, float casterAlpha, List<Layer> layers, int shrinkTicks, MagicCircle circle,
		RuneRings runeRings, GlowOrb orb, DevilScope scope) implements FxVisual {

	/** 조준경 문양이 없는 빔. */
	public BeamVisual(Identifier id, float casterAlpha, List<Layer> layers, int shrinkTicks, MagicCircle circle,
			RuneRings runeRings, GlowOrb orb) {
		this(id, casterAlpha, layers, shrinkTicks, circle, runeRings, orb, DevilScope.NONE);
	}

	/**
	 * 빔의 한 층.
	 *
	 * @param radius 빔 반경 대비 이 층의 바깥 반경 (0~1). 가장 바깥 층은 1이어야 테두리가 굵기와 맞는다
	 * @param color  색 (0xRRGGBB)
	 * @param alpha  이 층의 불투명도 (0~1). 1보다 작으면 반투명
	 */
	public record Layer(double radius, int color, float alpha) {
		/** 불투명한 층. */
		public Layer(double radius, int color) {
			this(radius, color, 1f);
		}
	}

	public BeamVisual {
		layers = List.copyOf(layers);
	}
}
