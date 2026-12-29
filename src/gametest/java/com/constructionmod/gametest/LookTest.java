package com.constructionmod.gametest;

import com.constructionmod.ModContent;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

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
			run("kill @e[type=!player]");

			buildInEveryDirection();
			refusals();
			draftingTable();
		}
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
		check(pane.is(Blocks.GLASS_PANE) && pane.getValue(BlockStateProperties.EAST) == (direction.getAxis() == Direction.Axis.Z)
				&& pane.getValue(BlockStateProperties.NORTH) == (direction.getAxis() == Direction.Axis.X), "window joined to the wall" + where + ": " + pane);
		BlockState bed = state(front.relative(direction, 5).relative(direction.getCounterClockWise(), 2).above());
		check(bed.getBlock() instanceof BedBlock, "bed" + where + ": " + bed);
		check(state(front.relative(direction, 4).relative(direction.getClockWise(), 2).above()).is(Blocks.CHEST), "chest" + where);
		check(onServer(player -> player.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
				new net.minecraft.world.phys.AABB(front).inflate(15)).isEmpty()), "nothing dropped" + where);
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

		run("summon cow 40.5 -60 95.5 {NoAI:1b}");
		refused(40, 100, "cow");

		// A cliff: the ground is gone except for the first two rows
		run("fill 70 -64 80 90 -61 96 air");
		refused(80, 100, "cliff");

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

	private void draftingTable() {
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
		context.setScreen(() -> null);
	}

	/** Sends the button packet even when the button is greyed out, like a cheating client could. */
	private void pressMake() {
		context.runOnClient(mc -> mc.gameMode.handleInventoryButtonClick(mc.player.containerMenu.containerId, 0));
		context.waitTicks(5);
	}

	/** Stands at (x, z), right-clicks the ground two blocks ahead. Returns that ground block: the middle of the front. */
	private BlockPos useBlueprint(int x, int z, Direction direction) {
		run("tp @p %d.5 -60 %d.5 %d 40".formatted(x, z, (int) direction.toYRot()));
		context.waitTicks(30);
		world.getConnection().waitForChunksDownload();
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		return new BlockPos(x, GROUND_Y, z).relative(direction, 2);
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
