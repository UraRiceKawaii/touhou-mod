package com.touhoumod.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** 모드 상태 효과용 기본 클래스 (바닐라 생성자가 protected라 공개 생성자를 둔다). */
public class ModMobEffect extends MobEffect {
	public ModMobEffect(MobEffectCategory category, int color) {
		super(category, color);
	}
}
