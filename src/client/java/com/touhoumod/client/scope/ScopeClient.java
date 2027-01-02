package com.touhoumod.client.scope;

import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.fx.GunEffects;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.item.SkillItem;
import com.touhoumod.network.GunStatePayload;
import com.touhoumod.network.ScopePayload;
import com.touhoumod.skill.gun.GunSkill;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 조준경이 있는 총({@link GunSkill.Scope})을 든 본인의 조작과 화면: 누르고 있던 시간을 재서 조준을 시작하고, 조준 중 좌클릭을 발사로 보낸다.
 *
 * <p>핑이 있어도 바로 확대되도록 조준은 먼저 보여 주고, 서버가 걸어 준 {@link ModEffects#SCOPED}가 사라지면(장전, CC, 죽음) 함께 푼다.
 * 확대 중에는 화면 흔들림, 손에 든 총, 조준점을 그리지 않아 조준경 가운데와 탄착점이 정확히 같다.
 */
public final class ScopeClient {
	/** 조준을 먼저 보여 준 뒤 서버의 효과가 오기를 기다리는 최대 시간 (틱). */
	private static final int CONFIRM_TICKS = 20;

	private static int heldTicks;
	private static boolean aiming;
	private static boolean confirmed;
	private static int aimTicks;
	/** 3인칭에서 조준하면 1인칭으로 바꾸고, 끝나면 되돌린다. */
	private static CameraType previousCamera;

	private ScopeClient() {
	}

	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(ScopeClient::tick);
	}

	/** 들고 있는 총의 조준경. 없으면 null. */
	private static GunSkill.Scope scope(LocalPlayer player) {
		return player.getMainHandItem().getItem() instanceof SkillItem item && item.skill() instanceof GunSkill gun
				? gun.scope() : null;
	}

	private static void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		GunSkill.Scope scope = player == null ? null : scope(player);
		if (scope == null || !player.isAlive() || !player.isUsingItem()) {
			heldTicks = 0;
			stop(mc);
			return;
		}
		heldTicks++;
		if (heldTicks == scope.holdTicks() + 1 && ClientPlayNetworking.canSend(ScopePayload.TYPE)) {
			ClientPlayNetworking.send(new ScopePayload(false, Vec3.ZERO, 0f, 0f));
			if (canFire()) {
				aiming = true;
				confirmed = false;
				aimTicks = 0;
				if (!mc.options.getCameraType().isFirstPerson()) {
					previousCamera = mc.options.getCameraType();
					mc.options.setCameraType(CameraType.FIRST_PERSON);
				}
			}
		}
		if (aiming) {
			aimTicks++;
			boolean effect = player.hasEffect(ModEffects.SCOPED);
			confirmed |= effect;
			if (!effect && (confirmed || aimTicks > CONFIRM_TICKS) || !canFire()) {
				stop(mc);
			}
		}
	}

	private static boolean canFire() {
		GunStatePayload state = GunEffects.state();
		return !GunEffects.reloading() && (!state.visible() || state.ammo() > 0);
	}

	/** 화면 복구: 확대와 낮춘 감도를 바로 끝낸다. 다시 조준하려면 우클릭을 새로 눌러야 한다. 조준 중이 아니었으면 false. */
	public static boolean reset(Minecraft mc) {
		boolean was = aiming;
		stop(mc);
		return was;
	}

	private static void stop(Minecraft mc) {
		if (!aiming) {
			return;
		}
		aiming = false;
		if (previousCamera != null) {
			if (mc.options.getCameraType().isFirstPerson()) {
				mc.options.setCameraType(previousCamera);
			}
			previousCamera = null;
		}
	}

	/** 지금 내 화면이 조준경으로 확대돼 있는지. */
	public static boolean aiming() {
		Minecraft mc = Minecraft.getInstance();
		return aiming && mc.player != null && mc.player.isUsingItem() && mc.options.getCameraType().isFirstPerson()
				&& !CameraControl.isDetached();
	}

	/** 조준경이 있는 총을 쓰는 중인지 (이때 좌클릭은 평타가 아니다). */
	public static boolean holding(LocalPlayer player) {
		return player.isUsingItem() && scope(player) != null;
	}

	/** 좌클릭: 조준 중이면 화면 가운데로 한 발 쏜다고 알린다. 간격과 탄은 서버가 본다. */
	public static void fire(LocalPlayer player) {
		if (aiming() && ClientPlayNetworking.canSend(ScopePayload.TYPE)) {
			Vec3 eye = Minecraft.getInstance().gameRenderer.mainCamera().position();
			ClientPlayNetworking.send(new ScopePayload(true, eye, player.getYRot(), player.getXRot()));
		}
	}

	private static double zoom() {
		LocalPlayer player = Minecraft.getInstance().player;
		GunSkill.Scope scope = player == null ? null : scope(player);
		return scope != null && aiming() ? scope.zoom() : 1.0;
	}

	/** 확대한 시야각: 화면에 보이는 크기가 정확히 배율만큼 커진다. */
	public static float fov(float fov) {
		double zoom = zoom();
		return zoom == 1.0 ? fov
				: (float) (2.0 * Math.atan(Math.tan(fov * Mth.DEG_TO_RAD / 2.0) / zoom) * Mth.RAD_TO_DEG);
	}

	/** 마우스 감도 배율: 확대한 만큼 낮춰 화면에서 움직이는 속도가 같게 느껴진다. */
	public static double sensitivity() {
		return 1.0 / zoom();
	}
}
