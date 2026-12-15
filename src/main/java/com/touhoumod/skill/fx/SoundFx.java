package com.touhoumod.skill.fx;

import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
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
			if (UltimateFx.active()) {
				UltimateFx.sound(level, sound, volume, pitch, pos); // 궁극기 소리: 팀 플레이어 모두에게, 방향은 그대로
				return;
			}
			level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch);
		}
	}

	/**
	 * 이 플레이어에게만, 플레이어 위치에서 들리게 재생한다 (거리에 따라 작아지지 않음).
	 * 알림처럼 범위 안 모두에게 같은 크기로 들려야 하는 소리에 쓴다.
	 */
	public void playTo(ServerPlayer player) {
		if (sound != null) {
			player.connection.send(new ClientboundSoundPacket(sound, SoundSource.PLAYERS, player.getX(), player.getEyeY(),
					player.getZ(), volume, pitch, player.getRandom().nextLong()));
		}
	}
}
