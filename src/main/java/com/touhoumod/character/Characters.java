package com.touhoumod.character;

import com.touhoumod.character.roster.Daiyousei;
import com.touhoumod.character.roster.Exia;
import com.touhoumod.character.roster.Junko;
import com.touhoumod.character.roster.Hoshino;
import com.touhoumod.character.roster.Hatate;
import com.touhoumod.character.roster.Marisa;
import com.touhoumod.character.roster.Koishi;
import com.touhoumod.character.roster.Lemuen;
import com.touhoumod.character.roster.Momiji;
import com.touhoumod.character.roster.Tenshi;
import com.touhoumod.character.roster.TestCharacter;
import com.touhoumod.character.roster.Youmu;
import net.minecraft.resources.Identifier;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 모든 캐릭터 목록. 새 캐릭터는
 * 1) character/roster/에 캐릭터 파일(출신 작품, 스탯, 스킬, 이펙트)을 만들고
 * 2) 여기에 한 줄 등록한 뒤
 * 3) 아이템 모델(assets/touhoumod/items/)과 번역(lang/)을 추가하면 된다.
 * 크리에이티브 탭에는 등록 순서대로 나온다.
 */
public final class Characters {
	private static final Map<Identifier, CharacterDefinition> REGISTRY = new LinkedHashMap<>();

	public static final CharacterDefinition TEST_CHARACTER = register(TestCharacter.create());
	public static final CharacterDefinition YOUMU = register(Youmu.create());
	public static final CharacterDefinition MARISA = register(Marisa.create());
	public static final CharacterDefinition DAIYOUSEI = register(Daiyousei.create());
	public static final CharacterDefinition HATATE = register(Hatate.create());
	public static final CharacterDefinition MOMIJI = register(Momiji.create());
	public static final CharacterDefinition KOISHI = register(Koishi.create());
	public static final CharacterDefinition EXIA = register(Exia.create());
	public static final CharacterDefinition JUNKO = register(Junko.create());
	public static final CharacterDefinition HOSHINO = register(Hoshino.create());
	public static final CharacterDefinition TENSHI = register(Tenshi.create());
	public static final CharacterDefinition LEMUEN = register(Lemuen.create());

	private Characters() {
	}

	private static CharacterDefinition register(CharacterDefinition definition) {
		if (REGISTRY.putIfAbsent(definition.id(), definition) != null) {
			throw new IllegalStateException("캐릭터 id 중복: " + definition.id());
		}
		return definition;
	}

	public static Collection<CharacterDefinition> all() {
		return Collections.unmodifiableCollection(REGISTRY.values());
	}

	public static CharacterDefinition get(Identifier id) {
		return REGISTRY.get(id);
	}
}
