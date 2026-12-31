package com.touhoumod.combat;

import com.touhoumod.character.PlayerCharacterData;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.mixin.AttackGaugeAccessor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/**
 * 평타 연타 금지 규칙. 캐릭터를 고른 플레이어에게만 적용되고, 고르지 않은 플레이어와 관전자는 바닐라 그대로.
 *
 * <ul>
 *   <li>공격 게이지가 완전히 찼을 때만 평타가 나간다. 덜 찼을 때의 좌클릭은 모션까지 모두 무시하고 게이지도 그대로 둔다.</li>
 *   <li>게이지는 <b>휘두를 때만</b> 0이 된다 (맞히든 빗나가든, 블록을 치든). 바닐라의 다른 초기화(아이템 교체, 버리기,
 *       우클릭, 블록 캐기)는 {@code mixin/BasicAttackGaugeMixin}이 막는다. 클라이언트와 서버의 게이지가 어긋나
 *       정상적인 평타가 씹히지 않게 하기 위해서이기도 하다.</li>
 *   <li>좌클릭을 누르고 있으면 게이지가 찰 때마다 휘두른다 ({@code client/mixin/BasicAttackInputMixin}).</li>
 *   <li>서버도 검사한다 ({@code mixin/BasicAttackServerMixin}). 핑이 흔들려 조금 일찍 도착한 평타는
 *       {@link #SERVER_GRACE_TICKS}틱까지 봐주고, 꽉 찬 평타와 똑같이 처리한다.</li>
 * </ul>
 */
public final class BasicAttacks {
	/** 서버가 게이지 검사에서 봐주는 틱 수 (2틱 = 0.1초). */
	public static final int SERVER_GRACE_TICKS = 2;

	private BasicAttacks() {
	}

	/** 이 플레이어에게 평타 규칙이 적용되는지. 클라이언트에서는 본인에게만 쓸 수 있다. */
	public static boolean applies(Player player) {
		return !player.isSpectator() && PlayerCharacterData.get(player) != null;
	}

	/** 지금 휘두를 수 있는지: 평타를 막는 효과가 없고, 게이지가 다 찼다 (graceTicks만큼 봐준다). */
	public static boolean canSwing(Player player, int graceTicks) {
		return !ModEffects.blocksAttack(player)
				&& gauge(player).touhoumod$getAttackTicks() + graceTicks >= player.getCurrentItemAttackStrengthDelay();
	}

	/** 게이지를 꽉 채운다. 봐준 평타의 데미지와 넉백이 줄지 않게, 때리기 직전에 서버가 부른다. */
	public static void fillGauge(Player player) {
		int full = Mth.ceil(player.getCurrentItemAttackStrengthDelay());
		if (gauge(player).touhoumod$getAttackTicks() < full) {
			gauge(player).touhoumod$setAttackTicks(full);
		}
	}

	/** 휘둘렀으므로 게이지를 0으로 되돌린다. */
	public static void spendGauge(Player player) {
		player.resetOnlyAttackStrengthTicker();
	}

	private static AttackGaugeAccessor gauge(Player player) {
		return (AttackGaugeAccessor) player;
	}
}
