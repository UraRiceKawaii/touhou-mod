package com.touhoumod.skill.fx;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 여러 효과음을 같은 순간에 겹쳐 내는 소리 하나. 바닐라 소리를 음 높이를 바꿔 겹쳐서 새 소리처럼 만든다.
 * 겹: {@link SoundFx}(소리, 볼륨, 피치) 목록. 먼저 적은 것부터 재생한다.
 */
public record SoundLayers(List<SoundFx> layers) {
	public static final SoundLayers NONE = new SoundLayers(List.of());

	public static SoundLayers of(SoundFx... layers) {
		return new SoundLayers(List.of(layers));
	}

	/** pos에서 모두에게 들리게 (거리에 따라 작아짐). */
	public void play(ServerLevel level, Vec3 pos) {
		for (SoundFx layer : layers) {
			layer.play(level, pos);
		}
	}

	/** player 한 명에게만 들리게 (다른 플레이어에게는 들리지 않음. 예: 투명화되는 순간의 소리). */
	public void playOnlyTo(ServerPlayer player) {
		for (SoundFx layer : layers) {
			if (layer.sound() != null) {
				layer.playTo(player);
			}
		}
	}

	/**
	 * player에게는 거리와 상관없이 크고 또렷하게(자기 위치에서), 주변 다른 플레이어에게는 player 위치에서 들리게.
	 * 시전자가 확실히 알아채야 하는 소리(가드 성공 등)에 쓴다.
	 */
	public void playLoudTo(ServerPlayer player) {
		ServerLevel level = player.level();
		Vec3 pos = player.position();
		for (SoundFx layer : layers) {
			if (layer.sound() == null) {
				continue;
			}
			layer.playTo(player);
			// player 자신은 빼고 주변에 (이미 위에서 크게 들었으므로 두 번 들리지 않게)
			level.playSound(player, pos.x, pos.y, pos.z, layer.sound(), SoundSource.PLAYERS, layer.volume(),
					layer.pitch());
		}
	}
}
