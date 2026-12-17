package com.touhoumod.skill.fx;

import com.touhoumod.network.UltimateTitlePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 궁극기 이름 표시 (공통). 궁극기를 쓰는 순간 시전자 화면 가운데 아래쪽에 이름이 크게 떴다가 사라진다.
 *
 * <ul>
 *   <li>{@link com.touhoumod.item.SkillItem}이 궁극기를 쓸 때마다 자동으로 부른다: 새 궁극기는 아이템 이름(번역)만
 *       정하면 된다.</li>
 *   <li>컷신이 이름을 띄우면({@link Cutscenes#play}) 그 사용에서는 따로 띄우지 않는다 (두 번 뜨지 않게).
 *       컷신이 없거나 컷신 설정이 꺼져 있으면 이것이 띄운다.</li>
 *   <li>두 번 눌러 쓰는 궁극기는 처음 누를 때만 ({@link com.touhoumod.skill.Skill#isFollowUpUse}).</li>
 * </ul>
 */
public final class UltimateTitles {
	/** 이번 서버 틱에 컷신(이름 포함)을 보낸 플레이어 → 그 틱. */
	private static final Map<UUID, Integer> CUTSCENE_SENT = new HashMap<>();

	private UltimateTitles() {
	}

	/** 컷신이 시전자에게 이름을 띄웠다 ({@link Cutscenes#play}가 부른다). */
	static void cutsceneShown(ServerPlayer player) {
		CUTSCENE_SENT.put(player.getUUID(), player.level().getServer().getTickCount());
	}

	/** 궁극기를 썼다: 이번 사용에서 컷신이 이름을 띄우지 않았으면 이름을 띄운다. */
	public static void show(ServerPlayer player, String titleKey) {
		Integer tick = CUTSCENE_SENT.remove(player.getUUID());
		if (tick != null && tick == player.level().getServer().getTickCount()) {
			return; // 컷신이 이미 띄웠다
		}
		UltimateTitlePayload payload = new UltimateTitlePayload(titleKey);
		if (ServerPlayNetworking.canSend(player, payload.type())) {
			ServerPlayNetworking.send(player, payload);
		}
	}
}
