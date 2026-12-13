package com.touhoumod.ultimate;

import com.touhoumod.TouhouMod;
import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.PlayerCharacterData;
import com.touhoumod.item.SkillItem;
import com.touhoumod.settings.TouhouSettings;
import com.touhoumod.team.Teams;
import com.touhoumod.team.ZoneTeam;
import com.touhoumod.util.Ticks;
import com.touhoumod.zone.CaptureZone;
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
import net.minecraft.world.phys.Vec3;

/**
 * 궁극기 게이지. 플레이어에게 저장되고(월드 저장, 재접속, 사망 후에도 유지), 캐릭터를 바꾸면 0이 된다.
 *
 * <ul>
 *   <li>충전: 우리 팀이 소유한 점령지 바닥 원 안에 서 있으면 1초에 {@link UltimateConfig#CHARGE_PER_SECOND}씩.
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
		double perTick = UltimateConfig.CHARGE_PER_SECOND / Ticks.PER_SECOND;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			int max = max(player);
			if (max <= 0) {
				continue;
			}
			double before = get(player);
			boolean charging = before < max && isCharging(player);
			if (charging) {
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

	/** 우리 팀이 소유한 점령지의 바닥 원 안에 서 있는지. */
	private static boolean isCharging(ServerPlayer player) {
		ZoneTeam team = Teams.get(player);
		if (team == null || !player.isAlive() || player.isSpectator()) {
			return false;
		}
		Vec3 feet = player.position();
		for (CaptureZone zone : Zones.in(player.level())) {
			if (zone.owner() == team && zone.contains(feet)) {
				return true;
			}
		}
		return false;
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
