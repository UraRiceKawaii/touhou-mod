package com.touhoumod.skill;

import com.touhoumod.effect.ModEffects;
import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.skill.fx.ShieldVisual;
import com.touhoumod.skill.fx.SoundLayers;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 방어 태세 (유지형 스킬, {@link SkillTiming#channel}): 누르고 있는 동안 받는 모든 데미지가 줄어든다.
 *
 * <ul>
 *   <li>유지하는 동안 "방어 태세"({@link ModEffects#DEFENSE_STANCE})가 걸린다. 데미지는 방어구 계산 전에
 *       {@code damageTaken} 비율로 줄어든다 (GuardDamageMixin). 낙하 등 공격자가 없는 데미지도 줄어든다.</li>
 *   <li>실제로 데미지를 받을 때마다 막는 소리 (시전자에게 크고 또렷하게, 주변에도 들림).</li>
 *   <li>유지 중 이동 제한은 {@link SkillTiming}이 정한다 (모미지는 느리게 걷기만). 시야는 자유, 점령 시도 불가, 일반 데미지로는 안 끊기고 CC에 걸리면 끊긴다 (유지형 스킬 공통 규칙).</li>
 *   <li>몸 앞의 방패({@link ShieldVisual})는 클라이언트가 그린다: 방어 태세를 가진 엔티티는 {@code StatusMarkers}가
 *       모든 클라이언트에 알려 주므로 따로 보낼 것이 없다. 데미지를 받을 때 방패가 흔들리는 것도 클라이언트가 피격
 *       애니메이션을 보고 그린다.</li>
 * </ul>
 */
public final class DefenseStanceSkill implements Skill {
	/**
	 * 이펙트 설정.
	 *
	 * @param shield     몸 앞의 방패 (클라이언트가 그림)
	 * @param startSound 유지 시작 소리
	 * @param blockSound 데미지를 받을 때마다 나는 막는 소리
	 */
	public record Effects(ShieldVisual shield, SoundLayers startSound, SoundLayers blockSound) {
	}

	/** "방어 태세"를 한 번 걸 때의 지속 시간 (초). 매 틱 다시 걸어서 유지하는 동안 끊기지 않는다 (나가도 남지 않게 짧게). */
	private static final double MARK_SECONDS = 0.3;

	/** 지금 방어 태세 중인 플레이어 → 그 스킬. */
	private static final Map<UUID, DefenseStanceSkill> ACTIVE = new HashMap<>();
	/** 방어 태세의 방패 모습 (클라이언트가 그릴 때 쓴다). 방어 태세는 한 가지 모습만 쓴다. */
	private static ShieldVisual shieldVisual;

	private final float damageTaken;
	private final Effects fx;

	/**
	 * @param damageTaken 받는 데미지 비율 (0.2 = 80% 감소)
	 */
	public DefenseStanceSkill(double damageTaken, Effects fx) {
		this.damageTaken = (float) damageTaken;
		this.fx = fx;
		FxVisual.register(fx.shield());
		if (shieldVisual != null && !shieldVisual.equals(fx.shield())) {
			throw new IllegalStateException("방어 태세 방패 모습은 하나만 쓸 수 있음: " + fx.shield().id());
		}
		shieldVisual = fx.shield();
	}

	/** 방어 태세의 방패 모습. 방어 태세 스킬이 없으면 null. */
	public static ShieldVisual shieldVisual() {
		return shieldVisual;
	}

	public static void register() {
		// 실제로 데미지를 받았을 때만 막는 소리 (무적 시간에 무시된 데미지는 소리 없음)
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, taken, blocked) -> {
			if (entity instanceof ServerPlayer player && player.hasEffect(ModEffects.DEFENSE_STANCE)) {
				DefenseStanceSkill skill = ACTIVE.get(player.getUUID());
				if (skill != null) {
					skill.fx.blockSound().playLoudTo(player);
				}
			}
		});
	}

	/** 방어 태세 중 받는 데미지 비율 (방어 태세가 아니면 1). GuardDamageMixin이 쓴다. */
	public static float damageTakenMultiplier(LivingEntity entity) {
		DefenseStanceSkill skill = ACTIVE.get(entity.getUUID());
		return skill == null ? 1.0f : skill.damageTaken;
	}

	@Override
	public void describe(SkillDescription description) {
		description.text((1.0 - damageTaken) * 100.0);
	}

	@Override
	public boolean use(SkillContext context) {
		ServerPlayer player = context.player();
		ACTIVE.put(player.getUUID(), this);
		ModEffects.apply(player, ModEffects.DEFENSE_STANCE, MARK_SECONDS);
		fx.startSound().play(context.level(), player.position());
		return true;
	}

	@Override
	public void channelTick(SkillContext context, int age) {
		ServerPlayer player = context.player();
		ACTIVE.put(player.getUUID(), this);
		ModEffects.apply(player, ModEffects.DEFENSE_STANCE, MARK_SECONDS);
	}

	@Override
	public void channelEnd(ServerPlayer player) {
		ACTIVE.remove(player.getUUID());
		player.removeEffect(ModEffects.DEFENSE_STANCE);
	}
}
