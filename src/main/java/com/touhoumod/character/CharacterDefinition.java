package com.touhoumod.character;

import com.touhoumod.TouhouMod;
import com.touhoumod.item.CharacterSelectItem;
import com.touhoumod.item.SkillItem;
import com.touhoumod.skill.Skill;
import com.touhoumod.skill.SkillStats;
import com.touhoumod.skill.SkillTiming;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 캐릭터 하나의 정의. {@link Characters}에서 {@link #builder(String, Origin)}로 만든다.
 * 아이템(선택 아이템, 스킬 아이템)은 {@link com.touhoumod.item.ModItems}가 이 정의를 보고 자동으로 등록한다.
 */
public final class CharacterDefinition {
	/**
	 * 스킬 아이템 하나의 설정. id는 아이템 id가 된다.
	 * timing = 일반 스킬의 사용 방식(일반/충전, 내부 쿨타임). 궁극기는 null (게이지로 쓰고, 시전은 스킬이 직접 처리).
	 */
	public record SkillSpec(String id, SkillStats stats, SkillTiming timing, Skill skill) {
		public boolean ultimate() {
			return timing == null;
		}
	}

	private final Identifier id;
	private final Origin origin;
	private final double maxHealth;
	private final double attack;
	private final double speedMultiplier;
	private final double attackSpeed;
	private final int ultimateGauge;
	private final boolean teamOnly;
	private final List<SkillSpec> skillSpecs;

	// ModItems가 등록 후 채워 넣는다.
	private CharacterSelectItem selectItem;
	private final List<SkillItem> skillItems = new ArrayList<>();

	private CharacterDefinition(Builder builder) {
		this.id = TouhouMod.id(builder.id);
		this.origin = builder.origin;
		this.maxHealth = builder.maxHealth;
		this.attack = builder.attack;
		this.speedMultiplier = builder.speedMultiplier;
		this.attackSpeed = builder.attackSpeed;
		this.ultimateGauge = builder.ultimateGauge;
		this.teamOnly = builder.teamOnly;
		this.skillSpecs = List.copyOf(builder.skills);
	}

	/** 출신 작품은 꼭 정해야 한다 (빠뜨리면 컴파일되지 않고, null이면 시작할 때 오류). */
	public static Builder builder(String id, Origin origin) {
		return new Builder(id, origin);
	}

	public Identifier id() {
		return id;
	}

	/** 출신 작품. */
	public Origin origin() {
		return origin;
	}

	/** 최대 체력 (2 = 하트 1칸). */
	public double maxHealth() {
		return maxHealth;
	}

	public double attack() {
		return attack;
	}

	/** 바닐라 이동속도에 곱하는 배율 (1.0 = 바닐라). */
	public double speedMultiplier() {
		return speedMultiplier;
	}

	/**
	 * 공격 속도: 초당 꽉 찬 평타 횟수 (마크 공격 속도 속성과 같음, 맨손 4.0, 검 1.6).
	 * 플레이어 자체에 붙으므로 스킬 아이템을 바꿔 들어도 같고, 레벨로 바뀌지 않는다.
	 */
	public double attackSpeed() {
		return attackSpeed;
	}

	/** 궁극기 게이지 최대치. 이만큼 차야 궁극기를 쓸 수 있다. */
	public int ultimateGauge() {
		return ultimateGauge;
	}

	/** 팀전 전용 캐릭터인지 (개인전에서는 고를 수 없다). */
	public boolean teamOnly() {
		return teamOnly;
	}

	/** 궁극기 스킬이 있는지. */
	public boolean hasUltimate() {
		return skillSpecs.stream().anyMatch(SkillSpec::ultimate);
	}

	public List<SkillSpec> skillSpecs() {
		return skillSpecs;
	}

	public CharacterSelectItem selectItem() {
		return selectItem;
	}

	/** 핫바 1번 칸부터 지급되는 순서대로의 스킬 아이템. */
	public List<SkillItem> skillItems() {
		return skillItems;
	}

	public void bindItems(CharacterSelectItem selectItem, List<SkillItem> skillItems) {
		if (this.selectItem != null) {
			throw new IllegalStateException("캐릭터 아이템이 이미 등록됨: " + id);
		}
		this.selectItem = selectItem;
		this.skillItems.addAll(skillItems);
	}

	public static final class Builder {
		private final String id;
		private final Origin origin;
		private double maxHealth = 20.0;
		private double attack = 1.0;
		private double speedMultiplier = 1.0;
		/** 기본은 마크 플레이어 기본값 (맨손과 같은 4.0). */
		private double attackSpeed = CharacterManager.VANILLA_ATTACK_SPEED;
		private int ultimateGauge = com.touhoumod.ultimate.UltimateConfig.DEFAULT_MAX_GAUGE;
		private boolean teamOnly;
		private final List<SkillSpec> skills = new ArrayList<>();

		private Builder(String id, Origin origin) {
			this.id = id;
			this.origin = Objects.requireNonNull(origin, () -> "캐릭터의 출신 작품이 없음: " + id);
		}

		public Builder maxHealth(double maxHealth) {
			this.maxHealth = maxHealth;
			return this;
		}

		public Builder attack(double attack) {
			this.attack = attack;
			return this;
		}

		public Builder speedMultiplier(double speedMultiplier) {
			this.speedMultiplier = speedMultiplier;
			return this;
		}

		/** 공격 속도 (초당 꽉 찬 평타 횟수). 0보다 커야 한다. */
		public Builder attackSpeed(double attackSpeed) {
			if (attackSpeed <= 0.0) {
				throw new IllegalArgumentException("공격 속도는 0보다 커야 함: " + attackSpeed);
			}
			this.attackSpeed = attackSpeed;
			return this;
		}

		/** 궁극기 게이지 최대치 (기본 {@link com.touhoumod.ultimate.UltimateConfig#DEFAULT_MAX_GAUGE}). */
		public Builder ultimateGauge(int max) {
			this.ultimateGauge = max;
			return this;
		}

		/** 팀전 전용 캐릭터로 (아군을 돕는 스킬 위주라 개인전에서는 고를 수 없음). */
		public Builder teamOnly() {
			this.teamOnly = true;
			return this;
		}

		/**
		 * 스킬 아이템 추가. 추가한 순서대로 핫바 1번 칸부터 지급된다. 최대 9개.
		 * timing으로 일반/충전, 내부 쿨타임을 정한다 ({@link SkillTiming#normal}, {@link SkillTiming#charge}).
		 */
		public Builder skill(String itemId, SkillStats stats, SkillTiming timing, Skill skill) {
			skills.add(new SkillSpec(itemId, stats, Objects.requireNonNull(timing), skill));
			return this;
		}

		/**
		 * 궁극기 스킬 아이템 추가. 궁극기 게이지가 다 차야 쓸 수 있고, 쓰면 게이지가 0이 된다.
		 * 내부 쿨타임 대신 궁극기 게이지를 쓰고, 스킬이 직접 시전 시간을 처리한다. 자리는 {@link #skill}과 같이 추가한 순서대로.
		 */
		public Builder ultimate(String itemId, SkillStats stats, Skill skill) {
			skills.add(new SkillSpec(itemId, stats, null, skill));
			return this;
		}

		public CharacterDefinition build() {
			if (skills.size() > 9) {
				throw new IllegalStateException("스킬 아이템은 핫바 크기(9개)를 넘을 수 없음: " + id);
			}
			return new CharacterDefinition(this);
		}
	}
}
