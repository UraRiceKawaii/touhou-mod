package com.touhoumod.client.fx;

import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.fx.shape.GlowOrbShape;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.effect.ModEffects;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * 플레이어 몸 자체의 모습을 바꾸는 표시 (모두에게 보임, {@code mixin/BodyTintMixin}과 {@code mixin/AvatarLookMixin}이 그릴 때 부른다).
 *
 * <ul>
 *   <li>불사({@link ModEffects#UNDYING}): 몸 전체가 어두운 곳에서도 밝은 붉은색으로 맥박치듯 빛나고, 몸 주위로 붉은 빛이 번진다.
 *       발광 테두리와 달리 벽 뒤에서는 보이지 않는다.</li>
 *   <li>회피: 잠깐 몸이 흐릿(반투명)해진다.</li>
 * </ul>
 */
public final class BodyTints {
	/** 불사: 몸에 곱하는 색 (옅을 때 ~ 진할 때), 한 번 맥박치는 시간 (틱), 둘레 빛의 색, 반경, 불투명도. */
	private static final int UNDYING_TINT_LIGHT = 0xFFFF7070;
	private static final int UNDYING_TINT_DEEP = 0xFFFF2828;
	private static final double PULSE_TICKS = 12.0;
	private static final int AURA_COLOR = 0xFF1828;
	private static final double AURA_RADIUS = 1.25;
	private static final float AURA_ALPHA = 0.4f;
	private static final int FULL_BRIGHT = 0xF000F0;

	/** 흐릿한 엔티티 id → 끝나는 게임 시간. */
	private static final Map<Integer, Long> BLURRED = new HashMap<>();

	private BodyTints() {
	}

	public static void register() {
		FxRender.register(BodyTints::renderAura);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(BLURRED::clear));
	}

	static void blur(int entityId, int ticks) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level != null) {
			long now = level.getGameTime();
			BLURRED.values().removeIf(until -> now >= until);
			BLURRED.put(entityId, now + ticks);
		}
	}

	private static boolean undying(int entityId) {
		return StatusMarkersClient.holders(ModEffects.UNDYING).contains(entityId);
	}

	private static double pulse(double time) {
		return 0.5 + 0.5 * Math.sin(time / PULSE_TICKS * Math.PI * 2.0);
	}

	/** 그릴 준비가 끝난 플레이어 모습을 고친다. */
	public static void modify(AvatarRenderState state) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return;
		}
		if (undying(state.id)) {
			state.lightCoords = FULL_BRIGHT;
		}
		Long until = BLURRED.get(state.id);
		if (until != null && level.getGameTime() < until && !state.isInvisible) {
			// 바닐라가 "투명하지만 나에게는 보이는" 대상을 그리는 방식 (몸이 반투명)
			state.isInvisible = true;
			state.isInvisibleToPlayer = false;
		}
	}

	/** 몸에 곱할 색. */
	public static int tint(int entityId, int original) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null || !undying(entityId)) {
			return original;
		}
		return ARGB.multiply(original, ARGB.linearLerp((float) pulse(level.getGameTime()), UNDYING_TINT_LIGHT,
				UNDYING_TINT_DEEP));
	}

	private static void renderAura(FxFrame frame) {
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null) {
			return;
		}
		for (int id : StatusMarkersClient.holders(ModEffects.UNDYING)) {
			Entity entity = level.getEntity(id);
			if (entity == null || entity.isRemoved() || entity.isInvisibleTo(mc.player)
					|| entity == mc.player && mc.options.getCameraType().isFirstPerson() && !CameraControl.isDetached()) {
				continue;
			}
			double pulse = pulse(level.getGameTime() + frame.partialTick());
			Vec3 center = entity.getPosition(frame.partialTick()).add(0.0, entity.getBbHeight() * 0.55, 0.0)
					.subtract(frame.camera());
			float alpha = AURA_ALPHA * (float) (0.6 + 0.4 * pulse);
			frame.draw(FxLayer.GLOW, canvas -> GlowOrbShape.draw(canvas, center, 0.05, AURA_RADIUS, AURA_COLOR,
					AURA_COLOR, alpha));
		}
	}
}
