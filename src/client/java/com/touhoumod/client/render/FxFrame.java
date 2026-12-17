package com.touhoumod.client.render;

import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/** 한 프레임을 그릴 때 이펙트에 넘겨주는 정보. 구현은 {@link FxRender}에 있다. */
public interface FxFrame {
	/** 카메라 월드 위치. 이펙트는 (월드 위치 - 카메라 위치)를 {@link FxCanvas}에 넘긴다. */
	Vec3 camera();

	/** 지난 틱에서 다음 틱까지 진행된 비율 (0~1). 움직임을 프레임 단위로 부드럽게 할 때 쓴다. */
	float partialTick();

	/** painter가 이 프레임에 layer 방식으로 그린다. painter 안의 그리기는 순서대로 그려진다. */
	void draw(FxLayer layer, Consumer<FxCanvas> painter);

	/**
	 * 항상 카메라를 바라보는 글자 (굵게, 가운데 정렬). 벽, 블록 뒤에 있으면 가려진다.
	 *
	 * @param center 글자 가운데 (카메라 기준 좌표)
	 * @param height 글자 높이 (블록)
	 * @param argb   글자 색 (0xAARRGGBB)
	 */
	void billboardText(Vec3 center, String text, double height, int argb);

	/**
	 * 항상 카메라를 바라보는 그림 한 장 (가장 밝게, 반투명 섞기). 벽, 블록 뒤에 있으면 가려진다.
	 *
	 * @param texture 그림 파일 ({@code <네임스페이스>:textures/.../이름.png})
	 * @param center  그림 가운데 (카메라 기준 좌표)
	 * @param size    그림 한 변 길이 (블록)
	 * @param argb    곱할 색과 불투명도 (0xFFFFFFFF면 그림 그대로)
	 */
	void billboardSprite(Identifier texture, Vec3 center, double size, int argb);
}
