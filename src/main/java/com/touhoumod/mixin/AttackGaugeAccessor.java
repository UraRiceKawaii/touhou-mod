package com.touhoumod.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 공격 게이지 (마지막으로 휘두른 뒤 지난 틱). */
@Mixin(LivingEntity.class)
public interface AttackGaugeAccessor {
	@Accessor("attackStrengthTicker")
	int touhoumod$getAttackTicks();

	@Accessor("attackStrengthTicker")
	void touhoumod$setAttackTicks(int ticks);

	@Accessor("itemSwapTicker")
	void touhoumod$setItemSwapTicks(int ticks);
}
