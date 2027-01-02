package com.touhoumod.client.cutscene;

import com.touhoumod.network.CutscenePayload;
import com.touhoumod.skill.fx.Cutscene;
import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.util.Ticks;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 시전자 화면의 궁극기 카메라 연출 진행. 서버가 시전자에게만 보낸 {@link CutscenePayload}로 시작한다.
 *
 * <p>카메라 믹스인이 매 프레임 {@link #cameraPose}와 {@link #fov}를 불러 카메라 위치, 방향, 시야각을 덮어쓴다.
 * 시간은 스킬 이펙트({@code ClientFx})와 같은 기준(패킷을 받은 게임 시간 + 프레임 보간)이라,
 * 1인칭으로 돌아오는 순간과 빔/검기가 발사되는 모습이 같은 프레임에 맞춰진다.
 *
 * <ul>
 *   <li>키프레임 사이: 속도가 끊기지 않는 곡선(에르미트 보간, 가운데 키프레임 접선은 앞뒤 키프레임으로 정함).</li>
 *   <li>블록 충돌: 시전자 눈에서 카메라까지 막히면 카메라를 눈 쪽으로 당긴다 (가까워질 때는 바로, 멀어질 때는 부드럽게).</li>
 *   <li>발사 순간(시전 시간 끝): 무조건 1인칭으로 돌아오고, 남은 화면 흔들림만 1인칭 시야에 더한다.</li>
 *   <li>1인칭 키프레임은 그 순간의 플레이어 눈 위치와 보는 방향이다. 마지막 키프레임을 1인칭으로 두면 1인칭으로 부드럽게 돌아온다.</li>
 *   <li>시전 취소(같은 castId의 취소 패킷), 시전자 사망, 월드 변경, 접속 끊김: 즉시 끝난다.</li>
 * </ul>
 */
public final class CutsceneDirector {
	/** 1인칭 키프레임이 바라보는 지점까지의 거리 (블록). */
	private static final double FIRST_PERSON_LOOK_DISTANCE = 6.0;

	/** 카메라 위치(null이면 1인칭 그대로)와 방향 (도). */
	public record CameraPose(Vec3 position, float yaw, float pitch) {
	}

	/** HUD가 그릴 정보. */
	public record HudState(double age, int durationTicks, Component title) {
	}

	/**
	 * 진행 중인 연출.
	 *
	 * @param ticksPerSecond 연출 정의의 1초가 실제로 몇 틱인지 (시전 시간에 맞춰 늘이거나 줄인 비율)
	 * @param endTicks       흔들림까지 끝나는 시간 (틱)
	 */
	private record Active(Cutscene cutscene, int castId, ClientLevel level, int playerId, long startTime,
			int durationTicks, double ticksPerSecond, double endTicks, Vec3 origin, Vec3 right, Vec3 forward,
			Vec3 eye, Vec3 look, Component title, Vec3 pivot, Vec3 diveBack) {
		Vec3 local(Cutscene.Point p) {
			return origin.add(right.scale(p.right())).add(0.0, p.up(), 0.0).add(forward.scale(p.forward()));
		}
	}

	/** 둘째 장면({@link Cutscene.Scene})의 좌표: 비출 지점들의 가운데가 원점이고, 흩어진 만큼 scale배로 커진다. */
	private record Stage(Vec3 origin, Vec3 right, Vec3 forward, double scale) {
		Vec3 local(Cutscene.Point p) {
			return origin.add(right.scale(p.right() * scale)).add(0.0, p.up() * scale, 0.0)
					.add(forward.scale(p.forward() * scale));
		}
	}

	/** 둘째 장면의 좌표가 커지기 시작하는 흩어진 거리와, 가장 크게 커지는 배율. */
	private static final double STAGE_RADIUS = 8.0;
	private static final double STAGE_MAX_SCALE = 6.0;
	private static Stage stage;

	/**
	 * 시전자 대신 하늘에서 떨어지는 에너지.
	 *
	 * @param position  위치 (월드 좌표)
	 * @param direction 떨어지는 방향 (단위 벡터)
	 * @param charge    떨어지기 전 하늘에 모인 정도 (0~1, 떨어지는 동안은 1)
	 */
	public record Fall(Vec3 position, Vec3 direction, double charge) {
	}

	/** 원점이 도착 지점일 때 카메라 막힘을 검사하는 기준 높이. */
	private static final double ANCHOR_PIVOT_HEIGHT = 1.5;

	private static Active active;
	private static final CameraCollision COLLISION = new CameraCollision();
	/** 마지막 카메라 계산 때의 프레임 보간 값 (같은 프레임의 손, HUD, 이펙트 판단에 쓴다). */
	private static float lastPartialTick;

	private CutsceneDirector() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(CutscenePayload.TYPE,
				(payload, context) -> start(context.client(), payload));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> active = null));
	}

	private static void start(Minecraft client, CutscenePayload payload) {
		Cutscene cutscene = FxVisual.get(payload.cutscene(), Cutscene.class);
		LocalPlayer player = client.player;
		ClientLevel level = client.level;
		if (cutscene == null || player == null || level == null || payload.chargeTicks() <= 0) {
			return;
		}
		Vec3 direction = payload.direction();
		Vec3 forward = new Vec3(direction.x, 0.0, direction.z);
		if (forward.lengthSqr() < 1.0E-6) { // 바로 위나 아래로 쓴 경우: 몸이 보는 수평 방향
			float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
			forward = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		}
		forward = forward.normalize();
		Vec3 right = new Vec3(-forward.z, 0.0, forward.x);

		double length = cutscene.length();
		double ticksPerSecond = length > 1.0E-6 ? payload.chargeTicks() / length : Ticks.PER_SECOND;
		double endTicks = payload.chargeTicks();
		for (Cutscene.Shake shake : cutscene.shakes()) {
			endTicks = Math.max(endTicks, shake.time() * ticksPerSecond + shake.seconds() * Ticks.PER_SECOND);
		}

		Vec3 anchor = payload.anchor();
		Vec3 origin = anchor != null ? anchor : player.position();
		Vec3 pivot = anchor != null ? anchor.add(0.0, ANCHOR_PIVOT_HEIGHT, 0.0) : player.getEyePosition();
		Vec3 back = forward.scale(-1.0);
		Active best = null;
		double bestReach = -1.0;
		// 도착 지점을 비추는 연출은 카메라가 벽에 막히지 않는 쪽을 고른다: 앞, 오른쪽, 왼쪽, 뒤
		double[] turns = anchor != null ? new double[] {0.0, 90.0, -90.0, 180.0} : new double[] {0.0};
		for (double turn : turns) {
			double cos = Math.cos(Math.toRadians(turn));
			double sin = Math.sin(Math.toRadians(turn));
			Vec3 f = forward.scale(cos).add(right.scale(sin));
			Vec3 r = right.scale(cos).add(forward.scale(-sin));
			Active candidate = new Active(cutscene, payload.castId(), level, player.getId(), level.getGameTime(),
					payload.chargeTicks(), ticksPerSecond, endTicks, origin, r, f, player.getEyePosition(),
					player.getViewVector(1f).normalize(), Component.translatable(payload.titleKey()), pivot, back);
			double reach = turns.length == 1 ? 1.0 : clearReach(candidate, player);
			if (reach > bestReach + 0.05) {
				bestReach = reach;
				best = candidate;
			}
		}
		active = best;
		stage = cutscene.scene() == null || payload.points().isEmpty() ? null
				: stage(level, player, cutscene.scene(), payload.points(), forward, right);
		COLLISION.reset();
	}

	/** 둘째 장면의 자리: 뒤, 오른쪽, 왼쪽, 앞 중 지점들이 벽에 가장 덜 가려지는 쪽에서 비춘다. */
	private static Stage stage(ClientLevel level, LocalPlayer player, Cutscene.Scene scene, List<Vec3> points,
			Vec3 forward, Vec3 right) {
		AABB bounds = new AABB(points.getFirst(), points.getFirst());
		for (Vec3 point : points) {
			bounds = bounds.minmax(new AABB(point, point));
		}
		Vec3 center = bounds.getCenter();
		double radius = points.stream().mapToDouble(center::distanceTo).max().orElse(0.0);
		double scale = Math.clamp(0.75 + radius / STAGE_RADIUS, 1.0, STAGE_MAX_SCALE);
		Stage best = null;
		int bestSeen = -1;
		for (double turn : new double[] {0.0, 90.0, -90.0, 180.0}) {
			double cos = Math.cos(Math.toRadians(turn));
			double sin = Math.sin(Math.toRadians(turn));
			Stage candidate = new Stage(center, right.scale(cos).add(forward.scale(-sin)),
					forward.scale(cos).add(right.scale(sin)), scale);
			Vec3 camera = candidate.local(scene.shots().getLast().camera());
			int seen = 0;
			for (Vec3 point : points) {
				if (level.clip(new ClipContext(camera, point.add(0.0, 1.5, 0.0), ClipContext.Block.VISUAL,
						ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS) {
					seen++;
				}
			}
			if (seen > bestSeen) {
				bestSeen = seen;
				best = candidate;
			}
		}
		return best;
	}

	/** time초에 둘째 장면을 비추는 중인지. */
	private static boolean onStage(Active a, double time) {
		return stage != null && a.cutscene().scene() != null && time >= a.cutscene().scene().time();
	}

	/** 모든 키프레임 중 카메라가 가장 많이 막히는 곳에서 남는 거리 비율 (1 = 전혀 안 막힘). */
	private static double clearReach(Active a, LocalPlayer player) {
		double worst = 1.0;
		for (Cutscene.Shot shot : a.cutscene().shots()) {
			if (shot.firstPerson()) {
				continue;
			}
			Vec3 camera = a.local(shot.camera());
			COLLISION.reset();
			Vec3 reached = COLLISION.resolve(a.level(), player, a.pivot(), camera, 0.0);
			worst = Math.min(worst, reached.distanceTo(a.pivot()) / Math.max(1.0E-3, camera.distanceTo(a.pivot())));
		}
		return worst;
	}

	/** 연출이 시전자를 숨기는 중인지 (시전자 대신 떨어지는 에너지를 보여 준다). */
	public static boolean hidesBody(Entity entity, float partialTick) {
		Active a = current();
		return a != null && a.cutscene().dive() != null && entity.getId() == a.playerId()
				&& age(a, partialTick) < a.durationTicks();
	}

	/** 내 연출에서 원점으로 떨어지는 에너지의 지금 모습, 없으면 null. */
	public static Fall fall(float partialTick) {
		Active a = current();
		if (a == null || a.cutscene().dive() == null) {
			return null;
		}
		double age = age(a, partialTick);
		if (age >= a.durationTicks()) {
			return null;
		}
		Cutscene.Dive dive = a.cutscene().dive();
		Vec3 offset = a.diveBack().scale(dive.back()).add(0.0, dive.height(), 0.0);
		double time = age / a.ticksPerSecond();
		double k = Math.clamp((time - dive.time()) / Math.max(1.0E-3, a.cutscene().length() - dive.time()), 0.0, 1.0);
		double left = 1.0 - Math.pow(k, 1.5); // 점점 빨라진다
		return new Fall(a.origin().add(offset.scale(left)), offset.normalize().scale(-1.0),
				Math.min(1.0, time / Math.max(1.0E-3, dive.time())));
	}

	/** 시전 취소 패킷: 같은 시전의 연출이면 바로 끝낸다. */
	public static void cancel(int castId) {
		if (active != null && active.castId() == castId) {
			active = null;
		}
	}

	/** 지금 카메라 연출 중인지 (1인칭으로 돌아온 뒤 흔들림만 남은 동안은 false). */
	public static boolean isCinematic() {
		Active a = current();
		return a != null && age(a, lastPartialTick) < a.durationTicks();
	}

	/** 연출이 카메라를 움직이는 중인지 (1인칭으로 돌아온 뒤의 흔들림 포함). */
	public static boolean isRunning() {
		return current() != null;
	}

	static void reset() {
		active = null;
	}

	/** 연출 중이면 HUD 정보, 아니면 null. */
	public static HudState hud(float partialTick) {
		Active a = current();
		if (a == null) {
			return null;
		}
		double age = age(a, partialTick);
		return age < a.durationTicks() ? new HudState(age, a.durationTicks(), a.title()) : null;
	}

	/**
	 * 카메라 믹스인이 매 프레임 바닐라 카메라 계산 뒤에 부른다.
	 *
	 * @param yaw   바닐라가 정한 카메라 방향 (흔들림만 더할 때 기준)
	 * @param pitch 〃
	 * @return 덮어쓸 카메라, 연출이 없으면 null
	 */
	public static CameraPose cameraPose(float partialTick, float yaw, float pitch) {
		lastPartialTick = partialTick;
		Active a = current();
		if (a == null) {
			return null;
		}
		double age = age(a, partialTick);
		if (age >= a.endTicks()) {
			active = null;
			return null;
		}
		float shakeYaw = shake(a, age, 0.0);
		float shakePitch = shake(a, age, 1.7);
		if (age >= a.durationTicks()) { // 발사 뒤: 1인칭에 흔들림만
			return new CameraPose(null, yaw + shakeYaw, pitch + shakePitch);
		}

		double time = age / a.ticksPerSecond();
		double[] s = sample(a, time, 0.0);
		Vec3 desired = new Vec3(s[0], s[1], s[2]);
		Vec3 lookAt = new Vec3(s[3], s[4], s[5]);
		Vec3 camera = onStage(a, time) ? desired : COLLISION.resolve(a.level(), Minecraft.getInstance().player, a.pivot(), desired, age);

		Vec3 dir = lookAt.subtract(camera);
		double horizontal = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
		if (horizontal > 1.0E-6 || Math.abs(dir.y) > 1.0E-6) {
			yaw = (float) (Mth.atan2(dir.z, dir.x) * Mth.RAD_TO_DEG) - 90.0f;
			pitch = (float) -(Mth.atan2(dir.y, horizontal) * Mth.RAD_TO_DEG);
		}
		return new CameraPose(camera, yaw + shakeYaw, Mth.clamp(pitch + shakePitch, -90.0f, 90.0f));
	}

	/** 카메라 믹스인이 바닐라 시야각 계산 뒤에 부른다. 연출 중이 아니면 바닐라 값 그대로. */
	public static float fov(float partialTick, float vanillaFov) {
		Active a = current();
		if (a == null) {
			return vanillaFov;
		}
		double age = age(a, partialTick);
		if (age >= a.durationTicks()) {
			return vanillaFov;
		}
		return (float) sample(a, age / a.ticksPerSecond(), vanillaFov)[6];
	}

	/** 유효한 연출 (시전자가 죽었거나 월드가 바뀌었으면 끝낸다). */
	private static Active current() {
		Active a = active;
		if (a == null) {
			return null;
		}
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (player == null || client.level != a.level() || player.getId() != a.playerId()
				|| player.isDeadOrDying() || player.isRemoved() || client.getCameraEntity() != player) {
			active = null;
			return null;
		}
		return a;
	}

	private static double age(Active a, float partialTick) {
		return (a.level().getGameTime() - a.startTime()) + partialTick;
	}

	// ===================== 키프레임 보간 =====================

	/** 키프레임 하나의 값: 카메라 xyz, 바라볼 지점 xyz, 시야각. */
	private static double[] values(Active a, Stage onStage, Cutscene.Shot shot, double playerFov) {
		Vec3 camera;
		Vec3 lookAt;
		if (shot.firstPerson()) {
			// 지금 플레이어의 눈과 보는 방향 (연출 끝에 1인칭으로 돌아올 때 실제 1인칭 화면과 정확히 이어지게)
			LocalPlayer player = Minecraft.getInstance().player;
			Vec3 eye = player != null ? player.getEyePosition(lastPartialTick) : a.eye();
			Vec3 look = player != null ? player.getViewVector(lastPartialTick).normalize() : a.look();
			camera = eye;
			lookAt = eye.add(look.scale(FIRST_PERSON_LOOK_DISTANCE));
		} else {
			camera = onStage != null ? onStage.local(shot.camera()) : a.local(shot.camera());
			lookAt = onStage != null ? onStage.local(shot.lookAt()) : a.local(shot.lookAt());
		}
		double fov = shot.firstPerson() || shot.fov() <= 0.0 ? playerFov : shot.fov();
		return new double[] {camera.x, camera.y, camera.z, lookAt.x, lookAt.y, lookAt.z, fov};
	}

	/**
	 * time(초, 연출 정의 기준)의 값. 키프레임 사이를 에르미트 곡선으로 잇는다.
	 * 첫, 마지막 키프레임에서는 속도 0 (천천히 출발, 천천히 멈춤), 가운데 키프레임에서는 앞뒤 키프레임 방향으로 지나간다.
	 */
	private static double[] sample(Active a, double time, double playerFov) {
		Stage at = onStage(a, time) ? stage : null;
		List<Cutscene.Shot> shots = at != null ? a.cutscene().scene().shots() : a.cutscene().shots();
		int n = shots.size();
		if (n == 1 || time <= shots.getFirst().time()) {
			return values(a, at, shots.getFirst(), playerFov);
		}
		if (time >= shots.getLast().time()) {
			return values(a, at, shots.getLast(), playerFov);
		}
		int i = 0;
		while (i < n - 2 && time >= shots.get(i + 1).time()) {
			i++;
		}
		double t0 = shots.get(i).time();
		double t1 = shots.get(i + 1).time();
		double h = t1 - t0;
		if (h <= 1.0E-9) {
			return values(a, at, shots.get(i + 1), playerFov);
		}
		double[] p0 = values(a, at, shots.get(i), playerFov);
		double[] p1 = values(a, at, shots.get(i + 1), playerFov);
		double[] m0 = tangent(a, at, shots, i, playerFov);
		double[] m1 = tangent(a, at, shots, i + 1, playerFov);

		double u = (time - t0) / h;
		double u2 = u * u;
		double u3 = u2 * u;
		double h00 = 2 * u3 - 3 * u2 + 1;
		double h10 = u3 - 2 * u2 + u;
		double h01 = -2 * u3 + 3 * u2;
		double h11 = u3 - u2;
		double[] out = new double[p0.length];
		for (int k = 0; k < out.length; k++) {
			out[k] = h00 * p0[k] + h10 * h * m0[k] + h01 * p1[k] + h11 * h * m1[k];
		}
		return out;
	}

	/** 키프레임 i의 접선 (초당 변화량). 첫, 마지막은 0. */
	private static double[] tangent(Active a, Stage at, List<Cutscene.Shot> shots, int i, double playerFov) {
		if (i <= 0 || i >= shots.size() - 1) {
			return new double[7];
		}
		double dt = shots.get(i + 1).time() - shots.get(i - 1).time();
		double[] out = new double[7];
		if (dt <= 1.0E-9) {
			return out;
		}
		double[] prev = values(a, at, shots.get(i - 1), playerFov);
		double[] next = values(a, at, shots.get(i + 1), playerFov);
		for (int k = 0; k < out.length; k++) {
			out[k] = (next[k] - prev[k]) / dt;
		}
		return out;
	}

	// ===================== 흔들림 =====================

	/** 화면 흔들림 각도 (도). 시작 순간 가장 세고 점점 약해진다. phase로 가로, 세로를 다르게 흔든다. */
	private static float shake(Active a, double age, double phase) {
		double total = 0.0;
		for (Cutscene.Shake shake : a.cutscene().shakes()) {
			double start = shake.time() * a.ticksPerSecond();
			double duration = shake.seconds() * Ticks.PER_SECOND;
			if (duration <= 0.0 || age < start || age >= start + duration) {
				continue;
			}
			double fade = 1.0 - (age - start) / duration;
			double amplitude = shake.strength() * fade * fade;
			total += amplitude * (0.6 * Math.sin(age * 3.1 + phase) + 0.4 * Math.sin(age * 5.7 + phase * 2.3));
		}
		return (float) total;
	}
}
