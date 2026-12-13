package com.touhoumod.level;

/** 경험치를 얻은 방법. 알림 글자와 게임 끝 기록에 쓴다. 네트워크로는 ordinal로 보낸다. */
public enum XpSource {
	STAND("stand"),
	CAPTURE("capture"),
	KILL("kill"),
	ASSIST("assist"),
	COMEBACK("comeback");

	private final String id;

	XpSource(String id) {
		this.id = id;
	}

	/** 번역 키: xp.touhoumod.&lt;id&gt; */
	public String translationKey() {
		return "xp.touhoumod." + id;
	}

	public static XpSource byOrdinal(int ordinal) {
		return ordinal < 0 || ordinal >= values().length ? null : values()[ordinal];
	}
}
