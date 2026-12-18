package com.touhoumod.mixin;

import com.touhoumod.effect.Invisibility;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.waypoints.WaypointTransmitter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * 투명화({@link Invisibility}) 중에는 같은 팀이 아닌 플레이어의 위치 표시 바(바닐라 로케이터 바)에 나오지 않는다.
 * 투명화가 바뀔 때 {@link Invisibility}가 연결을 다시 만든다. 발소리는 {@link InvisibleStepsMixin}.
 */
@Mixin(LivingEntity.class)
public abstract class InvisibleTraceMixin {
	@Inject(method = "makeWaypointConnectionWith", at = @At("HEAD"), cancellable = true)
	private void touhoumod$hideFromLocatorBar(ServerPlayer receiver,
			CallbackInfoReturnable<Optional<WaypointTransmitter.Connection>> cir) {
		if (Invisibility.hiddenFrom((LivingEntity) (Object) this, receiver)) {
			cir.setReturnValue(Optional.empty());
		}
	}
}
