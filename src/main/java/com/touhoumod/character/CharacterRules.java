package com.touhoumod.character;

/**
 * 캐릭터 선택 규칙. 대전 시스템이 생기면 대전 시작 시 setChangeAllowed(false),
 * 종료 시 setChangeAllowed(true)를 호출하면 된다.
 * 서버가 다시 시작되면 기본값(변경 허용)으로 돌아간다.
 */
public final class CharacterRules {
	private static volatile boolean changeAllowed = true;

	private CharacterRules() {
	}

	public static boolean isChangeAllowed() {
		return changeAllowed;
	}

	public static void setChangeAllowed(boolean allowed) {
		changeAllowed = allowed;
	}
}
