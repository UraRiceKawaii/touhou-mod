package com.touhoumod.character;

import com.touhoumod.match.MatchModes;
import com.touhoumod.skill.SkillCasts;
import com.touhoumod.TouhouMod;
import com.touhoumod.character.roster.Exia;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.effect.ItemLocks;
import com.touhoumod.skill.gun.GunSkill;
import com.touhoumod.item.SkillItem;
import com.touhoumod.level.PlayerLevels;
import com.touhoumod.skill.DashManager;
import com.touhoumod.skill.hoshino.HoshinoModes;
import com.touhoumod.skill.lemuen.DriveSkill;
import com.touhoumod.skill.lemuen.MemorialSkill;
import com.touhoumod.skill.tenshi.TenshiWeather;
import com.touhoumod.ultimate.UltimateGauge;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** 캐릭터 선택, 해제, 스탯 적용을 담당한다. 모든 메서드는 서버에서만 호출한다. */
public final class CharacterManager {
	private static final Identifier MODIFIER_ID = TouhouMod.id("character");
	private static final double VANILLA_MAX_HEALTH = 20.0;
	/** 마크 플레이어 기본 공격 속도 (맨손). 캐릭터 공격 속도와의 차이를 수정치로 더한다. */
	public static final double VANILLA_ATTACK_SPEED = 4.0;

	private CharacterManager() {
	}

	/** 캐릭터 선택 아이템 우클릭 시 호출. 변경이 잠겨 있으면 false. */
	public static boolean select(ServerPlayer player, CharacterDefinition character) {
		if (!CharacterRules.isChangeAllowed()) {
			player.sendOverlayMessage(Component.translatable("message.touhoumod.change_locked"));
			return false;
		}
		if (character.teamOnly() && MatchModes.isFfa()) {
			player.sendOverlayMessage(Component.translatable("message.touhoumod.team_only_character"));
			return false;
		}

		stopEverything(player);
		clearInventory(player);
		giveSkillItems(player, character);
		PlayerCharacterData.set(player, character);
		applyStats(player, character);
		player.setHealth(player.getMaxHealth());
		UltimateGauge.reset(player); // 캐릭터를 바꾸면 궁극기 게이지는 0
		PlayerLevels.reset(player); // 레벨과 경험치도 1레벨 0으로
		syncInventory(player);

		player.sendOverlayMessage(Component.translatable("message.touhoumod.selected",
				Component.translatable(character.selectItem().getDescriptionId())));
		return true;
	}

	/** 캐릭터를 완전히 해제한다 (스킬 아이템, 스탯, 저장된 선택 제거). 대전 종료 등에 사용. */
	public static void clear(ServerPlayer player) {
		stopEverything(player);
		removeSkillItems(player);
		removeStats(player);
		PlayerCharacterData.set(player, null);
		UltimateGauge.reset(player);
		PlayerLevels.reset(player);
		syncInventory(player);
	}

	/**
	 * 레이싱 참가자를 잠시 character로 바꾼다 ({@code race.Race}). 캐릭터 변경 금지와 상관없고, 스킬 아이템은 주지 않는다
	 * (경기 중에는 스킬과 평타를 쓸 수 없다). 부르기 전에 원래 모습을 저장해 둘 것 ({@code race.RaceSnapshot}).
	 */
	public static void enterRace(ServerPlayer player, CharacterDefinition character) {
		stopEverything(player);
		clearInventory(player);
		PlayerCharacterData.set(player, character);
		UltimateGauge.reset(player);
		PlayerLevels.reset(player);
		applyStats(player, character);
		player.setHealth(player.getMaxHealth());
		syncInventory(player);
	}

	/** 레이싱이 끝난 플레이어를 original로 되돌린다 (없었으면 null). 아이템과 체력은 {@code race.RaceSnapshot}이 되돌린다. */
	public static void leaveRace(ServerPlayer player, CharacterDefinition original) {
		stopEverything(player);
		clearInventory(player);
		PlayerCharacterData.set(player, original);
		if (original == null) {
			removeStats(player);
		} else {
			applyStats(player, original);
		}
	}

	/** 진행 중인 스킬, 주행, 상태 효과, 잠금을 모두 끝낸다. */
	private static void stopEverything(ServerPlayer player) {
		DashManager.stop(player);
		HoshinoModes.forget(player);
		TenshiWeather.forget(player);
		DriveSkill.stop(player);
		MemorialSkill.cancel(player);
		Exia.FIRING_FRENZY.cancel(player);
		SkillCasts.reset(player); // 충전 취소 + 내부 쿨타임 초기화
		GunSkill.resetAll(player); // 총 장전 취소, 탄창 가득
		ItemLocks.clear(player);
		ModEffects.clearAll(player);
	}

	/** 접속, 리스폰 시 저장된 캐릭터의 스탯을 다시 적용하고 빠진 스킬 아이템을 채운다. */
	public static void restore(ServerPlayer player) {
		CharacterDefinition character = PlayerCharacterData.get(player);
		if (character == null) {
			removeStats(player);
			return;
		}
		applyStats(player, character);
		ensureSkillItems(player, character);
		syncInventory(player);
	}

	// ---------- 스탯 ----------

	public static void applyStats(ServerPlayer player, CharacterDefinition character) {
		setModifier(player, Attributes.MAX_HEALTH,
				character.maxHealth() - VANILLA_MAX_HEALTH, AttributeModifier.Operation.ADD_VALUE);
		setModifier(player, Attributes.MOVEMENT_SPEED,
				character.speedMultiplier() - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		// 공격 속도는 플레이어 자체에 붙인다 (스킬 아이템에는 공격 속도 수정치가 없어 바꿔 들어도 그대로). 레벨은 건드리지 않음.
		setModifier(player, Attributes.ATTACK_SPEED,
				character.attackSpeed() - VANILLA_ATTACK_SPEED, AttributeModifier.Operation.ADD_VALUE);

		if (player.getHealth() > player.getMaxHealth()) {
			player.setHealth(player.getMaxHealth());
		}
	}

	public static void removeStats(ServerPlayer player) {
		removeModifier(player, Attributes.MAX_HEALTH);
		removeModifier(player, Attributes.MOVEMENT_SPEED);
		removeModifier(player, Attributes.ATTACK_SPEED);
		if (player.getHealth() > player.getMaxHealth()) {
			player.setHealth(player.getMaxHealth());
		}
	}

	/**
	 * 캐릭터 이동속도 배율 (예: 마리사 0.9). 캐릭터가 없으면 1.
	 * 이동속도 속성에 붙인 캐릭터 수정치에서 읽으므로 클라이언트, 서버 어디서든 같은 값이 나온다
	 * (플레이어 이동은 클라이언트에서 계산되므로 클라이언트에서도 알아야 한다).
	 */
	public static double speedMultiplier(Player player) {
		AttributeInstance instance = player.getAttribute(Attributes.MOVEMENT_SPEED);
		if (instance == null) {
			return 1.0;
		}
		AttributeModifier modifier = instance.getModifier(MODIFIER_ID);
		if (modifier == null || modifier.operation() != AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) {
			return 1.0;
		}
		return 1.0 + modifier.amount();
	}

	/** 캐릭터 이동속도 배율을 바꾼다 (모드에 따라 달라지는 캐릭터). 이미 같으면 아무 일도 없다. */
	public static void setSpeedMultiplier(ServerPlayer player, double multiplier) {
		if (Math.abs(speedMultiplier(player) - multiplier) > 1.0E-6) {
			setModifier(player, Attributes.MOVEMENT_SPEED, multiplier - 1.0,
					AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		}
	}

	private static void setModifier(ServerPlayer player, Holder<Attribute> attribute, double amount,
			AttributeModifier.Operation operation) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance == null) {
			return;
		}
		instance.removeModifier(MODIFIER_ID);
		if (amount != 0.0) {
			// 접속, 리스폰 때마다 다시 적용하므로 저장되지 않는 임시 수정치로 충분하다.
			instance.addTransientModifier(new AttributeModifier(MODIFIER_ID, amount, operation));
		}
	}

	private static void removeModifier(ServerPlayer player, Holder<Attribute> attribute) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance != null) {
			instance.removeModifier(MODIFIER_ID);
		}
	}

	// ---------- 인벤토리 ----------

	/** 인벤토리 전체와 커서에 들고 있는 스킬 아이템을 모두 지운다. */
	private static void removeSkillItems(ServerPlayer player) {
		Inventory inventory = player.getInventory();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			if (SkillItem.isSkillItem(inventory.getItem(slot))) {
				inventory.setItem(slot, ItemStack.EMPTY);
			}
		}
		if (SkillItem.isSkillItem(player.containerMenu.getCarried())) {
			player.containerMenu.setCarried(ItemStack.EMPTY);
		}
	}

	/**
	 * 인벤토리를 완전히 비운다: 핫바, 인벤토리 전체, 보조손, 방어구 칸, 커서에 들고 있는 아이템까지.
	 * (캐릭터 선택 아이템도 함께 지워진다.)
	 */
	private static void clearInventory(ServerPlayer player) {
		player.getInventory().clearContent();
		player.containerMenu.setCarried(ItemStack.EMPTY);
	}

	/** 스킬 아이템을 핫바 1번 칸부터 지급한다. */
	private static void giveSkillItems(ServerPlayer player, CharacterDefinition character) {
		Inventory inventory = player.getInventory();
		List<SkillItem> items = character.skillItems();
		for (int i = 0; i < items.size(); i++) {
			inventory.setItem(i, new ItemStack(items.get(i)));
		}
	}

	/** 캐릭터의 스킬 아이템 중 인벤토리에 없는 것만 채워 넣는다. */
	private static void ensureSkillItems(ServerPlayer player, CharacterDefinition character) {
		Inventory inventory = player.getInventory();
		List<SkillItem> items = character.skillItems();
		for (int i = 0; i < items.size(); i++) {
			SkillItem item = items.get(i);
			if (hasItem(inventory, item)) {
				continue;
			}
			ItemStack stack = new ItemStack(item);
			if (inventory.getItem(i).isEmpty()) {
				inventory.setItem(i, stack);
			} else {
				inventory.add(stack);
			}
		}
	}

	private static boolean hasItem(Inventory inventory, SkillItem item) {
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			if (inventory.getItem(slot).is(item)) {
				return true;
			}
		}
		return false;
	}

	private static void syncInventory(ServerPlayer player) {
		player.getInventory().setChanged();
		player.containerMenu.broadcastChanges();
	}
}
