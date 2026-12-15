package com.touhoumod.skill;

import com.touhoumod.effect.ModEffects;
import com.touhoumod.skill.fx.FxShapes;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.util.Ticks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * 방어 자세: 일정 시간 동안 고정됨 + 피해 상한 + 스킬 봉인 상태가 된다. 방어 자세가 끝난 뒤 후딜이 시작된다.
 * 데미지를 막을 때의 소리는 {@link ModEffects#GUARD_BLOCK_SOUND}에서 바꾼다.
 *
 * <p>방어막 이펙트는 몸을 감싸며 천천히 도는 빛 점(TRAIL 파티클) 구다. 점마다 수명을 "남은 지속 시간"보다
 * 길지 않게 주므로, 상태 효과와 같은 틱에 정확히 사라진다. 효과가 먼저 풀리면(사망, 캐릭터 변경 등)
 * 더 그리지 않아 몇 틱 안에 사라진다.
 */
public class GuardSkill implements Skill {
	/**
	 * 방어 자세 이펙트 설정.
	 *
	 * @param color      방어막 점 색 (0xRRGGBB)
	 * @param radius     몸 중심에서 방어막까지의 반경 (시각 효과 전용, 판정 없음)
	 * @param points     한 번 그릴 때 점 개수 (많을수록 촘촘, 파티클 증가)
	 * @param spinPerTick 틱당 회전 각도(라디안)
	 */
	public record Effects(SoundFx startSound, int color, double radius, int points, double spinPerTick) {
		public static final Effects DEFAULT = new Effects(
				SoundFx.of(SoundEvents.ANVIL_LAND, 0.5f, 2.0f), 0xBFEFFF, 1.3, 90, 0.12);
	}

	/** 방어막을 다시 그리는 간격(틱). 점 수명 = 간격 + 1 (겹쳐서 깜빡이지 않게). */
	private static final int DRAW_INTERVAL = 2;
	private static final double GOLDEN_ANGLE = Math.PI * (3.0 - Math.sqrt(5.0));

	private final double durationSeconds;
	private final Effects effects;

	public GuardSkill(double durationSeconds) {
		this(durationSeconds, Effects.DEFAULT);
	}

	public GuardSkill(double durationSeconds, Effects effects) {
		this.durationSeconds = durationSeconds;
		this.effects = effects;
	}

	/** 방어 자세가 끝나야 후딜이 시작된다. */
	@Override
	public boolean busy(ServerPlayer player) {
		return player.hasEffect(ModEffects.GUARD);
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		DashManager.stop(player);
		// 상태 효과와 방어막 이펙트가 같은 틱 수를 쓴다.
		int ticks = Ticks.fromSecondsAtLeastOne(durationSeconds);
		ModEffects.apply(player, ModEffects.ROOTED, durationSeconds);
		ModEffects.apply(player, ModEffects.GUARD, durationSeconds);
		ModEffects.apply(player, ModEffects.SKILL_LOCK, durationSeconds);
		effects.startSound().play(context.level(), player.position());

		ShieldTask task = new ShieldTask(player.getUUID(), context.level(), ticks);
		task.draw(player); // 사용한 바로 그 틱부터 보이게
		SkillTasks.add(task);
		return true;
	}

	/** 방어 자세 동안 몸을 감싸는 방어막. */
	private final class ShieldTask implements SkillTasks.Task {
		private final UUID playerId;
		private final ServerLevel level;
		private final int totalTicks;
		private int age;

		ShieldTask(UUID playerId, ServerLevel level, int totalTicks) {
			this.playerId = playerId;
			this.level = level;
			this.totalTicks = totalTicks;
		}

		@Override
		public boolean tick(MinecraftServer server) {
			age++;
			ServerPlayer player = server.getPlayerList().getPlayer(playerId);
			if (age >= totalTicks || player == null || !player.isAlive() || player.level() != level
					|| !player.hasEffect(ModEffects.GUARD)) {
				return true;
			}
			if (age % DRAW_INTERVAL == 0) {
				draw(player);
			}
			return false;
		}

		/** 회전하는 구 표면에 점을 뿌린다. 점은 수명 동안 회전 방향으로 조금씩 미끄러진다. */
		void draw(ServerPlayer player) {
			int duration = Math.min(DRAW_INTERVAL + 1, totalTicks - age);
			if (duration <= 0) {
				return;
			}
			Vec3 center = player.getBoundingBox().getCenter();
			double r = effects.radius();
			double spin = age * effects.spinPerTick();
			double spinEnd = spin + duration * effects.spinPerTick();
			int n = effects.points();
			for (int i = 0; i < n; i++) {
				double y = 1.0 - 2.0 * (i + 0.5) / n;
				double ring = Math.sqrt(1.0 - y * y);
				double theta = GOLDEN_ANGLE * i;
				Vec3 from = center.add(Math.cos(theta + spin) * ring * r, y * r, Math.sin(theta + spin) * ring * r);
				Vec3 to = center.add(Math.cos(theta + spinEnd) * ring * r, y * r, Math.sin(theta + spinEnd) * ring * r);
				FxShapes.glow(level, from, to, effects.color(), duration, false);
			}
		}
	}
}
