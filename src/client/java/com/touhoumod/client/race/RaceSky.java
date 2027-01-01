package com.touhoumod.client.race;

import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.Map;

/** 레이싱 중 하늘과 빛의 색: 주황빛 지평선, 옅은 보랏빛 하늘, 따뜻하고 충분히 밝은 햇빛. */
public final class RaceSky {
	private static final Map<EnvironmentAttribute<?>, Object> VALUES = Map.of(
			EnvironmentAttributes.SKY_COLOR, new Vector3f(0.52f, 0.42f, 0.58f),
			EnvironmentAttributes.FOG_COLOR, new Vector3f(0.96f, 0.62f, 0.42f),
			EnvironmentAttributes.SUNRISE_SUNSET_COLOR, new Vector4f(1.0f, 0.55f, 0.25f, 0.9f),
			EnvironmentAttributes.CLOUD_COLOR, new Vector4f(1.0f, 0.74f, 0.62f, 0.8f),
			EnvironmentAttributes.SKY_LIGHT_COLOR, new Vector3f(1.0f, 0.82f, 0.64f),
			EnvironmentAttributes.SKY_LIGHT_FACTOR, 0.85f,
			EnvironmentAttributes.STAR_BRIGHTNESS, 0f);

	private RaceSky() {
	}

	/** 바꿀 값, 그대로 둘 것이면 null. */
	public static Object value(EnvironmentAttribute<?> attribute) {
		return VALUES.get(attribute);
	}
}
