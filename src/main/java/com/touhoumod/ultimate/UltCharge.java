package com.touhoumod.ultimate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 궁극기 아이템에 붙는 게이지 상태. 서버가 실제 게이지({@link UltimateGauge})를 보고 아이템에 써 넣고,
 * 인벤토리 동기화로 클라이언트에 전달된다. 클라이언트는 이것으로 아이템 바, 반짝임, 화면 게이지를 그린다.
 *
 * @param value    현재 게이지 (정수)
 * @param max      최대치
 * @param charging 지금 차는 중인지 (화면 게이지가 은은하게 빛남)
 * @param free     쿨타임 0 모드라 게이지 없이 쓸 수 있는지
 */
public record UltCharge(int value, int max, boolean charging, boolean free) {
	public static final Codec<UltCharge> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("value").forGetter(UltCharge::value),
			Codec.INT.fieldOf("max").forGetter(UltCharge::max),
			Codec.BOOL.optionalFieldOf("charging", false).forGetter(UltCharge::charging),
			Codec.BOOL.optionalFieldOf("free", false).forGetter(UltCharge::free)
	).apply(i, UltCharge::new));

	public static final StreamCodec<ByteBuf, UltCharge> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, UltCharge::value,
			ByteBufCodecs.VAR_INT, UltCharge::max,
			ByteBufCodecs.BOOL, UltCharge::charging,
			ByteBufCodecs.BOOL, UltCharge::free,
			UltCharge::new);

	/** 게이지가 가득 찼는지. */
	public boolean full() {
		return max > 0 && value >= max;
	}

	/** 지금 궁극기를 쓸 수 있는지 (가득 찼거나 쿨타임 0 모드). */
	public boolean ready() {
		return free || full();
	}

	/** 0~1 비율. */
	public float fraction() {
		return max <= 0 ? 0f : Math.min(1f, (float) value / max);
	}
}
