package com.touhoumod.skill.shield;

import com.touhoumod.network.ModNetworking;
import com.touhoumod.network.ShieldCutPayload;
import com.touhoumod.skill.fx.SoundFx;
import com.touhoumod.skill.fx.UltimateFx;
import com.touhoumod.team.Relations;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * 투사체와 레이저를 막는 방패 (공통). 세워진 방패 목록과, 공격이 방패에 막혔는지 묻는 함수들.
 * 방패를 세운 사람의 아군이 아닌 모든 사람의 공격을 막고, 아군과 본인의 공격은 통과시킨다.
 *
 * <p><b>새 투사체, 레이저를 만들 때</b>
 * <ul>
 *   <li>{@code Projectiles.launch}나 {@code GunSkill}로 쏘면 저절로 막힌다.</li>
 *   <li>위치를 직접 계산하는 투사체는 매 틱 지나간 구간을 {@link #firstHit}으로 확인하고, 막히면 거기서 없앤다.</li>
 *   <li>굵은 레이저나 큰 검기는 {@link #cutsFor}(레이저) 또는 {@link #approaching}(날아가는 것)으로 막는 방패를 찾아,
 *       맞은 대상을 {@link #exposed}로 한 번 더 거르고, {@link #sendCuts}로 클라이언트에 알린다. 클라이언트 이펙트는
 *       {@code ClientEffect#cuts()}로 같은 부분을 지운다.</li>
 *   <li>벽에 막히는 공격은 {@code level.clip} 대신 {@code KeystonePillars.clip}을 쓴다 (텐시의 돌기둥에도 막히게).</li>
 *   <li>위치를 지정하는 공격(하타테 스킬 등)과 몸으로 하는 돌진은 막지 않는다: 아무것도 부르지 않으면 된다.</li>
 * </ul>
 */
public final class ProjectileShields {
	/** 막을 때 소리와, 같은 방패에서 소리를 다시 내기까지의 틱. */
	private static final SoundFx BLOCK_SOUND = SoundFx.of(net.minecraft.sounds.SoundEvents.SHIELD_BLOCK, 0.8f, 1.3f);
	private static final int BLOCK_SOUND_INTERVAL = 3;
	/** 대상의 몸이 가려졌는지 볼 때 몸을 나누는 간격 (블록). */
	private static final double SAMPLE_STEP = 0.1;

	/** 세워진 방패 하나. */
	public static final class Shield {
		private final ServerPlayer owner;
		private final ServerLevel level;
		private final int id;
		private ShieldPlane plane;
		/** 마지막 {@link #moveTo}에서 움직인 거리. */
		private Vec3 moved = Vec3.ZERO;
		private int lastSound = Integer.MIN_VALUE / 2;

		private Shield(int id, ServerPlayer owner, ServerLevel level, ShieldPlane plane) {
			this.id = id;
			this.owner = owner;
			this.level = level;
			this.plane = plane;
		}

		public ShieldPlane plane() {
			return plane;
		}

		/** 방패를 옮긴다. 움직이는 방패는 매 틱 한 번 불러야 한다 (멈춰 있어도): 옮긴 만큼 투사체 판정에 반영된다. */
		public void moveTo(Vec3 bottom) {
			moved = bottom.subtract(plane.bottom());
			plane = plane.at(bottom);
		}

		private boolean blocks(Entity shooter) {
			return shooter != owner && (shooter == null || !Relations.isAlly(shooter, owner));
		}
	}

	private static final List<Shield> SHIELDS = new ArrayList<>();

	private ProjectileShields() {
	}

	/** @param id 방패를 그리는 이펙트 번호 */
	public static Shield add(int id, ServerPlayer owner, ShieldPlane plane) {
		Shield shield = new Shield(id, owner, owner.level(), plane);
		SHIELDS.add(shield);
		return shield;
	}

	public static void remove(Shield shield) {
		SHIELDS.remove(shield);
	}

	public static void clear() {
		SHIELDS.clear();
	}

	// ---------- 작은 투사체 (총알, 매직 미사일, 밧줄) ----------

	/**
	 * from → to로 움직인 투사체가 방패에 막힌 지점 (안 막혔으면 null). 막혔으면 튕기는 소리와 불꽃도 낸다.
	 *
	 * @param half 투사체 크기의 반 (블록). 가장자리에 스쳐도 막힌다
	 */
	public static Vec3 firstHit(ServerLevel level, Entity shooter, Vec3 from, Vec3 to, double half) {
		if (SHIELDS.isEmpty()) {
			return null;
		}
		Shield nearest = null;
		double best = Double.MAX_VALUE;
		for (Shield shield : SHIELDS) {
			if (shield.level != level || !shield.blocks(shooter)) {
				continue;
			}
			// 방패가 앞으로 나온 만큼 투사체 바로 앞을 건너뛰지 않게, 방패에서 본 움직임으로 검사한다
			double t = shield.plane.cross(from.add(shield.moved), to, half);
			if (t >= 0.0 && t < best) {
				best = t;
				nearest = shield;
			}
		}
		if (nearest == null) {
			return null;
		}
		Vec3 at = from.add(nearest.moved).lerp(to, best);
		spark(nearest, at);
		return at;
	}

	/** 방패에 막힌 지점(end)에서 끝난 투사체가, 방패 바로 뒤에 붙어 있는 대상까지 건드리지 않게 거르는 조건. */
	public static boolean behindShield(ServerLevel level, Entity shooter, LivingEntity target, Vec3 end) {
		for (Shield shield : SHIELDS) {
			if (shield.level == level && shield.blocks(shooter) && Math.abs(shield.plane.ahead(end)) < 1.0E-3
					&& shield.plane.ahead(target.getBoundingBox().getCenter()) < 0.0) {
				return true;
			}
		}
		return false;
	}

	private static void spark(Shield shield, Vec3 at) {
		int now = shield.level.getServer().getTickCount();
		if (now - shield.lastSound >= BLOCK_SOUND_INTERVAL) {
			shield.lastSound = now;
			BLOCK_SOUND.play(shield.level, at);
		}
		UltimateFx.particles(shield.level, ParticleTypes.ELECTRIC_SPARK, true, at.x, at.y, at.z, 4, 0.08, 0.08, 0.08, 0.25);
	}

	// ---------- 큰 공격 (레이저, 검기) ----------

	/** start에서 direction으로 뻗는 굵은 레이저를 막는 방패들. */
	public static List<ShieldCut> cutsFor(ServerLevel level, Entity shooter, Vec3 start, Vec3 direction,
			double radius, double length) {
		AABB area = new AABB(start, start.add(direction.scale(length))).inflate(radius);
		List<ShieldCut> cuts = new ArrayList<>();
		for (Shield shield : SHIELDS) {
			if (stops(shield, level, shooter, direction, area)) {
				cuts.add(new ShieldCut(shield.id, shield.plane, 0.0));
				spark(shield, shield.plane.bottom().add(0.0, shield.plane.height() / 2.0, 0.0));
			}
		}
		return cuts;
	}

	/**
	 * 나란히 나아가지 않고 퍼지는 큰 공격(텐시 비상천)을 막는 방패들. 가려진 부분은 줄기마다 {@link ShieldCut#hidden}이나
	 * {@link ShieldCut#reach}에 그 줄기의 방향과 거리를 넣어 구한다.
	 *
	 * @param crosses 공격의 줄기 중 하나라도 이 판의 앞면을 뚫고 지나가는지
	 */
	public static List<ShieldCut> cutsFor(ServerLevel level, Entity shooter, Predicate<ShieldPlane> crosses) {
		List<ShieldCut> cuts = new ArrayList<>();
		for (Shield shield : SHIELDS) {
			if (shield.level == level && shield.blocks(shooter) && crosses.test(shield.plane)) {
				cuts.add(new ShieldCut(shield.id, shield.plane, 0.0));
				spark(shield, shield.plane.bottom().add(0.0, shield.plane.height() / 2.0, 0.0));
			}
		}
		return cuts;
	}

	/** 날아가는 큰 공격이 곧 지나갈 자리(area)에 있는, 아직 cuts에 없는 방패들을 cuts에 더한다. @return 새로 더한 것 */
	public static List<ShieldCut> approaching(ServerLevel level, Entity shooter, Vec3 direction, AABB area,
			double traveled, List<ShieldCut> cuts) {
		List<ShieldCut> added = new ArrayList<>();
		for (Shield shield : SHIELDS) {
			if (stops(shield, level, shooter, direction, area)
					&& cuts.stream().noneMatch(cut -> cut.shieldId() == shield.id)) {
				added.add(new ShieldCut(shield.id, shield.plane, traveled));
				spark(shield, shield.plane.bottom().add(0.0, shield.plane.height() / 2.0, 0.0));
			}
		}
		cuts.addAll(added);
		return added;
	}

	private static boolean stops(Shield shield, ServerLevel level, Entity shooter, Vec3 direction, AABB area) {
		return shield.level == level && shield.blocks(shooter) && direction.dot(shield.plane.forward()) < 0.0
				&& shield.plane.bounds().inflate(0.01).intersects(area);
	}

	/**
	 * 큰 공격에 맞은 대상의 몸 중, 방패에 가려지지 않고 공격에 닿는 부분이 있는지.
	 *
	 * @param inside 몸의 한 점이 공격 범위 안인지
	 * @param hidden 그 점까지 오는 길이 방패에 막혔는지
	 */
	public static boolean exposed(LivingEntity target, Predicate<Vec3> inside, Predicate<Vec3> hidden) {
		boolean[] anyHidden = new boolean[1];
		boolean open = anyPoint(target, p -> {
			if (hidden.test(p)) {
				anyHidden[0] = true;
				return false;
			}
			return inside.test(p);
		});
		return open || !anyHidden[0]; // 가려진 곳이 전혀 없으면 원래 판정(스치기만 해도 맞음) 그대로
	}

	/** 대상의 몸을 {@link #SAMPLE_STEP} 간격으로 나눈 점 중 하나라도 test를 만족하는지. */
	public static boolean anyPoint(LivingEntity target, Predicate<Vec3> test) {
		AABB box = target.getBoundingBox();
		int nx = steps(box.getXsize());
		int ny = steps(box.getYsize());
		int nz = steps(box.getZsize());
		for (int i = 0; i <= nx; i++) {
			for (int j = 0; j <= ny; j++) {
				for (int k = 0; k <= nz; k++) {
					if (test.test(new Vec3(box.minX + box.getXsize() * i / nx, box.minY + box.getYsize() * j / ny,
							box.minZ + box.getZsize() * k / nz))) {
						return true;
					}
				}
			}
		}
		return false;
	}

	private static int steps(double size) {
		return Math.max(1, (int) Math.ceil(size / SAMPLE_STEP));
	}

	/** 클라이언트가 castId 이펙트에서 같은 부분을 지우게 알린다. */
	public static void sendCuts(ServerLevel level, Vec3 pos, int castId, List<ShieldCut> cuts) {
		if (!cuts.isEmpty()) {
			ModNetworking.sendAround(level, pos, new ShieldCutPayload(castId, List.copyOf(cuts)));
		}
	}
}
