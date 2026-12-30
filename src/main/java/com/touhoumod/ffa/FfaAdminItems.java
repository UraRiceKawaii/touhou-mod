package com.touhoumod.ffa;

import com.touhoumod.TouhouMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Set;

/**
 * 개인전 관리자 아이템 (범위 지정, 거점/부활 지점 설치, 거점/부활 지점 확인) 자동 지급과 회수.
 *
 * <ul>
 *   <li>단계마다 그 단계를 한 관리자에게만 준다: 범위가 정해지면 설치 아이템 두 개, 생성이 끝나면 확인 아이템 두 개.</li>
 *   <li>이미 가지고 있으면 새로 주지 않고, 가진 것을 그 칸으로 옮겨 손에 들게 한다.</li>
 *   <li>그 칸에 다른 아이템이 있으면 인벤토리 빈칸으로 옮긴다. 빈칸이 없으면 주지 않고 채팅으로 알린다.</li>
 *   <li>승인(카운트다운 시작)이나 취소하면 모든 접속자의 인벤토리에서 회수한다.</li>
 * </ul>
 */
public final class FfaAdminItems {
	public static final String SETUP = "ffa_setup";
	public static final String ZONE_PLACE = "ffa_zone_place";
	public static final String SPAWN_PLACE = "ffa_spawn_place";
	public static final String ZONE_CHECK = "ffa_zone_check";
	public static final String SPAWN_CHECK = "ffa_spawn_check";
	private static final Set<String> ALL = Set.of(SETUP, ZONE_PLACE, SPAWN_PLACE, ZONE_CHECK, SPAWN_CHECK);

	private FfaAdminItems() {
	}

	public static Item item(String id) {
		return BuiltInRegistries.ITEM.getValue(TouhouMod.id(id));
	}

	/** 범위 지정 아이템을 손에 든다 ({@code /touhou ffa setup}). */
	public static boolean giveSetupItem(ServerPlayer player) {
		return give(player, List.of(SETUP), player.getInventory().getSelectedSlot());
	}

	/** 범위가 정해졌을 때: 설치 아이템 두 개를 지금 칸 다음 칸부터 (거점 설치를 손에 듦). */
	public static boolean givePlaceItems(ServerPlayer player) {
		int next = (player.getInventory().getSelectedSlot() + 1) % Inventory.getSelectionSize();
		return give(player, List.of(ZONE_PLACE, SPAWN_PLACE), next);
	}

	/** 생성이 끝났을 때: 거점 확인을 손에, 부활 지점 확인을 그다음 칸에. */
	public static boolean giveCheckItems(ServerPlayer player) {
		return give(player, List.of(ZONE_CHECK, SPAWN_CHECK), player.getInventory().getSelectedSlot());
	}

	/**
	 * ids의 아이템을 start 칸부터 차례로 핫바에 놓고 start 칸을 손에 든다.
	 *
	 * @return 모두 놓았으면 true (빈칸이 없어 못 준 것이 있으면 false, 채팅으로 알림)
	 */
	private static boolean give(ServerPlayer player, List<String> ids, int start) {
		Inventory inv = player.getInventory();
		int hotbar = Inventory.getSelectionSize();
		int slot = start;
		boolean ok = true;
		for (String id : ids) {
			Item item = item(id);
			int target = slot;
			slot = (slot + 1) % hotbar;
			int owned = find(inv, item);
			if (owned == target) {
				continue;
			}
			if (owned >= 0) {
				ItemStack moving = inv.getItem(owned);
				inv.setItem(owned, inv.getItem(target));
				inv.setItem(target, moving);
				continue;
			}
			ItemStack existing = inv.getItem(target);
			if (!existing.isEmpty()) {
				int free = freeStorageSlot(inv);
				if (free < 0) {
					player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.item.no_room",
							new ItemStack(item).getHoverName()).withStyle(ChatFormatting.RED));
					ok = false;
					continue;
				}
				inv.setItem(free, existing);
			}
			inv.setItem(target, new ItemStack(item));
		}
		inv.setSelectedSlot(start);
		player.connection.send(new ClientboundSetHeldSlotPacket(start));
		return ok;
	}

	/** 핫바 밖 인벤토리의 빈칸 (없으면 -1). */
	private static int freeStorageSlot(Inventory inv) {
		for (int i = Inventory.getSelectionSize(); i < Inventory.INVENTORY_SIZE; i++) {
			if (inv.getItem(i).isEmpty()) {
				return i;
			}
		}
		return -1;
	}

	private static int find(Inventory inv, Item item) {
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			if (inv.getItem(i).is(item)) {
				return i;
			}
		}
		return -1;
	}

	/** 모든 접속자의 인벤토리에서 관리자 아이템을 회수한다. */
	public static void collect(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			Inventory inv = player.getInventory();
			for (int i = 0; i < inv.getContainerSize(); i++) {
				if (isAdminItem(inv.getItem(i))) {
					inv.setItem(i, ItemStack.EMPTY);
				}
			}
			if (isAdminItem(player.containerMenu.getCarried())) {
				player.containerMenu.setCarried(ItemStack.EMPTY);
			}
		}
	}

	public static boolean isAdminItem(ItemStack stack) {
		return !stack.isEmpty() && ALL.stream().anyMatch(id -> stack.is(item(id)));
	}
}
