package com.touhoumod.skill;

import com.touhoumod.team.Relations;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.network.BurstCastPayload;
import com.touhoumod.network.FxCancelPayload;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.network.WingCastPayload;
import com.touhoumod.respawn.Respawns;
import com.touhoumod.respawn.ReviveGuards;
import com.touhoumod.skill.fx.BurstVisual;
import com.touhoumod.skill.fx.Cutscene;
import com.touhoumod.skill.fx.Cutscenes;
import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.skill.fx.UltimateFx;
import com.touhoumod.skill.fx.WingVisual;
import com.touhoumod.team.Teams;
import com.touhoumod.team.ZoneTeam;
import com.touhoumod.util.Ticks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * 팀 전체 부활 보호 (궁극기).
 *
 * <ol>
 *   <li>시전 (castSeconds): 시전자는 고정됨 + 스킬 봉인. 데미지로는 끊기지 않고, 죽거나 나가면 취소된다.
 *       등에 요정 날개가 나타나 펼쳐지고(모두에게 보임), 시전자 화면에는 카메라 연출.</li>
 *   <li>시전 끝 = 날개가 크게 파닥이는 순간: 같은 팀 전원(시전자 포함, 거리와 차원 상관없음)에게 부활 보호.
 *       이미 부활 보호가 있으면 그대로 둔다 (겹치지 않고 1회). 시전자 주변에 크게 퍼지는 빛,
 *       부활 보호를 받은 아군 한 명 한 명의 몸에서 위로 솟는 빛.</li>
 * </ol>
 * 부활 보호 발동은 {@code ReviveGuards}. 이펙트(날개, 빛, 소리, 파티클)는 궁극기 공통 규칙대로 모든 플레이어에게 전달된다.
 */
public final class ReviveGuardSkill implements Skill {
	/**
	 * @param castSeconds    시전 시간 (초). 끝나는 순간 날개가 파닥이며 부활 보호가 걸린다
	 * @param wings          등에 나타나는 날개 (클라이언트가 그림)
	 * @param cutscene       시전자 화면 카메라 연출 (null이면 없음)
	 * @param cutsceneSeconds 카메라 연출 전체 길이 (초). 시전 시간보다 길면 파닥인 뒤 남은 시간 동안 부드럽게 1인칭으로 돌아온다
	 * @param castSound      시전 시작 소리 (날개가 나타남)
	 * @param blessSound     파닥이는 순간 소리
	 * @param burst          파닥이는 순간 시전자 주변에 크게 퍼지는 빛 (클라이언트가 그림)
	 * @param burstParticles 파닥이는 순간 시전자 주변에 퍼지는 파티클 (density = 개수)
	 * @param burstSpread    그 파티클이 퍼지는 범위 (블록)
	 * @param grant          부활 보호를 받은 아군 몸에서 위로 솟는 빛 (클라이언트가 그림, 아군마다)
	 * @param grantParticles 그 아군 몸에서 위로 솟는 파티클 (density = 개수)
	 * @param grantSound     부활 보호를 받은 아군 위치에서 나는 소리
	 */
	public record Effects(double castSeconds, WingVisual wings, Cutscene cutscene, double cutsceneSeconds,
			SoundLayers castSound, SoundLayers blessSound, BurstVisual burst, List<ParticleFx> burstParticles,
			double burstSpread, BurstVisual grant, List<ParticleFx> grantParticles, SoundLayers grantSound) {
	}

	private final Effects fx;

	public ReviveGuardSkill(Effects fx) {
		this.fx = fx;
		FxVisual.register(fx.wings());
		FxVisual.register(fx.burst());
		FxVisual.register(fx.grant());
		if (fx.cutscene() != null) {
			FxVisual.register(fx.cutscene());
		}
	}

	@Override
	public void describe(SkillDescription description) {
		description.text(ReviveGuards.WAIT_SECONDS);
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer caster = context.player();
		ServerLevel level = context.level();
		ModEffects.apply(caster, ModEffects.ROOTED, fx.castSeconds());
		ModEffects.apply(caster, ModEffects.SKILL_LOCK, fx.castSeconds());

		BlessTask task = new BlessTask(caster, level);
		ModNetworking.sendAround(level, caster.position(), new WingCastPayload(task.castId, caster.getId(),
				fx.wings().id(), task.castTicks));
		float yawRad = caster.getYRot() * Mth.DEG_TO_RAD;
		Vec3 forward = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		Cutscenes.play(context, fx.cutscene(), task.castId,
				Math.max(task.castTicks, Ticks.fromSecondsAtLeastOne(fx.cutsceneSeconds())), forward);
		fx.castSound().play(level, caster.position());
		SkillTasks.add(task);
		return true;
	}

	private final class BlessTask implements SkillTasks.Task {
		private final int castId = ModNetworking.nextCastId();
		private final UUID ownerId;
		/** 시전할 때의 부활 횟수. 시전 중 죽었다 부활하면 달라져서 취소된다. */
		private final int ownerLife;
		private final ServerLevel level;
		private final Vec3 origin;
		private final int castTicks = Ticks.fromSecondsAtLeastOne(fx.castSeconds());
		private int age;

		BlessTask(ServerPlayer caster, ServerLevel level) {
			this.ownerId = caster.getUUID();
			this.ownerLife = Respawns.life(ownerId);
			this.level = level;
			this.origin = caster.position();
		}

		@Override
		public boolean tick(MinecraftServer server) {
			ServerPlayer caster = server.getPlayerList().getPlayer(ownerId);
			if (caster == null || !caster.isAlive() || caster.level() != level || Respawns.life(ownerId) != ownerLife) {
				cancel();
				return true;
			}
			age++;
			if (age < castTicks) {
				return false;
			}
			bless(caster);
			return true;
		}

		/** 시전 중 시전자가 죽거나 나가면: 날개와 카메라 연출을 지운다. */
		@Override
		public void cancel() {
			ModNetworking.sendAround(level, origin, new FxCancelPayload(castId));
		}

		/** 날개가 파닥이는 순간: 같은 팀 전원에게 부활 보호. */
		private void bless(ServerPlayer caster) {
			for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
				boolean ally = player == caster || Relations.isAlly(caster, player);
				if (!ally || !player.isAlive() || player.isSpectator() || player.hasEffect(ModEffects.REVIVE_GUARD)) {
					continue;
				}
				ModEffects.applyUntilRemoved(player, ModEffects.REVIVE_GUARD);
				grantEffects(player);
			}

			Vec3 center = caster.position();
			ModNetworking.sendAround(level, center, new BurstCastPayload(ModNetworking.nextCastId(), caster.getId(),
					fx.burst().id(), center, caster.getBbHeight()));
			fx.blessSound().play(level, center);
			for (ParticleFx particle : fx.burstParticles()) {
				if (!particle.isNone()) {
					UltimateFx.particles(level, particle.particle(), true, caster.getX(),
							caster.getY() + caster.getBbHeight() * 0.5, caster.getZ(),
							(int) Math.round(particle.density()), fx.burstSpread(), caster.getBbHeight() * 0.5,
							fx.burstSpread(), 0.05);
				}
			}
		}

		/** 부활 보호를 받은 아군 몸에서 위로 솟는 빛 (모두에게 보임). 받은 아군 화면에서는 반투명. */
		private void grantEffects(ServerPlayer player) {
			ServerLevel at = player.level();
			Vec3 feet = player.position();
			ModNetworking.sendAround(at, feet, new BurstCastPayload(ModNetworking.nextCastId(), player.getId(),
					fx.grant().id(), feet, player.getBbHeight()));
			for (ParticleFx particle : fx.grantParticles()) {
				if (particle.isNone()) {
					continue;
				}
				int count = (int) Math.round(particle.density());
				for (int i = 0; i < count; i++) {
					// 개수 0으로 보내면 (dx, dy, dz)가 그대로 움직이는 방향: 몸 여기저기서 위로 솟는다
					double x = player.getX() + (at.getRandom().nextDouble() - 0.5) * 0.7;
					double y = player.getY() + at.getRandom().nextDouble() * player.getBbHeight();
					double z = player.getZ() + (at.getRandom().nextDouble() - 0.5) * 0.7;
					UltimateFx.particles(at, particle.particle(), true, x, y, z, 0, 0.0, 1.0, 0.0,
							0.15 + at.getRandom().nextDouble() * 0.15);
				}
			}
			fx.grantSound().play(at, feet);
		}
	}
}
