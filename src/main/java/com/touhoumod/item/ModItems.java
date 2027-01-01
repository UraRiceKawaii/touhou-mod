package com.touhoumod.item;

import com.touhoumod.ffa.FfaPoint;
import com.touhoumod.TouhouMod;
import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.Characters;
import com.touhoumod.character.roster.Hoshino;
import com.touhoumod.team.ZoneTeam;
import com.touhoumod.zone.ZoneType;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.component.UseEffects;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

/** {@link Characters}에 정의된 캐릭터마다 선택 아이템과 스킬 아이템을 자동으로 등록한다. */
public final class ModItems {
	/** 플레이어의 기본 공격력. 아이템 공격력 수정치는 이 값에 더해진다. */
	private static final double PLAYER_BASE_ATTACK = 1.0;

	private static final List<SkillItem> SKILL_ITEMS = new ArrayList<>();
	private static final List<CharacterSelectItem> SELECT_ITEMS = new ArrayList<>();
	/** 점령전 아이템 (팀 선택 2개, 점령지 설치, 작은 점령지 설치, 1번 맵 설치, 게임 시작, 부활 포인트 2개). */
	private static final List<Item> ZONE_ITEMS = new ArrayList<>();
	/** 개인전 아이템 (개인전 참가). */
	private static final List<Item> FFA_ITEMS = new ArrayList<>();
	/** 르무엔 레이싱 아이템 (레이싱 맵 설치, 레이싱 참가, 레이싱 시작). */
	private static final List<Item> RACE_ITEMS = new ArrayList<>();

	/** 호시노가 왼손에 드는 것: 방어모드 방패, 공격모드 보조권총. */
	private static Item ironHorus;
	private static Item sidearm;

	private ModItems() {
	}

	public static Item ironHorus() {
		return ironHorus;
	}

	public static Item sidearm() {
		return sidearm;
	}

	public static void register() {
		for (ZoneTeam team : ZoneTeam.values()) {
			ZONE_ITEMS.add(register(team.id() + "_team_select", props -> new TeamSelectItem(props, team),
					new Item.Properties().stacksTo(1)));
		}
		ZONE_ITEMS.add(register("capture_zone", props -> new ZonePlaceItem(props, ZoneType.NORMAL),
				new Item.Properties().stacksTo(1)));
		ZONE_ITEMS.add(register("small_capture_zone", props -> new ZonePlaceItem(props, ZoneType.SMALL),
				new Item.Properties().stacksTo(1)));
		ZONE_ITEMS.add(register("map_1", props -> new MapPlaceItem(props, 1), new Item.Properties().stacksTo(1)));
		ZONE_ITEMS.add(register("map_2", props -> new MapPlaceItem(props, 2), new Item.Properties().stacksTo(1)));
		ZONE_ITEMS.add(register("map_3", props -> new MapPlaceItem(props, 3), new Item.Properties().stacksTo(1)));
		ZONE_ITEMS.add(register("match_start", MatchStartItem::new, new Item.Properties().stacksTo(1)));
		RACE_ITEMS.add(register("race_map", RaceMapItem::new, new Item.Properties().stacksTo(1)));
		RACE_ITEMS.add(register("race_join", RaceJoinItem::new, new Item.Properties().stacksTo(1)));
		RACE_ITEMS.add(register("race_start", RaceStartItem::new, new Item.Properties().stacksTo(1)));
		FFA_ITEMS.add(register("ffa_join", FfaJoinItem::new, new Item.Properties().stacksTo(1)));
		FFA_ITEMS.add(register("ffa_setup", FfaSetupItem::new, new Item.Properties().stacksTo(1)));
		FFA_ITEMS.add(register("ffa_zone_place", props -> new FfaPlaceItem(props, FfaPoint.Kind.ZONE),
				new Item.Properties().stacksTo(1)));
		FFA_ITEMS.add(register("ffa_spawn_place", props -> new FfaPlaceItem(props, FfaPoint.Kind.SPAWN),
				new Item.Properties().stacksTo(1)));
		FFA_ITEMS.add(register("ffa_zone_check", props -> new FfaCheckItem(props, FfaPoint.Kind.ZONE),
				new Item.Properties().stacksTo(1)));
		FFA_ITEMS.add(register("ffa_spawn_check", props -> new FfaCheckItem(props, FfaPoint.Kind.SPAWN),
				new Item.Properties().stacksTo(1)));
		for (ZoneTeam team : ZoneTeam.values()) {
			ZONE_ITEMS.add(register(team.id() + "_spawn_point", props -> new SpawnPointItem(props, team),
					new Item.Properties().stacksTo(1)));
		}

		ironHorus = register("hoshino_iron_horus", props -> new FixedOffhandItem(props, () -> null),
				new Item.Properties().stacksTo(1));
		sidearm = register("hoshino_sidearm", props -> new FixedOffhandItem(props, () -> Hoshino.SIDEARM),
				new Item.Properties().stacksTo(1));

		for (CharacterDefinition character : Characters.all()) {
			CharacterSelectItem selectItem = register(character.id().getPath(),
					props -> new CharacterSelectItem(props, character), new Item.Properties().stacksTo(1));

			List<SkillItem> skillItems = new ArrayList<>();
			for (CharacterDefinition.SkillSpec spec : character.skillSpecs()) {
				// 바닐라의 공격력, 공격 속도 설명은 숨긴다 (설명은 SkillDescription)
				Item.Properties props = new Item.Properties().stacksTo(1).component(DataComponents.TOOLTIP_DISPLAY,
						TooltipDisplay.DEFAULT.withHidden(DataComponents.ATTRIBUTE_MODIFIERS, true));
				if (spec.stats().canBasicAttack()) {
					double damage = character.attack() * spec.stats().attackMultiplier();
					props.attributes(ItemAttributeModifiers.builder()
							.add(Attributes.ATTACK_DAMAGE,
									new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, damage - PLAYER_BASE_ATTACK,
											AttributeModifier.Operation.ADD_VALUE),
									EquipmentSlotGroup.MAINHAND)
							.build());
				}
				if (spec.timing() != null && spec.timing().movableWhileHeld()) {
					// 유지 중 이동 가능: 아이템을 쓰는 동안 느려지는 바닐라 감속을 없애고 달리기도 허용한다
					props.component(DataComponents.USE_EFFECTS, new UseEffects(true, true, 1.0f));
				} else if (spec.timing() != null && spec.timing().walkableWhileHeld()) {
					// 유지 중 걷기만 가능: 바닐라 사용 중 감속을 정한 배율로 바꾸고 달리기는 막는다 (점프는 HELD_WALK 효과가 막음)
					props.component(DataComponents.USE_EFFECTS,
							new UseEffects(false, true, (float) spec.timing().heldWalkSpeed()));
				}
				skillItems.add(register(spec.id(), p -> new SkillItem(p, character, spec.stats(), spec.timing(), spec.skill()), props));
			}

			character.bindItems(selectItem, skillItems);
			SELECT_ITEMS.add(selectItem);
			SKILL_ITEMS.addAll(skillItems);
		}
	}

	public static List<SkillItem> allSkillItems() {
		return Collections.unmodifiableList(SKILL_ITEMS);
	}

	public static List<Item> zoneItems() {
		return Collections.unmodifiableList(ZONE_ITEMS);
	}

	public static List<Item> ffaItems() {
		return Collections.unmodifiableList(FFA_ITEMS);
	}

	public static List<Item> raceItems() {
		return Collections.unmodifiableList(RACE_ITEMS);
	}

	public static List<CharacterSelectItem> allSelectItems() {
		return Collections.unmodifiableList(SELECT_ITEMS);
	}

	private static <T extends Item> T register(String path, Function<Item.Properties, T> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, TouhouMod.id(path));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}
}
