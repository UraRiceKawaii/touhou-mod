package com.touhoumod.client.race;

import com.touhoumod.race.RaceConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;

/**
 * 레이싱 배경 음악 ({@link RaceConfig#MUSIC}). GO부터 경기가 끝나거나 나갈 때까지 되풀이하고, 그동안 바닐라 배경 음악은 멈춘다.
 * 소리 크기는 게임 설정의 "음악"을 따른다.
 */
final class RaceMusic extends AbstractTickableSoundInstance {
	/** 바닐라 배경 음악을 미루는 간격 (틱). 한 번 미루면 적어도 100틱은 새로 나오지 않는다. */
	private static final int HOLD_VANILLA_TICKS = 40;

	private static RaceMusic playing;

	private int age;

	private RaceMusic() {
		super(RaceConfig.MUSIC.value(), SoundSource.MUSIC, SoundInstance.createUnseededRandom());
		looping = true;
		volume = RaceConfig.MUSIC_VOLUME;
		relative = true;
		attenuation = SoundInstance.Attenuation.NONE;
	}

	static void start() {
		stopMusic();
		Minecraft mc = Minecraft.getInstance();
		mc.getMusicManager().stopPlaying();
		playing = new RaceMusic();
		mc.getSoundManager().play(playing);
	}

	static void stopMusic() {
		if (playing != null) {
			playing.stop();
			playing = null;
		}
	}

	@Override
	public void tick() {
		if (++age % HOLD_VANILLA_TICKS == 0) {
			Minecraft.getInstance().getMusicManager().stopPlaying();
		}
	}
}
