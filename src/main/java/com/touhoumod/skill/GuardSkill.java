package com.touhoumod.skill;

import com.touhoumod.team.Relations;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.item.SkillItem;
import com.touhoumod.skill.fx.FxShapes;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.skill.fx.SoundLayers;
import com.touhoumod.util.Ticks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import com.touhoumod.team.Teams;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 방어 자세: 일정 시간 동안 고정됨 + 피해 상한 + 스킬 봉인 상태가 된다. 방어 자세가 끝나면 바로 움직일 수 있다.
 * 데미지를 막을 때의 소리는 {@link ModEffects#GUARD_BLOCK_SOUND}에서 바꾼다.
 *
 * <p>방어막 이펙트는 몸을 감싸며 천천히 도는 빛 점(TRAIL 파티클) 구다. 점마다 수명을 "남은 지속 시간"보다
 * 길지 않게 주므로, 상태 효과와 같은 틱에 정확히 사라진다. 효과가 먼저 풀리면(사망, 캐릭터 변경 등)
 * 더 그리지 않아 몇 틱 안에 사라진다.
 *
 * <p>반격({@link #counter}): 방어 자세 중 상대(같은 팀이 아닌 다른 생명체, 팀 없는 플레이어 포함)의 공격을 처음 막는 순간,
 * 바라보는(고정된) 방향 앞쪽 반원 안의 상대에게 스킬 데미지를 준다. 한 번의 방어 자세에서 한 번만 나가고,
 * 반격 뒤에도 방어 자세는 남은 시간 동안 유지된다.
 */
public class GuardSkill implements Skill {
	/**
	 * 반격 설정.
	 *
	 * @param radius     반원 반지름 (블록). 높이는 시전자 발밑부터 시전자 키(판정 높이)만큼
	 * @param color      베기 궤적 색 (0xRRGGBB)
	 * @param slashSound 베는 소리 (가드 성공음이 묻히지 않게 낮고 작게 두는 것이 좋다)
	 */
	public record Counter(double radius, int color, SoundFx slashSound) {
	}

	/** 진행 중인 방어 자세 (반격을 이미 썼는지). */
	private static final class Stance {
		final GuardSkill skill;
		final SkillContext context;
		final int startTick;
		boolean blocked;
		boolean countered;

		Stance(GuardSkill skill, SkillContext context) {
			this.skill = skill;
			this.context = context;
			this.startTick = context.level().getServer().getTickCount();
		}
	}

	private static final Map<UUID, Stance> STANCES = new HashMap<>();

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
	/** 반격 설정. 없으면 null. */
	private final Counter counter;
	/** 가드 성공음: 방어 자세 중 상대 공격을 막을 때마다. 시전자에게 크고 또렷하게, 주변에도 들린다. */
	private final SoundLayers blockSound;
	/** 방어에 성공했을 때의 내부 쿨타임 (초, 사용한 순간부터). 0보다 작으면 스킬의 내부 쿨타임 그대로. */
	private final double successCooldown;

	public GuardSkill(double durationSeconds) {
		this(durationSeconds, Effects.DEFAULT);
	}

	public GuardSkill(double durationSeconds, Effects effects) {
		this(durationSeconds, effects, null, SoundLayers.of(ModEffects.GUARD_BLOCK_SOUND), -1.0);
	}

	private GuardSkill(double durationSeconds, Effects effects, Counter counter, SoundLayers blockSound,
			double successCooldown) {
		this.durationSeconds = durationSeconds;
		this.effects = effects;
		this.counter = counter;
		this.blockSound = blockSound;
		this.successCooldown = successCooldown;
	}

	/** 가드 성공 반격을 켠다. 데미지는 스킬 데미지(SkillStats: 고정 데미지 + 공격력 × 스킬 배율). */
	public GuardSkill counter(Counter counter) {
		return new GuardSkill(durationSeconds, effects, counter, blockSound, successCooldown);
	}

	/** 가드 성공음을 바꾼다 (여러 효과음을 겹칠 수 있음). */
	public GuardSkill blockSound(SoundLayers sound) {
		return new GuardSkill(durationSeconds, effects, counter, sound, successCooldown);
	}

	/**
	 * 상대 공격을 한 번이라도 막으면 내부 쿨타임을 이 시간(초)으로 줄인다. 둘 다 사용한 순간부터 센다.
	 * 아무것도 못 막으면 스킬의 내부 쿨타임({@link SkillTiming#internalCooldown})이 그대로 적용된다.
	 */
	public GuardSkill successCooldown(double seconds) {
		return new GuardSkill(durationSeconds, effects, counter, blockSound, seconds);
	}

	/**
	 * 방어 자세 중인 플레이어가 공격을 받는 순간 (데미지가 줄어들기 전, GuardDamageMixin).
	 * 상대의 공격을 막을 때마다 가드 성공음을 내고, 처음 막은 것이면 반격한다.
	 */
	public static void onGuardedHit(ServerPlayer player, DamageSource source) {
		Stance stance = STANCES.get(player.getUUID());
		if (stance == null || !player.hasEffect(ModEffects.GUARD)) {
			return;
		}
		Entity attacker = source.getEntity();
		if (attacker == null || attacker == player || Relations.isAlly(player, attacker)) {
			return; // 낙하 등 공격자가 없는 피해, 자기 자신, 같은 팀은 가드 성공이 아님 (팀이 없는 상대는 가드 성공)
		}
		stance.skill.blockSound.playLoudTo(player);
		if (!stance.blocked) {
			stance.blocked = true;
			if (stance.skill.successCooldown >= 0.0 && stance.context.stack().getItem() instanceof SkillItem item) {
				SkillCasts.shortenCooldown(player, item,
						stance.startTick + Ticks.fromSeconds(stance.skill.successCooldown));
			}
		}
		if (stance.countered || stance.skill.counter == null) {
			return;
		}
		stance.countered = true; // 먼저 표시: 반격 데미지가 다시 반격을 부르더라도 한 번만
		stance.skill.strikeCounter(stance.context, player);
	}

	/** 앞쪽 반원 반격. */
	private void strikeCounter(SkillContext context, ServerPlayer player) {
		ServerLevel level = context.level();
		Vec3 feet = player.position();
		float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
		Vec3 forward = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		double height = player.getBbHeight();

		float damage = context.skillDamage();
		for (LivingEntity target : SkillTargets.inHalfDisk(level, player, feet, forward, counter.radius(), height)) {
			SkillTargets.hurt(context, target, damage);
		}
		drawSlash(level, feet, forward, height);
		counter.slashSound().play(level, feet);
	}

	/** 반원을 따라 오른쪽에서 왼쪽으로 크게 베는 흰 궤적. 바깥쪽일수록 진하고, 베는 방향으로 조금씩 미끄러진다. */
	private void drawSlash(ServerLevel level, Vec3 feet, Vec3 forward, double height) {
		Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
		double r = counter.radius();
		int segments = 40;
		double[] bands = {r, r * 0.9, r * 0.8, r * 0.65};
		for (int b = 0; b < bands.length; b++) {
			double radius = bands[b];
			int color = FxShapes.lerpColor(counter.color(), 0xFFFFFF, b * 0.2);
			for (int i = 0; i <= segments; i++) {
				// 오른쪽(-90도)에서 왼쪽(+90도)으로, 베기 높이는 오른쪽이 조금 높고 왼쪽으로 내려간다
				double t = (double) i / segments;
				double angle = -Math.PI / 2.0 + Math.PI * t;
				double next = angle + Math.PI / segments * 1.5;
				double y = height * (0.65 - 0.25 * t);
				Vec3 from = arcPoint(feet, forward, right, radius, angle, y);
				Vec3 to = arcPoint(feet, forward, right, radius, next, y - 0.03);
				FxShapes.glow(level, from, to, color, 4 + b, false);
			}
		}
		for (int i = 0; i <= 4; i++) {
			double angle = -Math.PI / 2.0 + Math.PI * i / 4.0;
			Vec3 p = arcPoint(feet, forward, right, r * 0.75, angle, height * 0.55);
			level.sendParticles(ParticleTypes.SWEEP_ATTACK, p.x, p.y, p.z, 1, 0.0, 0.0, 0.0, 0.0);
		}
	}

	/** 발밑 기준 반원 위의 점. angle 0 = 정면, 음수 = 오른쪽. */
	private static Vec3 arcPoint(Vec3 feet, Vec3 forward, Vec3 right, double radius, double angle, double y) {
		return feet.add(forward.scale(Math.cos(angle) * radius)).add(right.scale(-Math.sin(angle) * radius))
				.add(0.0, y, 0.0);
	}

	/**
	 * 진행 중인 방어 자세를 바로 끝낸다 (행동 불가에 걸렸을 때 등). 고정됨, 피해 상한, 스킬 봉인과 반격 대기를 푼다.
	 * 방어막 이펙트는 피해 상한이 없어진 것을 보고 다음 틱에 사라진다.
	 */
	public static void cancel(ServerPlayer player) {
		if (STANCES.remove(player.getUUID()) == null) {
			return;
		}
		player.removeEffect(ModEffects.ROOTED);
		player.removeEffect(ModEffects.GUARD);
		player.removeEffect(ModEffects.SKILL_LOCK);
	}

	/** 방어 자세가 진행 중인지. */
	@Override
	public boolean busy(ServerPlayer player) {
		return player.hasEffect(ModEffects.GUARD);
	}

	@Override
	public void describe(SkillDescription description) {
		description.text(durationSeconds, ModEffects.GUARD_DAMAGE_CAP, description.cooldownSeconds());
		description.damage();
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

		Stance stance = new Stance(this, context);
		STANCES.put(player.getUUID(), stance);
		ShieldTask task = new ShieldTask(player.getUUID(), context.level(), ticks, stance);
		task.draw(player); // 사용한 바로 그 틱부터 보이게
		SkillTasks.add(task);
		return true;
	}

	/** 방어 자세 동안 몸을 감싸는 방어막. */
	private final class ShieldTask implements SkillTasks.Task {
		private final UUID playerId;
		private final ServerLevel level;
		private final int totalTicks;
		private final Stance stance;
		private int age;

		ShieldTask(UUID playerId, ServerLevel level, int totalTicks, Stance stance) {
			this.playerId = playerId;
			this.level = level;
			this.totalTicks = totalTicks;
			this.stance = stance;
		}

		@Override
		public boolean tick(MinecraftServer server) {
			age++;
			ServerPlayer player = server.getPlayerList().getPlayer(playerId);
			if (age >= totalTicks && player != null) {
				// 방어 자세 끝: 고정됨, 피해 상한, 스킬 봉인을 방어막과 같은 틱에 확실히 함께 푼다 (그 뒤로는 원래 데미지)
				player.removeEffect(ModEffects.ROOTED);
				player.removeEffect(ModEffects.GUARD);
				player.removeEffect(ModEffects.SKILL_LOCK);
			}
			if (age >= totalTicks || player == null || !player.isAlive() || player.level() != level
					|| !player.hasEffect(ModEffects.GUARD)) {
				STANCES.remove(playerId, stance); // 방어 자세 끝: 반격 대기도 끝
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
