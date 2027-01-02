package com.touhoumod.skill.fx;

import com.touhoumod.TouhouMod;
import com.mojang.serialization.Codec;
import com.touhoumod.network.CutscenePayload;
import com.touhoumod.item.SkillItem;
import com.touhoumod.skill.SkillContext;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 궁극기 카메라 연출 보내기와 플레이어별 연출 설정 (/touhou settings cutscene on|off). 점령 시점({@link com.touhoumod.zone.CaptureView})도 이 설정을 따른다.
 * 설정은 플레이어마다 저장되고 (재접속, 사망 후에도 유지) 기본값은 켜짐.
 */
public final class Cutscenes {
	private static final AttachmentType<Boolean> ENABLED = AttachmentRegistry.create(
			TouhouMod.id("cutscene_enabled"),
			builder -> builder.persistent(Codec.BOOL).copyOnDeath());

	private Cutscenes() {
	}

	public static void init() {
		// 클래스 로딩으로 attachment 타입을 등록한다.
	}

	/** 이 플레이어가 궁극기 카메라 연출을 보는지 (기본 켜짐). */
	public static boolean enabled(Player player) {
		Boolean value = player.getAttached(ENABLED);
		return value == null || value;
	}

	public static void setEnabled(Player player, boolean enabled) {
		player.setAttached(ENABLED, enabled);
	}

	/** 화면에 띄울 궁극기 이름 (상태에 따라 바뀌는 궁극기 포함). */
	private static String title(SkillContext context) {
		String key = context.stack().getItem().getDescriptionId();
		return context.stack().getItem() instanceof SkillItem item ? item.skill().titleKey(context.player(), key) : key;
	}

	/**
	 * 시전자에게만 연출 시작 패킷을 보낸다 (설정이 꺼져 있거나 모드가 없으면 보내지 않음).
	 *
	 * @param cutscene    연출 (null이면 아무것도 안 함)
	 * @param castId      스킬 이펙트의 시전 번호 (취소 패킷이 연출도 끝낸다)
	 * @param chargeTicks 시전 시간 (틱). 발사 순간 1인칭으로 돌아온다
	 * @param direction   스킬 방향
	 */
	public static void play(SkillContext context, Cutscene cutscene, int castId, int chargeTicks, Vec3 direction) {
		play(context, cutscene, castId, chargeTicks, direction, null);
	}

	/** @param anchor 로컬 좌표의 원점을 시전자 대신 둘 곳 (도착 지점 등). null이면 시전자의 발 */
	public static void play(SkillContext context, Cutscene cutscene, int castId, int chargeTicks, Vec3 direction,
			Vec3 anchor) {
		send(context, cutscene, castId, chargeTicks, direction, anchor, List.of());
	}

	/** 한 궁극기의 이어지는 장면: 이름은 처음에 이미 띄웠으므로 다시 띄우지 않는다. */
	public static void playUntitled(SkillContext context, Cutscene cutscene, int castId, int ticks, Vec3 direction,
			Vec3 anchor) {
		if (cutscene != null && enabled(context.player())) {
			CutscenePayload payload = new CutscenePayload(castId, cutscene.id(), "", direction, ticks, anchor, List.of());
			if (ServerPlayNetworking.canSend(context.player(), payload.type())) {
				ServerPlayNetworking.send(context.player(), payload);
			}
		}
	}

	/** 둘째 장면({@link Cutscene.Scene})이 points를 모두 비추는 연출. */
	public static void playScene(SkillContext context, Cutscene cutscene, int castId, int chargeTicks, Vec3 direction,
			List<Vec3> points) {
		send(context, cutscene, castId, chargeTicks, direction, null, points);
	}

	private static void send(SkillContext context, Cutscene cutscene, int castId, int chargeTicks, Vec3 direction,
			Vec3 anchor, List<Vec3> points) {
		ServerPlayer player = context.player();
		if (cutscene == null || !enabled(player)) {
			return;
		}
		CutscenePayload payload = new CutscenePayload(castId, cutscene.id(),
				title(context), direction, chargeTicks, anchor, points);
		if (ServerPlayNetworking.canSend(player, payload.type())) {
			ServerPlayNetworking.send(player, payload);
			UltimateTitles.cutsceneShown(player); // 이름은 컷신이 띄우므로 공통 이름 표시는 생략
		}
	}
}
