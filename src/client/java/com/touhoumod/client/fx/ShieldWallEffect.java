package com.touhoumod.client.fx;

import com.mojang.blaze3d.platform.NativeImage;
import com.touhoumod.TouhouMod;
import com.touhoumod.client.fx.shape.BarrierWingShape;
import com.touhoumod.client.fx.shape.PixelReliefShape;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.team.Relations;
import com.touhoumod.network.ShieldWallPayload;
import com.touhoumod.skill.shield.ShieldCut;
import com.touhoumod.skill.shield.ShieldPlane;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStream;

/**
 * 투사체를 막는 방패 (호시노 "방어태세 강화"). 가운데는 궁극기 아이콘 그림({@link #ICON})을 입체로 만든 접이식 방패({@link PixelReliefShape}), 양옆은 휘어지며 펼쳐지는
 * 분홍색 방어막({@link BarrierWingShape}). 가운데가 솟아오르며 방어막이 양옆으로 빠르게 펼쳐지고, 끝나기 직전에 깜빡인다.
 *
 * <p>위치는 매 프레임 세운 사람의 화면 속 위치에서 계산하므로 걸어도 떨리지 않는다. 상대가 쏜 총알 궤적은 이 방패에서 멈춘다
 * ({@link #stopDistance}).
 */
public final class ShieldWallEffect extends ClientEffect {
	private static final Identifier ICON = TouhouMod.id("textures/item/defense_wall.png");
	/** 양옆 방어막과 가운데 방패의 불투명도. 세운 사람 화면에서는 앞이 보이게 더 투명하다. */
	private static final float PANEL_ALPHA = 0.55f;
	private static final float CENTER_ALPHA = 0.95f;
	private static final float OWN_PANEL_ALPHA = 0.36f;
	private static final float OWN_CENTER_ALPHA = 0.4f;
	private static final int RISE_TICKS = 4;
	private static final int WARN_TICKS = 30;

	private final int ownerId;
	private final boolean mine;
	private final double distance;
	private final int ticks;
	private final PixelReliefShape centerShape;
	private ShieldPlane plane;

	ShieldWallEffect(ShieldWallPayload payload, boolean viewedByCaster) {
		super(payload.castId(), viewedByCaster);
		this.ownerId = payload.ownerId();
		this.mine = viewedByCaster;
		this.plane = payload.plane();
		this.distance = payload.distance();
		this.ticks = payload.ticks();
		this.centerShape = readIcon();
	}

	// ===================== 위치 =====================

	/** 지금 방패 위치: 세운 사람 앞. 세운 사람이 멀어 안 보이면 마지막 위치. */
	private ShieldPlane plane(float partialTick) {
		ClientLevel level = Minecraft.getInstance().level;
		Entity owner = level == null ? null : level.getEntity(ownerId);
		if (owner != null) {
			plane = plane.at(owner.getPosition(partialTick).add(plane.forward().scale(distance)));
		}
		return plane;
	}

	/** 이 엔티티가 방패를 세운 중이면 방패가 향한 방향(도), 아니면 null. */
	public static Float facing(int entityId) {
		for (ShieldWallEffect shield : ClientFx.active(ShieldWallEffect.class)) {
			if (shield.ownerId == entityId) {
				Vec3 forward = shield.plane.forward();
				return (float) Math.toDegrees(Math.atan2(-forward.x, forward.z));
			}
		}
		return null;
	}

	/** 가려진 부분을 지금 방패 위치로 옮긴 것 (방패가 이미 사라졌으면 그대로). */
	static ShieldCut follow(ShieldCut cut, float partialTick) {
		for (ShieldWallEffect shield : ClientFx.active(ShieldWallEffect.class)) {
			if (shield.castId() == cut.shieldId()) {
				return cut.at(shield.plane(partialTick).bottom());
			}
		}
		return cut;
	}

	/** shooter가 쏜 총알이 방패에 막히는 거리 (안 막히면 distance 그대로). 서버와 같은 규칙: 아군과 본인의 총알은 통과. */
	static double stopDistance(ClientLevel level, Entity shooter, Vec3 origin, Vec3 direction, double distance,
			double half, float partialTick) {
		double best = distance;
		for (ShieldWallEffect shield : ClientFx.active(ShieldWallEffect.class)) {
			Entity owner = level.getEntity(shield.ownerId);
			if (shooter != null && (shooter.getId() == shield.ownerId
					|| owner != null && Relations.isAlly(shooter, owner))) {
				continue;
			}
			double t = shield.plane(partialTick).cross(origin, origin.add(direction.scale(distance)), half);
			if (t >= 0.0) {
				best = Math.min(best, t * distance);
			}
		}
		return best;
	}

	// ===================== 그리기 =====================

	@Override
	public int durationTicks() {
		return ticks;
	}

	@Override
	public void render(FxFrame frame, double age) {
		double rise = Math.min(1.0, age / RISE_TICKS);
		ShieldPlane now = plane(frame.partialTick());
		double height = now.height() * (1.0 - (1.0 - rise) * (1.0 - rise));
		float blink = ticks - age < WARN_TICKS ? (float) (0.65 + 0.35 * Math.cos(age * 0.8)) : 1f;
		float panel = (mine ? OWN_PANEL_ALPHA : PANEL_ALPHA) * blink;
		float center = (mine ? OWN_CENTER_ALPHA : CENTER_ALPHA) * blink;
		Vec3 bottom = now.bottom().subtract(frame.camera());
		double inner = centerShape == null ? 0.0 : centerShape.half() * now.width();
		double open = height / now.height();
		if (centerShape != null) {
			frame.draw(FxLayer.SOLID_LATE, canvas -> centerShape.draw(canvas, bottom, now.right(), now.forward(), now.width(),
					height, center));
		}
		frame.draw(FxLayer.GLOW, canvas -> {
			BarrierWingShape.draw(canvas, bottom, now.right(), now.forward(), now.width() / 2.0, now.height(), inner, open,
					panel);
			if (centerShape != null) {
				BarrierWingShape.outlineCenter(canvas, centerShape, bottom, now.right(), now.width(), height, panel);
			}
		});
	}

	/** 아이콘 그림에서 가운데 방패를 만든다. 아이콘을 바꾸면 같이 바뀐다. */
	private static PixelReliefShape readIcon() {
		try (InputStream in = Minecraft.getInstance().getResourceManager().open(ICON);
				NativeImage image = NativeImage.read(in)) {
			return PixelReliefShape.of(image);
		} catch (IOException e) {
			return null; // 그림이 없으면 방어막만 그린다
		}
	}
}
