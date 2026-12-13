package com.touhoumod.ultimate;

import com.touhoumod.TouhouMod;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;

/** 모드 아이템 데이터 컴포넌트. */
public final class ModComponents {
	/**
	 * 궁극기 게이지 상태. 게이지가 차면서 자주 바뀌므로 손에 든 아이템이 바뀔 때의 아이템 다시 들기 동작을 하지 않게 한다.
	 */
	public static final DataComponentType<UltCharge> ULT_CHARGE = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE, TouhouMod.id("ult_charge"),
			DataComponentType.<UltCharge>builder()
					.persistent(UltCharge.CODEC)
					.networkSynchronized(UltCharge.STREAM_CODEC)
					.ignoreSwapAnimation()
					.build());

	private ModComponents() {
	}

	public static void register() {
		// 클래스 로딩으로 등록한다.
	}
}
