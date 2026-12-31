package com.touhoumod.item;

import com.touhoumod.skill.gun.GunSkill;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;

import java.util.function.Supplier;

/**
 * 왼손에 고정되는 아이템 (호시노의 방패, 보조권총). 스킬이 쥐여 주고 거두며, 플레이어가 빼거나 옮길 수 없다
 * ({@link SkillItemProtection}, {@code ItemLockServerMixin}). 우클릭해도 아무 일이 없다.
 */
public final class FixedOffhandItem extends Item {
	/** 총이면 그 총 (총구 위치 계산), 아니면 null. */
	private final Supplier<GunSkill> gun;

	public FixedOffhandItem(Properties properties, Supplier<GunSkill> gun) {
		super(properties);
		this.gun = gun;
	}

	public GunSkill gun() {
		return gun.get();
	}

	/** 지금 왼손에 고정 아이템을 들고 있는지. */
	public static boolean isHolding(Player player) {
		return player.getOffhandItem().getItem() instanceof FixedOffhandItem;
	}

	@Override
	public boolean canFitInsideContainerItems() {
		return false;
	}
}
