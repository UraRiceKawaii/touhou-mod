package com.touhoumod.client;

import com.touhoumod.client.fx.GunEffects;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.item.SkillItem;
import com.touhoumod.network.SidearmFirePayload;
import com.touhoumod.skill.hoshino.HoshinoModes;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

/** 호시노의 좌클릭 처리 ({@code BasicAttackInputMixin}이 부른다). */
public final class SidearmInput {
	private SidearmInput() {
	}

	/** 좌클릭이 보조권총인지 (공격모드에서 스킬 1을 듦). */
	public static boolean active(LocalPlayer player) {
		return HoshinoModes.usesSidearm(player);
	}

	/** 한 발 쏘겠다고 서버에 알린다. 탄과 간격은 서버가 본다. */
	public static void fire(LocalPlayer player) {
		if (!ModEffects.blocksAttack(player) && ClientPlayNetworking.canSend(SidearmFirePayload.TYPE)) {
			ClientPlayNetworking.send(new SidearmFirePayload());
		}
	}

	/** 샷건을 누른 채 장전 중인지: 이때는 방패 타격도 할 수 있다 (바닐라는 아이템을 쓰는 동안의 좌클릭을 버린다). */
	public static boolean canBashWhileHolding(LocalPlayer player) {
		return HoshinoModes.holdsEye(player) && GunEffects.reloading();
	}

	/** 들고 있을 때 좌클릭을 할 수 없는 스킬 아이템인지 (평타 배율 0). */
	public static boolean noBasicAttack(LocalPlayer player) {
		return player.getMainHandItem().getItem() instanceof SkillItem item && !item.stats().canBasicAttack();
	}

	/** 우클릭을 누른 채로 다시 쓰지 않는 스킬인지 (한 번 더 누르면 해제, 확정되는 궁극기). */
	public static boolean needsFreshPress(ItemStack stack) {
		return stack.getItem() instanceof SkillItem item && item.skill() != null && item.skill().needsFreshPress();
	}
}
