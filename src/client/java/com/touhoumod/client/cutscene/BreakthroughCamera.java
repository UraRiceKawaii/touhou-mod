package com.touhoumod.client.cutscene;

import com.touhoumod.client.breakthrough.BreakthroughClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 집중 돌파 시점: 하늘에 떠 있는 동안 착륙 표시를 뒤쪽 위에서 비스듬히 내려다보며 따라간다 (시전자 화면만).
 *
 * <ul>
 *   <li>좌우 방향은 마우스로 돌린다 ({@link BreakthroughClient#turn}). 몸의 시선은 바뀌지 않으므로 끝나면 원래 시선 그대로다.</li>
 *   <li>표시 위에 천장이 있으면 그 아래로 내려오고, 벽에 가려지면 표시 쪽으로 당겨진다.</li>
 *   <li>떨어지는 컷신이 나오면 물러나고, 컷신이 없으면(설정 끔) 착륙한 뒤 1인칭으로 부드럽게 돌아온다.</li>
 * </ul>
 */
public final class BreakthroughCamera {
	// ===================== 카메라 위치 (여기 숫자만 바꾸면 된다) =====================

	/** 표시 뒤로 떨어진 거리, 표시 위로 올라간 높이 (블록). */
	public static final double DISTANCE = 7.5;
	public static final double HEIGHT = 8.0;

	/** 떠오르는 시간, 1인칭으로 돌아오는 시간 (틱). */
	private static final double RISE_TICKS = 12.0;
	private static final double RETURN_TICKS = 6.0;
	/** 이 비율보다 이 시점에 가까우면 몸 밖으로 본다. */
	private static final double DETACH_WEIGHT = 0.1;
	/** 막힘을 검사하는 기준 높이 (표시 바닥에서, 블록). 선 키보다 낮아야 천장에 닿지 않는다. */
	private static final double PIVOT = 1.5;
	private static final double CEILING_GAP = 0.3;
	/** 천장에 맞춰 내려가고 올라가는 빠르기 (틱당 비율). */
	private static final double LOWER_RATE = 0.5;
	private static final double RAISE_RATE = 0.15;

	private static final CameraCollision COLLISION = new CameraCollision();
	private static ClientLevel lastLevel;
	private static double lastTime;
	private static double weight;
	private static boolean rising;
	/** 떨어지는 컷신에 화면을 넘겨줬는지. */
	private static boolean yielded;
	private static double height;
	/** 떠오르기 시작한 시점. */
	private static CutsceneDirector.CameraPose from;
	/** 마지막으로 계산한 시점. */
	private static CutsceneDirector.CameraPose last;

	private BreakthroughCamera() {
	}

	public static boolean isActive() {
		return weight > 0.0;
	}

	static boolean isDetached() {
		return rising && !yielded || weight > DETACH_WEIGHT;
	}

	/** 시점을 바로 놓는다. 아직 떠 있으면 몸이 보던 방향에서 다시 시작한다. */
	static void reset() {
		weight = 0.0;
		rising = false;
		yielded = false;
		BreakthroughClient.resetYaw();
	}

	/**
	 * 카메라 믹스인이 매 프레임 부른다.
	 *
	 * @param previous 지난 프레임에 실제로 보인 카메라. 여기서부터 떠오른다 (준비 컷신의 끝과 이어지게)
	 * @return 덮어쓸 카메라, 이 시점이 아니면 null
	 */
	static CutsceneDirector.CameraPose cameraPose(float partialTick, Vec3 vanillaPos, float vanillaYaw, float vanillaPitch,
			CutsceneDirector.CameraPose previous) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		ClientLevel level = mc.level;
		double now = level == null ? 0.0 : level.getGameTime() + partialTick;
		double dt = Math.max(0.0, now - lastTime);
		lastTime = now;
		if (player == null || level == null || level != lastLevel || player.isDeadOrDying() || mc.getCameraEntity() != player) {
			lastLevel = level;
			weight = 0.0;
			rising = yielded = false;
			return null;
		}
		if (!BreakthroughClient.flying()) {
			rising = false;
			if (yielded) {
				weight = 0.0;
				yielded = false;
			}
			weight = Math.max(0.0, weight - dt / RETURN_TICKS);
			if (weight <= 0.0 || last == null) {
				return null;
			}
			return blend(new CutsceneDirector.CameraPose(vanillaPos, vanillaYaw, vanillaPitch), last, smooth(weight));
		}
		boolean cinematic = CutsceneDirector.isCinematic();
		if (!rising) {
			if (cinematic && !BreakthroughClient.fixed()) { // 준비 컷신의 끝부분: 끝난 뒤에 떠오른다
				return null;
			}
			rising = true;
			weight = 0.0;
			height = HEIGHT;
			from = previous != null ? previous : new CutsceneDirector.CameraPose(vanillaPos, vanillaYaw, vanillaPitch);
			COLLISION.reset();
		}
		if (cinematic) { // 떨어지는 컷신: 끝나면 바로 1인칭으로 돌아간다
			yielded = true;
			weight = 0.0;
		}
		if (yielded) {
			return null;
		}
		weight = Math.min(1.0, weight + dt / RISE_TICKS);
		last = follow(level, player, partialTick, now, dt);
		return blend(from, last, smooth(weight));
	}

	private static CutsceneDirector.CameraPose follow(ClientLevel level, LocalPlayer player, float partialTick, double now,
			double dt) {
		float yaw = BreakthroughClient.yaw();
		Vec3 clear = BreakthroughClient.clearPosition(partialTick);
		Vec3 shown = BreakthroughClient.shown(partialTick);
		Vec3 pivot = clear.add(0.0, PIVOT, 0.0);
		BlockHitResult ceiling = level.clip(new ClipContext(pivot, clear.add(0.0, HEIGHT + CEILING_GAP, 0.0),
				ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
		double limit = ceiling.getType() == HitResult.Type.MISS ? HEIGHT
				: Math.max(PIVOT, ceiling.getLocation().y - clear.y - CEILING_GAP);
		height += (limit - height) * (1.0 - Math.exp(-(limit < height ? LOWER_RATE : RAISE_RATE) * dt));

		Vec3 desired = clear.subtract(Vec3.directionFromRotation(0f, yaw).scale(DISTANCE)).add(0.0, height, 0.0);
		Vec3 camera = COLLISION.resolve(level, player, pivot, desired, now);
		// 벽을 오르내릴 때는 표시와 같이 부드럽게 오르내린다 (그 자리가 블록 안이면 막히지 않은 자리 그대로)
		Vec3 eased = camera.add(0.0, shown.y - clear.y, 0.0);
		if (level.getBlockState(BlockPos.containing(eased)).getCollisionShape(level, BlockPos.containing(eased)).isEmpty()) {
			camera = eased;
		}
		Vec3 toMark = shown.add(0.0, 0.5, 0.0).subtract(camera);
		double flat = Math.sqrt(toMark.x * toMark.x + toMark.z * toMark.z);
		float pitch = (float) -Math.toDegrees(Math.atan2(toMark.y, Math.max(0.5, flat)));
		return new CutsceneDirector.CameraPose(camera, yaw, Mth.clamp(pitch, -30f, 85f));
	}

	private static CutsceneDirector.CameraPose blend(CutsceneDirector.CameraPose a, CutsceneDirector.CameraPose b, double k) {
		return new CutsceneDirector.CameraPose(a.position().lerp(b.position(), k),
				a.yaw() + Mth.wrapDegrees(b.yaw() - a.yaw()) * (float) k, Mth.lerp((float) k, a.pitch(), b.pitch()));
	}

	private static double smooth(double t) {
		return t * t * (3.0 - 2.0 * t);
	}
}
