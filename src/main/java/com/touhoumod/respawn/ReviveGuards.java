package com.touhoumod.respawn;

import com.touhoumod.effect.ModEffects;
import com.touhoumod.level.CombatCredit;
import com.touhoumod.match.MatchEvents;
import com.touhoumod.network.ReviveGuardHoldersPayload;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.team.Teams;
import com.touhoumod.util.Ticks;
import com.touhoumod.zone.ZoneCapture;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 부활 보호({@link ModEffects#REVIVE_GUARD}) 발동. 대요정 "대요정의 축복"가 걸지만, 이 효과만 걸면 어떤 스킬에서도 똑같이 동작한다.
 *
 * <ul>
 *   <li>부활 보호가 있는 (팀이 있는) 플레이어가 죽으면, 부활 포인트로 가지 않고 그 자리에서
 *       {@link #WAIT_SECONDS}초 뒤 최대 체력으로 부활한다. 부활 보호는 사라진다 (1회용).</li>
 *   <li>기다리는 동안({@link ModEffects#REVIVING}): 데미지를 받지 않고 이동, 점프, 평타, 스킬, 궁극기 불가.
 *       부활한 뒤에는 무적이 없다.</li>
 *   <li>죽은 것으로 치지 않는다: 킬, 킬 경험치, 킬 기여도, 어시스트, 데스 모두 없음. 사망 메시지도 띄우지 않는다.</li>
 *   <li>죽을 때 걸려 있던 CC와 강제 이동, 진행 중인 스킬은 공통 사망 처리({@link DeathCleanup})로 정리한다.</li>
 *   <li>부활 보호는 게임이 시작되거나 끝날 때, 캐릭터를 바꿀 때({@code ModEffects.clearAll}) 사라진다.</li>
 *   <li>부활 보호가 있는 플레이어 주변에는 작은 부활 아이콘이 천천히 돈다 (클라이언트가 그림, 상대 팀도 보임).
 *       서버는 누가 부활 보호를 가졌는지만 모두에게 보낸다 ({@link ReviveGuardHoldersPayload}).</li>
 * </ul>
 */
public final class ReviveGuards {
	// ===================== 수치, 이펙트 (여기서 바꾼다) =====================

	/** 죽은 뒤 다시 일어나기까지 기다리는 시간 (초). */
	public static final double WAIT_SECONDS = 0.5;

	/** 부활 순간: 큰 연두색 빛 (빛 가루 + 반짝이 + 위로 솟는 빛) 개수. */
	private static final DustParticleOptions REVIVE_DUST = new DustParticleOptions(0xB6FF6A, 1.6f);
	private static final int REVIVE_DUST_COUNT = 60;
	private static final int REVIVE_SPARKLE_COUNT = 25;

	/** 부활 순간 효과음. */
	private static final SoundLayers REVIVE_SOUND = SoundLayers.of(
			SoundFx.of(SoundEvents.BEACON_POWER_SELECT, 1.0f, 1.5f),      // 맑게 차오르는 빛
			SoundFx.of(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f, 1.2f),  // 울림
			SoundFx.of(SoundEvents.PLAYER_LEVELUP, 0.5f, 1.6f));          // 짧고 밝은 마무리

	// ===================== 상태 =====================

	/** 다시 일어나기를 기다리는 플레이어 → 남은 틱. */
	private static final Map<UUID, Integer> PENDING = new HashMap<>();
	/** 마지막으로 보낸 부활 보호 플레이어 목록, 아직 목록을 못 받은 새로 들어온 플레이어. */
	private static List<Integer> lastHolders = List.of();
	private static final Set<UUID> NEEDS_HOLDERS = new HashSet<>();

	private ReviveGuards() {
	}

	static void register() {
		ServerTickEvents.END_SERVER_TICK.register(ReviveGuards::tick);
		// 기다리는 동안은 데미지를 받지 않는다 (/kill 등 무적을 뚫는 데미지는 그대로)
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
				!entity.hasEffect(ModEffects.REVIVING) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY));
		MatchEvents.STARTED.register(ReviveGuards::clearAll);
		MatchEvents.ENDED.register((server, winner, forced) -> clearAll(server));
		// 기다리는 중에 나가면 바로 일으켜 둔다 (다시 들어왔을 때 묶여 있지 않게)
		ServerPlayerEvents.LEAVE.register(player -> {
			if (PENDING.remove(player.getUUID()) != null) {
				player.removeEffect(ModEffects.REVIVING);
				player.setHealth(player.getMaxHealth());
			}
		});
		ServerPlayerEvents.JOIN.register(player -> {
			player.removeEffect(ModEffects.REVIVING);
			NEEDS_HOLDERS.add(player.getUUID());
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			PENDING.clear();
			NEEDS_HOLDERS.clear();
			lastHolders = List.of();
		});
	}

	/**
	 * 부활 보호가 있으면 발동한다 (즉시 부활 직전, {@link Respawns}가 부른다). 발동했으면 true:
	 * 이 죽음은 죽은 것으로 치지 않고, 부활 포인트로도 보내지 않는다.
	 */
	static boolean tryRevive(ServerPlayer player, DamageSource source) {
		if (!player.hasEffect(ModEffects.REVIVE_GUARD)) {
			return false;
		}
		// 적에게 맞아 쓰러졌으면 점령 시도는 "맞아서 끊김" (점령 끊기 기여도는 그대로)
		if (source.getEntity() instanceof ServerPlayer attacker && Teams.enemies(player, attacker)) {
			ZoneCapture.interruptByAttack(player, attacker);
		}
		CombatCredit.forget(player); // 킬, 어시스트, 데스 없음. 그전까지 맞은 기록도 지운다
		DeathCleanup.run(player); // CC, 강제 이동, 스킬 진행, 모든 효과(부활 보호 포함) 정리
		player.clearFire();
		player.stopRiding();
		player.setHealth(1.0f); // 죽지 않은 상태로 잠깐 버틴다 (데미지는 받지 않음)
		player.setDeltaMovement(Vec3.ZERO);
		player.needsSync = true;
		ModEffects.applyUntilRemoved(player, ModEffects.REVIVING);
		PENDING.put(player.getUUID(), Ticks.fromSecondsAtLeastOne(WAIT_SECONDS));
		return true;
	}

	/** 기다리는 중이면 취소한다 (그 사이 다른 이유로 실제 부활하게 된 경우). */
	static void cancel(ServerPlayer player) {
		if (PENDING.remove(player.getUUID()) != null) {
			player.removeEffect(ModEffects.REVIVING);
		}
	}

	private static void tick(MinecraftServer server) {
		Iterator<Map.Entry<UUID, Integer>> it = PENDING.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Integer> entry = it.next();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null) {
				it.remove();
				continue;
			}
			int left = entry.getValue() - 1;
			if (left > 0) {
				entry.setValue(left);
				continue;
			}
			it.remove();
			standUp(player);
		}

		syncHolders(server);
	}

	/**
	 * 부활 보호가 있는 플레이어 목록이 바뀌었으면 모든 플레이어에게 보낸다 (몸 주변을 도는 부활 아이콘용, 상대 팀도 보임).
	 * 새로 들어온 플레이어에게는 바로 보낸다.
	 */
	private static void syncHolders(MinecraftServer server) {
		List<Integer> holders = new ArrayList<>();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (player.hasEffect(ModEffects.REVIVE_GUARD) && !player.isSpectator()) {
				holders.add(player.getId());
			}
		}
		if (holders.equals(lastHolders) && NEEDS_HOLDERS.isEmpty()) {
			return;
		}
		ReviveGuardHoldersPayload payload = new ReviveGuardHoldersPayload(List.copyOf(holders));
		boolean changed = !holders.equals(lastHolders);
		lastHolders = holders;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if ((changed || NEEDS_HOLDERS.contains(player.getUUID()))
					&& ServerPlayNetworking.canSend(player, ReviveGuardHoldersPayload.TYPE)) {
				ServerPlayNetworking.send(player, payload);
			}
		}
		NEEDS_HOLDERS.clear();
	}

	/** 최대 체력으로 다시 일어난다 (무적 없음). */
	private static void standUp(ServerPlayer player) {
		player.removeEffect(ModEffects.REVIVING);
		player.setHealth(player.getMaxHealth());
		ServerLevel level = player.level();
		double x = player.getX();
		double y = player.getY() + player.getBbHeight() * 0.5;
		double z = player.getZ();
		level.sendParticles(REVIVE_DUST, true, true, x, y, z, REVIVE_DUST_COUNT, 0.6, 0.9, 0.6, 0.0);
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, true, true, x, y, z, REVIVE_SPARKLE_COUNT, 0.7, 0.9, 0.7, 0.0);
		level.sendParticles(ParticleTypes.END_ROD, true, true, x, player.getY() + 0.2, z, REVIVE_SPARKLE_COUNT,
				0.3, 0.1, 0.3, 0.12);
		REVIVE_SOUND.play(level, player.position());
	}

	/** 모든 플레이어의 부활 보호를 지운다 (게임 시작, 끝). */
	private static void clearAll(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			player.removeEffect(ModEffects.REVIVE_GUARD);
		}
	}
}
