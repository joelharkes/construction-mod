package com.constructionmod.table;

import com.constructionmod.ModContent;
import com.constructionmod.blueprint.BlueprintItem;
import com.constructionmod.blueprint.Building;
import com.constructionmod.blueprint.Buildings;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;

/**
 * Only shows your inventory. The screen's Make button sends a button id (vanilla's container button packet): the place
 * of the building in {@link Buildings#ALL}. The server checks the price and gives the blueprint.
 */
public class DraftingTableMenu extends AbstractContainerMenu {
	/** Inventory position inside the screen; the screen draws around it. */
	public static final int INVENTORY_X = 58;
	public static final int INVENTORY_Y = 138;

	private final ContainerLevelAccess access;

	public DraftingTableMenu(int containerId, Inventory inventory) {
		this(containerId, inventory, ContainerLevelAccess.NULL);
	}

	public DraftingTableMenu(int containerId, Inventory inventory, ContainerLevelAccess access) {
		super(ModContent.DRAFTING_TABLE_MENU, containerId);
		this.access = access;
		addStandardInventorySlots(inventory, INVENTORY_X, INVENTORY_Y);
	}

	@Override
	public boolean clickMenuButton(Player player, int buttonId) {
		if (buttonId < 0 || buttonId >= Buildings.ALL.size()) {
			return false;
		}
		Building building = Buildings.ALL.get(buttonId);
		if (!Cost.pay(player, building.cost())) {
			return false;
		}
		player.getInventory().placeItemBackInInventory(BlueprintItem.of(building), Prediction.SERVER_ONLY);
		access.execute((level, pos) -> level.playSound(null, pos, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.BLOCKS, 1.0f, 1.0f));
		return true;
	}

	@Override
	public ItemStack quickMoveStack(Player player, int slotIndex) {
		// Shift-click does nothing here: there are no table slots to move items into
		return ItemStack.EMPTY;
	}

	@Override
	public boolean stillValid(Player player) {
		return stillValid(access, player, ModContent.DRAFTING_TABLE);
	}
}
