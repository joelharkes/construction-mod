package com.constructionmod.client;

import com.constructionmod.blueprint.BlueprintItem;
import com.constructionmod.blueprint.Building;
import com.constructionmod.blueprint.Buildings;
import com.constructionmod.table.Cost;
import com.constructionmod.table.DraftingTableMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** The Drafting Table: buildings on the left, the picked one's size and price with a Make button, your inventory below. */
public class DraftingTableScreen extends AbstractContainerScreen<DraftingTableMenu> {
	private static final Identifier SLOT_SPRITE = Identifier.withDefaultNamespace("container/slot");
	private static final int WIDTH = 238;
	private static final int HEIGHT = 196;

	/** The list has room for 4 buildings; more needs scrolling. */
	private static final int LIST_X = 8;
	private static final int LIST_Y = 18;
	private static final int LIST_ENTRY = 21;
	private static final int INFO_X = 38;
	private static final int COST_Y = 56;
	private static final int COST_SPACING = 38;
	private static final int BUTTON_Y = 78;

	private static final int TEXT = 0xFF404040;
	private static final int GOOD = 0xFF2E7B2E;
	private static final int BAD = 0xFFC03030;

	private int selected;
	private Button makeButton;

	public DraftingTableScreen(DraftingTableMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, WIDTH, HEIGHT);
		inventoryLabelX = DraftingTableMenu.INVENTORY_X;
		inventoryLabelY = DraftingTableMenu.INVENTORY_Y - 11;
	}

	private Building building() {
		return Buildings.ALL.get(selected);
	}

	@Override
	protected void init() {
		super.init();
		makeButton = addRenderableWidget(Button.builder(Component.translatable("gui.construction_mod.make"),
				b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, selected))
				.bounds(leftPos + INFO_X, topPos + BUTTON_Y, 100, 20).build());
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		int x0 = leftPos;
		int y0 = topPos;

		// Panel like a vanilla container: dark edge, light inside, bevel
		graphics.fill(x0, y0, x0 + WIDTH, y0 + HEIGHT, 0xFF000000);
		graphics.fill(x0 + 1, y0 + 1, x0 + WIDTH - 1, y0 + HEIGHT - 1, 0xFFC6C6C6);
		graphics.fill(x0 + 1, y0 + 1, x0 + WIDTH - 2, y0 + 3, 0xFFFFFFFF);
		graphics.fill(x0 + 1, y0 + 1, x0 + 3, y0 + HEIGHT - 2, 0xFFFFFFFF);
		graphics.fill(x0 + 3, y0 + HEIGHT - 3, x0 + WIDTH - 1, y0 + HEIGHT - 1, 0xFF555555);
		graphics.fill(x0 + WIDTH - 3, y0 + 3, x0 + WIDTH - 1, y0 + HEIGHT - 1, 0xFF555555);
		// Line between the list and the info
		graphics.fill(x0 + INFO_X - 6, y0 + LIST_Y, x0 + INFO_X - 5, y0 + BUTTON_Y + 20, 0xFF8B8B8B);

		for (Slot slot : menu.slots) {
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SLOT_SPRITE, x0 + slot.x - 1, y0 + slot.y - 1, 18, 18);
		}
		for (int i = 0; i < Buildings.ALL.size(); i++) {
			int bx = x0 + LIST_X;
			int by = y0 + LIST_Y + i * LIST_ENTRY;
			int color = i == selected ? 0xFFFFFFFF : isOverEntry(i, mouseX, mouseY) ? 0xFFDDDDDD : 0xFF8B8B8B;
			graphics.fill(bx, by, bx + 20, by + 20, color);
			graphics.fill(bx + 1, by + 1, bx + 19, by + 19, 0xFF6F6F6F);
			graphics.item(BlueprintItem.of(Buildings.ALL.get(i)), bx + 2, by + 2);
		}
		List<Cost> costs = building().cost();
		for (int i = 0; i < costs.size(); i++) {
			graphics.item(new ItemStack(costs.get(i).icon()), x0 + INFO_X + i * COST_SPACING, y0 + COST_Y);
		}
		makeButton.active = Cost.canAfford(minecraft.player, costs);
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		super.extractLabels(graphics, mouseX, mouseY);
		Building building = building();
		graphics.text(font, building.name(), INFO_X, 20, TEXT, false);
		graphics.text(font, Component.translatable("item.construction_mod.blueprint.size", building.width(), building.depth(), building.height()),
				INFO_X, 31, TEXT, false);
		boolean free = minecraft.player.hasInfiniteMaterials();
		graphics.text(font, Component.translatable(free ? "gui.construction_mod.free" : "gui.construction_mod.cost"), INFO_X, 45, TEXT, false);
		// "×5" next to each icon: green if you have enough, red if not
		List<Cost> costs = building.cost();
		for (int i = 0; i < costs.size(); i++) {
			Cost cost = costs.get(i);
			graphics.text(font, "×" + cost.count(), INFO_X + i * COST_SPACING + 17, COST_Y + 5, cost.canAfford(minecraft.player) ? GOOD : BAD, false);
		}
	}

	@Override
	protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		super.extractTooltip(graphics, mouseX, mouseY);
		for (int i = 0; i < Buildings.ALL.size(); i++) {
			if (isOverEntry(i, mouseX, mouseY)) {
				graphics.setTooltipForNextFrame(font, Buildings.ALL.get(i).name(), mouseX, mouseY);
			}
		}
		List<Cost> costs = building().cost();
		for (int i = 0; i < costs.size(); i++) {
			int x = leftPos + INFO_X + i * COST_SPACING;
			int y = topPos + COST_Y;
			if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
				Cost cost = costs.get(i);
				graphics.setTooltipForNextFrame(font, Component.translatable("gui.construction_mod.have", cost.name(),
						cost.countIn(minecraft.player), cost.count()), mouseX, mouseY);
			}
		}
	}

	private boolean isOverEntry(int index, double mouseX, double mouseY) {
		int x = leftPos + LIST_X;
		int y = topPos + LIST_Y + index * LIST_ENTRY;
		return mouseX >= x && mouseX < x + 20 && mouseY >= y && mouseY < y + 20;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		for (int i = 0; i < Buildings.ALL.size(); i++) {
			if (isOverEntry(i, event.x(), event.y())) {
				selected = i;
				minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}
}
