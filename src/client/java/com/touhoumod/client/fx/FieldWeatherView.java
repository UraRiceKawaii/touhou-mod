package com.touhoumod.client.fx;

import com.touhoumod.client.fx.shape.DustStormShape;
import com.touhoumod.client.fx.shape.FieldWeatherShape;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.network.FieldWeatherPayload;
import com.touhoumod.skill.tenshi.Weather;
import com.touhoumod.util.Ticks;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;

/**
 * 게임 필드에 보이는 텐시의 날씨 (모든 플레이어, 서버의 {@code skill.tenshi.FieldWeather}가 정한다).
 *
 * <ul>
 *   <li>장마, 눈: 바닐라의 비, 눈을 필드 안에만 내린다 ({@code FieldRainMixin}, {@code FieldPrecipitationMixin}).
 *       화면에만 있는 비라서 월드의 진짜 날씨와 다른 게임 규칙에는 영향이 없다.</li>
 *   <li>황사, 쾌청, 오로라: 하늘과 먼 곳의 색을 바꾸고 모래, 빛, 오로라를 그린다. 가까운 곳은 가리지 않는다.</li>
 *   <li>필드 밖에서는 옅어져 보이지 않는다. 시작하고 끝날 때 서서히 바뀐다.</li>
 * </ul>
 */
public final class FieldWeatherView {
	private static final float FADE_PER_TICK = 1.0f / 40.0f;
	/** 필드 경계 밖으로 이만큼 나가면 완전히 사라진다 (블록). */
	private static final double EDGE = 6.0;

	/** 지금 그리는 날씨와 범위 (사라지는 중에도 남아 있다. 없으면 null). */
	private static Weather weather;
	private static FieldWeatherPayload field = FieldWeatherPayload.NONE;
	/** 서버가 마지막으로 알려 준 것. */
	private static FieldWeatherPayload wanted = FieldWeatherPayload.NONE;
	private static float strength;
	private static float oldStrength;

	private FieldWeatherView() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(FieldWeatherPayload.TYPE, (payload, context) -> wanted = payload);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(FieldWeatherView::clear));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.level != null && !client.isPaused()) {
				tick();
			}
		});
		FxRender.register(FieldWeatherView::render);
	}

	private static void clear() {
		weather = null;
		field = FieldWeatherPayload.NONE;
		wanted = FieldWeatherPayload.NONE;
		strength = 0.0f;
		oldStrength = 0.0f;
	}

	private static void tick() {
		oldStrength = strength;
		if (wanted.equals(field)) {
			strength = weather == null ? 0.0f : Math.min(1.0f, strength + FADE_PER_TICK);
			return;
		}
		strength = Math.max(0.0f, strength - FADE_PER_TICK); // 먼저 지금 날씨가 걷힌 뒤에 바뀐다
		if (strength <= 0.0f) {
			field = wanted;
			weather = byId(field.weather());
		}
	}

	private static Weather byId(String id) {
		for (Weather w : Weather.values()) {
			if (w.id().equals(id)) {
				return w;
			}
		}
		return null;
	}

	/** 지금 보이는 날씨 (없으면 null). */
	public static Weather shown() {
		return weather;
	}

	private static boolean here(Level level) {
		return weather != null && level.dimension().identifier().toString().equals(field.dimension());
	}

	/** 이 자리에서 날씨가 보이는 정도 (0~1). */
	private static float strengthAt(Vec3 pos, float partialTick) {
		double dx = Math.max(0.0, Math.max(field.minX() - pos.x, pos.x - field.maxX()));
		double dz = Math.max(0.0, Math.max(field.minZ() - pos.z, pos.z - field.maxZ()));
		double edge = 1.0 - Math.sqrt(dx * dx + dz * dz) / EDGE;
		return (float) Mth.clamp(edge, 0.0, 1.0) * Mth.lerp(partialTick, oldStrength, strength);
	}

	// ===================== 비, 눈 (바닐라) =====================

	/** 월드에 진짜로 내리는 비의 세기 (마지막으로 물어봤을 때). */
	private static float realRain;

	/** 화면에 보일 비의 세기: 진짜 비와 필드의 비, 눈 중 센 쪽 ({@code FieldRainMixin}). */
	public static float rainLevel(ClientLevel level, float real, float partialTick) {
		realRain = real;
		if ((weather != Weather.RAIN && weather != Weather.SNOW) || !here(level)) {
			return real;
		}
		return Math.max(real,
				strengthAt(Minecraft.getInstance().gameRenderer.mainCamera().position(), partialTick));
	}

	/** 이 칸에 내리는 것 ({@code FieldPrecipitationMixin}). 월드에 진짜 비가 오지 않으면 필드 밖에는 내리지 않는다. */
	public static Biome.Precipitation precipitation(ClientLevel level, BlockPos pos, Biome.Precipitation vanilla) {
		if ((weather != Weather.RAIN && weather != Weather.SNOW) || !here(level)) {
			return vanilla;
		}
		if (pos.getX() >= field.minX() && pos.getX() < field.maxX() && pos.getZ() >= field.minZ()
				&& pos.getZ() < field.maxZ()) {
			return weather == Weather.RAIN ? Biome.Precipitation.RAIN : Biome.Precipitation.SNOW;
		}
		return realRain > 0.0f ? vanilla : Biome.Precipitation.NONE;
	}

	// ===================== 황사, 쾌청, 오로라 =====================

	private static void render(FxFrame frame) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null || !here(level) || weather == Weather.RAIN || weather == Weather.SNOW) {
			return;
		}
		Vec3 camera = frame.camera();
		float alpha = strengthAt(camera, frame.partialTick());
		if (alpha <= 0.0f) {
			return;
		}
		double seconds = ((level.getGameTime() % 24000L) + frame.partialTick()) / Ticks.PER_SECOND;
		// SOLID: 빛나는 이펙트(GLOW)보다 먼저 그려서 스킬의 색을 바꾸지 않는다
		switch (weather) {
			case DUST -> {
				frame.draw(FxLayer.SOLID, canvas -> FieldWeatherShape.dustHaze(canvas, seconds, alpha));
				frame.draw(FxLayer.GLOW, canvas -> DustStormShape.grains(canvas, camera, camera, seconds, alpha * 0.6f));
			}
			case CLEAR -> frame.draw(FxLayer.SOLID, canvas -> {
				FieldWeatherShape.sunnySky(canvas, alpha);
				FieldWeatherShape.sunRays(canvas, field.minX(), field.maxX(), field.minZ(), field.maxZ(), field.minY(),
						camera, seconds, alpha);
			});
			case AURORA -> frame.draw(FxLayer.SOLID, canvas -> {
				FieldWeatherShape.nightSky(canvas, alpha);
				FieldWeatherShape.aurora(canvas, field.minX(), field.maxX(), field.minZ(), field.maxZ(), field.minY(),
						camera, seconds, alpha);
			});
			default -> {
			}
		}
	}
}
