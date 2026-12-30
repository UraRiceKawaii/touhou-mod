package com.touhoumod.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.touhoumod.client.mixin.ItemLayerAccessor;
import com.touhoumod.client.mixin.ItemStackRenderStateAccessor;
import com.touhoumod.item.SkillItem;
import com.touhoumod.skill.gun.GunSkill;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * 손에 든 총 그림의 총구 끝 위치. 총을 그릴 때마다 실제로 그려지는 자세(팔 흔들림, 왼손, 모델 json의 display 포함)로
 * 계산해 기억해 두고, 총알 궤적과 총구 화염({@link GunEffects})이 그 자리에서 시작한다.
 * display 값(위치, 회전, 크기)을 바꿔도 따로 맞출 것이 없다. 총 그림을 바꾸면 {@link #MUZZLE}만 고친다.
 */
public final class GunMuzzles {
	/** 총 그림(sky_cleaning.png, 32x32)에서 총구 끝 (모델 좌표 0~1, 왼쪽 아래가 0): 왼쪽에서 29.5, 위에서 3픽셀. */
	private static final Vector3f MUZZLE = new Vector3f(29.5f / 32f, 1f - 3f / 32f, 0.5f);
	/** 1인칭에서 총구 앞으로 미는 거리 (블록). 손은 월드 위에 덧그려져서, 밀지 않으면 화염이 총에 가려진다. */
	private static final float FIRST_PERSON_FORWARD = 0.15f;
	/** 이 시간(나노초)보다 오래 안 그려졌으면 (화면 밖 등) 기억한 위치를 쓰지 않는다. */
	private static final long MAX_AGE_NANOS = 250_000_000L;

	/** @param offset 엔티티 위치(보간)에서 총구까지 */
	private record Muzzle(Vec3 offset, boolean firstPerson, long time) {
	}

	private static final Map<Integer, Muzzle> MUZZLES = new HashMap<>();

	private GunMuzzles() {
	}

	public static boolean isGun(ItemStack stack) {
		return stack.getItem() instanceof SkillItem item && item.skill() instanceof GunSkill;
	}

	/** 방금 그려진 총구의 월드 위치. 최근에 그려지지 않았으면 null. */
	static Vec3 get(Entity shooter, boolean firstPerson, float partialTick) {
		Muzzle muzzle = MUZZLES.get(shooter.getId());
		if (muzzle == null || muzzle.firstPerson() != firstPerson || System.nanoTime() - muzzle.time() > MAX_AGE_NANOS) {
			return null;
		}
		return shooter.getPosition(partialTick).add(muzzle.offset());
	}

	static void clear() {
		MUZZLES.clear();
	}

	/** 1인칭: 손은 월드와 다른 시야각으로 그려지므로, 화면에서 같은 자리에 보이도록 월드 시야각으로 바꾼다. */
	public static void captureFirstPerson(ItemStackRenderState item, boolean leftHand, PoseStack pose) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		Camera camera = mc.gameRenderer.mainCamera();
		Vector3f p = muzzle(item, leftHand, pose);
		Quaternionf rotation = camera.rotation();
		p.rotate(new Quaternionf(rotation).conjugate()); // 카메라 기준: x 오른쪽, y 위, -z 앞
		float scale = (float) (Math.tan(Math.toRadians(camera.getFov()) / 2.0)
				/ Math.tan(Math.toRadians(Camera.BASE_HUD_FOV) / 2.0));
		p.mul(scale, scale, 1f).sub(0f, 0f, FIRST_PERSON_FORWARD).rotate(rotation);
		store(mc, mc.player, p, true);
	}

	/** 3인칭 (다른 플레이어, 또는 내 3인칭 모습). */
	public static void captureThirdPerson(int entityId, ItemStackRenderState item, boolean leftHand, PoseStack pose) {
		Minecraft mc = Minecraft.getInstance();
		Entity entity = mc.level == null ? null : mc.level.getEntity(entityId);
		if (entity == null || entity == mc.player && mc.gui.screen() != null) {
			return; // 인벤토리 화면의 내 모습은 월드 위치가 아니다
		}
		store(mc, entity, muzzle(item, leftHand, pose), false);
	}

	/** 카메라 기준 총구 위치 (월드 축 방향). */
	private static Vector3f muzzle(ItemStackRenderState item, boolean leftHand, PoseStack pose) {
		PoseStack.Pose p = pose.last().copy();
		((ItemLayerAccessor) ((ItemStackRenderStateAccessor) item).touhoumod$firstLayer()).touhoumod$itemTransform()
				.apply(leftHand, p);
		return p.pose().transformPosition(MUZZLE, new Vector3f());
	}

	private static void store(Minecraft mc, Entity entity, Vector3f fromCamera, boolean firstPerson) {
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 world = mc.gameRenderer.mainCamera().position().add(fromCamera.x(), fromCamera.y(), fromCamera.z());
		MUZZLES.put(entity.getId(), new Muzzle(world.subtract(entity.getPosition(pt)), firstPerson, System.nanoTime()));
	}
}
