package com.touhoumod.client.mixin;

import net.minecraft.client.MouseHandler;
import net.minecraft.util.SmoothDouble;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 화면 복구({@code client/view/ViewReset})가 쌓인 마우스 이동량과 부드러운 회전을 비우는 데 쓴다. */
@Mixin(MouseHandler.class)
public interface MouseHandlerAccessor {
	@Accessor("accumulatedDX")
	void touhoumod$setAccumulatedDX(double value);

	@Accessor("accumulatedDY")
	void touhoumod$setAccumulatedDY(double value);

	@Accessor("smoothTurnX")
	SmoothDouble touhoumod$smoothTurnX();

	@Accessor("smoothTurnY")
	SmoothDouble touhoumod$smoothTurnY();
}
