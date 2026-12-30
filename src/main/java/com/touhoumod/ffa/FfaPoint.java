package com.touhoumod.ffa;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

/**
 * 개인전 거점 또는 부활 지점 하나. 월드 블록은 바꾸지 않고 위치만 저장한다.
 *
 * @param kind   거점 / 부활 지점
 * @param pos    플레이어 발이 들어가는 블록 (설치할 때 우클릭한 블록의 바로 위)
 * @param manual 직접 설치했는지 (아니면 자동 생성)
 */
public record FfaPoint(Kind kind, BlockPos pos, boolean manual) {
	public static final Codec<FfaPoint> CODEC = RecordCodecBuilder.create(i -> i.group(
			Kind.CODEC.fieldOf("kind").forGetter(FfaPoint::kind),
			BlockPos.CODEC.fieldOf("pos").forGetter(FfaPoint::pos),
			Codec.BOOL.fieldOf("manual").forGetter(FfaPoint::manual)
	).apply(i, FfaPoint::new));

	/** 종류. */
	public enum Kind implements StringRepresentable {
		ZONE("zone"),
		SPAWN("spawn");

		public static final StringRepresentable.EnumCodec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);

		private final String id;

		Kind(String id) {
			this.id = id;
		}

		public String id() {
			return id;
		}

		/** "거점" / "부활 지점". */
		public Component displayName() {
			return Component.translatable("ffa.touhoumod.kind." + id);
		}

		@Override
		public String getSerializedName() {
			return id;
		}
	}

	public FfaPoint withPos(BlockPos newPos, boolean newManual) {
		return new FfaPoint(kind, newPos.immutable(), newManual);
	}

	/**
	 * 번호: 거점은 A, B, C … (26개 넘으면 A2, B2 …), 부활 지점은 1, 2, 3 ….
	 *
	 * @param index 같은 종류 안에서의 순서 (0부터)
	 */
	public static String label(Kind kind, int index) {
		if (kind == Kind.SPAWN) {
			return Integer.toString(index + 1);
		}
		char letter = (char) ('A' + index % 26);
		return index < 26 ? String.valueOf(letter) : letter + Integer.toString(index / 26 + 1);
	}
}
