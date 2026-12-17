package com.touhoumod.contribution;

/**
 * 기여도를 얻은 항목. 결과 화면 내역, 채팅 기록에 이 순서로 나온다. 네트워크로는 ordinal 순서의 배열로 보낸다.
 * 새 항목을 더하려면 여기에 한 줄, {@link ContributionConfig}에 점수, 번역 파일에
 * {@code contribution.touhoumod.source.<id>}를 추가하면 된다.
 */
public enum ContributionSource {
	KILL("kill", true),
	ASSIST("assist", true),
	DAMAGE("damage", true),
	/** 점령 성공 + 상대 바닥 겹 줄이기. */
	CAPTURE("capture", true),
	/** 우리 팀 점령지 안에 있기. */
	ZONE("zone", true),
	/** 상대 점령 끊기. */
	BREAK("break", true),
	/** 회복 (회복 스킬이 생기면 쓴다). 0이면 내역에 보이지 않는다. */
	HEAL("heal", false);

	private final String id;
	private final boolean shownWhenZero;

	ContributionSource(String id, boolean shownWhenZero) {
		this.id = id;
		this.shownWhenZero = shownWhenZero;
	}

	/** 번역 키: contribution.touhoumod.source.&lt;id&gt; */
	public String translationKey() {
		return "contribution.touhoumod.source." + id;
	}

	/** 0점이어도 내역에 보여 주는지. */
	public boolean shownWhenZero() {
		return shownWhenZero;
	}

	public static ContributionSource byOrdinal(int ordinal) {
		return ordinal < 0 || ordinal >= values().length ? null : values()[ordinal];
	}
}
