package com.constructionmod.blueprint;

import com.constructionmod.ConstructionMod;
import com.constructionmod.blueprint.Building.Category;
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
	public static final Building STARTER_HUT = building("starter_hut", Category.HOMES, 7, 7, 8,
			logs(60), cobblestone(24), glass(5), wool(3), coal(1));
	public static final Building BIG_HOUSE = building("big_house", Category.HOMES, 13, 11, 15,
			logs(240), cobblestone(200), glass(12), wool(6), coal(20), iron(2));
	public static final Building FARM_HOUSE = building("farm_house", Category.HOMES, 17, 12, 9,
			logs(95), cobblestone(60), glass(4), wool(6), coal(2), Cost.of(Items.WHEAT, 36), Cost.of(Items.WHEAT_SEEDS, 46));
	public static final Building CASTLE = building("castle", Category.DEFENCE, 21, 21, 13,
			logs(45), cobblestone(1300), glass(5), wool(14), coal(130), iron(6));
	public static final Building RESTAURANT = building("restaurant", Category.HOMES, 13, 12, 9,
			logs(135), cobblestone(140), glass(8), wool(26), coal(18), iron(12));
	public static final Building WELL = building("well", Category.WORK, 4, 4, 6,
			logs(10), cobblestone(24), coal(1), iron(1));
	public static final Building STORAGE_ROOM = building("storage_room", Category.WORK, 13, 11, 11,
			logs(270), cobblestone(90), glass(4), coal(2), iron(4), Cost.of(Items.COPPER_INGOT, 8));
	/** Its shaft goes 20 deep. */
	public static final Building MINE_ENTRANCE = building("mine_entrance", Category.WORK, 7, 7, 28, 20, Building.Kind.HOUSE,
			logs(65), cobblestone(510), glass(2), coal(3));
	public static final Building ANIMAL_BARN = building("animal_barn", Category.WORK, 15, 13, 13,
			logs(200), cobblestone(130), glass(5), coal(2), iron(6), Cost.of(Items.WHEAT, 36));
	public static final Building GREENHOUSE = building("greenhouse", Category.WORK, 11, 9, 10,
			logs(55), cobblestone(70), glass(160), coal(10), Cost.of(Items.WHEAT_SEEDS, 12), Cost.of(Items.CARROT, 12),
			Cost.of(Items.POTATO, 12), Cost.of(Items.BEETROOT_SEEDS, 12));
	public static final Building LIBRARY = building("library", Category.WORK, 11, 12, 11,
			logs(150), cobblestone(180), glass(8), coal(20), iron(8), Cost.of(Items.BOOK, 57));
	public static final Building SMITHY = building("smithy", Category.WORK, 11, 9, 13,
			logs(60), cobblestone(315), glass(3), coal(18), iron(16));
	public static final Building NETHER_PORTAL = building("nether_portal", Category.ADVENTURE, 10, 7, 9,
			logs(15), cobblestone(125), coal(20), Cost.of(Items.OBSIDIAN, 14));
	public static final Building TREEHOUSE = building("treehouse", Category.HOMES, 11, 11, 17,
			logs(160), glass(4), wool(3), coal(1), iron(2));
	public static final Building PIRATE_SHIP = building("pirate_ship", Category.ADVENTURE, 9, 25, 21, 2, Building.Kind.SHIP,
			logs(235), glass(3), wool(95), coal(2), iron(4));
	public static final Building LIGHTHOUSE = building("lighthouse", Category.ADVENTURE, 9, 9, 26,
			logs(55), cobblestone(195), glass(28), coal(28), Cost.of(Items.SAND, 94), Cost.of(Items.GRAVEL, 94),
			Cost.of(Items.DYE.pick(DyeColor.RED), 12), Cost.of(Items.DYE.pick(DyeColor.WHITE), 12));
	public static final Building WINDMILL = building("windmill", Category.HOMES, 13, 8, 16,
			logs(130), cobblestone(80), glass(3), wool(19), coal(8), iron(1), Cost.of(Items.WHEAT, 27));
	public static final Building WATCHTOWER = building("watchtower", Category.DEFENCE, 5, 5, 14,
			logs(80), cobblestone(25), coal(1), iron(1));
	public static final Building ARENA = building("arena", Category.ADVENTURE, 17, 17, 7,
			logs(50), cobblestone(585), coal(45), Cost.of(Items.SAND, 81));
	public static final Building STONE_WALL = wall("stone_wall", 8, 2, 6,
			cobblestone(76), coal(6));
	public static final Building STONE_WALL_CORNER = wall("stone_wall_corner", 5, 5, 8,
			logs(5), cobblestone(128), coal(12));
	public static final Building STONE_WALL_GATE = wall("stone_wall_gate", 8, 2, 8,
			logs(2), cobblestone(72), coal(6));
	public static final Building WOODEN_WALL = wall("wooden_wall", 8, 1, 5,
			logs(20), cobblestone(8));
	public static final Building WOODEN_WALL_CORNER = wall("wooden_wall_corner", 3, 3, 8,
			logs(32), cobblestone(9));
	public static final Building WOODEN_WALL_GATE = wall("wooden_wall_gate", 8, 1, 7,
			logs(24), cobblestone(8), coal(1));

	public static final Building ROAD = building("road", Category.ROADS, 5, 8, 5, 0, Building.Kind.ROAD,
			logs(3), cobblestone(40), coal(3), iron(2));
	public static final Building ROAD_CROSSING = building("road_crossing", Category.ROADS, 5, 5, 5, 0, Building.Kind.ROAD,
			logs(3), cobblestone(25), coal(2), iron(2));
	public static final Building BRIDGE = building("bridge", Category.ROADS, 5, 8, 5, 1, Building.Kind.BRIDGE,
			logs(1), cobblestone(58), coal(5), iron(2));
	public static final Building ROAD_CORNER_RIGHT = building("road_corner_right", Category.ROADS, 5, 5, 5, 0, Building.Kind.ROAD,
			logs(2), cobblestone(25), coal(2), iron(1));
	public static final Building ROAD_CORNER_LEFT = building("road_corner_left", Category.ROADS, 5, 5, 5, 0, Building.Kind.ROAD,
			logs(2), cobblestone(25), coal(2), iron(1));

	/** Redstone machines: tidy at the front, the works can be seen at the back. */
	public static final Building AUTOMATIC_DOOR = building("automatic_door", Category.MACHINES, 8, 5, 6,
			logs(9), cobblestone(75), coal(11), iron(4));
	public static final Building PISTON_DOOR = building("piston_door", Category.MACHINES, 10, 6, 6,
			logs(5), cobblestone(150), coal(20), iron(4), redstone(30), Cost.of(Items.SLIME_BALL, 4));
	public static final Building DRAWBRIDGE = building("drawbridge", Category.MACHINES, 8, 8, 6, 3, Building.Kind.HOUSE,
			logs(1), cobblestone(150), coal(20), iron(35), redstone(12));
	public static final Building CODE_DOOR = building("code_door", Category.MACHINES, 10, 5, 5,
			logs(2), cobblestone(110), coal(15), iron(2), redstone(15));
	public static final Building CANE_FARM = building("cane_farm", Category.MACHINES, 10, 5, 7,
			logs(30), cobblestone(245), coal(25), glass(30), iron(12),
			redstone(30), Cost.of(Items.QUARTZ, 7), Cost.of(Items.SUGAR_CANE, 7), Cost.of(Items.SAND, 7));
	public static final Building MELON_FARM = building("melon_farm", Category.MACHINES, 7, 4, 7,
			logs(45), cobblestone(115), coal(10), glass(20), iron(50),
			redstone(30), Cost.of(Items.QUARTZ, 4), Cost.of(Items.MELON_SEEDS, 4));
	public static final Building EGG_FARM = building("egg_farm", Category.MACHINES, 4, 4, 5,
			logs(25), cobblestone(25), coal(3), glass(15), iron(20));
	public static final Building WHEAT_FARM = building("wheat_farm", Category.MACHINES, 7, 10, 6,
			logs(15), cobblestone(195), coal(25), glass(10), iron(35),
			Cost.of(Items.WHEAT_SEEDS, 30), redstone(15), Cost.of(Items.STRING, 6));
	public static final Building SUPER_SMELTER = building("super_smelter", Category.MACHINES, 7, 3, 6,
			logs(55), cobblestone(70), coal(6), glass(1), iron(60));
	public static final Building ITEM_SORTER = building("item_sorter", Category.MACHINES, 9, 5, 6,
			logs(50), cobblestone(135), coal(35), glass(3), iron(80), redstone(30), Cost.of(Items.QUARTZ, 3));
	public static final Building WATER_ELEVATOR = building("water_elevator", Category.MACHINES, 5, 4, 16,
			logs(65), cobblestone(115), coal(20), glass(20), Cost.of(Items.SOUL_SAND, 1));
	public static final Building NIGHT_LIGHT = building("night_light", Category.MACHINES, 3, 3, 5,
			logs(4), cobblestone(9), coal(2), glass(3), redstone(20),
			Cost.of(Items.QUARTZ, 3), Cost.of(Items.GLOWSTONE_DUST, 20));
	public static final Building TARGET_RANGE = building("target_range", Category.MACHINES, 7, 11, 6,
			logs(25), cobblestone(45), coal(7), Cost.of(Items.WHEAT, 30), redstone(25),
			Cost.of(Items.GLOWSTONE_DUST, 12), Cost.of(Items.SAND, 35));
	public static final Building MINECART_STATION = building("minecart_station", Category.MACHINES, 5, 9, 6,
			logs(20), cobblestone(60), coal(8), iron(2), redstone(20), Cost.of(Items.GOLD_INGOT, 3));

	/** Small redstone circuits, to build your own machines with: in at the front, out at the back. */
	public static final Building TIMER = building("timer", Category.PARTS, 5, 6, 2,
			logs(3), cobblestone(65), coal(9), wool(2), redstone(45));
	public static final Building BLINKER = building("blinker", Category.PARTS, 3, 5, 2,
			logs(1), cobblestone(25), coal(3), wool(2), redstone(15));
	public static final Building ON_OFF_BUTTON = building("on_off_button", Category.PARTS, 1, 4, 2,
			logs(1), cobblestone(6), coal(1), wool(2), Cost.of(Items.COPPER_INGOT, 7),
			redstone(5), Cost.of(Items.QUARTZ, 1), Cost.of(Items.BLAZE_ROD, 1), Cost.of(Items.HONEYCOMB, 1));
	public static final Building MEMORY = building("memory", Category.PARTS, 4, 4, 2,
			logs(1), cobblestone(20), coal(3), wool(3), redstone(8));
	public static final Building NOT_GATE = building("not_gate", Category.PARTS, 1, 5, 2,
			logs(1), cobblestone(5), coal(1), wool(2), redstone(3));
	public static final Building AND_GATE = building("and_gate", Category.PARTS, 3, 5, 3,
			logs(2), cobblestone(25), coal(3), wool(3), redstone(11));
	public static final Building OR_GATE = building("or_gate", Category.PARTS, 3, 4, 2,
			logs(1), cobblestone(20), coal(2), wool(3), redstone(10));
	public static final Building SIGNAL_LIFT = building("signal_lift", Category.PARTS, 1, 4, 6,
			logs(1), cobblestone(12), coal(2), wool(3), redstone(6));

	public static final List<Building> ALL = List.of(
			STARTER_HUT, BIG_HOUSE, FARM_HOUSE, CASTLE, RESTAURANT, WELL,
			STORAGE_ROOM, MINE_ENTRANCE, ANIMAL_BARN, GREENHOUSE, LIBRARY, SMITHY,
			NETHER_PORTAL, TREEHOUSE, PIRATE_SHIP, LIGHTHOUSE, WINDMILL, WATCHTOWER,
			ARENA, STONE_WALL, STONE_WALL_CORNER, STONE_WALL_GATE, WOODEN_WALL, WOODEN_WALL_CORNER,
			WOODEN_WALL_GATE, ROAD, ROAD_CROSSING, BRIDGE, ROAD_CORNER_RIGHT, ROAD_CORNER_LEFT,
			AUTOMATIC_DOOR, PISTON_DOOR, DRAWBRIDGE, CODE_DOOR, CANE_FARM, MELON_FARM,
			EGG_FARM, WHEAT_FARM, SUPER_SMELTER, ITEM_SORTER, WATER_ELEVATOR,
			NIGHT_LIGHT, TARGET_RANGE, MINECART_STATION,
			TIMER, BLINKER, ON_OFF_BUTTON, MEMORY, NOT_GATE, AND_GATE, OR_GATE, SIGNAL_LIFT);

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

	/** One group of the Drafting Table, in order. */
	public static List<Building> in(Category category) {
		return ALL.stream().filter(building -> building.category() == category).toList();
	}

	private static Building building(String name, Category category, int width, int depth, int height, Cost... cost) {
		return building(name, category, width, depth, height, 0, Building.Kind.HOUSE, cost);
	}

	private static Building building(String name, Category category, int width, int depth, int height, int floor, Building.Kind kind, Cost... cost) {
		return new Building(ConstructionMod.id(name), category, width, depth, height, floor, kind, List.of(cost));
	}

	/** A wall piece: the next one slides against it. */
	private static Building wall(String name, int width, int depth, int height, Cost... cost) {
		return building(name, Category.DEFENCE, width, depth, height, 0, Building.Kind.WALL, cost);
	}

	private static Cost logs(int count) {
		return Cost.of(ItemTags.LOGS, Items.OAK_LOG, "logs", count);
	}

	private static Cost cobblestone(int count) {
		return Cost.of(Items.COBBLESTONE, count);
	}

	private static Cost glass(int count) {
		return Cost.of(Items.GLASS, count);
	}

	private static Cost wool(int count) {
		return Cost.of(ItemTags.WOOL, Items.WOOL.pick(DyeColor.WHITE), "wool", count);
	}

	private static Cost coal(int count) {
		return Cost.of(Items.COAL, count);
	}

	private static Cost redstone(int count) {
		return Cost.of(Items.REDSTONE, count);
	}

	private static Cost iron(int count) {
		return Cost.of(Items.IRON_INGOT, count);
	}
}
