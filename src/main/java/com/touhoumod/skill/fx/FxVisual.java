package com.touhoumod.skill.fx;

import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 클라이언트에서 직접 그리는 큰 이펙트(빔, 마법진, 칼날 등)의 모습 설정.
 *
 * <p>모습 설정은 데이터만 담고 있어 서버와 클라이언트 양쪽에 똑같이 있다. 서버는 이펙트를 시작할 때
 * 설정의 id와 위치, 방향, 시간만 패킷으로 보내고, 클라이언트는 id로 설정을 찾아 매 프레임 그린다.
 * 스킬을 만들 때 {@link #register}로 등록한다.
 *
 * <p>공통 규칙: 이펙트가 시전자의 시야를 가릴 수 있으므로, 시전자 화면에서는 {@link #casterAlpha()} 비율로
 * 반투명하게 그리고 다른 플레이어 화면에서는 선명하게 그린다.
 */
public interface FxVisual {
	/** 설정 이름 (서버와 클라이언트가 같은 설정을 찾는 데 쓴다). */
	Identifier id();

	/** 시전자 화면에서의 불투명도 비율 (0 = 안 보임, 1 = 다른 플레이어와 똑같이 보임). */
	float casterAlpha();

	Map<Identifier, FxVisual> REGISTRY = new ConcurrentHashMap<>();

	/** 등록한다. 같은 id로 다른 설정을 등록하면 오류. */
	static void register(FxVisual visual) {
		FxVisual previous = REGISTRY.putIfAbsent(visual.id(), visual);
		if (previous != null && !previous.equals(visual)) {
			throw new IllegalStateException("FxVisual id 중복: " + visual.id());
		}
	}

	/** id와 종류로 찾는다. 없거나 종류가 다르면 null. */
	static <T extends FxVisual> T get(Identifier id, Class<T> type) {
		FxVisual visual = REGISTRY.get(id);
		return type.isInstance(visual) ? type.cast(visual) : null;
	}
}
