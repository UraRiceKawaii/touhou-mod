package com.touhoumod.skill;

import com.touhoumod.effect.ModEffects;
import com.touhoumod.network.BurstCastPayload;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.skill.fx.BurstVisual;
import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.skill.fx.UltimateFx;
import com.touhoumod.util.Ticks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * 광폭화 (궁극기, 시전 시간과 컷신 없음): 누르는 순간 체력을 최대로 회복하고, 일정 시간 동안 공격력이 오른다
 * ({@link ModEffects#BERSERK}, 버프창에 남은 시간 표시).
 *
 * <p>이펙트는 궁극기 공통 규칙대로 모든 플레이어에게 전달된다: 발동 순간 몸 주변으로 크게 터지는 빛(클라이언트가 그림)과
 * 파티클, 포효 소리. 효과가 이어지는 동안 몸 주변에 기운 파티클이 계속 피어오른다 (상대 팀도 보임).
 * 효과가 먼저 풀리면(사망 등) 파티클도 바로 멈춘다.
 */
public final class BerserkSkill implements Skill {
	/**
	 * 이펙트 설정.
	 *
	 * @param burst          발동 순간 몸 주변으로 크게 터지는 빛 (클라이언트가 그림)
	 * @param burstParticles 발동 순간 퍼지는 파티클 (density = 개수)
	 * @param burstSpread    그 파티클이 퍼지는 범위 (블록)
	 * @param roar           발동 순간 포효 소리
	 * @param aura           효과 동안 몸 주변에 피어오르는 파티클 (density = 한 번에 뿌리는 개수)
	 * @param auraInterval   기운 파티클 간격 (틱)
	 * @param auraSpread     기운 파티클이 몸에서 퍼지는 범위 (블록)
	 */
	public record Effects(BurstVisual burst, List<ParticleFx> burstParticles, double burstSpread, SoundLayers roar,
			List<ParticleFx> aura, int auraInterval, double auraSpread) {
	}

	private final double durationSeconds;
	private final Effects fx;

	/** @param durationSeconds 공격력 증가 지속 시간 (초) */
	public BerserkSkill(double durationSeconds, Effects fx) {
		this.durationSeconds = durationSeconds;
		this.fx = fx;
		FxVisual.register(fx.burst());
	}

	@Override
	public void describe(SkillDescription description) {
		description.text(durationSeconds, ModEffects.BERSERK_ATTACK_BONUS * 100.0);
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		ServerLevel level = context.level();
		player.setHealth(player.getMaxHealth());
		ModEffects.apply(player, ModEffects.BERSERK, durationSeconds);

		Vec3 feet = player.position();
		double height = player.getBbHeight();
		ModNetworking.sendAround(level, feet, new BurstCastPayload(ModNetworking.nextCastId(), player.getId(),
				fx.burst().id(), feet, (float) height));
		for (ParticleFx particle : fx.burstParticles()) {
			if (!particle.isNone()) {
				UltimateFx.particles(level, particle.particle(), true, feet.x, feet.y + height * 0.5, feet.z,
						(int) Math.round(particle.density()), fx.burstSpread(), height * 0.5, fx.burstSpread(), 0.08);
			}
		}
		fx.roar().play(level, feet);
		SkillTasks.add(new AuraTask(player.getUUID(), level, Ticks.fromSecondsAtLeastOne(durationSeconds)));
		return true;
	}

	/** 효과 동안 몸 주변에 피어오르는 기운. */
	private final class AuraTask implements SkillTasks.Task {
		private final UUID playerId;
		private final ServerLevel level;
		private final int totalTicks;
		private int age;

		AuraTask(UUID playerId, ServerLevel level, int totalTicks) {
			this.playerId = playerId;
			this.level = level;
			this.totalTicks = totalTicks;
		}

		@Override
		public boolean tick(MinecraftServer server) {
			age++;
			ServerPlayer player = server.getPlayerList().getPlayer(playerId);
			if (age > totalTicks || player == null || !player.isAlive() || player.level() != level
					|| !player.hasEffect(ModEffects.BERSERK)) {
				return true;
			}
			if (age % fx.auraInterval() == 0) {
				double height = player.getBbHeight();
				for (ParticleFx particle : fx.aura()) {
					if (!particle.isNone()) {
						UltimateFx.particles(level, particle.particle(), true, player.getX(),
								player.getY() + height * 0.5, player.getZ(), (int) Math.round(particle.density()),
								fx.auraSpread(), height * 0.4, fx.auraSpread(), 0.02);
					}
				}
			}
			return false;
		}
	}
}
