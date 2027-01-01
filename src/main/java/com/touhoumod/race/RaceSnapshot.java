package com.touhoumod.race;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.touhoumod.TouhouMod;
import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.CharacterManager;
import com.touhoumod.character.Characters;
import com.touhoumod.character.PlayerCharacterData;
import com.touhoumod.level.PlayerLevels;
import com.touhoumod.ultimate.UltimateGauge;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 경기에 들어가기 전의 모습: 캐릭터, 아이템, 위치, 체력, 게임 모드, 레벨, 궁극기 게이지.
 * 플레이어에게 저장되므로 경기 중에 접속이 끊기거나 서버가 꺼져도, 다시 들어올 때 {@link #restore}로 되돌린다.
 */
record RaceSnapshot(Optional<Identifier> character, List<ItemStackWithSlot> items, int selectedSlot, float health,
		ResourceKey<Level> dimension, Vec3 pos, float yaw, float pitch, GameType mode, double gauge, int xp) {
	private static final Codec<RaceSnapshot> CODEC = RecordCodecBuilder.create(i -> i.group(
			Identifier.CODEC.optionalFieldOf("character").forGetter(RaceSnapshot::character),
			ItemStackWithSlot.CODEC.listOf().fieldOf("items").forGetter(RaceSnapshot::items),
			Codec.INT.fieldOf("selected_slot").forGetter(RaceSnapshot::selectedSlot),
			Codec.FLOAT.fieldOf("health").forGetter(RaceSnapshot::health),
			Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(RaceSnapshot::dimension),
			Vec3.CODEC.fieldOf("pos").forGetter(RaceSnapshot::pos),
			Codec.FLOAT.fieldOf("yaw").forGetter(RaceSnapshot::yaw),
			Codec.FLOAT.fieldOf("pitch").forGetter(RaceSnapshot::pitch),
			GameType.CODEC.fieldOf("mode").forGetter(RaceSnapshot::mode),
			Codec.DOUBLE.fieldOf("gauge").forGetter(RaceSnapshot::gauge),
			Codec.INT.fieldOf("xp").forGetter(RaceSnapshot::xp)
	).apply(i, RaceSnapshot::new));

	private static final AttachmentType<RaceSnapshot> SAVED = AttachmentRegistry.create(
			TouhouMod.id("race_snapshot"), builder -> builder.persistent(CODEC).copyOnDeath());

	static void init() {
		// 클래스 로딩으로 attachment 타입을 등록한다.
	}

	static boolean has(ServerPlayer player) {
		return player.hasAttached(SAVED);
	}

	/** 지금 모습을 저장한다. 이미 저장된 것이 있으면 그대로 둔다 (경기 중 모습을 덮어쓰지 않게). */
	static void save(ServerPlayer player) {
		if (has(player)) {
			return;
		}
		player.closeContainer(); // 커서와 제작 칸에 있던 아이템을 인벤토리로
		Inventory inventory = player.getInventory();
		List<ItemStackWithSlot> items = new ArrayList<>();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			if (!inventory.getItem(slot).isEmpty()) {
				items.add(new ItemStackWithSlot(slot, inventory.getItem(slot).copy()));
			}
		}
		CharacterDefinition character = PlayerCharacterData.get(player);
		player.setAttached(SAVED, new RaceSnapshot(Optional.ofNullable(character).map(CharacterDefinition::id),
				List.copyOf(items), inventory.getSelectedSlot(), player.getHealth(), player.level().dimension(),
				player.position(), player.getYRot(), player.getXRot(), player.gameMode(), UltimateGauge.get(player),
				PlayerLevels.totalXp(player)));
	}

	/** 저장한 모습으로 되돌리고 저장한 것을 지운다. 없으면 아무 일도 없다. */
	static void restore(ServerPlayer player) {
		RaceSnapshot saved = player.getAttached(SAVED);
		if (saved == null) {
			return;
		}
		player.removeAttached(SAVED);
		CharacterManager.leaveRace(player, saved.character.map(Characters::get).orElse(null));
		Inventory inventory = player.getInventory();
		for (ItemStackWithSlot item : saved.items) {
			if (item.isValidInContainer(inventory.getContainerSize())) {
				inventory.setItem(item.slot(), item.stack().copy());
			}
		}
		inventory.setSelectedSlot(saved.selectedSlot);
		player.connection.send(new ClientboundSetHeldSlotPacket(saved.selectedSlot));
		inventory.setChanged();
		player.containerMenu.broadcastChanges();
		PlayerLevels.restore(player, saved.xp); // 최대 체력이 레벨을 따르므로 체력보다 먼저
		UltimateGauge.set(player, saved.gauge);
		player.setGameMode(saved.mode);
		ServerLevel level = player.level().getServer().getLevel(saved.dimension);
		if (level == null) {
			level = player.level().getServer().overworld();
		}
		player.teleportTo(level, saved.pos.x, saved.pos.y, saved.pos.z, Set.of(), saved.yaw, saved.pitch, true);
		player.setDeltaMovement(Vec3.ZERO);
		player.resetFallDistance();
		player.clearFire();
		player.setHealth(Math.clamp(saved.health, 1.0f, player.getMaxHealth()));
	}
}
