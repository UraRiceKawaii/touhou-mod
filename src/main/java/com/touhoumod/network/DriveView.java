package com.touhoumod.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.util.Mth;

/**
 * 주행 중인 휠체어의 모습.
 *
 * @param heading  차체가 향하는 방향 (yaw, 도)
 * @param course   실제로 가는 방향 (yaw, 도). 드리프트 중에는 차체와 다르다
 * @param tilt     차체가 기운 각도 (도, +면 오른쪽)
 * @param drifting 드리프트 중인지 (바퀴 자국, 연기, 타이어 소리)
 * @param boosting 순간부스트 중인지
 * @param braking  달리다가 브레이크를 밟는 중인지 (바퀴 자국, 브레이크 소리)
 */
public record DriveView(float heading, float course, float tilt, boolean drifting, boolean boosting, boolean braking) {
	public static final DriveView NONE = new DriveView(0f, 0f, 0f, false, false, false);

	public void write(RegistryFriendlyByteBuf buf) {
		buf.writeFloat(heading);
		buf.writeFloat(course);
		buf.writeFloat(tilt);
		buf.writeBoolean(drifting);
		buf.writeBoolean(boosting);
		buf.writeBoolean(braking);
	}

	public static DriveView read(RegistryFriendlyByteBuf buf) {
		return new DriveView(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readBoolean(), buf.readBoolean(),
				buf.readBoolean());
	}

	/** 숫자가 아닌 값을 걸러 낸 모습, 잘못됐으면 null. */
	public DriveView checked() {
		if (!Float.isFinite(heading) || !Float.isFinite(course) || !Float.isFinite(tilt)) {
			return null;
		}
		return new DriveView(Mth.wrapDegrees(heading), Mth.wrapDegrees(course), Mth.clamp(tilt, -45f, 45f), drifting,
				boosting, braking);
	}
}
