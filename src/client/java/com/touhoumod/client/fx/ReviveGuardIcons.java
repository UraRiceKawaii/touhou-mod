package com.touhoumod.client.fx;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.fx.shape.GlowOrbShape;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.network.ReviveGuardHoldersPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 부활 보호가 있는 플레이어 주변을 천천히 도는 작은 부활 아이콘 (모두에게 보임, 상대 팀 포함).
 * 누가 부활 보호를 가졌는지는 서버가 {@link ReviveGuardHoldersPayload}로 알려 준다. 부활 보호가 사라지면 아이콘도 사라진다.
 * 아이콘 뒤에는 은은한 연두색 빛 번짐이 천천히 밝아졌다 어두워진다.
 * 내 아이콘은 1인칭일 때 그리지 않는다 (내 시야를 가리지 않게). 3인칭, 컷신에서는 보인다.
 *
 * <p>그림: {@code assets/touhoumod/textures/fx/revive_guard_icon.png} (정사각형, 투명 배경). 이 파일만 바꾸면 된다.
 */
public final class ReviveGuardIcons {
	// ===================== 모습 (여기서 바꾼다) =====================

	private static final Identifier TEXTURE = TouhouMod.id("textures/fx/revive_guard_icon.png");
	/** 아이콘 크기 (블록). */
	private static final double SIZE = 0.57;
	/** 도는 반지름 (블록), 높이 (키 비율, 0.5 = 허리 근처). */
	private static final double RADIUS = 1.0;
	private static final double HEIGHT = 0.5;
	/** 한 바퀴 도는 시간 (틱). */
	private static final double PERIOD_TICKS = 80.0;
	/** 위아래로 살짝 떠다니는 폭 (블록), 주기 (틱). */
	private static final double BOB = 0.08;
	private static final double BOB_PERIOD_TICKS = 36.0;
	/** 그림에 곱할 색과 불투명도 (0xAARRGGBB). */
	private static final int TINT = 0xFFFFFFFF;
	/** 아이콘 뒤의 은은한 빛 번짐: 가운데 반경, 번짐 반경 (블록), 가운데 색, 번짐 색, 불투명도. */
	private static final double GLOW_CORE = 0.16;
	private static final double GLOW_HALO = 0.5;
	private static final int GLOW_CORE_COLOR = 0xF4FFD6;
	private static final int GLOW_HALO_COLOR = 0xA8FF5C;
	private static final float GLOW_ALPHA = 0.45f;
	/** 빛이 천천히 숨 쉬듯 밝아졌다 어두워지는 주기 (틱), 폭 (0~1). */
	private static final double PULSE_PERIOD_TICKS = 40.0;
	private static final double PULSE = 0.25;

	/** 부활 보호가 있는 플레이어 엔티티 id. 렌더 스레드에서만 접근한다. */
	private static List<Integer> holders = List.of();

	private ReviveGuardIcons() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(ReviveGuardHoldersPayload.TYPE,
				(payload, context) -> holders = payload.entityIds());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> holders = List.of()));
		FxRender.register(ReviveGuardIcons::render);
	}

	private static void render(FxFrame frame) {
		if (holders.isEmpty()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null) {
			return;
		}
		double time = level.getGameTime() + frame.partialTick();
		for (int id : holders) {
			Entity entity = level.getEntity(id);
			if (entity == null || entity.isRemoved() || entity.isInvisibleTo(mc.player)) {
				continue;
			}
			if (entity == mc.player && mc.options.getCameraType().isFirstPerson() && !CameraControl.isDetached()) {
				continue; // 내 1인칭 시야는 가리지 않는다
			}
			double angle = (time / PERIOD_TICKS + id * 0.37) * Math.PI * 2.0;
			double bob = Math.sin((time / BOB_PERIOD_TICKS + id * 0.21) * Math.PI * 2.0) * BOB;
			Vec3 center = entity.getPosition(frame.partialTick())
					.add(Math.cos(angle) * RADIUS, entity.getBbHeight() * HEIGHT + bob, Math.sin(angle) * RADIUS)
					.subtract(frame.camera());
			float pulse = (float) (1.0 - PULSE + PULSE * Math.sin((time / PULSE_PERIOD_TICKS + id * 0.13) * Math.PI * 2.0));
			frame.draw(FxLayer.GLOW, canvas -> GlowOrbShape.draw(canvas, center, GLOW_CORE, GLOW_HALO,
					GLOW_CORE_COLOR, GLOW_HALO_COLOR, GLOW_ALPHA * pulse));
			frame.billboardSprite(TEXTURE, center, SIZE, TINT);
		}
	}
}
