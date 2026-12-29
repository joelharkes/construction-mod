package com.constructionmod.blueprint;

import com.constructionmod.ConstructionMod;
import com.constructionmod.table.Cost;

import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Every building and its price, in the order of the Drafting Table and the creative tab.
 * A price must be at least what the blocks are worth (tools/make_buildings.py prints that), or players can build,
 * break it down and come out ahead.
 */
public final class Buildings {
	public static final Building STARTER_HUT = new Building(ConstructionMod.id("starter_hut"), 7, 7, 8, List.of(
			Cost.of(ItemTags.LOGS, Items.OAK_LOG, "logs", 60),
			Cost.of(Items.COBBLESTONE, 24),
			Cost.of(Items.GLASS, 5),
			Cost.of(ItemTags.WOOL, Items.WOOL.pick(DyeColor.WHITE), "wool", 3),
			Cost.of(Items.COAL, 1)));

	public static final List<Building> ALL = List.of(STARTER_HUT);

	private Buildings() {
	}

	public static @Nullable Building get(Identifier id) {
		for (Building building : ALL) {
			if (building.id().equals(id)) {
				return building;
			}
		}
		return null;
	}
}
