package com.touhoumod.skill;

import com.touhoumod.effect.Dazes;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.effect.MotionGuard;
import com.touhoumod.effect.PhotoFreezes;
import com.touhoumod.item.SkillItem;
import com.touhoumod.match.MatchEvents;
import com.touhoumod.network.CameraModePayload;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.network.PhotoFlashPayload;
import com.touhoumod.network.ViewfinderFitPayload;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.ultimate.UltimateGauge;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 카메라 촬영 궁극기 (하타테 "풀 파노라마 샷"). 우클릭 두 번으로 쓴다. 게이지는 촬영하는 순간에만 쓴다.
 *
 * <ol>
 *   <li>첫 우클릭: 카메라 모드 ({@link ModEffects#CAMERA_MODE}, 최대 {@link #cameraSeconds}초).
 *       이동 속도 50%, 평타와 다른 스킬 불가. 시전자 화면이 카메라 화면(뷰파인더)으로 바뀐다. 준비음은 모두에게 들린다.
 *       시간이 지나거나, 다른 칸으로 바꾸거나, 죽거나, CC에 걸리면 취소되고 게이지는 그대로다.</li>
 *   <li>뷰파인더가 시전자 화면보다 크면 화면에 맞게 줄여 그리고, 클라이언트가 줄인 크기를 알려 주면
 *       ({@link ViewfinderFitPayload}) 판정도 그 크기로 한다 (설정보다 크게는 안 됨).</li>
 *   <li>두 번째 우클릭: 촬영. 그 순간 뷰파인더({@link Viewfinder}) 안에 보이고 사거리 안이며 가려지지 않은 모든 상대에게
 *       스킬 데미지 + 기절. 게이지를 쓰고 카메라 모드가 끝난다. 큰 셔터 소리, 시전자 화면 플래시, 찍힌 상대 몸의 번쩍임
 *       (궁극기 공통 규칙대로 모두에게).</li>
 * </ol>
 */
public final class PanoramaShotSkill implements Skill {
	/**
	 * @param readySound   카메라 모드에 들어가는 순간 소리 (초점 맞추는 "찰칵")
	 * @param shutterSound 촬영 순간 큰 셔터 소리
	 * @param cancelSound  카메라 모드가 취소될 때 소리 (시전자 위치)
	 */
	public record Effects(SoundLayers readySound, SoundLayers shutterSound, SoundLayers cancelSound) {
	}

	/** 카메라 모드 중인 플레이어 → 그 궁극기 아이템. */
	private static final Map<UUID, SkillItem> ACTIVE = new HashMap<>();
	/** 카메라 모드 중인 플레이어의 화면에 실제로 그려지는 뷰파인더 크기 (화면에 맞게 줄인 경우, {@link ViewfinderFitPayload}). */
	private static final Map<UUID, float[]> FITTED = new HashMap<>();
	private static boolean registered;

	private final Viewfinder viewfinder;
	private final double cameraSeconds;
	private final double dazeSeconds;
	private final boolean freezeInPlace;
	private final Effects fx;

	/**
	 * @param viewfinder    뷰파인더 크기와 찍을 수 있는 거리
	 * @param cameraSeconds 카메라 모드 최대 시간 (초)
	 * @param dazeSeconds   찍힌 상대의 기절 시간 (초)
	 * @param freezeInPlace 기절하는 동안 사진 속처럼 그 자리에 완전히 멈추게 할지 ({@link PhotoFreezes}: 공중이면 떠 있음,
	 *                      밀려나지 않음, 넉백 없음)
	 */
	public PanoramaShotSkill(Viewfinder viewfinder, double cameraSeconds, double dazeSeconds, boolean freezeInPlace,
			Effects fx) {
		this.viewfinder = viewfinder;
		this.cameraSeconds = cameraSeconds;
		this.dazeSeconds = dazeSeconds;
		this.freezeInPlace = freezeInPlace;
		this.fx = fx;
		if (!registered) {
			registered = true;
			ServerTickEvents.END_SERVER_TICK.register(PanoramaShotSkill::tick);
			ServerPlayerEvents.LEAVE.register(player -> {
				ACTIVE.remove(player.getUUID());
				FITTED.remove(player.getUUID());
			});
			// 게임이 끝나면 카메라 모드도 끝난다 (게이지는 그대로)
			MatchEvents.ENDED.register((server, winner, forced) -> server.getPlayerList().getPlayers()
					.forEach(PanoramaShotSkill::cancelCameraMode));
			// 효과는 저장되므로, 카메라 모드 중에 나갔다 들어오면 지운다 (남아 있으면 다른 스킬을 못 쓴다)
			ServerPlayerEvents.JOIN.register(player -> player.removeEffect(ModEffects.CAMERA_MODE));
			ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
				ACTIVE.clear();
				FITTED.clear();
			});
			ServerPlayNetworking.registerGlobalReceiver(ViewfinderFitPayload.TYPE, (payload, context) -> {
				if (ACTIVE.containsKey(context.player().getUUID())) {
					FITTED.put(context.player().getUUID(), new float[] {payload.halfWidthDeg(), payload.halfHeightDeg()});
				}
			});
		}
	}

	@Override
	public boolean consumesUltimateOnUse() {
		return false; // 촬영하는 순간 직접 쓴다
	}

	/** 카메라 모드 중의 두 번째 누름(촬영)이면 궁극기 이름을 다시 띄우지 않는다 (처음 누를 때 뜬다). */
	@Override
	public boolean isFollowUpUse(ServerPlayer player) {
		return ACTIVE.containsKey(player.getUUID()) && player.hasEffect(ModEffects.CAMERA_MODE);
	}

	@Override
	public void describe(SkillDescription description) {
		description.text(dazeSeconds);
		description.damage();
	}

	@Override
	public boolean endInSpawnZone(ServerPlayer player) {
		boolean active = ACTIVE.containsKey(player.getUUID());
		cancelCameraMode(player);
		return active;
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		if (isFollowUpUse(player)) {
			shoot(context);
			return true;
		}
		if (!(context.stack().getItem() instanceof SkillItem item)) {
			return false;
		}
		ACTIVE.put(player.getUUID(), item);
		FITTED.remove(player.getUUID());
		ModEffects.apply(player, ModEffects.CAMERA_MODE, cameraSeconds);
		CameraModePayload payload = new CameraModePayload((float) viewfinder.halfWidthDeg(),
				(float) viewfinder.halfHeightDeg(), (float) viewfinder.range());
		if (ServerPlayNetworking.canSend(player, payload.type())) {
			ServerPlayNetworking.send(player, payload);
		}
		fx.readySound().play(context.level(), player.position()); // 궁극기 범위: 모두에게 들린다
		return true;
	}

	/** 촬영: 뷰파인더 안의 상대 모두에게 데미지와 기절, 게이지 사용, 카메라 모드 끝. */
	private void shoot(SkillContext context) {
		ServerPlayer player = context.player();
		ServerLevel level = context.level();
		ACTIVE.remove(player.getUUID());
		player.removeEffect(ModEffects.CAMERA_MODE);
		Viewfinder viewfinder = fitted(player);

		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getViewVector(1.0f);
		double r = viewfinder.range();
		AABB area = new AABB(eye.x - r, eye.y - r, eye.z - r, eye.x + r, eye.y + r, eye.z + r);
		List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, area,
				e -> SkillTargets.isValidTarget(e, player) && viewfinder.captures(level, player, eye, look, e));
		float damage = context.skillDamage();
		List<Integer> ids = new ArrayList<>();
		for (LivingEntity target : targets) {
			SkillTargets.hurt(context, target, damage);
			if (MotionGuard.canCrowdControl(target)) { // 이 촬영으로 죽어 부활했으면 기절, 멈춤을 걸지 않는다
				Dazes.apply(target, dazeSeconds);
				if (freezeInPlace) {
					PhotoFreezes.apply(target, dazeSeconds);
				}
			}
			ids.add(target.getId());
		}
		UltimateGauge.consume(player); // 쿨타임 0 모드면 줄지 않음
		ModNetworking.sendAround(level, player.position(), new PhotoFlashPayload(player.getId(), ids));
		fx.shutterSound().play(level, player.position());
	}

	/**
	 * 판정에 쓸 뷰파인더: 설정한 크기, 단 시전자 화면에서 화면에 맞게 줄였으면 그 크기 (설정보다 크게는 안 됨).
	 */
	private Viewfinder fitted(ServerPlayer player) {
		float[] fit = FITTED.remove(player.getUUID());
		if (fit == null) {
			return viewfinder;
		}
		double w = Math.clamp(fit[0], 1.0, viewfinder.halfWidthDeg());
		double h = Math.clamp(fit[1], 1.0, viewfinder.halfHeightDeg());
		return new Viewfinder(w, h, viewfinder.range());
	}

	/** 카메라 모드를 취소한다 (CC, 기절 등). 게이지는 그대로. 카메라 모드가 아니면 아무 일도 없다. */
	public static void cancelCameraMode(ServerPlayer player) {
		FITTED.remove(player.getUUID());
		if (ACTIVE.remove(player.getUUID()) != null) {
			player.removeEffect(ModEffects.CAMERA_MODE);
		}
	}

	/** 시간이 지났거나(효과가 사라짐), 죽었거나, 다른 칸으로 바꿨으면 취소. */
	private static void tick(MinecraftServer server) {
		if (ACTIVE.isEmpty()) {
			return;
		}
		for (Map.Entry<UUID, SkillItem> entry : List.copyOf(ACTIVE.entrySet())) {
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null) {
				ACTIVE.remove(entry.getKey());
				continue;
			}
			boolean holding = player.getMainHandItem().getItem() == entry.getValue();
			if (!player.isAlive() || !player.hasEffect(ModEffects.CAMERA_MODE) || !holding) {
				ACTIVE.remove(entry.getKey());
				FITTED.remove(entry.getKey());
				player.removeEffect(ModEffects.CAMERA_MODE);
				if (entry.getValue().skill() instanceof PanoramaShotSkill skill) {
					skill.fx.cancelSound().play(player.level(), player.position());
				}
			}
		}
	}
}
