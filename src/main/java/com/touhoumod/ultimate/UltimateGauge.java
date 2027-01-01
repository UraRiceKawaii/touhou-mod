package com.touhoumod.ultimate;

import com.touhoumod.ffa.FfaConfig;
import com.touhoumod.ffa.FfaScores;
import com.touhoumod.ffa.FfaZones;
import com.touhoumod.team.Relations;
import com.touhoumod.TouhouMod;
import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.PlayerCharacterData;
import com.touhoumod.item.SkillItem;
import com.touhoumod.settings.TouhouSettings;
import com.touhoumod.util.Ticks;
import com.touhoumod.zone.Zones;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * 궁극기 게이지. 플레이어에게 저장되고(월드 저장, 재접속, 사망 후에도 유지), 캐릭터를 바꾸면 0이 된다.
 *
 * <ul>
 *   <li>충전 (팀전): 우리 팀이 소유한 점령지 바닥 원 안에 서 있으면 1초에 {@link UltimateConfig#CHARGE_PER_SECOND}씩.
 *       개인전: 항상 조금씩 + 거점 안에서 더 + 적에게 준 데미지만큼 ({@code ffa.FfaConfig}).
 *       바닥이 얼마나 칠해졌는지는 상관없고 소유 팀만 같으면 된다.</li>
 *   <li>최대치는 캐릭터마다 ({@link CharacterDefinition#ultimateGauge()}). 가득 차면 효과음.</li>
 *   <li>궁극기를 쓰면 0 ({@link #consume}). 쿨타임 0 모드에서는 게이지 없이 쓸 수 있고 줄지도 않는다.</li>
 * </ul>
 *
 * 게이지 상태는 매 틱 궁극기 아이템의 {@link ModComponents#ULT_CHARGE}에 써 넣어 클라이언트로 보낸다.
 */
public final class UltimateGauge {
	private static final AttachmentType<Double> GAUGE = AttachmentRegistry.create(
			TouhouMod.id("ultimate_gauge"),
			builder -> builder.persistent(Codec.DOUBLE).copyOnDeath());

	private UltimateGauge() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(UltimateGauge::tick);
	}

	public static double get(ServerPlayer player) {
		Double value = player.getAttached(GAUGE);
		return value == null ? 0.0 : value;
	}

	public static int max(ServerPlayer player) {
		CharacterDefinition character = PlayerCharacterData.get(player);
		return character == null || !character.hasUltimate() ? 0 : character.ultimateGauge();
	}

	/** 게이지를 0으로 (캐릭터 변경 등). */
	public static void reset(ServerPlayer player) {
		player.removeAttached(GAUGE);
		refreshItems(player, false);
	}

	/** 게이지를 value로 되돌린다 (레이싱이 끝난 뒤, {@code race.RaceSnapshot}). */
	public static void set(ServerPlayer player, double value) {
		if (value > 0.0) {
			player.setAttached(GAUGE, value);
		} else {
			player.removeAttached(GAUGE);
		}
		refreshItems(player, false);
	}

	/** 궁극기를 썼을 때. 쿨타임 0 모드면 줄지 않는다. */
	public static void consume(ServerPlayer player) {
		if (TouhouSettings.noCooldown()) {
			return;
		}
		player.removeAttached(GAUGE);
		refreshItems(player, false);
	}

	/** 지금 상태 (아이템, 액션바 표시용). */
	public static UltCharge state(ServerPlayer player, boolean charging) {
		int max = max(player);
		int value = (int) Math.min(max, Math.floor(get(player) + 1.0e-6));
		return new UltCharge(value, max, charging, TouhouSettings.noCooldown());
	}

	private static void tick(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			int max = max(player);
			if (max <= 0) {
				continue;
			}
			double before = get(player);
			boolean zone = isCharging(player);
			double perTick = perSecond(player, zone) / Ticks.PER_SECOND;
			boolean charging = before < max && zone;
			if (before < max && perTick > 0.0) {
				double after = Math.min(max, before + perTick);
				player.setAttached(GAUGE, after);
				if (after >= max) {
					onFull(player);
					charging = false;
				}
			}
			refreshItems(player, charging);
		}
	}

	/**
	 * 1초에 차는 양. 팀전: 우리 팀 점령지 안이면 {@link UltimateConfig#CHARGE_PER_SECOND}.
	 * 개인전 게임 중 참가자: 항상 {@link FfaConfig#ULT_PER_SECOND}, 거점 안이면 {@link FfaConfig#ULT_ZONE_PER_SECOND} 더.
	 */
	private static double perSecond(ServerPlayer player, boolean inZone) {
		if (FfaScores.active() && Relations.isPlaying(player)) {
			return player.isAlive() ? FfaConfig.ULT_PER_SECOND + (inZone ? FfaConfig.ULT_ZONE_PER_SECOND : 0.0) : 0.0;
		}
		return inZone ? UltimateConfig.CHARGE_PER_SECOND : 0.0;
	}

	/** 게이지를 더한다 (개인전: 적에게 준 데미지). 가득 차면 효과음. */
	public static void add(ServerPlayer player, double amount) {
		int max = max(player);
		double before = get(player);
		if (max <= 0 || amount <= 0.0 || before >= max) {
			return;
		}
		double after = Math.min(max, before + amount);
		player.setAttached(GAUGE, after);
		if (after >= max) {
			onFull(player);
		}
	}

	/** 게이지가 거점에서 차는 중인지: 우리 팀 점령지 안 (팀전) 또는 개인전 거점 안. */
	private static boolean isCharging(ServerPlayer player) {
		return Zones.standingInOwnedZone(player) || FfaZones.isInZone(player);
	}

	private static void onFull(ServerPlayer player) {
		UltimateConfig.READY_SOUND.playTo(player);
		UltimateConfig.READY_SOUND_2.playTo(player);
		player.sendOverlayMessage(Component.translatable("message.touhoumod.ultimate_ready"));
	}

	/** 인벤토리의 궁극기 아이템에 게이지 상태를 써 넣는다 (바뀐 경우에만). */
	private static void refreshItems(ServerPlayer player, boolean charging) {
		UltCharge state = state(player, charging);
		Inventory inventory = player.getInventory();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.getItem() instanceof SkillItem item && item.isUltimate()
					&& !state.equals(stack.get(ModComponents.ULT_CHARGE))) {
				stack.set(ModComponents.ULT_CHARGE, state);
			}
		}
	}
}
