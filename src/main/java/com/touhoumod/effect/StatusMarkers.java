package com.touhoumod.effect;

import com.touhoumod.network.StatusMarkersPayload;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 몸 주변에 표시가 보이는 효과를 누가 가졌는지 모든 클라이언트에 알린다 (상대 팀 포함, 플레이어와 몹 모두).
 * 클라이언트가 표시를 그린다: 부활 보호 → 주변을 도는 부활 아이콘, 기절 → 머리 위를 도는 별, 방어 태세 → 몸 앞의 방패,
 * 투명화 → 상대 화면에서 숨김 / 아지랑이, 몸 숨김 → 모두에게서 숨김, 무의식의 시선 → 머리 위의 큰 눈, 불사 → 붉게 빛나는 몸, 아이템 잠금 → 양손 총의 3인칭 장전 모션.
 *
 * <p>효과가 걸리는 순간 {@code StatusEffectHooksMixin}이 {@link #track}으로 알려 주고, 매 틱 아직 그 효과가 있는지 확인해
 * 목록이 바뀌었으면 보낸다. 새 효과에 표시를 붙이려면 {@link #EFFECTS}에 넣고 클라이언트에서 그리면 된다.
 */
public final class StatusMarkers {
	/** 표시가 있는 효과. */
	private static final List<Holder<MobEffect>> EFFECTS = List.of(ModEffects.REVIVE_GUARD, ModEffects.DAZED,
			ModEffects.DEFENSE_STANCE, ModEffects.INVISIBLE, ModEffects.UNCONSCIOUS_GAZE, ModEffects.FIRING_FRENZY,
			ModEffects.UNDYING, ModEffects.ITEM_LOCK, ModEffects.MEMORIAL_WINGS,
			ModEffects.DRIVING, ModEffects.UNTARGETABLE, ModEffects.HIDDEN_BODY);

	/** 효과 → 그 효과가 걸렸던 엔티티 (매 틱 아직 있는지 확인해 뺀다). */
	private static final Map<Holder<MobEffect>, Set<LivingEntity>> HOLDERS = new LinkedHashMap<>();
	private static StatusMarkersPayload lastSent = new StatusMarkersPayload(List.of());
	/** 아직 목록을 못 받은 새로 들어온 플레이어. */
	private static final Set<UUID> NEEDS = new HashSet<>();

	private StatusMarkers() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(StatusMarkers::tick);
		ServerPlayerEvents.JOIN.register(player -> NEEDS.add(player.getUUID()));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			HOLDERS.clear();
			NEEDS.clear();
			lastSent = new StatusMarkersPayload(List.of());
		});
	}

	/** 효과가 걸렸을 때 (서버). 표시가 있는 효과면 목록에 넣는다. */
	public static void track(LivingEntity entity, Holder<MobEffect> effect) {
		if (entity.level().isClientSide()) {
			return;
		}
		for (Holder<MobEffect> marked : EFFECTS) {
			if (marked.value() == effect.value()) {
				HOLDERS.computeIfAbsent(marked, e -> new HashSet<>()).add(entity);
			}
		}
	}

	private static void tick(MinecraftServer server) {
		List<StatusMarkersPayload.Entry> entries = new ArrayList<>();
		for (Holder<MobEffect> effect : EFFECTS) {
			Set<LivingEntity> set = HOLDERS.get(effect);
			if (set == null) {
				continue;
			}
			set.removeIf(entity -> entity.isRemoved() || !entity.isAlive() || !entity.hasEffect(effect)
					|| entity.isSpectator());
			if (set.isEmpty()) {
				continue;
			}
			List<Integer> ids = new ArrayList<>();
			for (LivingEntity entity : set) {
				ids.add(entity.getId());
			}
			ids.sort(Integer::compare);
			effect.unwrapKey().ifPresent(key -> entries.add(new StatusMarkersPayload.Entry(key.identifier(), ids)));
		}
		StatusMarkersPayload payload = new StatusMarkersPayload(List.copyOf(entries));
		boolean changed = !payload.equals(lastSent);
		if (!changed && NEEDS.isEmpty()) {
			return;
		}
		lastSent = payload;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if ((changed || NEEDS.contains(player.getUUID()))
					&& ServerPlayNetworking.canSend(player, StatusMarkersPayload.TYPE)) {
				ServerPlayNetworking.send(player, payload);
			}
		}
		NEEDS.clear();
	}
}
