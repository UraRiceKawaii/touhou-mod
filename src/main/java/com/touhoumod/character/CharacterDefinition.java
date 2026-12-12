package com.touhoumod.character;

import com.touhoumod.TouhouMod;
import com.touhoumod.item.CharacterSelectItem;
import com.touhoumod.item.SkillItem;
import com.touhoumod.skill.Skill;
import com.touhoumod.skill.SkillStats;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * 캐릭터 하나의 정의. {@link Characters}에서 {@link #builder(String)}로 만든다.
 * 아이템(선택 아이템, 스킬 아이템)은 {@link com.touhoumod.item.ModItems}가 이 정의를 보고 자동으로 등록한다.
 */
public final class CharacterDefinition {
	/** 스킬 아이템 하나의 설정. id는 아이템 id가 된다. */
	public record SkillSpec(String id, SkillStats stats, Skill skill) {
	}

	private final Identifier id;
	private final double maxHealth;
	private final double attack;
	private final double speedMultiplier;
	private final List<SkillSpec> skillSpecs;

	// ModItems가 등록 후 채워 넣는다.
	private CharacterSelectItem selectItem;
	private final List<SkillItem> skillItems = new ArrayList<>();

	private CharacterDefinition(Builder builder) {
		this.id = TouhouMod.id(builder.id);
		this.maxHealth = builder.maxHealth;
		this.attack = builder.attack;
		this.speedMultiplier = builder.speedMultiplier;
		this.skillSpecs = List.copyOf(builder.skills);
	}

	public static Builder builder(String id) {
		return new Builder(id);
	}

	public Identifier id() {
		return id;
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
		private double maxHealth = 20.0;
		private double attack = 1.0;
		private double speedMultiplier = 1.0;
		private final List<SkillSpec> skills = new ArrayList<>();

		private Builder(String id) {
			this.id = id;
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

		/** 스킬 아이템 추가. 추가한 순서대로 핫바 1번 칸부터 지급된다. 최대 9개. */
		public Builder skill(String itemId, SkillStats stats, Skill skill) {
			skills.add(new SkillSpec(itemId, stats, skill));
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
