package com.touhoumod.skill.tenshi;

import com.touhoumod.effect.ModEffects;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;

/**
 * 히나나위 텐시의 날씨 (비상의 검). 실제 월드 날씨와는 상관없다 (게임 필드에는 화면으로만 보인다, {@link FieldWeather}). 효과는 {@link TenshiWeather}가 처리한다.
 * 버프창 아이콘과 이름은 각 날씨의 상태 효과({@code weather_*})를 따른다.
 */
public enum Weather {
	/** 쾌청: 평타 데미지 증가. */
	CLEAR("clear", ModEffects.WEATHER_CLEAR, new DustParticleOptions(0xFFD84A, 0.7f)),
	/** 황사: 맞은 적의 시야가 좁아진다. */
	DUST("dust", ModEffects.WEATHER_DUST, new DustParticleOptions(0xD9B36A, 0.8f)),
	/** 눈: 맞은 적이 아주 느려진다. */
	SNOW("snow", ModEffects.WEATHER_SNOW, ParticleTypes.SNOWFLAKE),
	/** 장마: 맞은 적이 더 밀려난다. */
	RAIN("rain", ModEffects.WEATHER_RAIN, ParticleTypes.FALLING_WATER),
	/** 오로라: 맞을 때마다 위 넷 중 하나. */
	AURORA("aurora", ModEffects.WEATHER_AURORA, new DustParticleOptions(0x4DF0B0, 0.8f),
			new DustParticleOptions(0xB45CF0, 0.8f));

	private static final List<Weather> SINGLE = List.of(CLEAR, DUST, SNOW, RAIN);

	private final String id;
	private final Holder<MobEffect> effect;
	private final List<ParticleOptions> particles;

	Weather(String id, Holder<MobEffect> effect, ParticleOptions... particles) {
		this.id = id;
		this.effect = effect;
		this.particles = List.of(particles);
	}

	public String id() {
		return id;
	}

	/** 버프창에 보여 주는 효과. */
	public Holder<MobEffect> effect() {
		return effect;
	}

	public Component displayName() {
		return Component.translatable(effect.value().getDescriptionId());
	}

	/** 날씨를 보여 주는 효과인지. */
	public static boolean isDisplay(Holder<MobEffect> effect) {
		for (Weather weather : values()) {
			if (weather.effect.value() == effect.value()) {
				return true;
			}
		}
		return false;
	}

	public static Weather random(RandomSource random) {
		return values()[random.nextInt(values().length)];
	}

	/** 이번 평타에 발동할 날씨: 오로라면 나머지 넷 중 하나, 아니면 자기 자신. */
	Weather roll(RandomSource random) {
		return this == AURORA ? SINGLE.get(random.nextInt(SINGLE.size())) : this;
	}

	/** 텐시 주위에 떠다니는 작은 입자 하나. */
	void drift(ServerPlayer player) {
		RandomSource random = player.getRandom();
		double angle = random.nextDouble() * Math.PI * 2.0;
		double radius = 0.6 + random.nextDouble() * 0.4;
		player.level().sendParticles(particles.get(random.nextInt(particles.size())),
				player.getX() + Math.cos(angle) * radius, player.getY() + 0.3 + random.nextDouble() * 1.3,
				player.getZ() + Math.sin(angle) * radius, 1, 0.05, 0.05, 0.05, 0.0);
	}

	/** 맞은 자리에 튀는 입자. */
	void burst(ServerPlayer attacker, net.minecraft.world.entity.LivingEntity target) {
		attacker.level().sendParticles(particles.getFirst(), target.getX(), target.getY(0.6), target.getZ(), 10,
				0.3, 0.4, 0.3, 0.05);
	}
}
