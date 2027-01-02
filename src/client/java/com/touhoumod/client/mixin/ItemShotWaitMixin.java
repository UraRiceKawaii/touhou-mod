package com.touhoumod.client.mixin;

import com.touhoumod.client.scope.ShotWait;
import com.touhoumod.item.SkillItem;
import com.touhoumod.skill.gun.GunSkill;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 조준경 총 아이템 위에 다음 발사까지 남은 시간을 바닐라 아이템 쿨타임과 같은 모양으로 그린다.
 * 진짜 아이템 쿨타임은 우클릭(조준)까지 막으므로 그림만 그린다.
 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class ItemShotWaitMixin {
	/** 발사 간격: 바닐라 쿨타임과 같은 색. 장전: 탄 수 표시의 장전 색과 같은 하늘색. */
	private static final int TOUHOUMOD$INTERVAL = 0x7FFFFFFF;
	private static final int TOUHOUMOD$RELOAD = 0xA050B8FF;

	@Shadow
	public abstract void fill(int x0, int y0, int x1, int y1, int color);

	@Inject(method = "itemCooldown", at = @At("TAIL"))
	private void touhoumod$shotWait(ItemStack stack, int x, int y, CallbackInfo ci) {
		if (!(stack.getItem() instanceof SkillItem item) || !(item.skill() instanceof GunSkill gun) || gun.scope() == null) {
			return;
		}
		float left = (float) ShotWait.left();
		if (left > 0f) {
			int top = y + Mth.floor(16f * (1f - left));
			fill(x, top, x + 16, top + Mth.ceil(16f * left),
					ShotWait.reloading() ? TOUHOUMOD$RELOAD : TOUHOUMOD$INTERVAL);
		}
	}
}
