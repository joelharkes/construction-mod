package com.constructionmod.gametest;

import com.constructionmod.ModContent;
import com.constructionmod.blueprint.Building;
import com.constructionmod.blueprint.Buildings;
import com.constructionmod.blueprint.Placement;
import com.constructionmod.client.BlueprintPreview;
import com.constructionmod.client.DraftingTableScreen;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.function.Function;

/**
 * "Robot player": plays the mod in a flat world, stops with an error when something is wrong, and takes screenshots so
 * Claude can see the game. Add a check and a screenshot for each new thing.
 */
public class LookTest implements FabricClientGameTest {
	private static final String HUT = "construction_mod:blueprint[construction_mod:plan=\"construction_mod:starter_hut\"]";
	/** The grass layer of the flat test world. */
	private static final int GROUND_Y = -61;

	private ClientGameTestContext context;
	private TestSingleplayerContext world;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			this.world = world;
			world.getConnection().waitForChunksDownload();
			run("time set noon");
			run("weather clear");
			run("gamerule spawn_mobs false");
			run("gamerule send_command_feedback false");
			run("kill @e[type=!player]");

			part("preview", this::preview);
			part("directions", this::buildInEveryDirection);
			part("refusals", this::refusals);
			part("hills", this::hills);
			part("buildings", () -> everyBuilding(false));
			part("redstone", () -> everyBuilding(true));
			part("walls", this::walls);
			part("roads", this::roads);
			part("mine", this::mineOres);
			part("table", this::draftingTable);
		}
	}

	/** To run only some parts: LOOK=roads,mine ./gradlew runClientGameTest */
	private static void part(String name, Runnable test) {
		String only = System.getenv("LOOK");
		if (only == null || List.of(only.split(",")).contains(name)) {
			test.run();
		}
	}

	/** The ghost of the building must be where the building comes, and pinning it must keep it there. */
	private void preview() {
		run("gamemode creative @p");
		load(0, -100);
		check(shown() == null, "no preview without a blueprint");
		hold(Buildings.STARTER_HUT);
		context.waitTicks(10);
		Placement hut = shown();
		check(hut != null && hut.problem() == null, "preview shows a hut that fits");
		context.takeScreenshot(TestScreenshotOptions.of("preview_hut"));

		// Pin it, walk away, look elsewhere: it stays. Then a click builds it there.
		context.getInput().holdKey(options -> options.keyShift);
		context.waitTicks(5);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(5);
		context.getInput().releaseKey(options -> options.keyShift);
		check(context.computeOnClient(mc -> BlueprintPreview.isPinned()), "sneak + click pins the preview");
		check(state(hut.origin()).is(Blocks.GRASS_BLOCK), "pinning builds nothing");
		run("tp @p 9.5 -57 -92.5 140 15");
		context.waitTicks(20);
		check(shown() != null && shown().origin().equals(hut.origin()), "a pinned preview stays");
		context.takeScreenshot(TestScreenshotOptions.of("preview_pinned"));
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		check(state(hut.origin()).is(Blocks.COBBLESTONE), "a click builds the pinned preview");

		// The biggest one, and one that doesn't fit
		load(60, -100);
		hold(Buildings.CASTLE);
		run("tp @p 60.5 -48 -90.5 180 35");
		context.waitTicks(20);
		context.takeScreenshot(TestScreenshotOptions.of("preview_castle"));
		run("setblock 62 -60 -112 chest");
		context.waitTicks(10);
		check(shown() != null && shown().problem() != null, "the preview sees the chest in the way");
		context.takeScreenshot(TestScreenshotOptions.of("preview_castle_blocked"));
	}

	private Placement shown() {
		return context.computeOnClient(mc -> BlueprintPreview.placement());
	}

	private void hold(Building building) {
		run("item replace entity @p weapon.mainhand with construction_mod:blueprint[construction_mod:plan=\"%s\"]".formatted(building.id()));
	}

	private void buildInEveryDirection() {
		run("gamemode creative @p");
		run("item replace entity @p weapon.mainhand with " + HUT);
		int x = 0;
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			BlockPos front = useBlueprint(x, 0, direction);
			checkHut(front, direction);
			check(count(ModContent.BLUEPRINT) == 1, "creative keeps the blueprint");
			// Step back to look at it
			BlockPos view = front.relative(direction, -7).relative(direction.getClockWise(), -5);
			run("tp @p %d %d %d facing %d %d %d".formatted(view.getX(), GROUND_Y + 4, view.getZ(),
					front.relative(direction, 3).getX(), GROUND_Y + 3, front.relative(direction, 3).getZ()));
			context.waitTicks(20);
			context.takeScreenshot(TestScreenshotOptions.of("hut_" + direction.getName()));
			x += 40;
		}
		// Inside the last one
		BlockPos front = new BlockPos(x - 40, GROUND_Y, 0).relative(Direction.WEST, 2);
		run("tp @p %d.5 %d %d.5 90 20".formatted(front.getX() - 1, GROUND_Y + 1, front.getZ()));
		context.waitTicks(20);
		context.takeScreenshot(TestScreenshotOptions.of("hut_inside"));
	}

	private void checkHut(BlockPos front, Direction direction) {
		String where = " (building " + direction + ")";
		check(state(front).is(Blocks.COBBLESTONE), "floor in the ground" + where);
		BlockState door = state(front.above());
		check(door.is(Blocks.OAK_DOOR) && door.getValue(DoorBlock.FACING) == direction, "door in the front" + where + ": " + door);
		check(state(front.above(2)).is(Blocks.OAK_DOOR), "upper door half" + where);
		check(state(front.relative(direction, 3).above(7)).is(Blocks.OAK_SLAB), "roof ridge" + where);
		BlockState pane = state(front.relative(direction, 6).above(2));
		check(pane.is(Blocks.GLASS_PANE) && pane.getValue(direction.getAxis() == Direction.Axis.Z ? BlockStateProperties.EAST : BlockStateProperties.NORTH), "window joined to the wall" + where + ": " + pane);
		BlockState bed = state(front.relative(direction, 5).relative(direction.getCounterClockWise(), 2).above());
		check(bed.getBlock() instanceof BedBlock, "bed" + where + ": " + bed);
		check(state(front.relative(direction, 4).relative(direction.getClockWise(), 2).above()).is(Blocks.CHEST), "chest" + where);
		check(onServer(player -> player.level().getEntitiesOfClass(ItemEntity.class,
				new AABB(front).inflate(15)).isEmpty()), "nothing dropped" + where);
	}

	private void refusals() {
		run("gamemode survival @p");
		run("clear @p");
		run("item replace entity @p weapon.mainhand with " + HUT + " 5");

		// A chest in the way stays
		run("setblock 1 -60 95 chest");
		refused(0, 100, "chest");
		check(state(new BlockPos(1, -60, 95)).is(Blocks.CHEST), "the chest is still there");
		context.takeScreenshot(TestScreenshotOptions.of("refused_chest"));

		run("summon zombie 40.5 -60 95.5 {NoAI:1b,Silent:1b,equipment:{head:{id:\"stone\"}}}");
		refused(40, 100, "zombie");
		run("kill @e[type=zombie]");

		// A cliff: the ground is gone except for the first two rows
		run("fill 70 -64 80 90 -61 96 air");
		refused(80, 100, "cliff");
		context.takeScreenshot(TestScreenshotOptions.of("refused_cliff"));

		run("fill 117 -60 92 123 -60 98 water");
		refused(120, 100, "water");

		// Flowers, tall grass and leaves are cleared, and the blueprint is used up
		run("fill 157 -60 92 163 -60 98 poppy");
		run("setblock 160 -59 94 oak_leaves[persistent=true]");
		run("setblock 160 -60 98 air");
		BlockPos front = useBlueprint(160, 100, Direction.NORTH);
		checkHut(front, Direction.NORTH);
		check(count(ModContent.BLUEPRINT) == 4, "survival uses up the blueprint");

		// A second one in the same place
		refused(160, 100, "hut");
		check(count(ModContent.BLUEPRINT) == 4, "a refused blueprint is not used up");
	}

	/** Uses the blueprint facing north and checks that nothing was built and it wasn't used up. */
	private void refused(int x, int z, String what) {
		int before = count(ModContent.BLUEPRINT);
		BlockState ridge = state(new BlockPos(x, GROUND_Y + 6, z - 4));
		useBlueprint(x, z, Direction.NORTH);
		check(count(ModContent.BLUEPRINT) == before, "not used up: " + what);
		check(state(new BlockPos(x, GROUND_Y + 6, z - 4)) == ridge, "nothing built: " + what);
	}

	private void hills() {
		run("clear @p");
		run("item replace entity @p weapon.mainhand with " + HUT + " 5");
		// Uphill: a step up after every second row, up to 3 high. A cow in the way is moved out.
		load(0, 300);
		for (int step = 1; step <= 3; step++) {
			run("fill -8 %1$d 280 8 %1$d %2$d dirt".formatted(GROUND_Y + step, 298 - 2 * step));
		}
		run("summon cow 0.5 -58 294.5 {NoAI:1b}");
		BlockPos front = useBlueprint(0, 300, Direction.NORTH);
		checkHut(front, Direction.NORTH);
		check(state(new BlockPos(4, GROUND_Y + 1, 293)).is(Blocks.DIRT), "the hill next to the hut stays");
		check(onServer(player -> player.level().getEntitiesOfClass(Cow.class, player.getBoundingBox().inflate(3)).size()) == 1, "the cow was moved out");
		view(front, Direction.NORTH, 9, "hut_uphill");

		// Downhill: 3 blocks lower behind the first rows
		load(40, 300);
		run("fill 30 %d 285 50 %d 296 air".formatted(GROUND_Y - 2, GROUND_Y));
		front = useBlueprint(40, 300, Direction.NORTH);
		checkHut(front, Direction.NORTH);
		check(state(new BlockPos(37, GROUND_Y - 2, 292)).is(Blocks.COBBLESTONE), "stone foundation outside");
		check(state(new BlockPos(40, GROUND_Y - 2, 294)).is(Blocks.DIRT), "dirt inside the foundation");
		check(count(ModContent.BLUEPRINT) == 3, "both huts used a blueprint");
		run("tp @p 28.5 -59 300.5 facing 40 -60 294");
		context.waitTicks(20);
		context.takeScreenshot(TestScreenshotOptions.of("hut_downhill"));

		// A roof of dirt is not a hill
		load(80, 300);
		run("fill 77 -57 292 83 -57 298 dirt");
		refused(80, 300, "dirt roof");
		// Too high to dig away
		load(120, 300);
		run("fill 117 -60 290 123 -55 296 dirt");
		refused(120, 300, "steep hill");
	}

	/** Builds every building (or every redstone blueprint) once and compares all blocks with its file, so nothing popped off. */
	private void everyBuilding(boolean redstone) {
		run("gamemode creative @p");
		int x = 0;
		for (Building building : Buildings.ALL) {
			if (redstone != (building.category() == Building.Category.MACHINES || building.category() == Building.Category.PARTS)) {
				continue;
			}
			load(x, 400);
			int y = prepareGround(building, x);
			hold(building);
			BlockPos front = useBlueprint(x, y, 400, Direction.NORTH);
			context.waitTicks(20);
			BlockPos origin = front.offset(-(building.width() / 2), -building.floor(), 1 - building.depth());
			String wrong = onServer(player -> compare((ServerLevel) player.level(), building, origin));
			check(wrong.isEmpty(), building.id() + ": " + wrong);
			view(front, Direction.NORTH, Math.max(building.width(), building.height() - building.floor()), building.id().getPath());
			if (redstone) {
				// The open back, with the mechanism
				look(building.id().getPath() + "_back", front.offset(-building.width() / 2 - 2, building.height() - building.floor() + 1, -building.depth() - 2), -40, 35);
			}
			switch (building.id().getPath()) {
				case "big_house" -> {
					look("big_house_down", front.offset(3, 1, -2), 135, 15);
					look("big_house_up", front.offset(-4, 6, -2), -135, 20);
				}
				case "farm_house" -> look("farm_house_inside", front.offset(1, 1, -6), 160, 20);
				case "castle" -> {
					look("castle_yard", front.offset(0, 1, -2), 180, -5);
					look("castle_walkway", front.offset(-5, 5, -2), -90, 10);
					look("castle_keep", front.offset(0, 1, -12), 180, 5);
					look("castle_above", front.offset(-14, 18, 8), -145, 40);
				}
				case "restaurant" -> look("restaurant_inside", front.offset(0, 1, -4), 160, 10);
				case "storage_room" -> {
					look("storage_room_inside", front.offset(0, 1, -1), 180, 5);
					look("storage_room_side", front.offset(3, 2, -3), 110, 10);
					copperGolem(origin);
				}
				case "stone_wall_gate" -> look("stone_wall_gate_back", front.offset(3, 1, -7), 25, -5);
				case "stone_wall_corner" -> look("stone_wall_corner_back", front.offset(3, 1, -9), 25, -10);
				case "wooden_wall_corner" -> look("wooden_wall_corner_back", front.offset(3, 1, -7), 25, -10);
				case "mine_entrance" -> {
					look("mine_hut", front.offset(1, 1, -1), 160, 40);
					look("mine_shaft", front.offset(0, -7, -4), 180, 30);
					look("mine_room", front.offset(1, -19, -2), 150, 5);
				}
				case "animal_barn" -> look("animal_barn_inside", front.offset(0, 1, -1), 180, 5);
				case "greenhouse" -> look("greenhouse_inside", front.offset(0, 1, -1), 180, 10);
				case "library" -> look("library_inside", front.offset(0, 1, -2), 180, 10);
				case "smithy" -> look("smithy_inside", front.offset(2, 1, -1), 170, 10);
				case "treehouse" -> {
					look("treehouse_ladder", front.offset(2, 1, 1), 155, -20);
					look("treehouse_balcony", front.offset(-3, 8, -2), -130, 10);
					look("treehouse_inside", front.offset(0, 8, -5), 180, 15);
				}
				case "pirate_ship" -> {
					look("pirate_ship_side", front.offset(-20, 6, -8), -110, 10);
					look("pirate_ship_deck", front.offset(1, 7, -4), 180, 20);
					look("pirate_ship_cabin", front.offset(0, 3, -6), 0, 10);
					look("pirate_ship_hold", front.offset(0, -1, -8), 180, 5);
				}
				case "lighthouse" -> {
					look("lighthouse_top", front.offset(5, 21, 3), 140, 20);
					look("lighthouse_inside", front.offset(0, 1, -1), 180, -30);
				}
				case "windmill" -> look("windmill_inside", front.offset(0, 1, -2), 180, 10);
				case "watchtower" -> look("watchtower_top", front.offset(0, 9, -1), 160, 20);
				case "arena" -> look("arena_above", front.offset(0, 6, 3), 180, 30);
				case "night_light" -> nightLight(origin);
				case "piston_door" -> look("piston_door_front", front.offset(0, 1, 3), 180, 5);
				case "wheat_farm" -> look("wheat_farm_above", front.offset(0, 8, 3), 180, 45);
				case "bridge" -> look("bridge_side", front.offset(-9, 2, 1), -120, 15);
				default -> { }
			}
			x += 60;
		}
	}

	/** Its lamps are off by day and on at night. */
	private void nightLight(BlockPos origin) {
		check(!state(origin.offset(1, 4, 0)).getValue(BlockStateProperties.LIT), "the night light is off by day");
		run("time set midnight");
		context.waitTicks(40);
		for (int[] at : new int[][] {{0, 1}, {2, 1}, {1, 0}, {1, 2}}) {
			check(state(origin.offset(at[0], 4, at[1])).getValue(BlockStateProperties.LIT), "the night light is on at night");
		}
		look("night_light_on", origin.offset(-3, 1, 6), -140, 0);
		run("time set noon");
	}

	/** The flat world is only 3 blocks deep: makes it higher for buildings with a part underground, and adds water. */
	private int prepareGround(Building building, int x) {
		if (building.floor() == 0) {
			return GROUND_Y;
		}
		int y = GROUND_Y + building.floor();
		run("fill %d %d %d %d %d %d stone".formatted(x - 12, GROUND_Y + 1, 370, x + 12, y, 404));
		if (building.kind() == Building.Kind.SHIP) {
			run("fill %d %d %d %d %d %d water".formatted(x - 10, y - 2, 371, x + 10, y, 398));
		} else if (building.kind() == Building.Kind.BRIDGE) {
			run("fill %d %d %d %d %d %d water".formatted(x - 10, y - 3, 392, x + 10, y, 396));
		}
		context.waitTicks(10);
		return y;
	}

	/** Each piece is clicked one block beside the middle of the road: it must line up by itself. */
	private void roads() {
		run("gamemode creative @p");
		load(0, 600);
		run("fill -30 %1$d 560 30 %1$d 585 water".formatted(GROUND_Y));
		hold(Buildings.ROAD);
		useBlueprint(0, 600, Direction.NORTH);
		// Covers z 591 to 598. Now the crossing: 586 to 590, on the last dry land
		hold(Buildings.ROAD_CROSSING);
		useBlueprint(1, 592, Direction.NORTH);
		roadRow(new BlockPos(0, GROUND_Y, 586), Direction.EAST, "crossing");
		hold(Buildings.BRIDGE);
		useBlueprint(-1, 588, Direction.NORTH);
		roadRow(new BlockPos(0, GROUND_Y, 585), Direction.EAST, "bridge");
		roadRow(new BlockPos(0, GROUND_Y, 578), Direction.EAST, "end of the bridge");
		check(state(new BlockPos(2, GROUND_Y - 1, 581)).is(Blocks.STONE_BRICKS) && state(new BlockPos(2, GROUND_Y - 1, 583)).is(Blocks.DIRT),
				"bridge pillar");
		// Clicking the bridge itself, near its end, makes it longer
		run("tp @p 0.5 -60 580.5 -140 30");
		context.waitTicks(50);
		check(shown() != null && shown().problem() == null && shown().box().maxZ() == 577 && shown().box().minX() == -2,
				"pointing at the side of the bridge: " + shown());
		useBlueprint(1, 581, Direction.NORTH);
		roadRow(new BlockPos(0, GROUND_Y, 570), Direction.EAST, "longer bridge");
		// To the right of the crossing: a road, and a corner back to the south
		hold(Buildings.ROAD);
		useBlueprint(1, 589, Direction.EAST);
		roadRow(new BlockPos(10, GROUND_Y, 588), Direction.SOUTH, "road to the east");
		hold(Buildings.ROAD_CORNER_RIGHT);
		useBlueprint(9, 587, Direction.EAST);
		roadRow(new BlockPos(13, GROUND_Y, 590), Direction.WEST, "right corner");
		hold(Buildings.ROAD);
		useBlueprint(14, 589, Direction.SOUTH);
		roadRow(new BlockPos(13, GROUND_Y, 598), Direction.WEST, "road back");
		hold(Buildings.ROAD_CORNER_LEFT);
		useBlueprint(-1, 587, Direction.WEST);
		roadRow(new BlockPos(-5, GROUND_Y, 590), Direction.WEST, "left corner");
		run("tp @p -10 -44 612 facing 3 -60 588");
		context.waitTicks(20);
		context.takeScreenshot(TestScreenshotOptions.of("roads"));
	}

	private void roadRow(BlockPos middle, Direction side, String what) {
		for (int i = -2; i <= 2; i++) {
			BlockState state = state(middle.relative(side, i));
			check(state.is(Math.abs(i) == 2 ? Blocks.STONE_BRICKS : Blocks.COBBLESTONE), "road row, " + what + " " + i + ": " + state + ", preview: " + shown());
		}
	}

	/** Ores and lava where the shaft comes: the player gets the ores, no lava stays inside. An old chest is not dug up. */
	private void mineOres() {
		// Creative first: the stone is made around the player
		run("gamemode creative @p");
		run("clear @p");
		load(0, 700);
		int y = GROUND_Y + 20;
		run("fill -12 %d 684 12 %d 704 stone".formatted(GROUND_Y + 1, y));
		run("setblock 0 %d 694 diamond_ore".formatted(y - 6));
		run("setblock 5 %d 694 diamond_ore".formatted(y - 6));
		run("fill -1 %1$d 693 1 %1$d 695 lava".formatted(y - 9));
		run("setblock 0 %d 695 chest".formatted(y - 18));
		run("tp @p 0.5 %d 700.5".formatted(y + 1));
		run("gamemode survival @p");
		run("give @p construction_mod:blueprint[construction_mod:plan=\"construction_mod:mine_entrance\"]");
		useBlueprint(0, y, 700, Direction.NORTH);
		check(count(ModContent.BLUEPRINT) == 1 && count(Items.DIAMOND) == 0, "a chest under the ground is not dug up");
		run("setblock 0 %d 695 stone".formatted(y - 18));
		useBlueprint(0, y, 700, Direction.NORTH);
		check(count(ModContent.BLUEPRINT) == 0, "the mine is built");
		check(count(Items.DIAMOND) == 1, "got the diamond from the shaft, not the one next to it: " + count(Items.DIAMOND));
		check(state(new BlockPos(5, y - 6, 694)).is(Blocks.DIAMOND_ORE), "the ore next to the shaft stays");
		check(state(new BlockPos(0, y - 9, 694)).isAir(), "no lava in the shaft");
	}

	/** A copper golem must bring things from the copper chest to the other chests. */
	private void copperGolem(BlockPos origin) {
		for (int y = 1; y <= 3; y++) {
			for (int[] at : new int[][] {{1, 1}, {4, 1}, {7, 1}, {10, 1}, {1, 3}, {1, 6}, {11, 3}, {11, 6}}) {
				BlockState chest = state(origin.offset(at[0], y, at[1]));
				check(chest.getValue(ChestBlock.TYPE) != ChestType.SINGLE, "double chest at " + at[0] + ", " + y + ", " + at[1]);
			}
		}
		BlockPos source = origin.offset(6, 1, 5);
		run("item replace block %d %d %d container.0 with diamond 5".formatted(source.getX(), source.getY(), source.getZ()));
		run("summon copper_golem %d.5 %d %d.5".formatted(source.getX(), source.getY(), source.getZ() + 2));
		int seconds = 0;
		while (diamonds(origin, 1) + diamonds(origin, 2) < 5) {
			check(seconds++ < 90, "the copper golem sorts the diamonds; still in the copper chest or its hand");
			context.waitTicks(20);
		}
		look("storage_room_golem", origin.offset(6, 1, 9), 180, 10);
		run("kill @e[type=copper_golem]");
	}

	/** Diamonds in the normal chests of one row. */
	private int diamonds(BlockPos origin, int row) {
		return onServer(player -> {
			int found = 0;
			for (BlockPos pos : BlockPos.betweenClosed(origin.offset(0, row, 0), origin.offset(12, row, 10))) {
				if (player.level().getBlockState(pos).is(Blocks.CHEST) && player.level().getBlockEntity(pos) instanceof Container chest) {
					found += chest.countItem(Items.DIAMOND);
				}
			}
			return found;
		});
	}

	private static String compare(ServerLevel level, Building building, BlockPos origin) {
		StructureTemplate template = level.getStructureTemplateManager().get(building.id()).orElseThrow();
		if (!template.getSize().equals(new Vec3i(building.width(), building.height(), building.depth()))) {
			return "size in Buildings.java is wrong, the file has " + template.getSize();
		}
		CompoundTag tag = template.save(new CompoundTag());
		ListTag palette = tag.getListOrEmpty("palette");
		StringBuilder wrong = new StringBuilder();
		tag.getListOrEmpty("blocks").compoundStream().forEach(block -> {
			ListTag pos = block.getListOrEmpty("pos");
			BlockPos at = origin.offset(pos.getIntOr(0, 0), pos.getIntOr(1, 0), pos.getIntOr(2, 0));
			String expected = palette.getCompoundOrEmpty(block.getIntOr("state", 0)).getStringOr("id", "");
			String actual = BuiltInRegistries.BLOCK.getKey(level.getBlockState(at).getBlock()).toString();
			if (!expected.equals(actual)) {
				wrong.append(pos).append(' ').append(expected).append(" is ").append(actual).append("; ");
			}
		});
		int items = level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(30)).size();
		return items == 0 ? wrong.toString() : wrong + " dropped items: " + items;
	}

	/** Clicks right beside each piece: the next one must slide against it. */
	private void walls() {
		wallWithCorner("stone_wall", 0, Blocks.STONE_BRICKS, 5);
		wallWithCorner("wooden_wall", 60, Blocks.SPRUCE_LOG, 3);
	}

	private void wallWithCorner(String wall, int x, Block block, int corner) {
		load(x, 500);
		String item = "item replace entity @p weapon.mainhand with construction_mod:blueprint[construction_mod:plan=\"construction_mod:%s\"]";
		run(item.formatted(wall));
		// Covers x-4 to x+3, front row at z 498
		BlockPos first = useBlueprint(x, 500, Direction.NORTH);
		run(item.formatted(wall + "_gate"));
		useBlueprint(x + 4, 500, Direction.NORTH);
		check(state(first.offset(4, 3, 0)).is(block) && state(first.offset(11, 1, 0)).is(state(first.offset(3, 1, 0)).getBlock()),
				wall + ": second piece touches the first");
		check(state(first.offset(12, 1, 0)).isAir(), wall + ": second piece ends after 8 blocks");
		run(item.formatted(wall + "_corner"));
		useBlueprint(x + 12, 500, Direction.NORTH);
		int outside = x + 12 + corner - 1;
		check(!state(new BlockPos(x + 12, -60, 498)).isAir() && !state(new BlockPos(outside, -60, 498)).isAir()
				&& state(new BlockPos(outside + 1, -60, 498)).isAir(), wall + ": corner touches the wall");
		// Round the corner: standing outside on the right, clicking the block behind the corner
		run(item.formatted(wall));
		useBlueprint(outside + 2, 498 - corner, Direction.WEST);
		check(!state(new BlockPos(outside, -60, 498 - corner)).isAir() && !state(new BlockPos(outside, -60, 498 - corner - 7)).isAir()
				&& state(new BlockPos(outside, -60, 498 - corner - 8)).isAir(), wall + ": wall goes on after the corner");
		run("tp @p %d -53 512 facing %d -60 494".formatted(x - 2, x + 9));
		context.waitTicks(20);
		context.takeScreenshot(TestScreenshotOptions.of(wall + "_line"));
		run("tp @p %d -50 480 facing %d -60 496".formatted(x - 2, x + 11));
		context.waitTicks(20);
		context.takeScreenshot(TestScreenshotOptions.of(wall + "_line_back"));
	}

	/** Goes there first, so commands like fill work (they fail silently in chunks that aren't loaded). */
	private void load(int x, int z) {
		run("tp @p %d.5 -60 %d.5 180 40".formatted(x, z));
		context.waitTicks(30);
	}

	/** Screenshot of the front, from the left, flying. */
	private void view(BlockPos front, Direction direction, int distance, String name) {
		run("gamemode spectator @p");
		BlockPos from = front.relative(direction, -distance).relative(direction.getClockWise(), -distance * 2 / 3);
		run("tp @p %d %d %d facing %d %d %d".formatted(from.getX(), front.getY() + 2 + distance / 2, from.getZ(),
				front.relative(direction, 3).getX(), front.getY() + 2, front.relative(direction, 3).getZ()));
		context.waitTicks(25);
		context.takeScreenshot(TestScreenshotOptions.of(name));
		run("gamemode survival @p");
		if (name.startsWith("hut")) {
			return;
		}
		run("gamemode creative @p");
	}

	private void look(String name, BlockPos feet, int yaw, int pitch) {
		run("gamemode spectator @p");
		run("tp @p %d.5 %d %d.5 %d %d".formatted(feet.getX(), feet.getY(), feet.getZ(), yaw, pitch));
		context.waitTicks(20);
		context.takeScreenshot(TestScreenshotOptions.of(name));
		run("gamemode creative @p");
	}

	private void draftingTable() {
		run("gamemode survival @p");
		run("clear @p");
		run("tp @p 0.5 -60 200.5 180 35");
		context.waitTicks(30);
		run("setblock 0 -60 198 construction_mod:drafting_table");
		context.waitTicks(10);
		context.takeScreenshot(TestScreenshotOptions.of("table_block"));
		// Two kinds of wood and wool count together; one log is missing
		run("give @p oak_log 30");
		run("give @p birch_log 29");
		run("give @p cobblestone 24");
		run("give @p glass 6");
		run("give @p red_wool 2");
		run("give @p white_wool 1");
		run("give @p coal 1");
		context.waitTicks(5);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		// The pop-ups for new recipes cover the picture
		context.runOnClient(mc -> mc.gui.toastManager().clear());
		context.takeScreenshot(TestScreenshotOptions.of("table_too_poor"));
		pressMake();
		check(count(ModContent.BLUEPRINT) == 0 && count(Items.COBBLESTONE) == 24, "can't buy without enough logs");

		run("give @p birch_log 1");
		context.waitTicks(5);
		context.takeScreenshot(TestScreenshotOptions.of("table_can_pay"));
		context.clickScreenButton("gui.construction_mod.make");
		context.waitTicks(5);
		check(count(ModContent.BLUEPRINT) == 1, "got the blueprint");
		check(count(Items.OAK_LOG) + count(Items.BIRCH_LOG) + count(Items.COBBLESTONE) + count(Items.COAL) == 0 && count(Items.GLASS) == 1,
				"paid the price");
		pressMake();
		check(count(ModContent.BLUEPRINT) == 1, "can't buy twice");
		context.takeScreenshot(TestScreenshotOptions.of("table_paid"));

		run("gamemode creative @p");
		context.waitTicks(5);
		pressMake();
		check(count(ModContent.BLUEPRINT) == 2, "free in creative");
		context.takeScreenshot(TestScreenshotOptions.of("table_creative"));
		mouseInTable();
		// The most kinds of materials, and the biggest number
		for (Building building : List.of(Buildings.FARM_HOUSE, Buildings.CASTLE, Buildings.LIGHTHOUSE, Buildings.ROAD_CORNER_LEFT,
				Buildings.PISTON_DOOR, Buildings.CANE_FARM, Buildings.MINECART_STATION, Buildings.AND_GATE)) {
			context.runOnClient(mc -> ((DraftingTableScreen) mc.gui.screen()).select(building));
			context.waitTicks(2);
			context.runOnClient(mc -> mc.gui.toastManager().clear());
			context.takeScreenshot(TestScreenshotOptions.of("table_" + building.id().getPath()));
		}
		context.setScreen(() -> null);
	}

	/** Picks a group, scrolls, picks a building, and drags the picture to see the back. Places inside the panel (312 x 234). */
	private void mouseInTable() {
		mouseTo(7 + 5 * 20 + 9, 17);
		context.getInput().pressMouse(0);
		context.waitTicks(2);
		check(picked() == Buildings.AUTOMATIC_DOOR, "clicking a group shows its first building: " + picked().id());
		mouseTo(60, 41 + 2 + 9 * 18 + 9);
		context.getInput().scroll(-1);
		context.waitTicks(2);
		context.getInput().pressMouse(0);
		context.waitTicks(2);
		check(picked() == Buildings.in(Building.Category.MACHINES).get(10), "scrolling one row down and clicking the last row: " + picked().id());
		mouseTo(160, 50);
		context.getInput().holdMouse(0);
		context.waitTicks(1);
		mouseTo(235, 50);
		context.waitTicks(2);
		context.getInput().releaseMouse(0);
		context.runOnClient(mc -> mc.gui.toastManager().clear());
		context.waitTicks(2);
		context.takeScreenshot(TestScreenshotOptions.of("table_turned"));
		// Away from everything, so no tooltip is in the way
		mouseTo(-20, 100);
	}

	private Building picked() {
		return context.computeOnClient(mc -> ((DraftingTableScreen) mc.gui.screen()).selected());
	}

	private void mouseTo(int x, int y) {
		double[] at = context.computeOnClient(mc -> {
			double scale = (double) mc.getWindow().getScreenWidth() / mc.getWindow().getGuiScaledWidth();
			return new double[] {(x + (mc.getWindow().getGuiScaledWidth() - 312) / 2) * scale, (y + (mc.getWindow().getGuiScaledHeight() - 234) / 2) * scale};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTicks(1);
	}

	/** Sends the button packet even when the button is greyed out, like a cheating client could. */
	private void pressMake() {
		context.runOnClient(mc -> mc.gameMode.handleInventoryButtonClick(mc.player.containerMenu.containerId, 0));
		context.waitTicks(5);
	}

	/** Stands at (x, z), right-clicks the ground two blocks ahead. Returns that ground block: the middle of the front. */
	private BlockPos useBlueprint(int x, int z, Direction direction) {
		return useBlueprint(x, GROUND_Y, z, direction);
	}

	private BlockPos useBlueprint(int x, int y, int z, Direction direction) {
		run("tp @p %s %d %s %d 40".formatted(x + 0.5, y + 1, z + 0.5, (int) direction.toYRot()));
		context.waitTicks(30);
		world.getConnection().waitForChunksDownload();
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		return new BlockPos(x, y, z).relative(direction, 2);
	}

	private void run(String command) {
		world.getServer().runCommand(command);
	}

	private <T> T onServer(Function<ServerPlayer, T> function) {
		return world.getServer().computeOnServer(server -> function.apply(server.getPlayerList().getPlayers().getFirst()));
	}

	private BlockState state(BlockPos pos) {
		return onServer(player -> ((ServerLevel) player.level()).getBlockState(pos));
	}

	private int count(Item item) {
		return onServer(player -> player.getInventory().countItem(item));
	}

	private static void check(boolean ok, String what) {
		if (!ok) {
			throw new AssertionError("Check failed: " + what);
		}
	}
}
