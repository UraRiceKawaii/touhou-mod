package com.touhoumod.skill;

import com.touhoumod.effect.HiddenBodies;
import com.touhoumod.team.Relations;
import com.touhoumod.effect.ItemLocks;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.match.MatchEvents;
import com.touhoumod.network.BurstCastPayload;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.respawn.DeathCleanup;
import com.touhoumod.skill.fx.BurstVisual;
import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.UltimateFx;
import com.touhoumod.skill.fx.ShardWingVisual;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.skill.gun.GunSkill;
import com.touhoumod.skill.gun.GunVisual;
import com.touhoumod.team.Teams;
import com.touhoumod.ultimate.UltimateGauge;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 발포 중독증 (궁극기, 컷신 없음): 누르는 즉시 손에 든 칸이 총으로 바뀌고 탄창이 모션 없이 capacity발로 가득 찬다.
 *
 * <ul>
 *   <li>최대 durationSeconds 동안 ({@link ModEffects#FIRING_FRENZY}, 버프창에 남은 시간). 끝날 때까지 아이템을 바꿀 수 없다
 *       ({@link ItemLocks}).</li>
 *   <li>총알 발사 속도 배율: baseRate + (radius 안의 적 플레이어 수 × perEnemy). 매 틱 다시 센다.
 *       다른 배율과는 곱해진다. 차슈 애플 파이는 궁극기를 쓰는 순간 끝난다.</li>
 *   <li>총알이 적에게 데미지를 줄 때마다 체력을 healPerHit 회복한다.</li>
 *   <li>탄창을 다 쓰거나 시간이 지나면 끝난다: 날개가 접히고, 평소 장전 규칙대로 장전해 원래 탄창 크기가 된다.</li>
 *   <li>도중에 죽으면 바로 끝나고 궁극기 게이지는 0이 된다 (쿨타임 0 모드면 그대로).</li>
 *   <li>등 뒤의 붉은 결정 날개는 효과를 보고 모든 클라이언트가 그린다 ({@code StatusMarkers}, {@link ShardWingVisual}).</li>
 * </ul>
 */
public final class FiringFrenzySkill implements Skill {
	/** 발포 중독증 중 아이템 잠금 이유. */
	private static final String LOCK = "firing_frenzy";

	/**
	 * 수치.
	 *
	 * @param durationSeconds 최대 지속 시간 (초)
	 * @param capacity        궁극기 중 탄창 크기 (발)
	 * @param baseRate        기본 발사 속도 배율
	 * @param perEnemy        주변 적 플레이어 한 명당 더해지는 발사 속도 배율
	 * @param radius          적을 세는 범위 (블록)
	 * @param healPerHit      총알이 데미지를 줄 때마다 회복하는 체력
	 */
	public record Stats(double durationSeconds, int capacity, double baseRate, double perEnemy, double radius,
			float healPerHit) {
	}

	/**
	 * 이펙트.
	 *
	 * @param wings       등 뒤의 빛 조각 날개 (효과 동안 유지, 클라이언트가 그림)
	 * @param burst       발동 순간 몸 주변으로 퍼지는 빛
	 * @param sound       발동 소리 (날개가 펼쳐지는 맑은 소리 포함)
	 * @param unfoldDust  날개가 펼쳐질 때 등 뒤에 흩날리는 빛 가루 (density = 개수)
	 * @param dustSpread  빛 가루가 퍼지는 범위 (블록)
	 * @param bullet      궁극기 중 총알 모습 (기본 총알과 구분되게: 더 붉고 굵은 궤적, 큰 총구 화염, 다른 발사음)
	 */
	public record Effects(ShardWingVisual wings, BurstVisual burst, SoundLayers sound, List<ParticleFx> unfoldDust,
			double dustSpread, GunVisual bullet) {
	}

	/** 클라이언트가 날개를 그릴 때 쓰는 모습 (마지막으로 만든 발포 중독증 것). */
	private static ShardWingVisual wingVisual;

	private final GunSkill gun;
	private final Stats stats;
	private final Effects fx;
	/** 궁극기 중인 플레이어. */
	private final Set<UUID> active = new HashSet<>();

	public FiringFrenzySkill(GunSkill gun, Stats stats, Effects fx) {
		this.gun = gun;
		this.stats = stats;
		this.fx = fx;
		FxVisual.register(fx.wings());
		FxVisual.register(fx.burst());
		wingVisual = fx.wings();

		GunSkill.addFireRateModifier(this::fireRateMultiplier);
		gun.addVisualOverride(fx.bullet(), player -> active.contains(player.getUUID()));
		gun.onDamage((shooter, target) -> {
			if (active.contains(shooter.getUUID()) && shooter.isAlive()) {
				shooter.heal(stats.healPerHit());
			}
		});
		gun.onEmpty(shooter -> {
			if (active.remove(shooter.getUUID())) {
				finish(shooter, true); // 100발을 다 씀: 이어서 총이 원래 크기로 장전한다
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(this::tick);
		DeathCleanup.EVENT.register(entity -> {
			if (entity instanceof ServerPlayer player && active.remove(player.getUUID())) {
				gun.restoreCapacity(player); // 효과, 잠금은 사망 정리가 지우고 탄창은 총이 가득 채운다
				UltimateGauge.consume(player); // 도중에 죽으면 게이지 0
			}
		});
		ServerPlayerEvents.LEAVE.register(player -> {
			if (active.remove(player.getUUID())) {
				gun.restoreCapacity(player);
			}
		});
		// 효과는 저장되므로, 쓰던 중에 나갔다 들어오면 지운다 (100발 탄창은 나갈 때 끝났다)
		ServerPlayerEvents.JOIN.register(player -> player.removeEffect(ModEffects.FIRING_FRENZY));
		// 게임이 끝나면 바로 끝낸다: 날개, 아이템 잠금, 100발 탄창이 남지 않게 (장전 없이 원래 탄창으로 가득)
		MatchEvents.ENDED.register((server, winner, forced) -> {
			for (UUID id : List.copyOf(active)) {
				active.remove(id);
				ServerPlayer player = server.getPlayerList().getPlayer(id);
				if (player != null) {
					finish(player, false);
					gun.reset(player);
				}
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> active.clear());
	}

	/** 클라이언트가 날개를 그릴 때 쓰는 모습 (없으면 null). */
	public static ShardWingVisual wingVisual() {
		return wingVisual;
	}

	@Override
	public void describe(SkillDescription description) {
		description.text(stats.durationSeconds(), stats.capacity());
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		int slot = gun.hotbarSlot(player);
		if (slot < 0) {
			return false; // 총이 핫바에 없다
		}
		player.removeEffect(ModEffects.CHASHU_APPLE_PIE); // 차슈 애플 파이 지속 중이면 즉시 끝낸다
		ItemLocks.selectSlot(player, slot); // 잠그기 전에 총으로 바꾼다
		gun.overrideCapacity(player, stats.capacity());
		ModEffects.apply(player, ModEffects.FIRING_FRENZY, stats.durationSeconds());
		ItemLocks.set(player, LOCK, true);
		active.add(player.getUUID());

		Vec3 feet = player.position();
		ModNetworking.sendAround(context.level(), feet, new BurstCastPayload(ModNetworking.nextCastId(),
				player.getId(), fx.burst().id(), feet, (float) player.getBbHeight()));
		fx.sound().play(context.level(), feet);
		// 날개가 펼쳐지는 등 뒤 자리에 빛 가루
		float yawRad = player.yBodyRot * ((float) Math.PI / 180f);
		Vec3 back = new Vec3(Math.sin(yawRad), 0.0, -Math.cos(yawRad));
		Vec3 wingCenter = feet.add(0.0, player.getBbHeight() * fx.wings().layout().centerHeight(), 0.0)
				.add(back.scale(fx.wings().layout().backOffset()));
		for (ParticleFx dust : fx.unfoldDust()) {
			if (!dust.isNone()) {
				UltimateFx.particles(context.level(), dust.particle(), true, wingCenter.x, wingCenter.y, wingCenter.z,
						(int) Math.round(dust.density()), fx.dustSpread(), fx.dustSpread() * 0.8, fx.dustSpread() * 0.4,
						0.05);
			}
		}
		return true;
	}

	/**
	 * 테스트용 ({@code /touhou cctest firing_frenzy}): 총이 없어도 궁극기 상태(효과, 날개, 아이템 잠금, 100발)만 건다.
	 * 이 상태로 죽어서 잠금과 날개가 남지 않는지 확인한다.
	 */
	public void startTest(ServerPlayer player) {
		gun.overrideCapacity(player, stats.capacity());
		ModEffects.apply(player, ModEffects.FIRING_FRENZY, stats.durationSeconds());
		ItemLocks.set(player, LOCK, true);
		active.add(player.getUUID());
	}

	private void tick(MinecraftServer server) {
		if (active.isEmpty()) {
			return;
		}
		for (UUID id : List.copyOf(active)) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player == null) {
				active.remove(id);
				continue;
			}
			if (!player.hasEffect(ModEffects.FIRING_FRENZY)) { // 시간이 다 됨 (사망은 DeathCleanup)
				active.remove(id);
				boolean hasGun = gun.hasGun(player); // 캐릭터를 바꿨으면 장전 없이 끝
				finish(player, hasGun);
				if (hasGun) {
					gun.beginReload(player);
				}
			}
		}
	}

	/**
	 * 궁극기를 끝낸다: 효과(날개), 잠금을 풀고 탄창 크기를 되돌린다. 장전은 부르는 쪽에서 바로 이어서 시작한다.
	 * reloadFollows면 장전 잠금을 먼저 걸고 이 잠금을 풀어, 아이템 잠금이 한순간도 끊기지 않게 한다.
	 */
	private void finish(ServerPlayer player, boolean reloadFollows) {
		player.removeEffect(ModEffects.FIRING_FRENZY);
		gun.restoreCapacity(player);
		if (reloadFollows) {
			ItemLocks.set(player, GunSkill.RELOAD_LOCK, true);
		}
		ItemLocks.set(player, LOCK, false);
	}

	/** 궁극기 중이면 장전 없이 바로 끝낸다 (캐릭터 변경, 해제). 아니면 아무 일도 없다. */
	public void cancel(ServerPlayer player) {
		if (active.remove(player.getUUID())) {
			finish(player, false);
		}
	}

	/** 발포 중독증 중이면 baseRate + 주변 적 플레이어 수 × perEnemy. */
	private double fireRateMultiplier(ServerPlayer player) {
		if (!active.contains(player.getUUID()) || !player.hasEffect(ModEffects.FIRING_FRENZY)) {
			return 1.0;
		}
		double r2 = stats.radius() * stats.radius();
		int enemies = 0;
		for (ServerPlayer other : player.level().players()) {
			if (other != player && other.isAlive() && !other.isSpectator() && !Relations.isAlly(player, other)
					&& !HiddenBodies.untargetable(other)
					&& other.distanceToSqr(player) <= r2) {
				enemies++;
			}
		}
		return stats.baseRate() + enemies * stats.perEnemy();
	}
}
