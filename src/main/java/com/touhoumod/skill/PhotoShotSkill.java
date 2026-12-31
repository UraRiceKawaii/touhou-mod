package com.touhoumod.skill;

import com.touhoumod.effect.Binds;
import com.touhoumod.network.BurstCastPayload;
import com.touhoumod.network.FocusMarkPayload;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.skill.fx.BurstVisual;
import com.touhoumod.skill.fx.FocusVisual;
import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.util.Ticks;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * 바닥을 찍는 사진 스킬 (하타테 포커스 샷, 캡처 샷). 일반 스킬.
 *
 * <ol>
 *   <li>커서로 조준한 바닥(블록 윗면)을 찾는다 ({@link FloorAim}: 플레이어와 몹은 무시, 벽이나 천장이면 실패).
 *       못 찾으면 아무 일도 없고 내부 쿨타임도 돌지 않는다.</li>
 *   <li>바닥에 카메라 초점 표시가 생기고 {@link Shape#delaySeconds}초 뒤, 그 위치 위의 사각 기둥
 *       (가로 세로 {@link Shape#size}, 바닥부터 높이 {@link Shape#height}) 안의 상대에게 효과:
 *       데미지(스킬 데미지) 또는 속박.</li>
 * </ol>
 * 시전자는 시전 중에도 자유롭게 움직인다 (판정 위치는 처음 조준한 곳).
 */
public final class PhotoShotSkill implements Skill {
	/** 판정 순간의 효과. */
	public enum Mode {
		/** 스킬 데미지를 준다. */
		DAMAGE,
		/** {@link Shape#bindSeconds}초 동안 속박한다 (데미지 없음). */
		BIND
	}

	/**
	 * @param range        사거리 (블록, 눈에서)
	 * @param delaySeconds 조준 뒤 판정까지 시간 (초)
	 * @param size         판정 사각 기둥의 가로 = 세로 (블록)
	 * @param height       판정 높이 (블록, 바닥부터 위로)
	 * @param snapToBlock  true면 조준한 블록 한가운데를 중심으로 (1블록 판정이 그 블록 칸과 딱 맞게),
	 *                     false면 조준한 점을 중심으로
	 * @param mode         판정 순간의 효과
	 * @param bindSeconds  속박 시간 (초, BIND만)
	 */
	public record Shape(double range, double delaySeconds, double size, double height, boolean snapToBlock, Mode mode,
			double bindSeconds) {
	}

	/**
	 * @param mark          바닥의 카메라 초점 표시 (클라이언트가 그림)
	 * @param flash         판정 순간 기둥 모양으로 번쩍이는 빛 (클라이언트가 그림, 없으면 null)
	 * @param shutter       판정 순간 셔터 소리
	 * @param aimSound      조준 순간 소리 (초점 맞추는 소리)
	 * @param frame         맞은(속박된) 상대 발밑의 사진 테두리 사각형 파티클 (없으면 null)
	 * @param frameSize     사진 테두리 한 변 (블록)
	 * @param frameDensity  테두리 1블록당 파티클 수
	 */
	public record Effects(FocusVisual mark, BurstVisual flash, SoundLayers shutter, SoundLayers aimSound,
			ParticleOptions frame, double frameSize, double frameDensity) {
	}

	private final Shape shape;
	private final Effects fx;

	public PhotoShotSkill(Shape shape, Effects fx) {
		this.shape = shape;
		this.fx = fx;
		FxVisual.register(fx.mark());
		if (fx.flash() != null) {
			FxVisual.register(fx.flash());
		}
	}

	@Override
	public void describe(SkillDescription description) {
		description.text(shape.bindSeconds());
		description.damage();
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		Vec3 hit = FloorAim.aim(player, shape.range());
		if (hit == null) {
			return false; // 바닥을 조준하지 않음: 발동 안 함, 내부 쿨타임 없음
		}
		Vec3 center = shape.snapToBlock()
				? new Vec3(Math.floor(hit.x) + 0.5, hit.y, Math.floor(hit.z) + 0.5)
				: hit;
		int delay = Ticks.fromSecondsAtLeastOne(shape.delaySeconds());
		int castId = ModNetworking.nextCastId();
		ModNetworking.sendAround(context.level(), center, new FocusMarkPayload(castId, player.getId(),
				fx.mark().id(), center, delay));
		fx.aimSound().play(context.level(), center);
		SkillTasks.add(new ShotTask(context, player.getUUID(), center, delay));
		return true;
	}

	private final class ShotTask implements SkillTasks.Task {
		private final SkillContext context;
		private final UUID ownerId;
		private final ServerLevel level;
		private final Vec3 center;
		private final int delay;
		private int age;

		ShotTask(SkillContext context, UUID ownerId, Vec3 center, int delay) {
			this.context = context;
			this.ownerId = ownerId;
			this.level = context.level();
			this.center = center;
			this.delay = delay;
		}

		@Override
		public boolean tick(MinecraftServer server) {
			age++;
			if (age < delay) {
				return false;
			}
			ServerPlayer owner = server.getPlayerList().getPlayer(ownerId);
			if (owner == null) {
				return true; // 시전자가 나갔으면 판정 없음
			}
			shoot(owner);
			return true;
		}

		private void shoot(ServerPlayer owner) {
			double half = shape.size() / 2.0;
			AABB area = new AABB(center.x - half, center.y, center.z - half,
					center.x + half, center.y + shape.height(), center.z + half);
			List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, area,
					e -> SkillTargets.isValidTarget(e, owner));
			float damage = context.skillDamage();
			for (LivingEntity target : targets) {
				if (shape.mode() == Mode.DAMAGE) {
					SkillTargets.hurt(context, target, damage);
				} else {
					Binds.apply(target, shape.bindSeconds());
					photoFrame(target);
				}
			}
			fx.shutter().play(level, center);
			if (fx.flash() != null) {
				ModNetworking.sendAround(level, center, new BurstCastPayload(ModNetworking.nextCastId(), owner.getId(),
						fx.flash().id(), center, (float) shape.height()));
			}
		}

		/** 상대 발밑에 사진 테두리 같은 사각형 파티클. */
		private void photoFrame(LivingEntity target) {
			if (fx.frame() == null) {
				return;
			}
			double h = fx.frameSize() / 2.0;
			double y = target.getY() + 0.1;
			int perSide = Math.max(2, (int) Math.round(fx.frameSize() * fx.frameDensity()));
			for (int i = 0; i <= perSide; i++) {
				double t = -h + fx.frameSize() * i / perSide;
				level.sendParticles(fx.frame(), target.getX() + t, y, target.getZ() - h, 1, 0, 0, 0, 0);
				level.sendParticles(fx.frame(), target.getX() + t, y, target.getZ() + h, 1, 0, 0, 0, 0);
				level.sendParticles(fx.frame(), target.getX() - h, y, target.getZ() + t, 1, 0, 0, 0, 0);
				level.sendParticles(fx.frame(), target.getX() + h, y, target.getZ() + t, 1, 0, 0, 0, 0);
			}
		}
	}
}
