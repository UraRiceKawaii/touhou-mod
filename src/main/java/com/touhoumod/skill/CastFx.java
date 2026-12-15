package com.touhoumod.skill;

import com.touhoumod.skill.fx.FxShapes;
import com.touhoumod.skill.fx.SoundFx;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * 스킬 선딜(충전) 이펙트와 소리. 주변 적이 보고 피할 수 있게 모든 플레이어에게 보이고 들린다.
 *
 * <ul>
 *   <li>일반 스킬: 시작할 때 소리 한 번, 선딜 동안 발밑에서 빛 고리가 몸 쪽으로 모인다.</li>
 *   <li>충전 스킬: 충전되는 동안 빛 고리가 점점 커지고 촘촘해지며, 소리도 점점 커지고 높아진다.
 *       최대 충전이 되면 다른 소리가 한 번 난다.</li>
 * </ul>
 *
 * @param color       빛 고리 색 (0xRRGGBB). 충전될수록 brightColor 쪽으로 바뀐다.
 * @param brightColor 최대 충전 때 색
 * @param startSound  선딜(충전)을 시작할 때 소리
 * @param chargeSound 충전 중 일정 간격으로 나는 소리 (크기와 높이가 충전 정도에 따라 커짐)
 * @param readySound  최대 충전이 된 순간 소리
 */
public record CastFx(int color, int brightColor, SoundFx startSound, SoundFx chargeSound, SoundFx readySound) {
	public static final CastFx DEFAULT = new CastFx(0x9FD8FF, 0xFFFFFF,
			SoundFx.of(SoundEvents.ENCHANTMENT_TABLE_USE, 0.9f, 1.4f),
			SoundFx.of(SoundEvents.NOTE_BLOCK_PLING, 1.0f, 1.0f),
			SoundFx.of(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f, 1.6f));

	/** 고리를 다시 그리는 간격 (틱). */
	static final int DRAW_INTERVAL = 2;
	/** 충전 소리 간격 (틱). */
	static final int CHARGE_SOUND_INTERVAL = 4;

	/** 선딜(충전) 시작. */
	void start(ServerLevel level, ServerPlayer player) {
		startSound.play(level, player.position());
	}

	/**
	 * 일반 스킬 선딜 중 매 틱. 발밑 큰 고리에서 몸 쪽으로 모이는 빛.
	 *
	 * @param age   선딜 시작 후 틱
	 * @param total 선딜 전체 틱
	 */
	void startupTick(ServerLevel level, ServerPlayer player, int age, int total) {
		if (age % DRAW_INTERVAL != 0) {
			return;
		}
		int life = Math.max(DRAW_INTERVAL + 1, Math.min(8, total - age + 1));
		ring(level, player, 1.4, 0.35, 24, color, life);
	}

	/**
	 * 충전 중 매 틱. 고리 크기, 점 수, 소리 크기와 높이가 충전 정도에 따라 커진다.
	 *
	 * @param age      충전 시작 후 틱
	 * @param progress 충전 정도 (0~1)
	 * @param justFull 이번 틱에 최대 충전이 되었는지
	 */
	void chargeTick(ServerLevel level, ServerPlayer player, int age, double progress, boolean justFull) {
		if (age % DRAW_INTERVAL == 0) {
			double outer = 0.8 + 1.2 * progress;
			int points = 10 + (int) Math.round(30 * progress);
			ring(level, player, outer, 0.3, points, FxShapes.lerpColor(color, brightColor, progress), DRAW_INTERVAL + 4);
		}
		if (age % CHARGE_SOUND_INTERVAL == 0 && chargeSound.sound() != null) {
			float volume = (float) (chargeSound.volume() * (0.25 + 0.75 * progress));
			float pitch = (float) (0.6 + 1.2 * progress) * chargeSound.pitch();
			Vec3 p = player.position();
			level.playSound(null, p.x, p.y, p.z, chargeSound.sound(), SoundSource.PLAYERS, volume, pitch);
		}
		if (justFull) {
			readySound.play(level, player.position());
		}
	}

	/** 발밑 높이에서 반경 from인 고리의 점들이 life 틱 동안 반경 to, 조금 위로 모인다. */
	private static void ring(ServerLevel level, ServerPlayer player, double from, double to, int points, int rgb,
			int life) {
		Vec3 feet = player.position().add(0.0, 0.1, 0.0);
		double spin = player.tickCount * 0.15;
		for (int i = 0; i < points; i++) {
			double a = spin + Math.PI * 2.0 * i / points;
			double cos = Math.cos(a);
			double sin = Math.sin(a);
			Vec3 start = feet.add(cos * from, 0.0, sin * from);
			Vec3 end = feet.add(cos * to, 0.6, sin * to);
			FxShapes.glow(level, start, end, rgb, life, true);
		}
	}
}
