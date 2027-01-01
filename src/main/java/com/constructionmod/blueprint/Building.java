package com.constructionmod.blueprint;

import com.constructionmod.table.Cost;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Locale;

/**
 * One building a blueprint can make.
 *
 * @param id    also the name of its structure file: data/(namespace)/structure/(path).nbt
 * @param width blocks from left to right, seen from the front
 * @param floor which layer of the file is the floor (level with the ground); layers below it are underground
 * @param category where it is in the Drafting Table
 * @param kind  how it fits in the world and against other pieces
 * @param cost  what its blueprint costs at the Drafting Table
 */
public record Building(Identifier id, Category category, int width, int depth, int height, int floor, Kind kind, List<Cost> cost) {
	/** In the order of the Drafting Table. Lang key: category.construction_mod.(name) */
	public enum Category {
		HOMES, WORK, DEFENCE, ROADS, ADVENTURE, MACHINES, PARTS;

		public Component displayName() {
			return Component.translatable("category.construction_mod." + name().toLowerCase(Locale.ROOT));
		}
	}

	public enum Kind {
		/** Stands on the ground, with a foundation on a slope. */
		HOUSE,
		/** Like a house, and slides sideways against what is already there. */
		WALL,
		/** Like a house, and lines up with the end of the road you add it to. */
		ROAD,
		/** Lines up like a road, and goes over water and gaps on pillars. */
		BRIDGE,
		/** Lies in the water, up to its floor. */
		SHIP
	}

	/** Lang key: building.(namespace).(path) */
	public static Component name(Identifier id) {
		return Component.translatable(id.toLanguageKey("building"));
	}

	public Component name() {
		return name(id);
	}

	/** One line on what it is for. Lang key: building.(namespace).(path).about */
	public Component about() {
		return Component.translatable(id.toLanguageKey("building") + ".about");
	}
}
