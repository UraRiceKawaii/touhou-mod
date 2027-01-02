package com.touhoumod.client.fx;

import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.scope.ShotWait;
import com.touhoumod.network.GunShotPayload;
import com.touhoumod.network.GunStatePayload;
import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.skill.gun.GunVisual;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * 총 ({@code skill.gun}) 클라이언트 처리: 쏜 총알의 모습({@link BulletTracerEffect})과 발사음, 내 탄창 상태.
 *
 * <ul>
 *   <li>발사음은 쏘는 사람마다 {@link GunVisual#soundInterval()}틱에 한 번까지만 낸다 (연사가 빨라도 시끄럽지 않게).</li>
 *   <li>내 탄창 상태는 화면 오른쪽 아래 표시({@code GunAmmoHud})와 1인칭 장전 모션({@code FirstPersonReloadMixin})이 쓴다.</li>
 * </ul>
 */
public final class GunEffects {
	private static GunStatePayload state = GunStatePayload.hidden(false);
	/** 왼손 권총의 탄창 상태. */
	private static GunStatePayload offhandState = GunStatePayload.hidden(true);
	/** 쏘는 사람 엔티티 id → 마지막으로 발사음을 낸 게임 시간. */
	private static final Map<Integer, Long> LAST_SOUND = new HashMap<>();
	/** 쏘는 사람 엔티티 id → 마지막으로 총알 패킷을 받은 게임 시간. */
	private static final Map<Integer, Long> LAST_SHOT = new HashMap<>();
	/** 양손 총을 쏘는 사람 엔티티 id → 다음 총알이 나올 총이 반대손(겉모습만 있는 총)인지. */
	private static final Map<Integer, Boolean> NEXT_SECOND = new HashMap<>();
	/** 내가 지금까지 쏜 총알 수 (조준점이 쏠 때마다 벌어지는 연출). */
	private static int myShots;
	/** 내가 지금까지 왼손 권총으로 쏜 총알 수. */
	private static int myOffhandShots;

	private GunEffects() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(GunStatePayload.TYPE, (payload, context) -> {
			if (payload.offhand()) {
				offhandState = payload;
			} else {
				ShotWait.update(state, payload);
				state = payload;
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(GunShotPayload.TYPE, (payload, context) -> onShots(payload));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			state = GunStatePayload.hidden(false);
			offhandState = GunStatePayload.hidden(true);
			LAST_SOUND.clear();
			LAST_SHOT.clear();
			NEXT_SECOND.clear();
			GunMuzzles.clear();
		}));
	}

	/** 내 탄창 상태 (총이 없으면 visible = false). */
	public static GunStatePayload state() {
		return state;
	}

	/** 내 왼손 권총의 탄창 상태 (없으면 visible = false). */
	public static GunStatePayload offhandState() {
		return offhandState;
	}

	/** 이 엔티티가 최근 maxTicks틱 안에 총을 쐈는지 (발포 중독증 날개 끝이 밝아짐). */
	public static boolean firedRecently(int entityId, long now, int maxTicks) {
		Long last = LAST_SHOT.get(entityId);
		return last != null && now >= last && now - last <= maxTicks;
	}

	/** 내가 지금까지 쏜 총알 수 (늘어난 만큼 이번에 쏜 것). */
	public static int myShotCount() {
		return myShots;
	}

	/** 내가 지금까지 왼손 권총으로 쏜 총알 수. */
	public static int myOffhandShotCount() {
		return myOffhandShots;
	}

	/** 지금 내가 장전 중인지 (1인칭 장전 모션). */
	public static boolean reloading() {
		return state.visible() && state.reloading();
	}

	private static void onShots(GunShotPayload payload) {
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		GunVisual visual = FxVisual.get(payload.visual(), GunVisual.class);
		if (level == null || visual == null || payload.shots().isEmpty()) {
			return;
		}
		LAST_SHOT.put(payload.shooterId(), level.getGameTime());
		if (LAST_SHOT.size() > 64) {
			long now = level.getGameTime();
			LAST_SHOT.entrySet().removeIf(e -> now - e.getValue() > 200);
			NEXT_SECOND.keySet().retainAll(LAST_SHOT.keySet());
		}
		Entity shooter = level.getEntity(payload.shooterId());
		boolean mine = mc.player != null && mc.player.getId() == payload.shooterId();
		if (mine && payload.offhand()) {
			myOffhandShots += payload.shots().size();
		} else if (mine) {
			myShots += payload.shots().size();
		}
		for (GunShotPayload.Shot shot : payload.shots()) {
			boolean leftHand = payload.offhand()
					? !(shooter instanceof LivingEntity living) || living.getMainArm() == HumanoidArm.RIGHT
					: nextIsLeftHand(shooter);
			Vec3 muzzle = muzzle(mc, shooter, mine, leftHand, shot.origin());
			ClientFx.add(new BulletTracerEffect(visual, mine, level, shooter, muzzle, shot.origin(), shot.direction(),
					payload.speed(), payload.range(), payload.size(), shot.age()));
		}
		playSound(level, visual, payload.offhand() ? ~payload.shooterId() : payload.shooterId(), shooter != null ? shooter.getEyePosition() : payload.shots().get(0).origin());
	}

	/** 이번 총알이 왼손 총에서 나오는지. 양손 총이면 주로 쓰는 손부터 번갈아, 아니면 항상 주로 쓰는 손. */
	private static boolean nextIsLeftHand(Entity shooter) {
		if (!(shooter instanceof LivingEntity living)) {
			return false;
		}
		boolean mainIsLeft = living.getMainArm() == HumanoidArm.LEFT;
		if (!GunMuzzles.showsSecondGun(living.getMainHandItem(), living.getOffhandItem())) {
			return mainIsLeft;
		}
		boolean second = NEXT_SECOND.getOrDefault(shooter.getId(), false);
		NEXT_SECOND.put(shooter.getId(), !second);
		return mainIsLeft != second;
	}

	/** 궤적과 화염이 시작하는 총구 위치: 그려진 총의 총구 끝 ({@link GunMuzzles}). 안 그려졌으면 눈에서 앞, 그 손 쪽 아래. */
	private static Vec3 muzzle(Minecraft mc, Entity shooter, boolean mine, boolean leftHand, Vec3 fallback) {
		if (shooter == null) {
			return fallback;
		}
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		boolean firstPerson = mine && mc.options.getCameraType().isFirstPerson() && !CameraControl.isDetached();
		Vec3 drawn = GunMuzzles.get(shooter, leftHand, firstPerson, pt);
		if (drawn != null) {
			return drawn;
		}
		Vec3 eye = shooter.getEyePosition(pt);
		Vec3 look = shooter.getViewVector(pt).normalize();
		Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
		if (right.lengthSqr() < 1.0E-6) {
			return eye.add(look.scale(0.6));
		}
		right = right.normalize();
		Vec3 up = right.cross(look).normalize();
		double side = leftHand ? -1.0 : 1.0;
		return firstPerson
				? eye.add(look.scale(0.7)).add(right.scale(0.28 * side)).add(up.scale(-0.22))
				: eye.add(look.scale(0.55)).add(right.scale(0.36 * side)).add(up.scale(-0.3));
	}

	private static void playSound(ClientLevel level, GunVisual visual, int shooterId, Vec3 pos) {
		if (visual.fireSound().sound() == null) {
			return;
		}
		long now = level.getGameTime();
		Long last = LAST_SOUND.get(shooterId);
		if (last != null && now >= last && now - last < visual.soundInterval()) {
			return;
		}
		LAST_SOUND.put(shooterId, now);
		if (LAST_SOUND.size() > 64) {
			LAST_SOUND.entrySet().removeIf(e -> now - e.getValue() > 200);
		}
		float pitch = visual.fireSound().pitch() * (0.94f + level.getRandom().nextFloat() * 0.12f);
		level.playLocalSound(pos.x, pos.y, pos.z, visual.fireSound().sound().value(), SoundSource.PLAYERS,
				visual.fireSound().volume(), pitch, false);
	}
}
