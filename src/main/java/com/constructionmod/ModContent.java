package com.constructionmod;

import com.constructionmod.blueprint.BlueprintItem;
import com.constructionmod.blueprint.BlueprintPlan;
import com.constructionmod.blueprint.Buildings;
import com.constructionmod.table.DraftingTableBlock;
import com.constructionmod.table.DraftingTableMenu;

import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.item.v1.ItemComponentTooltipProviderRegistry;

import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import java.util.function.Function;

/** Registers every block, item, menu and creative tab of the mod. */
public final class ModContent {
	/** Which building a blueprint makes. */
	public static final DataComponentType<BlueprintPlan> BLUEPRINT_PLAN = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
			ConstructionMod.id("plan"),
			DataComponentType.<BlueprintPlan>builder().persistent(BlueprintPlan.CODEC).networkSynchronized(BlueprintPlan.STREAM_CODEC).build());
	/** One item for all buildings; {@link BlueprintItem#of} makes the stack for one. */
	public static final Item BLUEPRINT = registerItem("blueprint", BlueprintItem::new, new Item.Properties().stacksTo(16));

	public static final Block DRAFTING_TABLE = registerBlock("drafting_table", DraftingTableBlock::new, BlockBehaviour.Properties.of()
			.mapColor(MapColor.WOOD)
			.strength(2.5f)
			.sound(BlockSoundSets.WOOD)
			.ignitedByLava());
	public static final Item DRAFTING_TABLE_ITEM = registerItem("drafting_table",
			p -> new BlockItem(DRAFTING_TABLE, p.useBlockDescriptionPrefix()), new Item.Properties());
	public static final MenuType<DraftingTableMenu> DRAFTING_TABLE_MENU = Registry.register(BuiltInRegistries.MENU,
			ConstructionMod.id("drafting_table"), new MenuType<>(DraftingTableMenu::new, FeatureFlags.VANILLA_SET));

	private ModContent() {
	}

	private static Block registerBlock(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, ConstructionMod.id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties.setId(key)));
	}

	private static Item registerItem(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, ConstructionMod.id(name));
		Item item = factory.apply(properties.setId(key));
		if (item instanceof BlockItem blockItem) {
			blockItem.registerBlocks(Item.BY_BLOCK, item);
		}
		return Registry.register(BuiltInRegistries.ITEM, key, item);
	}

	public static void init() {
		ItemComponentTooltipProviderRegistry.addLast(BLUEPRINT_PLAN);
		CreativeModeTab tab = FabricCreativeModeTab.builder()
				.title(Component.translatable("itemGroup.construction_mod"))
				.icon(() -> BlueprintItem.of(Buildings.STARTER_HUT))
				.displayItems((context, output) -> {
					output.accept(DRAFTING_TABLE_ITEM);
					Buildings.ALL.forEach(building -> output.accept(BlueprintItem.of(building)));
				})
				.build();
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, ConstructionMod.id("construction"), tab);
	}
}
