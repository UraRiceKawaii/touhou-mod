package com.touhoumod.skill.gun;

import com.touhoumod.effect.ItemLocks;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.item.SkillItem;
import com.touhoumod.match.MatchEvents;
import com.touhoumod.network.GunHitPayload;
import com.touhoumod.network.GunShotPayload;
import com.touhoumod.network.GunStatePayload;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.network.ScopePayload;
import com.touhoumod.respawn.DeathCleanup;
import com.touhoumod.respawn.SpawnZoneRules;
import com.touhoumod.skill.Projectiles;
import com.touhoumod.skill.Skill;
import com.touhoumod.skill.SkillCasts;
import com.touhoumod.skill.SkillContext;
import com.touhoumod.skill.SkillDescription;
import com.touhoumod.skill.SkillTargets;
import com.touhoumod.skill.SkillTasks;
import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.skill.shield.ProjectileShields;
import com.touhoumod.skill.tenshi.KeystonePillars;
import com.touhoumod.util.Ticks;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * 총 (여러 캐릭터 공용 유지형 스킬, {@code SkillTiming.channel().movable()}로 쓴다).
 * 우클릭을 누르고 있는 동안 연사하고, 손을 떼면 그 스킬의 내부 쿨타임이 지난 뒤 다시 쏠 수 있다.
 *
 * <ul>
 *   <li><b>발사 속도</b>: 매 틱 "초당 발사 수 × 배율 / 20"을 누적해 1이 넘을 때마다 한 발 쏜다. 발사 간격이 틱으로
 *       나누어떨어지지 않아도 평균 속도가 정확히 맞는다. 한 틱에 여러 발이 나가면 틱 안에서 쏜 시점만큼 먼저 날아간
 *       상태로 출발해 간격이 고르다. 누르기 시작한 순간 첫 발이 바로 나간다. 배율은 {@link #addFireRateModifier}로
 *       등록한 것들을 곱한다 (예: 차슈 애플 파이 1.2, 발포 중독증).</li>
 *   <li><b>총알</b>: 엔티티를 만들지 않고 서버가 위치만 계산한다. 매 틱 지나간 구간 전체를 검사해(벽은 블록 충돌선,
 *       대상은 {@link Projectiles#sweep}) 빨라도 대상이나 벽을 건너뛰지 않는다. 처음 닿은 적이나 블록에서 사라진다.
 *       데미지는 {@link SkillTargets#hurt}로 주므로 피격 무적 시간을 무시하고 넉백이 없다. 맞히면 쏜 사람에게
 *       {@link GunHitPayload}를 보내 조준점에 적중 표시를 띄운다.</li>
 *   <li><b>탄퍼짐</b>: 사거리 끝 지점에서 가로 spreadWidth × 세로 spreadHeight 사각형 안의 무작위 위치를 향한다
 *       (거리에 비례해 퍼진다).</li>
 *   <li><b>탄창과 장전</b>: 다 쓰면 장전 모션(팔 휘두르기, 1인칭에서는 아이템이 내려갔다 올라옴)과 함께 장전한다.
 *       장전 중에는 발사와 아이템 변경이 안 되고({@link ItemLocks}), 이동과 점프는 된다. 장전 속도 배율은
 *       {@link #addReloadSpeedModifier}. 누르고 있는 채로 장전이 끝나면 바로 이어서 쏜다.
 *       총을 든 채 autoReloadSeconds 동안 쏘지 않으면 모션 없이 바로 가득 찬다. 죽거나 캐릭터를 고르면 가득 찬다.
 *       장전 시간이 0인 총은 장전하지 않는다 (다 쓰면 채워 줄 때까지 못 쏨).</li>
 *   <li><b>산탄</b> ({@link #pellets}): 한 번에 여러 발이 정한 각도로 나가 즉시 맞는다. 탄은 한 발만 쓰고, 연타해도
 *       발사 간격보다 빨리 나가지 않는다.</li>
 *   <li><b>조준경</b> ({@link #scoped}): 연사하지 않는다. 우클릭을 짧게 누르면 탄퍼짐이 있는 한 발, 오래 누르면 조준 상태가 되고
 *       조준 중 좌클릭하면 퍼지지 않고 조준점으로 정확히 한 발 나간다. 두 방식은 발사 간격을 같이 쓴다.
 *       다음 발사까지 남은 시간을 매 틱 총 주인에게 보내 핫바와 조준경에 표시한다 (발사 판정과 같은 계산, {@link #waitLeft}).
 *       바닐라 아이템 쿨타임은 우클릭(조준)까지 막으므로 쓰지 않는다.</li>
 *   <li><b>왼손 권총</b> ({@link #offhand}): 유지형 스킬이 아니라 {@link #fireOnce}로 한 발씩 쏜다. 탄 수는 따로 표시된다.</li>
 *   <li><b>표시</b>: 탄 수와 장전 진행은 총 주인에게만 보낸다 ({@link GunStatePayload}, 화면 오른쪽 아래).
 *       총구 화염, 궤적, 발사음은 주변 모두에게 틱마다 패킷 하나로 보내고 클라이언트가 그린다 ({@link GunShotPayload}).</li>
 * </ul>
 */
public final class GunSkill implements Skill {
	/** 장전 중 아이템 잠금 이유. */
	public static final String RELOAD_LOCK = "gun_reload";
	private static final Vec3 WORLD_UP = new Vec3(0.0, 1.0, 0.0);

	/** 플레이어별 배율 (1.0 = 변화 없음). */
	@FunctionalInterface
	public interface RateModifier {
		double multiplier(ServerPlayer player);
	}

	/** 총알이 대상에게 데미지를 줬을 때. */
	@FunctionalInterface
	public interface DamageListener {
		void onDamage(ServerPlayer shooter, LivingEntity target);
	}

	/** 마지막 탄을 쏴서 탄창이 비었을 때 (장전이 시작되기 직전). */
	@FunctionalInterface
	public interface EmptyListener {
		void onEmpty(ServerPlayer shooter);
	}

	/**
	 * 조준경.
	 *
	 * @param holdSeconds 우클릭을 이만큼 넘게 누르고 있으면 조준한다. 그 안에 떼면 조준 없이 한 발 쏜다 (초)
	 * @param zoom        조준 중 화면 확대 배율
	 */
	public record Scope(double holdSeconds, double zoom) {
		public int holdTicks() {
			return Ticks.fromSecondsAtLeastOne(holdSeconds);
		}
	}

	/** 조준하고 쏠 때 클라이언트가 알려 준 눈 위치를 믿는 최대 거리 (블록). */
	private static final double MAX_EYE_ERROR = 1.5;

	/** 조건이 맞는 동안 총알을 다른 모습으로 보여 준다 (궁극기 중 등). */
	private record VisualOverride(GunVisual visual, Predicate<ServerPlayer> when) {
	}

	private static final List<RateModifier> FIRE_RATE = new ArrayList<>();
	private static final List<RateModifier> RELOAD_SPEED = new ArrayList<>();
	private static final List<GunSkill> ALL = new ArrayList<>();

	private final GunSpec spec;
	private final GunVisual visual;
	/** 손에 든 모습 (기본: 엑시아 하늘 대청소 그림의 총구, 한 자루). */
	private GunHold hold = new GunHold(29.5f, 3.0f, false);
	private final Map<UUID, Magazine> magazines = new HashMap<>();
	/** 총 주인에게 마지막으로 보낸 탄창 상태. */
	private final Map<UUID, GunStatePayload> lastSent = new HashMap<>();
	private final List<DamageListener> damageListeners = new ArrayList<>();
	private final List<EmptyListener> emptyListeners = new ArrayList<>();
	private final List<VisualOverride> visualOverrides = new ArrayList<>();
	/** 산탄이면 한 번에 나가는 총알들의 좌우 각도 (라디안), 아니면 null. */
	private double[] pelletAngles;
	/** 왼손 권총이면 지금 쥐고 있는지 묻는 조건, 아니면 null (스킬 아이템인 총). */
	private Predicate<ServerPlayer> offhandWhen;
	/** 조준경. 없으면 null (연사하는 총). */
	private Scope scope;

	/** 플레이어 한 명의 탄창. */
	private final class Magazine {
		int ammo = spec.magazine();
		int capacity = spec.magazine();
		boolean reloading;
		double reloadProgress;
		/** 발사 누적값. 1이 넘을 때마다 한 발. */
		double fireAcc;
		/** 다음 틱에 첫 발을 바로 쏜다 (누르기 시작, 누른 채 장전이 끝남). */
		boolean primed;
		/** 우클릭을 누르고 있는지 (유지 중). */
		boolean triggerHeld;
		SkillContext context;
		/** 총을 든 채 쏘지 않은 틱 수 (자동 장전). */
		int idleTicks;
		/** 마지막으로 쏜 서버 틱 (산탄, 왼손 권총의 발사 간격). */
		int lastShotTick = Integer.MIN_VALUE / 2;
		/** 조준경: 지금 떼면 조준 없이 한 발 나간다 (아직 조준할 만큼 누르지 않음). */
		boolean tapArmed;
		/** 조준경: 조준 중. */
		boolean aiming;

		void refill() {
			capacity = spec.magazine();
			ammo = capacity;
			reloading = false;
			reloadProgress = 0.0;
			fireAcc = 0.0;
			idleTicks = 0;
		}
	}

	public GunSkill(GunSpec spec, GunVisual visual) {
		this.spec = spec;
		this.visual = visual;
		FxVisual.register(visual);
		ALL.add(this);
	}

	public static void register() {
		ServerPlayNetworking.registerGlobalReceiver(ScopePayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			if (player.getMainHandItem().getItem() instanceof SkillItem item && item.skill() instanceof GunSkill gun
					&& gun.scope != null) {
				if (payload.fire()) {
					gun.fireScoped(player, payload);
				} else {
					gun.aim(player);
				}
			}
		});
		// 효과는 저장되므로, 조준한 채 나갔다 들어오면 지운다
		ServerPlayerEvents.JOIN.register(player -> player.removeEffect(ModEffects.SCOPED));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (GunSkill gun : ALL) {
				gun.tick(server);
			}
		});
		DeathCleanup.EVENT.register(entity -> {
			if (entity instanceof ServerPlayer player) {
				resetAll(player); // 죽으면 장전 취소, 탄창 가득 (아이템 잠금은 사망 정리가 지운다)
			}
		});
		// 게임이 끝나면 조준경 총의 발사 간격과 장전도 끝난다 (남은 시간 표시가 남지 않게)
		MatchEvents.ENDED.register((server, winner, forced) -> {
			for (GunSkill gun : ALL) {
				if (gun.scope != null) {
					server.getPlayerList().getPlayers().forEach(gun::reset);
				}
			}
		});
		ServerPlayerEvents.LEAVE.register(player -> {
			for (GunSkill gun : ALL) {
				gun.magazines.remove(player.getUUID());
				gun.lastSent.remove(player.getUUID());
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			for (GunSkill gun : ALL) {
				gun.magazines.clear();
				gun.lastSent.clear();
			}
		});
	}

	/** 총 발사 속도 배율을 더한다 (모든 총에 곱해진다). */
	public static void addFireRateModifier(RateModifier modifier) {
		FIRE_RATE.add(modifier);
	}

	/** 장전 속도 배율을 더한다 (모든 총에 곱해진다). */
	public static void addReloadSpeedModifier(RateModifier modifier) {
		RELOAD_SPEED.add(modifier);
	}

	/** 모든 총의 탄창을 가득 채우고 장전을 취소한다 (사망, 캐릭터 선택, 캐릭터 해제). */
	public static void resetAll(ServerPlayer player) {
		for (GunSkill gun : ALL) {
			gun.reset(player);
		}
	}

	/** 손에 든 모습을 정한다 (총구 위치, 양손 여부). */
	public GunSkill hold(GunHold hold) {
		this.hold = hold;
		return this;
	}

	/** 산탄총으로 만든다: 한 번에 anglesDegrees(좌우 각도)마다 한 발씩 나가고, 사거리 안에서 바로 맞는다. */
	public GunSkill pellets(double... anglesDegrees) {
		this.pelletAngles = java.util.Arrays.stream(anglesDegrees).map(Math::toRadians).toArray();
		return this;
	}

	/** 왼손 권총으로 만든다 (스킬 아이템이 아님). held = 지금 쥐고 있는지. */
	public GunSkill offhand(Predicate<ServerPlayer> held) {
		this.offhandWhen = held;
		return this;
	}

	/** 조준경이 있는 저격총으로 만든다: 짧게 누르면 한 발, 길게 누르면 조준. */
	public GunSkill scoped(Scope scope) {
		this.scope = scope;
		return this;
	}

	/** 조준경 설정 (없으면 null). 클라이언트도 쓴다. */
	public Scope scope() {
		return scope;
	}

	public GunHold hold() {
		return hold;
	}

	public GunSpec spec() {
		return spec;
	}

	/** 총알이 대상에게 데미지를 줄 때마다 알린다. */
	public void onDamage(DamageListener listener) {
		damageListeners.add(listener);
	}

	/** 탄창이 비었을 때 알린다 (장전 시작 직전). */
	public void onEmpty(EmptyListener listener) {
		emptyListeners.add(listener);
	}

	/**
	 * 조건이 맞는 동안 총알 모습(궤적, 총구 화염, 발사음)을 바꾼다. 먼저 더한 것이 우선이고, 맞는 것이 없으면 기본 모습.
	 * 바꿀 모습은 여기서 클라이언트에도 알려진다 ({@link FxVisual#register}).
	 */
	public void addVisualOverride(GunVisual override, Predicate<ServerPlayer> when) {
		FxVisual.register(override);
		visualOverrides.add(new VisualOverride(override, when));
	}

	/** 이 플레이어가 지금 쏘는 총알 모습. */
	private GunVisual visualFor(ServerPlayer player) {
		for (VisualOverride override : visualOverrides) {
			if (override.when().test(player)) {
				return override.visual();
			}
		}
		return visual;
	}

	// ---------- 유지형 스킬 ----------

	@Override
	public void describe(SkillDescription description) {
		if (scope != null) {
			description.text(spec.magazine(), scope.zoom(), spec.fireIntervalSeconds(), spec.reloadSeconds());
		} else {
			description.text(spec.magazine());
		}
		description.bulletDamage(pelletAngles == null ? 1 : pelletAngles.length);
	}

	/** 조준경이 있는 총은 부활 구역에서도 조준할 수 있다. 발사는 {@link #fireSingle}이 막는다. */
	@Override
	public boolean usableInSpawnZone() {
		return scope != null;
	}

	@Override
	public boolean use(SkillContext context) {
		Magazine m = magazine(context.player());
		m.context = context;
		m.triggerHeld = true;
		m.primed = scope == null;
		m.tapArmed = scope != null;
		m.fireAcc = 0.0;
		return true; // 장전 중이어도 누르고 있을 수 있다 (장전이 끝나면 바로 쏜다)
	}

	/** 조준경 총은 새로 눌러야 한다: 조준이 강제로 풀린 뒤 누르고 있다고 다시 조준되지 않게. */
	@Override
	public boolean needsFreshPress() {
		return scope != null;
	}

	/** 조준할 만큼 눌렀다: 조준을 시작한다. 장전 중이면 조준하지 않고, 떼도 쏘지 않는다. */
	private void aim(ServerPlayer player) {
		Magazine m = magazines.get(player.getUUID());
		if (m == null || !m.triggerHeld || !m.tapArmed) {
			return;
		}
		m.tapArmed = false;
		if (!m.reloading && m.ammo > 0) {
			m.aiming = true;
			ModEffects.applyUntilRemoved(player, ModEffects.SCOPED);
		}
	}

	private void endAim(ServerPlayer player, Magazine m) {
		m.tapArmed = false;
		if (m.aiming) {
			m.aiming = false;
			player.removeEffect(ModEffects.SCOPED);
		}
	}

	/** 조준한 채 쐈다: 그 순간 화면의 조준점으로 퍼지지 않고 나간다. */
	private void fireScoped(ServerPlayer player, ScopePayload payload) {
		Magazine m = magazines.get(player.getUUID());
		if (m == null || !m.aiming || !player.hasEffect(ModEffects.SCOPED)
				|| !Float.isFinite(payload.yaw()) || !Float.isFinite(payload.pitch())) {
			return;
		}
		Vec3 eye = player.getEyePosition();
		Vec3 origin = payload.origin();
		if (!(origin.distanceTo(eye) <= MAX_EYE_ERROR) || player.level().clip(new ClipContext(eye, origin,
				ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.BLOCK) {
			origin = eye;
		}
		fireSingle(player, m, origin, Vec3.directionFromRotation(payload.pitch(), payload.yaw()).normalize(), false);
	}

	/** 조준경 총을 한 발 쏜다. 간격, 탄, 쏠 수 없는 곳은 여기서 모두 본다. */
	private void fireSingle(ServerPlayer player, Magazine m, Vec3 origin, Vec3 look, boolean spread) {
		if (m.reloading || m.ammo <= 0 || !player.isAlive() || !intervalPassed(player, m)) {
			return;
		}
		if (SpawnZoneRules.applies(player)) { // 부활 구역에서는 조준만 된다 (탄은 줄지 않음)
			SpawnZoneRules.notify(player);
			return;
		}
		List<GunShotPayload.Shot> shots = new ArrayList<>();
		GunVisual shotVisual = visualFor(player);
		shoot(player, m, origin, look, spread, 0.0, shots);
		sendShots(player, shotVisual, shots);
	}

	@Override
	public void channelTick(SkillContext context, int age) {
		ServerPlayer player = context.player();
		Magazine m = magazine(player);
		m.context = context;
		m.triggerHeld = true;
		if (scope != null) {
			return; // 누르고 있는 것만으로는 쏘지 않는다 (조준하는 시간도 자동 장전 시간에 들어간다)
		}
		m.idleTicks = 0;
		if (m.reloading || m.ammo <= 0) {
			return;
		}
		List<GunShotPayload.Shot> shots = new ArrayList<>();
		// 모습은 쏘기 전에 정한다: 이번 틱에 마지막 탄을 쏴서 궁극기가 끝나도 그 탄까지 궁극기 모습으로
		GunVisual shotVisual = visualFor(player);
		if (pelletAngles != null) {
			if (intervalPassed(player, m)) { // 연타해도 간격보다 빨리 나가지 않는다
				shoot(player, m, 0.0, shots);
			}
		} else if (m.primed) {
			m.primed = false;
			m.fireAcc = 0.0;
			shoot(player, m, 0.0, shots); // 누른 순간 첫 발
		} else {
			double perTick = fireRate(player) / Ticks.PER_SECOND;
			m.fireAcc += perTick;
			while (m.fireAcc >= 1.0 && m.ammo > 0 && !m.reloading) {
				double shotAge = Math.min(1.0, (m.fireAcc - 1.0) / perTick); // 이 틱 안에서 쏜 뒤 지난 시간
				m.fireAcc -= 1.0;
				shoot(player, m, shotAge, shots);
			}
		}
		sendShots(player, shotVisual, shots);
	}

	/** 왼손 권총을 한 발 쏜다. 탄이 없거나 발사 간격이 지나지 않았으면 아무 일도 없이 false. */
	public boolean fireOnce(SkillContext context) {
		ServerPlayer player = context.player();
		Magazine m = magazine(player);
		if (m.reloading || m.ammo <= 0 || !intervalPassed(player, m)) {
			return false;
		}
		m.context = context;
		List<GunShotPayload.Shot> shots = new ArrayList<>();
		GunVisual shotVisual = visualFor(player);
		shoot(player, m, 0.0, shots);
		sendShots(player, shotVisual, shots);
		return true;
	}

	private long intervalTicks(ServerPlayer player) {
		return Math.round(Ticks.PER_SECOND / fireRate(player));
	}

	private boolean intervalPassed(ServerPlayer player, Magazine m) {
		return player.level().getServer().getTickCount() - m.lastShotTick >= intervalTicks(player);
	}

	/** 다음 발사까지 남은 비율 (1 → 0). 정확히 0일 때 {@link #intervalPassed}가 참이고 장전 중이 아니다. */
	private double waitLeft(ServerPlayer player, Magazine m) {
		if (m.reloading) {
			return 1.0 - m.reloadProgress;
		}
		long interval = intervalTicks(player);
		long left = interval - (player.level().getServer().getTickCount() - m.lastShotTick);
		return left <= 0 ? 0.0 : (double) left / interval;
	}

	/** {@link #waitLeft}가 한 틱에 줄어드는 양. */
	private double waitStep(ServerPlayer player, Magazine m) {
		return m.reloading ? reloadPerTick(player) : 1.0 / Math.max(1L, intervalTicks(player));
	}

	/** 장전이 한 틱에 진행되는 양. */
	private double reloadPerTick(ServerPlayer player) {
		return reloadSpeed(player) / Math.max(1.0, spec.reloadSeconds() * Ticks.PER_SECOND);
	}

	private void sendShots(ServerPlayer player, GunVisual shotVisual, List<GunShotPayload.Shot> shots) {
		if (!shots.isEmpty()) {
			ModNetworking.sendAround(player.level(), player.getEyePosition(), new GunShotPayload(player.getId(),
					shotVisual.id(), offhandWhen != null, (float) (spec.speed() / Ticks.PER_SECOND),
					(float) spec.range(), (float) spec.bulletSize(), List.copyOf(shots)));
		}
	}

	@Override
	public void channelEnd(ServerPlayer player, boolean released) {
		Magazine m = magazines.get(player.getUUID());
		boolean tap = released && m != null && m.tapArmed;
		if (m != null) {
			endAim(player, m);
		}
		channelEnd(player);
		if (tap) { // 짧게 눌렀다 뗌: 조준 없이 한 발
			fireSingle(player, m, player.getEyePosition(), player.getViewVector(1.0f).normalize(), true);
		}
	}

	@Override
	public void channelEnd(ServerPlayer player) {
		Magazine m = magazines.get(player.getUUID());
		if (m != null) {
			m.triggerHeld = false;
			m.primed = false;
			m.fireAcc = 0.0;
		}
	}

	// ---------- 탄창 (다른 스킬이 쓰는 기능) ----------

	/** 손에 든 칸을 바꿀 수 있도록, 핫바에서 이 총이 있는 칸 (없으면 -1). */
	public int hotbarSlot(ServerPlayer player) {
		Inventory inventory = player.getInventory();
		for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
			if (isThisGun(inventory.getItem(slot).getItem())) {
				return slot;
			}
		}
		return -1;
	}

	/** 장전을 취소하고 탄창 크기를 바꿔 바로 가득 채운다 (모션, 시간 없음. 예: 발포 중독증 100발). */
	public void overrideCapacity(ServerPlayer player, int capacity) {
		Magazine m = magazine(player);
		cancelReload(player, m);
		m.capacity = capacity;
		m.ammo = capacity;
		m.idleTicks = 0;
	}

	/** 탄창 크기를 원래대로 되돌린다 (남은 탄은 원래 크기를 넘지 않게). */
	public void restoreCapacity(ServerPlayer player) {
		Magazine m = magazine(player);
		m.capacity = spec.magazine();
		m.ammo = Math.min(m.ammo, m.capacity);
	}

	/** 장전을 시작한다 (모션, 소리, 아이템 잠금). 이미 장전 중이면 아무 일도 없다. */
	public void beginReload(ServerPlayer player) {
		Magazine m = magazine(player);
		if (m.reloading) {
			return;
		}
		m.reloading = true;
		m.reloadProgress = 0.0;
		m.fireAcc = 0.0;
		if (scope != null) {
			SkillCasts.interruptChannel(player); // 장전 중에는 조준할 수 없다 (새로 눌러야 다시 조준된다)
		}
		ItemLocks.set(player, RELOAD_LOCK, true);
		if (!hold.dual()) { // 양손 총은 클라이언트가 두 팔을 함께 내린다 (GunReloadPose)
			player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true); // 다른 플레이어에게 보이는 장전 모션
		}
		visual.reloadSound().play(player.level(), player.position());
	}

	/** 탄창을 가득 채우고 장전을 취소한다. */
	public void reset(ServerPlayer player) {
		Magazine m = magazines.get(player.getUUID());
		if (m == null) {
			return;
		}
		cancelReload(player, m);
		endAim(player, m);
		m.refill();
		if (scope != null) {
			m.lastShotTick = Integer.MIN_VALUE / 2; // 발사 간격도 처음부터
		}
		m.triggerHeld = false;
		m.primed = false;
	}

	// ---------- 내부 ----------

	private Magazine magazine(ServerPlayer player) {
		return magazines.computeIfAbsent(player.getUUID(), id -> new Magazine());
	}

	private boolean isThisGun(net.minecraft.world.item.Item item) {
		return item instanceof SkillItem skillItem && skillItem.skill() == this;
	}

	/** 이 총을 인벤토리에 가지고 있는지. */
	public boolean hasGun(ServerPlayer player) {
		if (offhandWhen != null) {
			return offhandWhen.test(player);
		}
		Inventory inventory = player.getInventory();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			if (isThisGun(inventory.getItem(slot).getItem())) {
				return true;
			}
		}
		return false;
	}

	private void cancelReload(ServerPlayer player, Magazine m) {
		if (m.reloading) {
			m.reloading = false;
			m.reloadProgress = 0.0;
			ItemLocks.set(player, RELOAD_LOCK, false);
		}
	}

	/** 초당 발사 수 (배율 포함). */
	private double fireRate(ServerPlayer player) {
		double rate = 1.0 / spec.fireIntervalSeconds();
		for (RateModifier modifier : FIRE_RATE) {
			rate *= modifier.multiplier(player);
		}
		return Math.max(0.01, rate);
	}

	private double reloadSpeed(ServerPlayer player) {
		double speed = 1.0;
		for (RateModifier modifier : RELOAD_SPEED) {
			speed *= modifier.multiplier(player);
		}
		return Math.max(0.01, speed);
	}

	/** 지금 보는 방향으로 한 발 쏜다. shotAge = 이 틱이 끝날 때 이미 날아간 시간 (틱, 0~1). */
	private void shoot(ServerPlayer player, Magazine m, double shotAge, List<GunShotPayload.Shot> shots) {
		shoot(player, m, player.getEyePosition(), player.getViewVector(1.0f).normalize(), true, shotAge, shots);
	}

	/** eye에서 look 방향으로 한 발 쏜다. spread가 false면 퍼지지 않는다. */
	private void shoot(ServerPlayer player, Magazine m, Vec3 eye, Vec3 look, boolean spread, double shotAge,
			List<GunShotPayload.Shot> shots) {
		Vec3 right = look.cross(WORLD_UP);
		if (right.lengthSqr() < 1.0E-6) { // 바로 위나 아래를 볼 때: 몸 방향 기준
			float yaw = player.getYRot() * ((float) Math.PI / 180f);
			right = new Vec3(-Math.cos(yaw), 0.0, -Math.sin(yaw));
		}
		right = right.normalize();
		Vec3 up = right.cross(look).normalize();

		m.ammo--;
		m.idleTicks = 0;
		m.lastShotTick = player.level().getServer().getTickCount();
		if (pelletAngles != null) {
			for (double angle : pelletAngles) {
				Vec3 direction = look.scale(Math.cos(angle)).add(right.scale(Math.sin(angle)));
				shots.add(new GunShotPayload.Shot(eye, direction, 0f));
				new Bullet(m.context, eye, direction).step(spec.range() / spec.speed() * Ticks.PER_SECOND + 1.0);
			}
		} else {
			RandomSource random = player.getRandom();
			double u = spread ? (random.nextDouble() - 0.5) * spec.spreadWidth() : 0.0;
			double v = spread ? (random.nextDouble() - 0.5) * spec.spreadHeight() : 0.0;
			Vec3 direction = look.scale(spec.range()).add(right.scale(u)).add(up.scale(v)).normalize();
			shots.add(new GunShotPayload.Shot(eye, direction, (float) shotAge));
			Bullet bullet = new Bullet(m.context, eye, direction);
			if (!bullet.step(shotAge)) {
				SkillTasks.add(bullet);
			}
		}
		if (m.ammo <= 0) {
			m.fireAcc = 0.0;
			for (EmptyListener listener : emptyListeners) {
				listener.onEmpty(player);
			}
			if (spec.reloadSeconds() > 0.0) {
				beginReload(player);
			}
		}
	}

	private void tick(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			UUID id = player.getUUID();
			if (!hasGun(player)) {
				Magazine stale = magazines.remove(id); // 캐릭터를 바꾸는 등 총이 없어짐: 장전 잠금이 남지 않게
				if (stale != null) {
					endAim(player, stale);
					cancelReload(player, stale);
				}
				GunStatePayload previous = lastSent.remove(id);
				if (previous != null && previous.visible()) {
					send(player, GunStatePayload.hidden(offhandWhen != null));
				}
				continue;
			}
			Magazine m = magazine(player);
			if (m.reloading && player.isAlive()) {
				m.reloadProgress += reloadPerTick(player);
				if (m.reloadProgress >= 1.0) {
					m.reloading = false;
					m.reloadProgress = 0.0;
					m.ammo = m.capacity;
					m.primed = m.triggerHeld; // 누르고 있으면 바로 이어서 쏜다
					ItemLocks.set(player, RELOAD_LOCK, false);
					visual.reloadDoneSound().play(player.level(), player.position());
				}
			}
			// 자동 장전: 총을 든 채 쏘지 않고 기다리면 모션 없이 가득 찬다 (탄창 크기가 바뀐 동안은 없음)
			boolean holding = isThisGun(player.getMainHandItem().getItem());
			if (holding && !m.reloading && (!m.triggerHeld || scope != null) && m.capacity == spec.magazine() && m.ammo < m.capacity
					&& spec.autoReloadSeconds() > 0.0) {
				if (++m.idleTicks >= Ticks.fromSeconds(spec.autoReloadSeconds())) {
					m.ammo = m.capacity;
					m.idleTicks = 0;
				}
			} else if (!holding) {
				m.idleTicks = 0;
			}

			double wait = scope == null ? 0.0 : waitLeft(player, m);
			GunStatePayload state = new GunStatePayload(offhandWhen != null, true, m.ammo, m.capacity, m.reloading,
					(float) Math.min(1.0, m.reloadProgress), (float) wait, wait > 0.0 ? (float) waitStep(player, m) : 0f);
			if (!state.equals(lastSent.get(id))) {
				lastSent.put(id, state);
				send(player, state);
			}
		}
	}

	private static void send(ServerPlayer player, GunStatePayload payload) {
		if (ServerPlayNetworking.canSend(player, payload.type())) {
			ServerPlayNetworking.send(player, payload);
		}
	}

	/** 날아가는 총알 하나. 엔티티 없이 위치만 계산한다. */
	private final class Bullet implements SkillTasks.Task {
		private final SkillContext context;
		private final ServerLevel level;
		private final Vec3 direction;
		private final double stepPerTick;
		private Vec3 position;
		private double traveled;

		Bullet(SkillContext context, Vec3 origin, Vec3 direction) {
			this.context = context;
			this.level = context.level();
			this.direction = direction;
			this.stepPerTick = spec.speed() / Ticks.PER_SECOND;
			this.position = origin;
		}

		@Override
		public boolean tick(MinecraftServer server) {
			return step(1.0);
		}

		/** fraction 틱만큼 날아가며 지나간 구간 전체를 검사한다. @return 총알이 사라졌으면 true */
		boolean step(double fraction) {
			double step = Math.min(stepPerTick * fraction, spec.range() - traveled);
			if (step <= 0.0) {
				return traveled >= spec.range() - 1.0E-6;
			}
			Vec3 from = position;
			Vec3 to = from.add(direction.scale(step));
			BlockHitResult block = KeystonePillars.clip(level, new ClipContext(from, to, ClipContext.Block.COLLIDER,
					ClipContext.Fluid.NONE, context.player()));
			boolean hitWall = block.getType() == HitResult.Type.BLOCK;
			Vec3 end = hitWall ? block.getLocation() : to;
			double half = spec.bulletSize() / 2.0;
			Vec3 shielded = ProjectileShields.firstHit(level, context.player(), from, end, half);
			if (shielded != null) { // 방패에 막히면 벽에 맞은 것처럼 거기서 사라진다
				end = shielded;
				hitWall = true;
			}
			List<Projectiles.Hit> hits = Projectiles.sweep(level, context.player(), from, end, half, half, half);
			if (shielded != null) {
				hits.removeIf(hit -> ProjectileShields.behindShield(level, context.player(), hit.target(), shielded));
			}
			if (!hits.isEmpty()) {
				LivingEntity target = hits.get(0).target();
				if (SkillTargets.hurt(context, target, context.skillDamage())) {
					// 쏜 사람 조준점에 적중 표시 (처치했으면 처치 표시)
					ServerPlayNetworking.send(context.player(), new GunHitPayload(target.isDeadOrDying()));
					for (DamageListener listener : damageListeners) {
						listener.onDamage(context.player(), target);
					}
				}
				return true; // 처음 닿은 적에서 사라진다
			}
			if (hitWall) {
				return true;
			}
			position = end;
			traveled += step;
			return traveled >= spec.range() - 1.0E-6;
		}
	}
}
