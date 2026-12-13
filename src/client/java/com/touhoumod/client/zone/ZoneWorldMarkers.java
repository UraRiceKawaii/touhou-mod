package com.touhoumod.client.zone;

import com.touhoumod.client.fx.shape.GaugeShape;
import com.touhoumod.client.fx.shape.LightBeamShape;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.network.ZoneSyncPayload;
import com.touhoumod.skill.fx.FxShapes;
import com.touhoumod.team.ZoneTeam;
import com.touhoumod.zone.ZoneConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 점령지 월드 표시 (클라이언트): 기둥 위로 하늘까지 뻗는 빛기둥과, 그 위의 점령 게이지 / 소유 표시.
 * <ul>
 *   <li>빛기둥: 소유 팀 색 (중립 회색). 점령 시도 중에는 시도 팀 색으로 깜빡인다. 멀수록 조금 굵어진다.</li>
 *   <li>게이지: 점령 시도 중이면 시도 팀 색 게이지 바, 아니면 소유 팀 색 마름모. 보는 사람 쪽을 향하고,
 *       {@link ZoneConfig#GAUGE_FIXED_SIZE_DISTANCE}보다 멀면 화면에 보이는 크기가 유지되도록 커진다.</li>
 * </ul>
 * <ul>
 *   <li>이름 글자 (A, B, C): 기둥 꼭대기에서 {@link ZoneConfig#LABEL_ABOVE_PILLAR} 위 공중에 크게.
 *       색은 빛기둥과 같다. 벽, 블록 뒤에서는 가려지고, {@link ZoneConfig#LABEL_VIEW_DISTANCE} 안에서 보인다.
 *       (벽 너머로 보이는 것은 화면 거점 아이콘뿐.)</li>
 * </ul>
 * 빛기둥과 게이지는 {@link ZoneConfig#VIEW_DISTANCE} 안에서 보인다. 모든 수치는 {@link ZoneConfig}.
 * 화면 위의 거점 아이콘은 {@link ZoneWaypointHud}.
 */
public final class ZoneWorldMarkers {
	private ZoneWorldMarkers() {
	}

	public static void register() {
		FxRender.register(ZoneWorldMarkers::render);
	}

	private static void render(FxFrame frame) {
		List<ZoneSyncPayload.Entry> zones = ZoneClientState.zones();
		ClientLevel level = Minecraft.getInstance().level;
		if (zones.isEmpty() || level == null) {
			return;
		}
		double maxSqr = ZoneConfig.VIEW_DISTANCE * ZoneConfig.VIEW_DISTANCE;
		double skyY = level.getMaxY() + 1.0;
		frame.draw(FxLayer.GLOW, canvas -> {
			for (ZoneSyncPayload.Entry zone : zones) {
				Vec3 pillarTop = pillarTop(zone);
				Vec3 rel = pillarTop.subtract(frame.camera());
				double horizontalSqr = rel.x * rel.x + rel.z * rel.z;
				if (horizontalSqr > maxSqr) {
					continue;
				}
				drawBeam(canvas, rel, Math.sqrt(horizontalSqr), skyY - pillarTop.y, zone, frame.partialTick());
				drawGauge(canvas, rel, zone, frame.partialTick());
			}
		});
		double labelMaxSqr = ZoneConfig.LABEL_VIEW_DISTANCE * ZoneConfig.LABEL_VIEW_DISTANCE;
		for (ZoneSyncPayload.Entry zone : zones) {
			Vec3 rel = pillarTop(zone).subtract(frame.camera());
			if (rel.x * rel.x + rel.z * rel.z <= labelMaxSqr) {
				drawLabel(frame, rel, zone);
			}
		}
	}

	private static Vec3 pillarTop(ZoneSyncPayload.Entry zone) {
		return new Vec3(zone.center().getX() + 0.5, zone.center().getY() + 1.0 + ZoneConfig.PILLAR_HEIGHT,
				zone.center().getZ() + 0.5);
	}

	/**
	 * 이름 글자 (A, B, C): 기둥 꼭대기에서 {@link ZoneConfig#LABEL_ABOVE_PILLAR} 위 공중에 크게, 보는 사람 쪽을 향해.
	 * 색은 소유 팀 색 (중립 회색), 점령 시도 중이면 시도 팀 색과 부드럽게 오간다.
	 * {@link ZoneConfig#LABEL_FIXED_SIZE_DISTANCE}보다 멀면 커져서 화면 크기가 유지된다. 벽, 블록 뒤에서는 가려진다.
	 */
	private static void drawLabel(FxFrame frame, Vec3 pillarTopRel, ZoneSyncPayload.Entry zone) {
		Vec3 center = pillarTopRel.add(0.0, ZoneConfig.LABEL_ABOVE_PILLAR, 0.0);
		double scale = Math.max(1.0, center.length() / ZoneConfig.LABEL_FIXED_SIZE_DISTANCE);
		int rgb = ZoneClientState.displayRgb(zone, frame.partialTick());
		frame.billboardText(center, zone.name(), ZoneConfig.LABEL_HEIGHT * scale, 0xFF000000 | rgb);
	}

	private static void drawBeam(FxCanvas canvas, Vec3 rel, double distance, double height,
			ZoneSyncPayload.Entry zone, float partialTick) {
		if (height <= 0.0) {
			return;
		}
		int rgb = ZoneClientState.displayRgb(zone, partialTick);
		double core = Math.max(ZoneConfig.BEAM_WIDTH, distance * ZoneConfig.BEAM_WIDTH_PER_DISTANCE);
		LightBeamShape.draw(canvas, rel, height, core, core * ZoneConfig.BEAM_GLOW_SCALE,
				FxCanvas.argb(FxShapes.lerpColor(rgb, 0xFFFFFF, 0.35), ZoneConfig.BEAM_CORE_ALPHA),
				FxCanvas.argb(rgb, ZoneConfig.BEAM_GLOW_ALPHA));
	}

	private static void drawGauge(FxCanvas canvas, Vec3 pillarTopRel, ZoneSyncPayload.Entry zone,
			float partialTick) {
		// 멀면 거리에 비례해 키워서 화면에 보이는 크기를 유지한다.
		double baseCenterHeight = ZoneConfig.GAUGE_ABOVE_PILLAR + ZoneConfig.GAUGE_HEIGHT / 2.0;
		double distance = pillarTopRel.add(0.0, baseCenterHeight, 0.0).length();
		double scale = Math.max(1.0, distance / ZoneConfig.GAUGE_FIXED_SIZE_DISTANCE);
		Vec3 center = pillarTopRel.add(0.0, ZoneConfig.GAUGE_ABOVE_PILLAR + ZoneConfig.GAUGE_HEIGHT * scale / 2.0, 0.0);

		ZoneTeam capturing = ZoneTeam.fromByte(zone.capturing());
		if (capturing != null) {
			GaugeShape.bar(canvas, center, ZoneConfig.GAUGE_WIDTH * scale, ZoneConfig.GAUGE_HEIGHT * scale,
					ZoneConfig.GAUGE_BORDER * scale, ZoneClientState.progress(zone, partialTick),
					ZoneConfig.GAUGE_BACKGROUND, FxCanvas.argb(capturing.rgb(), ZoneConfig.GAUGE_FILL_ALPHA),
					ZoneConfig.GAUGE_BORDER_COLOR);
			return;
		}
		GaugeShape.diamond(canvas, center, ZoneConfig.MARKER_SIZE * scale,
				FxCanvas.argb(ZoneClientState.ownerRgb(zone), 0.95f), ZoneConfig.GAUGE_BORDER_COLOR,
				ZoneConfig.GAUGE_BORDER * scale);
	}
}
