package com.touhoumod.client.mixin;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 아이템 모델 json의 display 변환 (손에 든 총의 총구 위치 계산: {@link com.touhoumod.client.fx.GunMuzzles}). */
@Mixin(ItemStackRenderState.LayerRenderState.class)
public interface ItemLayerAccessor {
	@Accessor("itemTransform")
	ItemTransform touhoumod$itemTransform();
}
