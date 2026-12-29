package com.constructionmod.blueprint;

import com.constructionmod.table.Cost;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * One building a blueprint can make.
 *
 * @param id    also the name of its structure file: data/(namespace)/structure/(path).nbt
 * @param width blocks from left to right, seen from the front (shown to the player; the file decides the real size)
 * @param cost  what its blueprint costs at the Drafting Table
 */
public record Building(Identifier id, int width, int depth, int height, List<Cost> cost) {
	/** Lang key: building.(namespace).(path) */
	public static Component name(Identifier id) {
		return Component.translatable(id.toLanguageKey("building"));
	}

	public Component name() {
		return name(id);
	}
}
