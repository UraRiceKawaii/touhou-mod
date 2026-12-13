package com.touhoumod.skill;

import net.minecraft.server.level.ServerPlayer;

/**
 * 바라보는 방향(위아래 포함) 그대로 투사체 하나를 쏜다. 눈 위치에서 출발한다.
 * 데미지는 스킬 데미지(고정 데미지 + 공격력 × 스킬 배율)를 쓴다.
 * 투사체 동작은 {@link Projectiles} 참고.
 */
public class ProjectileSkill implements Skill {
	private final ProjectileSpec spec;
	private final Projectiles.Effects effects;

	public ProjectileSkill(ProjectileSpec spec, Projectiles.Effects effects) {
		this.spec = spec;
		this.effects = effects;
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		Projectiles.launch(context, player.getEyePosition(), player.getLookAngle(), spec, context.skillDamage(), effects);
		return true;
	}
}
