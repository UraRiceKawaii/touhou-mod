package com.touhoumod.item;

import com.touhoumod.TouhouMod;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 크리에이티브 탭. 캐릭터 선택 아이템과 점령전 아이템(팀 선택, 점령지 설치)을 보여 준다 (스킬 아이템은 캐릭터를 골라야 얻을 수 있음). */
public final class ModItemGroups {
	public static final ResourceKey<CreativeModeTab> CHARACTERS =
			ResourceKey.create(Registries.CREATIVE_MODE_TAB, TouhouMod.id("characters"));

	private ModItemGroups() {
	}

	public static void register() {
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, CHARACTERS, FabricCreativeModeTab.builder()
				.title(Component.translatable("itemGroup.touhoumod.characters"))
				.icon(() -> ModItems.allSelectItems().isEmpty()
						? new ItemStack(Items.NETHER_STAR)
						: new ItemStack(ModItems.allSelectItems().getFirst()))
				.displayItems((parameters, output) -> {
					ModItems.allSelectItems().forEach(output::accept);
					ModItems.zoneItems().forEach(output::accept);
					ModItems.ffaItems().forEach(output::accept);
					ModItems.raceItems().forEach(output::accept);
				})
				.build());
	}
}
