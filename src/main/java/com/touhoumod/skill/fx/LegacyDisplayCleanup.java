package com.touhoumod.skill.fx;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;

/**
 * 예전 버전(블록 디스플레이 이펙트)에서 이펙트 도중 서버가 꺼져 월드에 남은 이펙트 엔티티를 지운다.
 * 지금 이펙트는 모두 파티클이라 새로 생기지 않는다. 테스트 월드가 정리되면 지워도 된다.
 */
public final class LegacyDisplayCleanup {
	private static final String LEGACY_FX_TAG = "touhoumod_fx";

	private LegacyDisplayCleanup() {
	}

	public static void register() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity.entityTags().contains(LEGACY_FX_TAG)) {
				entity.discard();
			}
		});
	}
}
