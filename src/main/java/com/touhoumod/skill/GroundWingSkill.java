package com.touhoumod.skill;

import com.touhoumod.effect.ModEffects;
import com.touhoumod.effect.Stuns;
import com.touhoumod.respawn.Respawns;
import com.touhoumod.skill.fx.FxShapes;
import com.touhoumod.skill.fx.ParticleFx;
import com.touhoumod.skill.fx.SoundLayers;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 붙잡고 밀어붙이는 돌진 (마리사 그라운드 윙). 우클릭하면 세 단계로 진행된다.
 *
 * <ol>
 *   <li>기 모으기: 우클릭한 순간의 수평 방향으로 돌진 방향을 고정하고 (시야는 자유롭게 돌릴 수 있다), {@link Motion#backstepSeconds}초 동안
 *       뒤로 {@link Motion#backstep}블록 천천히 물러난다 (벽에 막히면 그 자리에서 멈춘다). 이어서 {@link Motion#holdSeconds}초 동안
 *       그 자리에 멈춰 기다리며 기 모으는 이펙트가 가장 강해진다. 그 뒤 바로 돌진한다.</li>
 *   <li>돌진: 고정된 방향으로 {@link Motion#dashSpeed}(블록/초)로 {@link Motion#dashDistance}블록 수평 돌진.
 *       지형을 따라간다 (계단, 반 블록, 1블록 턱은 넘고 2블록 이상 벽에서 멈춤, {@link DashManager#move}).
 *       앞쪽 좌우 폭 {@link Motion#hitWidth}, 높이 = 시전자 키 판정에 처음 닿은 상대(플레이어, 몹)는
 *       스킬 데미지를 한 번 받고 행동 불가({@link Stuns})가 되어, 시전자 앞 {@link Motion#carryGap}블록에 붙어 함께 밀려간다.
 *       끌려가던 대상이 벽에 막히면 그 대상은 멈추고, 시전자도 그 앞에서 돌진을 멈춘다.</li>
 *   <li>날려 보내기: 돌진이 끝나면 끌려가던 대상은 같은 방향으로 돌진과 같은 속도({@link Motion#dashSpeed}, 블록/초)로
 *       {@link Motion#launchDistance}블록 더 밀려난다. 벽에 막히면 멈추고, 높은 곳을 벗어나면 떨어진다.
 *       밀려나는 게 끝나는 순간 행동 불가가 풀린다.</li>
 * </ol>
 * 진행 중에 시전자는 행동 불가(시야는 돌릴 수 있음)이며, 맞아도 취소되지 않는다 (위치를 서버가 매 틱 정한다).
 * 같은 팀과 자기 자신은 판정에서 빠진다 ({@link SkillTargets#isValidTarget}).
 * 내부 쿨타임은 돌진과 날려 보내기가 모두 끝난 순간부터 센다 ({@link #cooldownAfterAction}).
 */
public class GroundWingSkill implements Skill {
	/**
	 * 움직임 수치. 속도는 블록/초.
	 *
	 * @param backstepSeconds 기 모으기 앞부분: 뒤로 물러나는 시간 (초)
	 * @param holdSeconds    기 모으기 뒷부분: 그 자리에 멈춰 기다리는 시간 (초). 기 모으는 이펙트가 가장 강하다
	 * @param backstep       뒤로 물러나는 거리
	 * @param dashSpeed      돌진 속도 (블록/초)
	 * @param dashDistance   돌진 거리
	 * @param hitWidth       돌진 판정 좌우 폭 (높이는 시전자 키)
	 * @param carryGap       끌려가는 대상이 붙는 위치 (시전자 앞 블록)
	 * @param launchDistance 날려 보내는 거리 (속도는 항상 돌진 속도와 같다)
	 */
	public record Motion(double backstepSeconds, double holdSeconds, double backstep, double dashSpeed, double dashDistance,
			double hitWidth, double carryGap, double launchDistance) {
	}

	/**
	 * 이펙트 (파티클, 효과음만).
	 *
	 * @param windupSound   기 모으기 시작 소리 (주변에도 들림)
	 * @param peakSound     다 물러나고 멈춰 기다리기 시작할 때 소리 (기가 가장 강해지는 순간)
	 * @param windupColor   기 모으기 때 시전자에게 빨려 드는 빛 점 색 (0xRRGGBB)
	 * @param windupSparkle 기 모으기 때 반짝이 파티클
	 * @param dashSound     돌진 시작 소리
	 * @param starColor     빗자루 자리에 남는 별 잔상 색
	 * @param starRadius    별 잔상 크기 (블록)
	 * @param starTicks     별 잔상이 남는 틱
	 * @param trail         돌진 자리에 뿌리는 반짝이 (1블록당 개수)
	 * @param impact        대상에게 닿을 때 사방으로 튀는 파티클 (density = 개수)
	 * @param impactFlash   대상에게 닿을 때 가운데 번쩍임 (하나)
	 * @param impactSound   대상에게 닿을 때 소리
	 * @param launchSound   날려 보낼 때 짧게 터지는 소리
	 * @param launchBurst   날려 보낼 때 대상 자리에서 사방으로 터지는 파티클 (density = 개수)
	 */
	public record Effects(SoundLayers windupSound, SoundLayers peakSound, int windupColor, ParticleFx windupSparkle,
			SoundLayers dashSound, int starColor, double starRadius, int starTicks, ParticleFx trail,
			ParticleFx impact, ParticleFx impactFlash, SoundLayers impactSound, SoundLayers launchSound,
			ParticleFx launchBurst) {
	}

	/** 별 잔상을 몇 틱마다 하나씩 남기는지. */
	private static final int STAR_INTERVAL = 1;
	/** 빗자루 높이 (시전자 키 대비). */
	private static final double BROOM_HEIGHT_RATIO = 0.35;
	/** 떨어질 때 중력 (블록/틱², 바닐라 생명체와 같음). */
	private static final double GRAVITY = 0.08;
	private static final double DRAG = 0.98;
	private static final double EPSILON = 1.0E-6;

	/** 진행 중인 시전 (시전자 UUID). */
	private static final Map<UUID, Cast> ACTIVE = new HashMap<>();

	private final Motion motion;
	private final Effects effects;

	public GroundWingSkill(Motion motion, Effects effects) {
		this.motion = motion;
		this.effects = effects;
	}

	/**
	 * 시전자가 행동 불가 등에 걸렸을 때: 기 모으기나 돌진 중이면 바로 멈추고 붙잡은 대상도 놓아준다.
	 * (날려 보내기가 이미 시작됐으면 대상은 그대로 날아간다.)
	 */
	public static void interrupt(ServerPlayer player) {
		Cast cast = ACTIVE.get(player.getUUID());
		if (cast != null && cast.phase != Phase.LAUNCH) {
			cast.aborted = true;
			cast.finish(player);
		}
	}

	/**
	 * entity가 죽었을 때 (공통 사망 정리, {@link com.touhoumod.respawn.DeathCleanup}): 끌려가거나 날아가는 중이었으면
	 * 그 시전의 강제 이동 목록에서 바로 빼고 풀어 준다 (시전자의 돌진은 그대로 계속된다).
	 * 시전자 본인이면 기 모으기나 돌진을 멈추고 붙잡은 대상을 모두 놓아준다.
	 */
	public static void forget(LivingEntity entity) {
		for (Cast cast : List.copyOf(ACTIVE.values())) {
			cast.drop(entity);
		}
		if (entity instanceof ServerPlayer player) {
			interrupt(player);
		}
	}

	@Override
	public boolean canStart(ServerPlayer player) {
		return player.onGround() && !ACTIVE.containsKey(player.getUUID());
	}

	@Override
	public boolean busy(ServerPlayer player) {
		return ACTIVE.containsKey(player.getUUID());
	}

	@Override
	public boolean cooldownAfterAction() {
		return true;
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		if (!canStart(player) || player.isPassenger()) {
			return false;
		}
		Vec3 look = player.getLookAngle();
		Vec3 dir = new Vec3(look.x, 0.0, look.z);
		if (dir.lengthSqr() < 1.0E-6) {
			// 바로 위나 아래를 보고 있으면 몸이 향한 방향
			float yaw = player.getYRot() * ((float) Math.PI / 180.0f);
			dir = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
		}
		dir = dir.normalize();

		DashManager.stop(player);
		ModEffects.applyUntilRemoved(player, ModEffects.ACTION_LOCK); // 내부용 행동 제한 (버프창에 "행동 불가"로 보이지 않게)
		player.setNoGravity(true);
		player.setDeltaMovement(Vec3.ZERO);
		player.resetFallDistance();

		Cast cast = new Cast(context, dir);
		ACTIVE.put(player.getUUID(), cast);
		effects.windupSound().play(context.level(), player.position());
		SkillTasks.add(cast);
		return true;
	}

	// ===================== 진행 =====================

	private enum Phase {
		WINDUP, DASH, LAUNCH
	}

	/** 끌려가거나 날아가는 대상 하나. */
	private static final class Carried {
		final LivingEntity entity;
		/** 시전자 기준 좌우 위치 (판정 폭 안에서 닿은 자리 그대로). */
		final double lateral;
		/** 플레이어면 붙잡힌 순간의 부활 횟수 (그 사이 부활했으면 놓아준다). */
		final int life;
		Vec3 position;
		/** 날려 보내기: 남은 수평 거리와 떨어지는 속도. */
		double launchLeft;
		double fallSpeed;
		boolean done;

		Carried(LivingEntity entity, double lateral) {
			this.entity = entity;
			this.lateral = lateral;
			this.life = Respawns.life(entity.getUUID());
			this.position = entity.position();
		}

		boolean valid(ServerLevel level) {
			return entity.isAlive() && entity.level() == level && !entity.isRemoved()
					&& !(entity instanceof ServerPlayer p && (p.isSpectator() || Respawns.life(p.getUUID()) != life));
		}
	}

	private final class Cast implements SkillTasks.Task {
		private final SkillContext context;
		private final ServerLevel level;
		private final UUID playerId;
		private final int life;
		private final Vec3 dir;
		private final Vec3 right;
		private final int backstepTicks;
		private final int windupTicks;
		private final double backstepPerTick;
		private final double dashPerTick;
		private final double launchPerTick;

		private Phase phase = Phase.WINDUP;
		private int age;
		private Vec3 position;
		private double dashLeft;
		private final List<Carried> carried = new ArrayList<>();
		private final Set<UUID> hit = new HashSet<>();
		private boolean casterReleased;
		private boolean aborted;

		Cast(SkillContext context, Vec3 dir) {
			this.context = context;
			this.level = context.level();
			ServerPlayer player = context.player();
			this.playerId = player.getUUID();
			this.life = Respawns.life(playerId);
			this.dir = dir;
			this.right = new Vec3(-dir.z, 0.0, dir.x);
			this.backstepTicks = Math.max(1, (int) Math.round(motion.backstepSeconds() * 20.0));
			this.windupTicks = backstepTicks + Math.max(0, (int) Math.round(motion.holdSeconds() * 20.0));
			this.backstepPerTick = motion.backstep() / backstepTicks;
			this.dashPerTick = motion.dashSpeed() / 20.0;
			this.launchPerTick = this.dashPerTick; // 날려 보내는 속도 = 항상 돌진 속도
			this.position = player.position();
			this.dashLeft = motion.dashDistance();
		}

		@Override
		public boolean tick(MinecraftServer server) {
			if (aborted) {
				return true;
			}
			age++;
			ServerPlayer player = server.getPlayerList().getPlayer(playerId);
			boolean casterOk = player != null && player.isAlive() && player.level() == level
					&& Respawns.life(playerId) == life && !player.isSpectator();
			if (!casterOk && phase != Phase.LAUNCH) {
				finish(player);
				return true;
			}

			switch (phase) {
				case WINDUP -> windup(player);
				case DASH -> dash(player);
				case LAUNCH -> {
					if (launch()) {
						finish(player);
						return true;
					}
				}
			}
			return false;
		}

		@Override
		public void cancel() {
			finish(level.getServer().getPlayerList().getPlayer(playerId));
		}

		// ---------- 1단계: 기 모으기 ----------

		private void windup(ServerPlayer player) {
			// 처음 backstepTicks 동안 뒤로 천천히 물러난다 (지형 따라감). 뒤가 벽에 막히면 그 자리에 멈출 뿐 취소되지 않고,
			// 얼마나 물러났든 기 모으기 시간(windupTicks)이 지나면 항상 돌진한다. 그 뒤로는 그 자리에서 기다린다
			Vec3 from = position;
			if (age <= backstepTicks) {
				position = DashManager.move(player, from, dir.reverse(), backstepPerTick, true, null).position();
			}
			placeCaster(player, position.subtract(from), false);

			// 기 모으기: 노란 빛 점이 몸 쪽으로 빨려 들고, 빗자루 앞에 반짝이. 멈춰서 기다리는 동안 가장 강하다
			boolean holding = age > backstepTicks;
			if (age == backstepTicks + 1) {
				effects.peakSound().play(level, position); // 다 물러나고 멈춘 순간
			}
			Vec3 center = position.add(0.0, player.getBbHeight() * 0.5, 0.0);
			int glows = holding ? 10 : 4;
			for (int i = 0; i < glows; i++) {
				Vec3 offset = new Vec3(level.getRandom().nextGaussian(), level.getRandom().nextGaussian() * 0.6,
						level.getRandom().nextGaussian()).normalize().scale(1.6);
				FxShapes.glow(level, center.add(offset), center, effects.windupColor(), 6, false);
			}
			FxShapes.converge(level, effects.windupSparkle(), position, dir, 1.2, 1.2, player.getBbHeight(),
					holding ? 6 : 2, 1.2, 6);
			if (holding) {
				// 몸을 감싸는 노란 빛 고리가 돈다
				double spin = age * 0.9;
				for (int i = 0; i < 8; i++) {
					double a = spin + i * Math.PI / 4.0;
					Vec3 p = center.add(Math.cos(a) * 0.9, 0.0, Math.sin(a) * 0.9);
					FxShapes.glow(level, p, p, effects.windupColor(), 2, false);
				}
			}

			if (age >= windupTicks) {
				phase = Phase.DASH;
				effects.dashSound().play(level, position);
				collect(player, position, position); // 돌진 시작 순간 바로 앞에 있는 대상
			}
		}

		// ---------- 2단계: 돌진 ----------

		private void dash(ServerPlayer player) {
			double want = Math.min(dashPerTick, dashLeft);
			Vec3 from = position;
			DashManager.Move step = DashManager.move(player, from, dir, want, true, null);
			double allowed = step.moved();

			// 끌려가는 대상 중 하나라도 벽에 막히면 그만큼만 간다
			carried.removeIf(c -> {
				if (c.valid(level)) {
					return false;
				}
				release(c);
				return true;
			});
			for (Carried c : carried) {
				allowed = Math.min(allowed, DashManager.move(c.entity, c.position, dir, allowed, true, null).moved());
			}
			if (allowed + EPSILON < step.moved()) {
				step = DashManager.move(player, from, dir, allowed, true, null);
			}
			position = step.position();
			dashLeft -= step.moved();
			for (Carried c : carried) {
				c.position = DashManager.move(c.entity, c.position, dir, step.moved(), true, null).position();
			}
			boolean finished = step.moved() + EPSILON < want || dashLeft <= EPSILON;

			placeCaster(player, finished ? Vec3.ZERO : dir.scale(Math.min(dashPerTick, dashLeft)), true);
			for (Carried c : carried) {
				placeCarried(c, finished ? Vec3.ZERO : dir.scale(dashPerTick));
			}
			drawTrail(player, from, position);
			collect(player, from, position);
			if (aborted) {
				return; // 타격 중에 시전자가 죽음
			}

			if (finished) {
				startLaunch(player);
			}
		}

		/** 이번 틱에 지나간 구간(from → to) 앞쪽 판정에 처음 닿은 상대를 붙잡는다. */
		private void collect(ServerPlayer player, Vec3 from, Vec3 to) {
			double reach = player.getBbWidth() * 0.5 + motion.carryGap() + 0.5; // 붙는 자리 + 대상 몸 절반 정도
			double swept = to.subtract(from).horizontalDistance();
			double depth = reach + swept;
			Vec3 bottomCenter = from.add(dir.scale(depth * 0.5));
			List<LivingEntity> targets = SkillTargets.inOrientedBox(level, player, bottomCenter, dir,
					motion.hitWidth(), depth, player.getBbHeight());
			float damage = context.skillDamage();
			for (LivingEntity target : targets) {
				if (!hit.add(target.getUUID())) {
					continue; // 한 번의 돌진에서 대상마다 한 번만
				}
				Vec3 at = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
				int lifeBefore = Respawns.life(target.getUUID());
				SkillTargets.hurt(context, target, damage);
				burst(effects.impact(), at, 0.45);
				FxShapes.point(level, effects.impactFlash(), at);
				effects.impactSound().play(level, at);
				if (aborted) {
					return; // 이 타격 때문에 시전자가 죽었다 (반격 등): 시전은 이미 정리됨
				}
				// 이 타격으로 죽었으면 붙잡지 않는다. 즉시 부활하는 플레이어는 이미 부활 포인트로 옮겨져 살아 있으므로
				// isAlive만으로는 알 수 없다: 부활 횟수가 바뀌었는지도 본다.
				if (!target.isAlive() || Respawns.life(target.getUUID()) != lifeBefore) {
					continue;
				}
				double half = motion.hitWidth() * 0.5;
				double lateral = Math.max(-half, Math.min(half, target.position().subtract(to).dot(right)));
				Carried c = new Carried(target, lateral);
				Stuns.apply(target);
				target.setNoGravity(true);
				// 시전자 앞에 붙는다 (그 자리가 막혀 있으면 지금 자리에서 그대로 끌려감)
				Vec3 slot = slot(player, target, to, lateral);
				if (DashManager.fitsAt(target, slot)) {
					c.position = slot;
				}
				carried.add(c);
				placeCarried(c, dir.scale(dashPerTick));
			}
		}

		/** 끌려가는 대상이 붙는 자리 (발 위치): 시전자 앞 carryGap, 시전자와 같은 높이. */
		private Vec3 slot(ServerPlayer player, LivingEntity target, Vec3 casterFeet, double lateral) {
			double gap = Math.max(motion.carryGap(), player.getBbWidth() * 0.5 + target.getBbWidth() * 0.5 + 0.05);
			return casterFeet.add(dir.scale(gap)).add(right.scale(lateral));
		}

		// ---------- 3단계: 날려 보내기 ----------

		private void startLaunch(ServerPlayer player) {
			releaseCaster(player);
			phase = Phase.LAUNCH;
			if (carried.isEmpty()) {
				return;
			}
			for (Carried c : carried) {
				c.launchLeft = motion.launchDistance();
				c.fallSpeed = 0.0;
				Vec3 at = c.position.add(0.0, c.entity.getBbHeight() * 0.5, 0.0);
				burst(effects.launchBurst(), at, 0.3);
			}
			effects.launchSound().play(level, carried.get(0).position);
		}

		/** @return 모든 대상이 다 날아갔으면 true */
		private boolean launch() {
			boolean all = true;
			for (Carried c : carried) {
				if (c.done) {
					continue;
				}
				if (!c.valid(level)) {
					release(c);
					continue;
				}
				Vec3 from = c.position;
				// 수평: 지형 따라 밀려남, 벽에 막히면 끝
				double want = Math.min(launchPerTick, c.launchLeft);
				DashManager.Move step = DashManager.move(c.entity, from, dir, want, true, null);
				c.launchLeft -= step.moved();
				Vec3 pos = step.position();
				// 수직: 발밑이 비었으면 떨어진다 (높은 곳을 벗어나면 그대로 떨어짐)
				double drop = DashManager.freeDrop(c.entity, pos, 4.0);
				if (drop > EPSILON) {
					c.fallSpeed = (c.fallSpeed + GRAVITY) * DRAG;
					pos = pos.add(0.0, -Math.min(c.fallSpeed, drop), 0.0);
				} else {
					c.fallSpeed = 0.0;
				}
				c.position = pos;
				boolean ended = step.moved() + EPSILON < want || c.launchLeft <= EPSILON;
				placeCarried(c, ended ? new Vec3(0.0, -c.fallSpeed, 0.0)
						: dir.scale(Math.min(launchPerTick, c.launchLeft)).add(0.0, -c.fallSpeed, 0.0));
				FxShapes.line(level, effects.trail(), from.add(0.0, c.entity.getBbHeight() * 0.5, 0.0),
						pos.add(0.0, c.entity.getBbHeight() * 0.5, 0.0));
				if (ended) {
					release(c); // 밀려나는 게 끝나는 순간 행동 불가가 풀린다 (공중이면 이어서 떨어진다)
				} else {
					all = false;
				}
			}
			return all;
		}

		// ---------- 위치, 상태 ----------

		/** 시전자를 position으로 옮긴다 (시선은 건드리지 않음). velocity는 다음 틱에 갈 만큼 (부드럽게 보이게). */
		private void placeCaster(ServerPlayer player, Vec3 velocity, boolean dashing) {
			// 위치만 서버가 정하고 시선은 그대로 (시야는 자유롭게 돌릴 수 있고, 돌진 방향은 시작할 때 고정됨)
			player.connection.teleport(new PositionMoveRotation(position, dashing ? velocity : Vec3.ZERO, 0.0f, 0.0f),
					Relative.ROTATION);
			player.resetFallDistance();
			player.needsSync = true;
		}

		private void placeCarried(Carried c, Vec3 velocity) {
			LivingEntity e = c.entity;
			if (e instanceof ServerPlayer p) {
				// 위치만 서버가 정하고 시선은 그대로 (행동 불가여도 시야는 돌릴 수 있다)
				p.connection.teleport(new PositionMoveRotation(c.position, velocity, 0.0f, 0.0f), Relative.ROTATION);
			} else {
				e.setPos(c.position);
				e.setDeltaMovement(Vec3.ZERO); // 몹 스스로의 물리 이동이 겹치지 않게
			}
			e.resetFallDistance();
			e.needsSync = true;
		}

		/** 빗자루가 지나간 자리에 노란 별 잔상과 반짝이. */
		private void drawTrail(ServerPlayer player, Vec3 from, Vec3 to) {
			double h = player.getBbHeight() * BROOM_HEIGHT_RATIO;
			Vec3 a = from.add(0.0, h, 0.0);
			Vec3 b = to.add(0.0, h, 0.0);
			FxShapes.line(level, effects.trail(), a, b);
			if (age % STAR_INTERVAL == 0) {
				drawStar(a.add(b).scale(0.5));
			}
		}

		/** 진행 방향에 수직인 평면에 다섯 꼭짓점 별 (한붓 그리기 선 5개). */
		private void drawStar(Vec3 center) {
			double r = effects.starRadius();
			double spin = age * 0.6;
			Vec3[] points = new Vec3[5];
			for (int i = 0; i < 5; i++) {
				double angle = spin + i * Math.PI * 2.0 / 5.0;
				points[i] = center.add(right.scale(Math.cos(angle) * r)).add(0.0, Math.sin(angle) * r, 0.0);
			}
			for (int i = 0; i < 5; i++) {
				Vec3 p = points[i];
				Vec3 q = points[(i + 2) % 5];
				int dots = 4;
				for (int k = 0; k < dots; k++) {
					Vec3 dot = p.add(q.subtract(p).scale(k / (double) dots));
					FxShapes.glow(level, dot, dot, effects.starColor(), effects.starTicks(), false);
				}
			}
		}

		/** at에서 사방으로 튀는 입자 (fx.density()개, 속력 speed). */
		private void burst(ParticleFx fx, Vec3 at, double speed) {
			if (fx.isNone()) {
				return;
			}
			int count = (int) Math.round(fx.density());
			for (int i = 0; i < count; i++) {
				Vec3 v = new Vec3(level.getRandom().nextGaussian(), level.getRandom().nextGaussian() * 0.6,
						level.getRandom().nextGaussian()).normalize().scale(speed);
				FxShapes.moving(level, fx, at, v);
			}
		}

		/** entity를 강제 이동 목록에서 바로 빼고 풀어 준다. */
		void drop(LivingEntity entity) {
			carried.removeIf(c -> {
				if (c.entity != entity) {
					return false;
				}
				release(c);
				return true;
			});
		}

		private void release(Carried c) {
			if (c.done) {
				return;
			}
			c.done = true;
			c.entity.setNoGravity(false);
			Stuns.release(c.entity);
		}

		private void releaseCaster(ServerPlayer player) {
			if (casterReleased) {
				return;
			}
			casterReleased = true;
			if (player != null) {
				player.removeEffect(ModEffects.ACTION_LOCK);
				player.setNoGravity(false);
			}
		}

		/** 시전을 끝낸다: 시전자와 남은 대상을 모두 풀어 준다. */
		private void finish(ServerPlayer player) {
			releaseCaster(player);
			for (Carried c : carried) {
				release(c);
			}
			ACTIVE.remove(playerId, this);
		}
	}
}
