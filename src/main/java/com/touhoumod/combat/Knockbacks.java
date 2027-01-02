package com.touhoumod.combat;

import com.touhoumod.util.Ticks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * 넉백 규칙. 플레이어의 공격은 피격 무적 시간을 무시하므로({@code mixin/PlayerAttackCooldownMixin}), 넉백은 여기서 따로 정한다.
 *
 * <ul>
 *   <li><b>평타 넉백</b> (기본 넉백, 달리며 때릴 때의 추가 넉백, 넉백 마법 부여, 휩쓸기 넉백 모두):
 *       공격 게이지가 {@link #MELEE_MIN_CHARGE} 이상 찼을 때만 들어간다. 덜 찬 평타는 데미지만 들어간다.
 *       맞는 대상마다 평타 넉백을 한 번 받으면 {@link #MELEE_COOLDOWN_SECONDS}초 동안 다른 평타 넉백을 받지 않는다.
 *       때린 사람이 달라도 같은 쿨타임을 쓴다. 넉백만 막고 데미지는 그대로 들어간다.</li>
 *   <li><b>평타가 아닌 플레이어의 데미지</b> (총알, 스킬, 궁극기): 맞은 사람의 움직임에 아무 영향이 없다. 밀려나지 않고,
 *       느려지지 않고, 달리기와 점프도 그대로다. 넉백을 받지 못한 평타도 같다. 데미지를 주는 방법과 상관없이
 *       {@code mixin/DefaultKnockbackMixin} 한 곳에서 막으므로 새 캐릭터에도 저절로 적용된다.</li>
 *   <li>스킬 효과로 밀거나 끌어당기는 강제 이동(그라운드 윙, 캐치 앤드 로즈 등)은 넉백이 아니라 직접 옮기는 것이라
 *       이 규칙과 상관없다.</li>
 *   <li>그 밖의 데미지(몹의 공격, 환경 데미지 등)는 바닐라 넉백 그대로.</li>
 * </ul>
 *
 * <p>상태는 서버 스레드에서만 쓴다 (평타 처리는 클라이언트에서도 불리지만 그쪽은 바닐라 그대로 둔다).
 */
public final class Knockbacks {
	// ---- 바꾸기 쉬운 설정 ----

	/** 평타 넉백 쿨타임(초). 맞는 대상 기준, 때린 사람과 상관없이. */
	public static final double MELEE_COOLDOWN_SECONDS = 0.5;
	/** 평타 넉백이 들어가는 최소 공격 게이지 (0~1). */
	public static final float MELEE_MIN_CHARGE = 0.9f;
	/** 평타 기본 넉백 세기 (바닐라 0.4). */
	public static final double MELEE_BASE_STRENGTH = 0.4;
	/** 달리며 때릴 때 더해지는 넉백 세기 (바닐라 0.5). */
	public static final float MELEE_SPRINT_STRENGTH = 0.5f;
	/** 휩쓸기 공격으로 주변 대상이 받는 넉백 세기 (바닐라 0.4). */
	public static final double MELEE_SWEEP_STRENGTH = 0.4;

	// ---- 바닐라 값 (세기 비율 계산용, 바꾸지 말 것) ----

	/** 바닐라 기본 넉백 세기 ({@code LivingEntity.dealDefaultKnockback}). */
	public static final double VANILLA_BASE_STRENGTH = 0.4;
	/** 바닐라 달리기 추가 넉백 세기와 그 조건 게이지 ({@code Player.attack}). */
	public static final float VANILLA_SPRINT_STRENGTH = 0.5f;
	public static final float VANILLA_STRONG_CHARGE = 0.9f;

	private static final int MELEE_COOLDOWN_TICKS = Ticks.fromSeconds(MELEE_COOLDOWN_SECONDS);

	/** 대상 → 마지막으로 평타 넉백을 받은 서버 틱. */
	private static final Map<UUID, Integer> LAST_MELEE_KNOCKBACK = new HashMap<>();

	/** 지금 처리 중인 평타 (없으면 null). 평타 도중 다른 평타가 불리면 잠깐 바꿨다 되돌린다. */
	private static Melee current;
	/** 0보다 크면 스킬 데미지를 주는 중. */
	private static int skillDepth;

	private Knockbacks() {
	}

	/** 한 번의 평타. 대상마다 넉백을 줄지는 처음 물었을 때 정하고, 같은 평타 안에서는 그 답을 그대로 쓴다. */
	public static final class Melee {
		private final Player attacker;
		private final float charge;
		private final MinecraftServer server;
		private final Set<UUID> granted = new HashSet<>();
		private final Set<UUID> denied = new HashSet<>();

		private Melee(Player attacker, float charge, MinecraftServer server) {
			this.attacker = attacker;
			this.charge = charge;
			this.server = server;
		}

		public float charge() {
			return charge;
		}

		/** 이 평타로 target에게 넉백을 줄 수 있는지. 처음 허락할 때 target의 평타 넉백 쿨타임이 시작된다. */
		public boolean allows(Entity target) {
			UUID id = target.getUUID();
			if (granted.contains(id)) {
				return true;
			}
			if (denied.contains(id)) {
				return false;
			}
			int now = server.getTickCount();
			Integer last = LAST_MELEE_KNOCKBACK.get(id);
			boolean ok = charge >= MELEE_MIN_CHARGE && (last == null || now - last >= MELEE_COOLDOWN_TICKS || now < last);
			if (ok) {
				pruneOld(now);
				LAST_MELEE_KNOCKBACK.put(id, now);
				granted.add(id);
			} else {
				denied.add(id);
			}
			return ok;
		}
	}

	/**
	 * 평타 하나를 처리한다 ({@code Player.attack}). charge는 평타 시작 때의 공격 게이지.
	 * 서버가 아니면 null (규칙 없이 바닐라).
	 */
	public static <T> T duringMelee(Player attacker, float charge, Supplier<T> attack) {
		MinecraftServer server = attacker.level().getServer();
		if (attacker.level().isClientSide() || server == null) {
			return attack.get();
		}
		Melee previous = current;
		current = new Melee(attacker, charge, server);
		try {
			return attack.get();
		} finally {
			current = previous;
		}
	}

	/** 스킬 데미지를 준다: 이 안에서 들어가는 데미지에는 기본 넉백이 없다. */
	public static <T> T duringSkillDamage(Supplier<T> hurt) {
		skillDepth++;
		try {
			return hurt.get();
		} finally {
			skillDepth--;
		}
	}

	/** 지금 attacker의 평타를 처리 중이면 그 평타 (스킬 데미지 중이면 null). */
	public static Melee meleeBy(Entity attacker) {
		Melee melee = current;
		return melee != null && skillDepth == 0 && melee.attacker == attacker ? melee : null;
	}

	/**
	 * 데미지에 딸린 기본 넉백의 세기 배율 ({@code LivingEntity.hurtServer} → dealDefaultKnockback).
	 * 0이면 넉백 없음, 1이면 바닐라 그대로.
	 */
	public static double defaultKnockbackScale(Entity target, DamageSource source) {
		if (!(source.getEntity() instanceof Player player) || target.level().isClientSide()) {
			return 1.0;
		}
		if (skillDepth > 0) {
			return 0.0; // 스킬, 총알: 기본 넉백 없음
		}
		Melee melee = meleeBy(player);
		if (melee == null) {
			return 0.0; // 평타가 아닌 플레이어 데미지도 모두 스킬로 본다
		}
		return melee.allows(target) ? MELEE_BASE_STRENGTH / VANILLA_BASE_STRENGTH : 0.0;
	}

	/**
	 * 이 데미지가 맞은 대상의 움직임을 바꿀 수 있는지 (넉백이 있는지).
	 *
	 * <p>바닐라는 데미지를 줄 때마다 서버가 아는 속도를 맞은 플레이어에게 보낸다({@code markHurt}). 플레이어의 이동은
	 * 클라이언트가 계산해서 서버가 아는 속도는 거의 0이므로, 넉백이 없어도 맞을 때마다 달리던 속도가 0이 된다.
	 * 그래서 넉백이 없는 데미지에는 이것도 보내지 않는다.
	 */
	public static boolean movesTarget(Entity target, DamageSource source) {
		return defaultKnockbackScale(target, source) > 0.0;
	}

	/** target이 바로 이번 틱에 평타 넉백을 받았는지 (그 속도는 이미 대상에게 보냈다). */
	public static boolean justKnocked(Entity target) {
		MinecraftServer server = target.level().getServer();
		Integer last = LAST_MELEE_KNOCKBACK.get(target.getUUID());
		return server != null && last != null && last == server.getTickCount();
	}

	/** 오래된 쿨타임 기록을 지운다. */
	private static void pruneOld(int now) {
		if (LAST_MELEE_KNOCKBACK.size() < 64) {
			return;
		}
		Iterator<Integer> it = LAST_MELEE_KNOCKBACK.values().iterator();
		while (it.hasNext()) {
			int last = it.next();
			if (now - last >= MELEE_COOLDOWN_TICKS || now < last) {
				it.remove();
			}
		}
	}
}
