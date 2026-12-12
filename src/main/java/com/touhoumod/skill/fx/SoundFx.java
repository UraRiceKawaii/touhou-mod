package com.touhoumod.skill.fx;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * 효과음 설정 (소리 종류, 볼륨, 피치). 스킬 이펙트 설정에서 이 값만 바꾸면 소리가 바뀐다.
 * 바닐라 소리 목록: net.minecraft.sounds.SoundEvents
 */
public record SoundFx(Holder<SoundEvent> sound, float volume, float pitch) {
	/** 소리 없음. */
	public static final SoundFx NONE = new SoundFx(null, 0f, 0f);

	public static SoundFx of(SoundEvent sound, float volume, float pitch) {
		return new SoundFx(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), volume, pitch);
	}

	public static SoundFx of(Holder<SoundEvent> sound, float volume, float pitch) {
		return new SoundFx(sound, volume, pitch);
	}

	public void play(ServerLevel level, Vec3 pos) {
		if (sound != null) {
			level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch);
		}
	}
}
