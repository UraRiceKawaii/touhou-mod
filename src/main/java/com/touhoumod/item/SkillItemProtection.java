package com.touhoumod.item;

import com.touhoumod.effect.ItemLocks;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 스킬 아이템이 플레이어 인벤토리 밖(상자, 제작대 칸, 바닥 등)으로 나가는 인벤토리 클릭을 판별한다.
 * 클라이언트와 서버에서 똑같이 판정해서, 클라이언트 화면과 서버 상태가 어긋나지 않게 한다.
 */
public final class SkillItemProtection {
	private SkillItemProtection() {
	}

	public static boolean shouldBlockClick(AbstractContainerMenu menu, int slotId, int button, ContainerInput input, Player player) {
		if (ItemLocks.isLocked(player)) {
			return true; // 아이템 잠금 중 (장전, 발포 중독증 등): 인벤토리 칸을 건드릴 수 없다
		}
		ItemStack carried = menu.getCarried();
		boolean carryingSkill = SkillItem.isSkillItem(carried);
		Slot slot = slotId >= 0 && slotId < menu.slots.size() ? menu.slots.get(slotId) : null;
		boolean slotHasSkill = slot != null && SkillItem.isSkillItem(slot.getItem());
		if (carried.getItem() instanceof FixedOffhandItem
				|| slot != null && slot.getItem().getItem() instanceof FixedOffhandItem
				|| input == ContainerInput.SWAP && button == Inventory.SLOT_OFFHAND && FixedOffhandItem.isHolding(player)) {
			return true; // 왼손 고정 아이템은 빼거나 옮길 수 없다
		}

		return switch (input) {
			// 들고 있는 스킬 아이템을 창 밖에 버리거나, 플레이어 인벤토리가 아닌 칸에 놓기
			case PICKUP -> carryingSkill && (slotId == AbstractContainerMenu.SLOT_CLICKED_OUTSIDE
					|| (slot != null && !isPlayerSlot(slot, player)));
			// Shift+클릭: 플레이어 인벤토리 화면이 아니면 상대 칸(상자 등)으로 넘어가므로 막는다
			case QUICK_MOVE -> slotHasSkill && !(menu instanceof InventoryMenu);
			// 숫자키 / F키 교체: 스킬 아이템을 플레이어 인벤토리가 아닌 칸으로 보내기
			case SWAP -> slot != null && !isPlayerSlot(slot, player)
					&& SkillItem.isSkillItem(swapSource(player, button));
			// Q / Ctrl+Q로 칸에서 바로 버리기
			case THROW -> slotHasSkill;
			// 드래그 분배 (스킬 아이템은 1개라 쓸 일이 없으므로 통째로 막음)
			case QUICK_CRAFT -> carryingSkill;
			// 크리에이티브 휠클릭 복제
			case CLONE -> slotHasSkill;
			case PICKUP_ALL -> false;
		};
	}

	private static boolean isPlayerSlot(Slot slot, Player player) {
		return slot.container == player.getInventory();
	}

	private static ItemStack swapSource(Player player, int button) {
		Inventory inventory = player.getInventory();
		if (button == 40) {
			return inventory.getItem(Inventory.SLOT_OFFHAND);
		}
		return button >= 0 && button < Inventory.getSelectionSize() ? inventory.getItem(button) : ItemStack.EMPTY;
	}
}
