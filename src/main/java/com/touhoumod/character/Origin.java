package com.touhoumod.character;

import net.minecraft.network.chat.Component;

/**
 * 캐릭터의 출신 작품. 캐릭터마다 하나씩 반드시 정한다 ({@link CharacterDefinition#builder}).
 * 화면에 나오는 작품 이름은 번역 {@code origin.touhoumod.<id>}에서 불러온다. 새 작품은 여기에 한 줄, 번역 두 파일에 한 줄씩 추가한다.
 */
public enum Origin {
	TOUHOU("touhou"),
	ARKNIGHTS("arknights"),
	BLUE_ARCHIVE("blue_archive"),
	/** 작품에서 온 캐릭터가 아님 (동작 확인용 테스트 캐릭터). */
	NONE("none");

	private final String id;

	Origin(String id) {
		this.id = id;
	}

	/** 화면에 보여 줄 작품 이름. */
	public Component displayName() {
		return Component.translatable("origin.touhoumod." + id);
	}
}
