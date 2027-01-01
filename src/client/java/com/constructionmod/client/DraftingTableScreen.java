package com.constructionmod.client;

import com.constructionmod.blueprint.BlueprintItem;
import com.constructionmod.blueprint.Building;
import com.constructionmod.blueprint.Building.Category;
import com.constructionmod.blueprint.Buildings;
import com.constructionmod.table.Cost;
import com.constructionmod.table.DraftingTableMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Map;

/**
 * The Drafting Table, like a picture book: on the left the groups and the names of their buildings, on the right the picked
 * one in 3D (drag to turn), what it is for, its price with what you have of it, and the Make button.
 */
public class DraftingTableScreen extends AbstractContainerScreen<DraftingTableMenu> {
	// The smallest screen the game makes is 320 x 240
	private static final int WIDTH = 312;
	private static final int HEIGHT = 234;

	private static final int GROUP_X = 7;
	private static final int GROUP_Y = 7;
	private static final int GROUP_SPACING = 20;

	/** This many rows fit; the rest is reached with the mouse wheel or the scroll bar. */
	private static final int LIST_ROWS = 10;
	private static final int ROW_HEIGHT = 18;
	private static final int LIST_X = 7;
	private static final int LIST_Y = 41;
	private static final int LIST_WIDTH = 132;
	private static final int LIST_HEIGHT = LIST_ROWS * ROW_HEIGHT + 4;
	private static final int BAR_X = LIST_X + LIST_WIDTH + 1;
	private static final int BAR_WIDTH = 5;

	private static final int INFO_X = 151;
	private static final int INFO_WIDTH = WIDTH - INFO_X - 8;
	private static final int PICTURE_Y = 7;
	private static final int PICTURE_HEIGHT = 84;
	private static final int NAME_Y = 95;
	private static final int ABOUT_Y = 117;
	private static final int COST_Y = 138;
	private static final int COST_ROW = 17;
	private static final int COST_ROWS = 3;
	private static final int MISSING_Y = 193;
	private static final int BUTTON_Y = 206;

	private static final int TEXT = 0xFF404040;
	private static final int SOFT_TEXT = 0xFF5A5A5A;
	private static final int GOOD = 0xFF1D5C1D;
	private static final int BAD = 0xFFA01818;

	private static final Map<Category, ItemStack> GROUP_ICONS = Map.of(
			Category.HOMES, BlueprintItem.of(Buildings.STARTER_HUT), Category.WORK, BlueprintItem.of(Buildings.SMITHY),
			Category.DEFENCE, BlueprintItem.of(Buildings.CASTLE), Category.ROADS, BlueprintItem.of(Buildings.ROAD),
			Category.ADVENTURE, BlueprintItem.of(Buildings.PIRATE_SHIP), Category.MACHINES, new ItemStack(Items.PISTON),
			Category.PARTS, new ItemStack(Items.REDSTONE));

	/** Seen from the front, a bit from the side. */
	private static final float FRONT = 30;

	/** The last one picked: the table opens there again. */
	private static Building selected = Buildings.ALL.getFirst();

	/** The first row shown. */
	private int scroll;
	private float turn = FRONT;
	private boolean draggingBar;
	private boolean draggingPicture;
	private Button makeButton;

	public DraftingTableScreen(DraftingTableMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, WIDTH, HEIGHT);
	}

	@Override
	protected void init() {
		super.init();
		makeButton = addRenderableWidget(Button.builder(Component.translatable("gui.construction_mod.make"),
				b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, Buildings.ALL.indexOf(selected)))
				.bounds(leftPos + INFO_X, topPos + BUTTON_Y, INFO_WIDTH, 20).build());
		select(selected);
	}

	/** The menu has your inventory, so the client knows what you can pay. It is not shown. */
	@Override
	protected void updateSlotWidgets() {
		setSlotWidgets(List.of());
	}

	private static List<Building> shown() {
		return Buildings.in(selected.category());
	}

	/** Picks a building (also used by the screenshot test). */
	public void select(Building building) {
		if (building != selected) {
			turn = FRONT;
		}
		selected = building;
		int row = shown().indexOf(building);
		scrollTo(Math.clamp(scroll, Math.max(0, row - LIST_ROWS + 1), row));
	}

	/** The picked building (for the screenshot test). */
	public Building selected() {
		return selected;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		int mouseX = graphics.mouseX();
		int mouseY = graphics.mouseY();
		int x0 = leftPos;
		int y0 = topPos;

		// Panel like a vanilla container: dark edge, light inside, bevel
		graphics.fill(x0, y0, x0 + WIDTH, y0 + HEIGHT, 0xFF000000);
		graphics.fill(x0 + 1, y0 + 1, x0 + WIDTH - 1, y0 + HEIGHT - 1, 0xFFC6C6C6);
		graphics.fill(x0 + 1, y0 + 1, x0 + WIDTH - 2, y0 + 3, 0xFFFFFFFF);
		graphics.fill(x0 + 1, y0 + 1, x0 + 3, y0 + HEIGHT - 2, 0xFFFFFFFF);
		graphics.fill(x0 + 3, y0 + HEIGHT - 3, x0 + WIDTH - 1, y0 + HEIGHT - 1, 0xFF555555);
		graphics.fill(x0 + WIDTH - 3, y0 + 3, x0 + WIDTH - 1, y0 + HEIGHT - 1, 0xFF555555);

		for (Category category : Category.values()) {
			int x = groupX(category);
			int y = y0 + GROUP_Y;
			boolean on = category == selected.category();
			graphics.fill(x, y, x + 19, y + 20, on ? 0xFFFFFFFF : 0xFF373737);
			graphics.fill(x + 1, y + 1, x + 19, y + 20, on ? 0xFF555555 : 0xFFFFFFFF);
			graphics.fill(x + 1, y + 1, x + 18, y + 19, on ? 0xFFDDDDDD : isOverGroup(category, mouseX, mouseY) ? 0xFFA8A8A8 : 0xFF8B8B8B);
			graphics.item(GROUP_ICONS.get(category), x + 1, y + 2);
		}

		sunken(graphics, x0 + LIST_X, y0 + LIST_Y, LIST_WIDTH, LIST_HEIGHT, 0xFF5B5B5B);
		List<Building> list = shown();
		for (int i = scroll; i < endShown(); i++) {
			int x = x0 + LIST_X + 2;
			int y = rowY(i);
			boolean on = list.get(i) == selected;
			if (on || isOverRow(i, mouseX, mouseY)) {
				graphics.fill(x, y, x + LIST_WIDTH - 4, y + ROW_HEIGHT, on ? 0xFFFFFFFF : 0xFF787878);
			}
			graphics.item(BlueprintItem.of(list.get(i)), x + 1, y + 1);
			graphics.text(font, shortened(list.get(i).name(), LIST_WIDTH - 26), x + 20, y + 5, on ? 0xFF202020 : 0xFFFFFFFF, !on);
		}
		if (maxScroll() > 0) {
			int barLength = barLength();
			int barY = y0 + LIST_Y + (LIST_HEIGHT - barLength) * scroll / maxScroll();
			graphics.fill(x0 + BAR_X, y0 + LIST_Y, x0 + BAR_X + BAR_WIDTH, y0 + LIST_Y + LIST_HEIGHT, 0xFF8B8B8B);
			graphics.fill(x0 + BAR_X, barY, x0 + BAR_X + BAR_WIDTH, barY + barLength, 0xFFFFFFFF);
			graphics.fill(x0 + BAR_X + 1, barY + 1, x0 + BAR_X + BAR_WIDTH, barY + barLength, 0xFF555555);
		}

		sunken(graphics, x0 + INFO_X, y0 + PICTURE_Y, INFO_WIDTH, PICTURE_HEIGHT, 0xFF41566E);
		BuildingPicture.add(selected, turn, x0 + INFO_X + 1, y0 + PICTURE_Y + 1, x0 + INFO_X + INFO_WIDTH - 1, y0 + PICTURE_Y + PICTURE_HEIGHT - 1);

		List<Cost> costs = selected.cost();
		for (int i = 0; i < costs.size(); i++) {
			graphics.item(new ItemStack(costs.get(i).icon()), x0 + costX(i), y0 + costY(i));
		}
		makeButton.active = Cost.canAfford(minecraft.player, costs);
	}

	private static void sunken(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
		graphics.fill(x, y, x + width, y + height, 0xFF373737);
		graphics.fill(x + 1, y + 1, x + width, y + height, 0xFFFFFFFF);
		graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, color);
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor graphics) {
		graphics.text(font, selected.category().displayName(), LIST_X + 1, 30, TEXT, false);

		graphics.text(font, shortened(selected.name(), INFO_WIDTH), INFO_X, NAME_Y, 0xFF202020, false);
		graphics.text(font, Component.translatable("item.construction_mod.blueprint.size", selected.width(), selected.depth(),
				selected.height() - selected.floor()), INFO_X, NAME_Y + 11, SOFT_TEXT, false);
		List<FormattedCharSequence> about = font.split(selected.about(), INFO_WIDTH);
		for (int i = 0; i < Math.min(2, about.size()); i++) {
			graphics.text(font, about.get(i), INFO_X, ABOUT_Y + i * 10, TEXT, false);
		}

		// "24/60" next to each icon: green if you have enough, red if not. Only "60" when there are many kinds, or in creative
		boolean free = minecraft.player.hasInfiniteMaterials();
		List<Cost> costs = selected.cost();
		for (int i = 0; i < costs.size(); i++) {
			Cost cost = costs.get(i);
			String count = free || costColumns() > 2 ? "×" + cost.count() : Math.min(cost.countIn(minecraft.player), cost.count()) + "/" + cost.count();
			graphics.text(font, count, costX(i) + 18, costY(i) + 5, cost.canAfford(minecraft.player) ? GOOD : BAD, false);
		}
		if (free) {
			graphics.text(font, Component.translatable("gui.construction_mod.free"), INFO_X, MISSING_Y, GOOD, false);
		} else {
			costs.stream().filter(cost -> !cost.canAfford(minecraft.player)).findFirst().ifPresent(cost -> graphics.text(font,
					shortened(Component.translatable("gui.construction_mod.missing", cost.count() - cost.countIn(minecraft.player), cost.name()), INFO_WIDTH),
					INFO_X, MISSING_Y, BAD, false));
		}
	}

	private Component shortened(Component text, int width) {
		String all = text.getString();
		return font.width(all) <= width ? text : Component.literal(font.plainSubstrByWidth(all, width - font.width("...")) + "...");
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		int mouseX = graphics.mouseX();
		int mouseY = graphics.mouseY();
		for (Category category : Category.values()) {
			if (isOverGroup(category, mouseX, mouseY)) {
				graphics.setTooltipForNextFrame(font, category.displayName(), mouseX, mouseY);
			}
		}
		for (int i = scroll; i < endShown(); i++) {
			Component name = shown().get(i).name();
			if (isOverRow(i, mouseX, mouseY) && font.width(name) > LIST_WIDTH - 26) {
				graphics.setTooltipForNextFrame(font, name, mouseX, mouseY);
			}
		}
		if (isOverPicture(mouseX, mouseY) && !draggingPicture) {
			graphics.setTooltipForNextFrame(font, Component.translatable("gui.construction_mod.turn"), mouseX, mouseY);
		}
		List<Cost> costs = selected.cost();
		for (int i = 0; i < costs.size(); i++) {
			if (isOver(costX(i), costY(i), INFO_WIDTH / costColumns(), 16, mouseX, mouseY)) {
				Cost cost = costs.get(i);
				graphics.setTooltipForNextFrame(font, Component.translatable("gui.construction_mod.have", cost.name(),
						cost.countIn(minecraft.player), cost.count()), mouseX, mouseY);
			}
		}
	}

	private static int maxScroll() {
		return Math.max(0, shown().size() - LIST_ROWS);
	}

	private static int barLength() {
		return LIST_HEIGHT * LIST_ROWS / Math.max(LIST_ROWS, shown().size());
	}

	private int endShown() {
		return Math.min(shown().size(), scroll + LIST_ROWS);
	}

	private void scrollTo(int row) {
		scroll = Math.clamp(row, 0, maxScroll());
	}

	private int groupX(Category category) {
		return leftPos + GROUP_X + category.ordinal() * GROUP_SPACING;
	}

	private int rowY(int index) {
		return topPos + LIST_Y + 2 + (index - scroll) * ROW_HEIGHT;
	}

	private static int costColumns() {
		return Math.max(2, Mth.positiveCeilDiv(selected.cost().size(), COST_ROWS));
	}

	/** Place of a cost inside the panel. */
	private static int costX(int index) {
		return INFO_X + index % costColumns() * (INFO_WIDTH / costColumns());
	}

	private static int costY(int index) {
		return COST_Y + index / costColumns() * COST_ROW;
	}

	/** x and y inside the panel. */
	private boolean isOver(int x, int y, int width, int height, double mouseX, double mouseY) {
		return mouseX >= leftPos + x && mouseX < leftPos + x + width && mouseY >= topPos + y && mouseY < topPos + y + height;
	}

	private boolean isOverGroup(Category category, double mouseX, double mouseY) {
		return isOver(GROUP_X + category.ordinal() * GROUP_SPACING, GROUP_Y, 19, 20, mouseX, mouseY);
	}

	private boolean isOverRow(int index, double mouseX, double mouseY) {
		return isOver(LIST_X + 2, LIST_Y + 2 + (index - scroll) * ROW_HEIGHT, LIST_WIDTH - 4, ROW_HEIGHT, mouseX, mouseY);
	}

	private boolean isOverPicture(double mouseX, double mouseY) {
		return isOver(INFO_X, PICTURE_Y, INFO_WIDTH, PICTURE_HEIGHT, mouseX, mouseY);
	}

	private void dragBar(double mouseY) {
		double part = (mouseY - topPos - LIST_Y - barLength() / 2.0) / Math.max(1, LIST_HEIGHT - barLength());
		scrollTo((int) Math.round(part * maxScroll()));
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (isOver(LIST_X, LIST_Y, LIST_WIDTH + 1 + BAR_WIDTH, LIST_HEIGHT, mouseX, mouseY) && scrollY != 0) {
			scrollTo(scroll - (int) Math.signum(scrollY));
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (draggingBar) {
			dragBar(event.y());
			return true;
		}
		if (draggingPicture) {
			turn = Mth.wrapDegrees(turn + (float) dx * 2);
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		draggingBar = false;
		draggingPicture = false;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (maxScroll() > 0 && isOver(BAR_X, LIST_Y, BAR_WIDTH, LIST_HEIGHT, event.x(), event.y())) {
			draggingBar = true;
			dragBar(event.y());
			return true;
		}
		if (isOverPicture(event.x(), event.y())) {
			draggingPicture = true;
			return true;
		}
		for (Category category : Category.values()) {
			if (isOverGroup(category, event.x(), event.y())) {
				return pick(Buildings.in(category).getFirst());
			}
		}
		for (int i = scroll; i < endShown(); i++) {
			if (isOverRow(i, event.x(), event.y())) {
				return pick(shown().get(i));
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	private boolean pick(Building building) {
		select(building);
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
		return true;
	}
}
