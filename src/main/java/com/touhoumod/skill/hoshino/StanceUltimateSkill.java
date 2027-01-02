package com.touhoumod.skill.hoshino;

import com.touhoumod.effect.ModEffects;
import com.touhoumod.skill.Skill;
import com.touhoumod.skill.SkillContext;
import com.touhoumod.skill.SkillDescription;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * 모드에 따라 달라지는 궁극기: 방어모드는 {@link ShieldWallSkill}, 공격모드는 {@link BreakthroughSkill}.
 * 게이지는 각 궁극기가 실제로 발동하는 순간 직접 쓴다.
 */
public final class StanceUltimateSkill implements Skill {
	private final ShieldWallSkill defense;
	private final BreakthroughSkill attack;

	public StanceUltimateSkill(ShieldWallSkill defense, BreakthroughSkill attack) {
		this.defense = defense;
		this.attack = attack;
	}

	BreakthroughSkill attack() {
		return attack;
	}

	private Skill current(ServerPlayer player) {
		return HoshinoModes.mode(player) == HoshinoModes.Mode.ATTACK ? attack : defense;
	}

	/** 아이템의 이름과 같은 모드의 궁극기만 설명한다. */
	@Override
	public void describe(SkillDescription description) {
		if (Component.translatable(HoshinoModes.ultimateTitle(true)).equals(description.stack().get(DataComponents.ITEM_NAME))) {
			attack.describe(description.as("hoshino_breakthrough"));
		} else {
			defense.describe(description);
		}
	}

	@Override
	public boolean endInSpawnZone(ServerPlayer player) {
		boolean ended = defense.endInSpawnZone(player);
		return attack.endInSpawnZone(player) || ended;
	}

	@Override
	public boolean use(SkillContext context) {
		return current(context.player()).use(context);
	}

	@Override
	public boolean consumesUltimateOnUse() {
		return false;
	}

	@Override
	public boolean isFollowUpUse(ServerPlayer player) {
		return current(player).isFollowUpUse(player);
	}

	/** 방패를 세운 동안은 게이지가 없어도 눌러서 해제할 수 있다. */
	@Override
	public boolean usableWithoutGauge(Player player) {
		return player.hasEffect(ModEffects.SHIELD_WALL);
	}

	/** 누른 채로 있으면 바로 해제, 확정되지 않게 매번 새로 눌러야 한다. */
	@Override
	public boolean needsFreshPress() {
		return true;
	}

	@Override
	public String titleKey(ServerPlayer player, String itemKey) {
		return HoshinoModes.ultimateTitle(HoshinoModes.mode(player) == HoshinoModes.Mode.ATTACK);
	}
}
