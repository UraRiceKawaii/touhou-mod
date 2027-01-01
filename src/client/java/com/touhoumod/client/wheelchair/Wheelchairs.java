package com.touhoumod.client.wheelchair;

import com.touhoumod.character.roster.Lemuen;
import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.cutscene.CutsceneDirector;
import com.touhoumod.client.drive.DriveClient;
import com.touhoumod.client.drive.DriveViews;
import com.touhoumod.client.fx.DustBlindView;
import com.touhoumod.network.DriveView;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 르무엔을 고른 모든 플레이어의 휠체어: 바퀴가 굴러간 거리를 세고, 어디에 어떤 모습으로 그릴지 정한다.
 * 실제로 그리는 것은 {@link com.touhoumod.client.render.WheelchairRender}.
 */
public final class Wheelchairs {
	/** 한 틱에 이보다 멀리(블록) 움직이면 순간이동이라 바퀴를 굴리지 않는다. */
	private static final double TELEPORT = 3.0;

	/** 굴러간 거리 (블록). */
	private static final class Roll {
		Vec3 last;
		double distance;
		double previousDistance;
	}

	/**
	 * 이번 프레임에 그릴 휠체어 하나.
	 *
	 * @param base     모델 좌표 → 카메라 기준 좌표
	 * @param distance 바퀴가 굴러간 거리 (블록)
	 * @param light    블록, 하늘 빛 (패킹된 값)
	 */
	public record Instance(Matrix4f base, double distance, int light) {
	}

	private static final Map<Integer, Roll> ROLLS = new HashMap<>();

	private Wheelchairs() {
	}

	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(Wheelchairs::tick);
	}

	private static void tick(Minecraft mc) {
		if (mc.level == null) {
			ROLLS.clear();
			return;
		}
		if (mc.isPaused()) {
			return;
		}
		ROLLS.keySet().removeIf(id -> !(mc.level.getEntity(id) instanceof AbstractClientPlayer player)
				|| !Lemuen.is(player));
		for (AbstractClientPlayer player : mc.level.players()) {
			if (!Lemuen.is(player)) {
				continue;
			}
			Roll roll = ROLLS.computeIfAbsent(player.getId(), id -> new Roll());
			roll.previousDistance = roll.distance;
			Vec3 now = player.position();
			if (roll.last != null) {
				Vec3 moved = now.subtract(roll.last);
				if (moved.lengthSqr() < TELEPORT * TELEPORT) {
					double rad = heading(player, 1f) * Mth.DEG_TO_RAD;
					roll.distance += -Math.sin(rad) * moved.x + Math.cos(rad) * moved.z;
				}
			}
			roll.last = now;
		}
	}

	/** 차체가 향하는 방향 (도). */
	private static float heading(AbstractClientPlayer player, float partialTick) {
		DriveView view = DriveViews.get(player, partialTick);
		return view != null ? view.heading() : Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
	}

	/** 굴러간 거리 (프레임 사이 보간). */
	static double distance(int entityId, float partialTick) {
		Roll roll = ROLLS.get(entityId);
		return roll == null ? 0.0 : Mth.lerp(partialTick, roll.previousDistance, roll.distance);
	}

	/** 이번 프레임에 보이는 휠체어들. */
	public static List<Instance> visible(Vec3 camera, float partialTick, java.util.function.Predicate<
			net.minecraft.world.phys.AABB> inView) {
		Minecraft mc = Minecraft.getInstance();
		List<Instance> list = new ArrayList<>();
		if (mc.level == null || mc.player == null) {
			return list;
		}
		for (AbstractClientPlayer player : mc.level.players()) {
			if (!Lemuen.is(player) || !shown(mc, player, partialTick)
					|| !inView.test(player.getBoundingBox().inflate(0.8))) {
				continue;
			}
			Vec3 at = player.getPosition(partialTick).subtract(camera);
			if (player == mc.player) {
				at = at.add(0.0, DriveClient.stepOffset(partialTick), 0.0);
			}
			DriveView view = DriveViews.get(player, partialTick);
			Matrix4f base = new Matrix4f().translate((float) at.x, (float) at.y, (float) at.z)
					.rotateY((float) Math.toRadians(-heading(player, partialTick)))
					.scale(player.getScale());
			if (view != null) {
				base.rotateZ((float) Math.toRadians(view.tilt()));
			}
			list.add(new Instance(base, distance(player.getId(), partialTick),
					mc.getEntityRenderDispatcher().getPackedLightCoords(player, partialTick)));
		}
		return list;
	}

	/** 몸이 보일 때만 휠체어도 보인다. 본인 1인칭에서는 그리지 않는다 (시야를 가리지 않게). */
	private static boolean shown(Minecraft mc, AbstractClientPlayer player, float partialTick) {
		if (player == mc.player && mc.options.getCameraType().isFirstPerson() && !CameraControl.isDetached()
				&& mc.getCameraEntity() == player) {
			return false;
		}
		return !player.isInvisible() && !player.isSpectator() && !player.isDeadOrDying() && !player.isSleeping()
				&& !(mc.getCameraEntity() == player && player != mc.player)
				&& !CutsceneDirector.hidesBody(player, partialTick) && !DustBlindView.hides(player);
	}
}
