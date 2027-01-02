package com.touhoumod.respawn;

import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.PlayerCharacterData;
import com.touhoumod.item.SkillItem;
import com.touhoumod.match.ModeState;
import com.touhoumod.race.Race;
import com.touhoumod.skill.Skill;
import com.touhoumod.skill.SkillCasts;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * 팀전 공통 규칙: <b>자기 팀 부활 구역 안에서는 스킬과 궁극기를 쓸 수 없다</b> (평타와 호시노의 보조권총은 가능).
 * 모든 캐릭터에 자동으로 적용된다. 캐릭터마다 따로 검사하지 말 것.
 *
 * <ul>
 *   <li>검사는 {@code SkillItem.use} 한 곳 (자원을 쓰기 전). 그 밖에서 발동하는 것(충전을 떼는 순간, 조준경 발사)도 {@link #deny}를 부른다.</li>
 *   <li>구역에서도 쓸 수 있는 스킬은 {@link Skill#usableInSpawnZone}으로 정한다 (천리안, 천무이행, 태세 변화, 르무엔의 조준).</li>
 *   <li>켠 채로 들어오면 바로 끝난다: 충전과 유지형은 공통으로 ({@link SkillCasts#endInSpawnZone}), 그 밖에 켜 두는 스킬은
 *       {@link Skill#endInSpawnZone}을 구현한다 (방어태세 강화, 휠체어, 카메라 모드, 집중 돌파 조준).</li>
 *   <li>항상 적용되는 패시브와 이미 걸린 시간제 버프는 그대로다.</li>
 *   <li>개인전과 레이싱에는 적용하지 않는다. 팀전이면 게임 시작 전에도 적용한다.</li>
 * </ul>
 */
public final class SpawnZoneRules {
	private SpawnZoneRules() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (player.isAlive() && applies(player)) {
					endActive(player);
				}
			}
		});
	}

	/** 지금 이 규칙이 적용되는 곳에 있는지. 판정은 서버가 하고, 클라이언트는 쓸 수 없는 스킬의 모션을 미리 막는 데만 쓴다. */
	public static boolean applies(Player player) {
		return !ModeState.of(player.level().isClientSide()).isFfa() && SpawnZones.inOwnArea(player)
				&& !Race.isRacing(player);
	}

	/** 부활 구역이라 이 스킬을 쓸 수 없는지. */
	public static boolean blocks(Player player, Skill skill) {
		return !skill.isPassive() && !skill.usableInSpawnZone() && applies(player);
	}

	/** 부활 구역이라 쓸 수 없으면 본인에게 알리고 true. */
	public static boolean deny(ServerPlayer player, Skill skill) {
		if (!blocks(player, skill)) {
			return false;
		}
		notify(player);
		return true;
	}

	/** "부활 구역에서는 사용할 수 없습니다"를 짧게 보여 준다 (액션바). */
	public static void notify(ServerPlayer player) {
		player.sendOverlayMessage(Component.translatable("message.touhoumod.spawn.no_skills"));
	}

	private static void endActive(ServerPlayer player) {
		boolean ended = SkillCasts.endInSpawnZone(player);
		CharacterDefinition character = PlayerCharacterData.get(player);
		if (character != null) {
			for (SkillItem item : character.skillItems()) {
				ended |= item.skill().endInSpawnZone(player);
			}
		}
		if (ended) {
			notify(player);
		}
	}
}
