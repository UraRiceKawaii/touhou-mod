package com.touhoumod.client.mixin;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 그려질 아이템의 첫 레이어 (손에 든 총의 총구 위치 계산: {@link com.touhoumod.client.fx.GunMuzzles}). */
@Mixin(ItemStackRenderState.class)
public interface ItemStackRenderStateAccessor {
	@Invoker("firstLayer")
	ItemStackRenderState.LayerRenderState touhoumod$firstLayer();
}
