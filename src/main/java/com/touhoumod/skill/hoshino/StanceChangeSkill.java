package com.touhoumod.skill.hoshino;

import com.touhoumod.character.roster.Hoshino;
import com.touhoumod.skill.Skill;
import com.touhoumod.skill.SkillContext;
import com.touhoumod.skill.SkillDescription;
import com.touhoumod.skill.fx.SoundLayers;
import net.minecraft.server.level.ServerPlayer;

/** 태세 변화: 방어모드와 공격모드를 바꾸고 스킬 1을 손에 든다 ({@link HoshinoModes#change}). 방어태세 강화 중에는 쓸 수 없다. */
public final class StanceChangeSkill implements Skill {
	private final SoundLayers sound;

	public StanceChangeSkill(SoundLayers sound) {
		this.sound = sound;
	}

	@Override
	public boolean canStart(ServerPlayer player) {
		return !ShieldWallSkill.isActive(player);
	}

	@Override
	public void describe(SkillDescription description) {
		description.text(Hoshino.DEFENSE_MODE_REDUCTION * 100.0);
	}

	@Override
	public boolean usableInSpawnZone() {
		return true;
	}

	@Override
	public boolean use(SkillContext context) {
		change(context.player(), HoshinoModes.mode(context.player()) == HoshinoModes.Mode.DEFENSE
				? HoshinoModes.Mode.ATTACK : HoshinoModes.Mode.DEFENSE);
		return true;
	}

	void change(ServerPlayer player, HoshinoModes.Mode mode) {
		HoshinoModes.change(player, mode);
		sound.play(player.level(), player.position());
	}
}
