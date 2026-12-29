package com.constructionmod.table;

import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * One part of a price: an item, or any item of a tag (like all logs), and how many. Paid from the inventory.
 * In one price no item may count for two parts: each part is checked on its own.
 *
 * @param icon the item itself, or the one shown for the tag
 */
public record Cost(Item icon, @Nullable TagKey<Item> tag, Component name, int count) {
	public static Cost of(Item item, int count) {
		return new Cost(item, null, Component.translatable(item.getDescriptionId()), count);
	}

	/** {@code name}: lang key cost.construction_mod.(name) */
	public static Cost of(TagKey<Item> tag, Item icon, String name, int count) {
		return new Cost(icon, tag, Component.translatable("cost.construction_mod." + name), count);
	}

	private boolean matches(ItemStack stack) {
		return tag == null ? stack.is(icon) : stack.is(tag);
	}

	public int countIn(Player player) {
		Inventory inventory = player.getInventory();
		int found = 0;
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			ItemStack stack = inventory.getItem(i);
			if (matches(stack)) {
				found += stack.getCount();
			}
		}
		return found;
	}

	/** Creative players can always pay. */
	public boolean canAfford(Player player) {
		return player.hasInfiniteMaterials() || countIn(player) >= count;
	}

	public static boolean canAfford(Player player, List<Cost> costs) {
		return costs.stream().allMatch(cost -> cost.canAfford(player));
	}

	/** Takes the items out of the inventory (nothing in creative). False, and nothing taken, if there isn't enough. */
	public static boolean pay(Player player, List<Cost> costs) {
		if (!canAfford(player, costs)) {
			return false;
		}
		if (player.hasInfiniteMaterials()) {
			return true;
		}
		Inventory inventory = player.getInventory();
		for (Cost cost : costs) {
			int left = cost.count();
			for (int i = 0; i < Inventory.INVENTORY_SIZE && left > 0; i++) {
				ItemStack stack = inventory.getItem(i);
				if (cost.matches(stack)) {
					int take = Math.min(left, stack.getCount());
					stack.shrink(take);
					left -= take;
				}
			}
		}
		inventory.setChanged();
		return true;
	}
}
