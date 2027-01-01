package com.constructionmod.gametest;

import com.constructionmod.blueprint.Building;
import com.constructionmod.blueprint.BuildingPlacer;
import com.constructionmod.blueprint.Buildings;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Builds every redstone blueprint in all 4 directions and uses it: pulls the levers, waits, and looks at what happens.
 * No screen needed: ./gradlew runGameTest. Places are those of tools/make_buildings.py.
 */
public class RedstoneTest {
	private static final int SPACING = 48;
	private static int nextPlace;

	/** One built machine. */
	private record Machine(GameTestHelper helper, Building building, Rotation rotation, BlockPos origin) {
		BlockPos at(int x, int y, int z) {
			return origin.offset(StructureTemplate.transform(new BlockPos(x, y, z), Mirror.NONE, rotation, BlockPos.ZERO));
		}

		ServerLevel level() {
			return helper.getLevel();
		}

		BlockState state(int x, int y, int z) {
			return level().getBlockState(at(x, y, z));
		}

		void check(boolean ok, String what) {
			helper.assertTrue(ok, building.id().getPath() + " " + rotation + ": " + what);
		}

		/** Pulls a lever or presses a button. */
		void use(int x, int y, int z) {
			BlockState state = state(x, y, z);
			if (state.getBlock() instanceof LeverBlock lever) {
				lever.pull(state, level(), at(x, y, z), null);
			} else if (state.getBlock() instanceof ButtonBlock button) {
				button.press(state, level(), at(x, y, z), null);
			} else {
				check(false, "no lever or button at " + x + ", " + y + ", " + z + ": " + state);
			}
		}

		void dust(int x, int y, int z, boolean on) {
			BlockState state = state(x, y, z);
			check(state.is(Blocks.REDSTONE_WIRE) && state.getValue(BlockStateProperties.POWER) > 0 == on, "signal out should be " + (on ? "on" : "off") + ": " + state);
		}

		void open(int x, int y, int z, boolean open) {
			check(state(x, y, z).getValue(BlockStateProperties.OPEN) == open, "should be " + (open ? "open" : "shut"));
		}

		void put(int x, int y, int z, int slot, ItemStack stack) {
			((Container) level().getBlockEntity(at(x, y, z))).setItem(slot, stack);
		}

		int count(int x, int y, int z, Item item) {
			return ((Container) level().getBlockEntity(at(x, y, z))).countItem(item);
		}

		<T extends Entity> T spawn(EntityType<T> type, int x, int y, int z) {
			T entity = type.create(level(), EntitySpawnReason.COMMAND);
			BlockPos pos = at(x, y, z);
			entity.setPos(pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5);
			level().addFreshEntity(entity);
			return entity;
		}

		/** Nothing may have popped off. */
		void complete() {
			check(items().isEmpty(), "dropped after building: " + items());
		}

		/** Items lying around. */
		List<String> items() {
			return level().getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(20)).stream()
					.map(item -> item.getItem() + " at " + item.blockPosition().subtract(origin)).toList();
		}
	}

	/** Builds it in 4 directions, each in its own place, and runs the steps on all of them at once. */
	private static void test(GameTestHelper helper, Building building, Consumer<Steps> script) {
		List<Machine> machines = new ArrayList<>();
		ServerLevel level = helper.getLevel();
		StructureTemplate template = level.getStructureTemplateManager().get(building.id()).orElseThrow();
		for (Rotation rotation : Rotation.values()) {
			BlockPos origin = new BlockPos(1000 + SPACING * nextPlace++, 100, 1000);
			for (int x = -2; x <= 2; x++) {
				for (int z = -2; z <= 2; z++) {
					level.setChunkForced((origin.getX() >> 4) + x, (origin.getZ() >> 4) + z, true);
				}
			}
			machines.add(new Machine(helper, building, rotation, origin));
		}
		GameTestSequence sequence = helper.startSequence();
		// The chunks need a moment before things in them move
		sequence.thenExecuteAfter(40, () -> machines.forEach(m -> m.check(BuildingPlacer.build(level, template, m.origin, m.rotation), "not built")));
		sequence.thenExecuteAfter(40, () -> machines.forEach(Machine::complete));
		script.accept((wait, step) -> sequence.thenExecuteAfter(wait, () -> machines.forEach(step)));
		sequence.thenSucceed();
	}

	private interface Steps {
		void then(int wait, Consumer<Machine> step);
	}

	// --- Parts ---

	@GameTest(maxTicks = 400)
	public void notGate(GameTestHelper helper) {
		test(helper, Buildings.NOT_GATE, s -> {
			s.then(1, m -> m.dust(0, 1, 0, true));
			s.then(1, m -> m.use(0, 1, 4));
			s.then(10, m -> m.dust(0, 1, 0, false));
		});
	}

	@GameTest(maxTicks = 400)
	public void andGate(GameTestHelper helper) {
		test(helper, Buildings.AND_GATE, s -> {
			s.then(1, m -> m.dust(1, 1, 0, false));
			s.then(1, m -> m.use(0, 1, 4));
			s.then(20, m -> m.dust(1, 1, 0, false));
			s.then(1, m -> m.use(2, 1, 4));
			s.then(20, m -> m.dust(1, 1, 0, true));
			s.then(1, m -> m.use(0, 1, 4));
			s.then(20, m -> m.dust(1, 1, 0, false));
		});
	}

	@GameTest(maxTicks = 400)
	public void orGate(GameTestHelper helper) {
		test(helper, Buildings.OR_GATE, s -> {
			s.then(1, m -> m.dust(1, 1, 0, false));
			s.then(1, m -> m.use(0, 1, 3));
			s.then(20, m -> m.dust(1, 1, 0, true));
			s.then(1, m -> m.use(2, 1, 3));
			s.then(20, m -> m.dust(1, 1, 0, true));
			s.then(1, m -> m.use(0, 1, 3));
			s.then(20, m -> m.dust(1, 1, 0, true));
			s.then(1, m -> m.use(2, 1, 3));
			s.then(20, m -> m.dust(1, 1, 0, false));
		});
	}

	@GameTest(maxTicks = 400)
	public void timer(GameTestHelper helper) {
		test(helper, Buildings.TIMER, s -> {
			s.then(1, m -> m.use(0, 1, 5));
			s.then(85, m -> m.dust(4, 1, 0, false));
			s.then(20, m -> m.dust(4, 1, 0, true));
			s.then(40, m -> m.dust(4, 1, 0, false));
		});
	}

	@GameTest(maxTicks = 500)
	public void blinker(GameTestHelper helper) {
		int[] on = new int[1];
		int[] changes = new int[1];
		test(helper, Buildings.BLINKER, s -> {
			for (int i = 0; i < 160; i++) {
				s.then(1, m -> {
					// Each direction on its own would be the same; count them together
					on[0] += m.state(1, 1, 0).getValue(BlockStateProperties.POWER) > 0 ? 1 : 0;
					changes[0]++;
				});
			}
			s.then(1, m -> m.check(on[0] > changes[0] / 4 && on[0] < changes[0] * 3 / 4, "blinks: on " + on[0] + " of " + changes[0]));
			s.then(1, m -> m.use(0, 1, 4));
			s.then(40, m -> m.dust(1, 1, 0, false));
			s.then(20, m -> m.dust(1, 1, 0, false));
		});
	}

	@GameTest(maxTicks = 500)
	public void memory(GameTestHelper helper) {
		test(helper, Buildings.MEMORY, s -> {
			s.then(1, m -> m.dust(1, 1, 0, false));
			s.then(1, m -> m.use(0, 1, 3));
			s.then(50, m -> m.dust(1, 1, 0, true));
			s.then(1, m -> m.use(0, 1, 3));
			s.then(50, m -> m.dust(1, 1, 0, true));
			s.then(1, m -> m.use(3, 1, 3));
			s.then(50, m -> m.dust(1, 1, 0, false));
		});
	}

	@GameTest(maxTicks = 400)
	public void onOffButton(GameTestHelper helper) {
		test(helper, Buildings.ON_OFF_BUTTON, s -> {
			s.then(1, m -> m.dust(0, 1, 0, false));
			s.then(1, m -> m.use(0, 1, 3));
			s.then(50, m -> m.dust(0, 1, 0, true));
			s.then(1, m -> m.use(0, 1, 3));
			s.then(50, m -> m.dust(0, 1, 0, false));
		});
	}

	@GameTest(maxTicks = 400)
	public void signalLift(GameTestHelper helper) {
		test(helper, Buildings.SIGNAL_LIFT, s -> {
			s.then(1, m -> m.dust(0, 5, 0, false));
			s.then(1, m -> m.use(0, 1, 3));
			s.then(20, m -> m.dust(0, 5, 0, true));
			s.then(1, m -> m.use(0, 1, 3));
			s.then(20, m -> m.dust(0, 5, 0, false));
		});
	}

	// --- Machines ---

	@GameTest(maxTicks = 400)
	public void automaticDoor(GameTestHelper helper) {
		List<Mob> pigs = new ArrayList<>();
		test(helper, Buildings.AUTOMATIC_DOOR, s -> {
			s.then(1, m -> m.open(3, 1, 2, false));
			s.then(1, m -> {
				for (int x : new int[] {3, 4}) {
					Mob pig = m.spawn(EntityTypes.PIG, x, 1, 3);
					pig.setNoAi(true);
					pigs.add(pig);
				}
			});
			s.then(10, m -> {
				m.open(3, 1, 2, true);
				m.open(4, 2, 2, true);
			});
			s.then(1, m -> pigs.forEach(Entity::discard));
			s.then(40, m -> m.open(3, 1, 2, false));
		});
	}

	private static void pistonDoorIs(Machine m, boolean open) {
		for (int x = 4; x <= 5; x++) {
			for (int y = 1; y <= 2; y++) {
				m.check(m.state(x, y, 3).isAir() == open, "should be " + (open ? "open" : "shut") + " at " + x + ", " + y + ": " + m.state(x, y, 3)
						+ ", piston " + m.state(x == 4 ? 2 : 7, y, 3));
			}
		}
	}

	@GameTest(maxTicks = 500)
	public void pistonDoor(GameTestHelper helper) {
		test(helper, Buildings.PISTON_DOOR, s -> {
			s.then(1, m -> pistonDoorIs(m, false));
			for (int[] lever : new int[][] {{0, 5}, {9, 0}}) {
				s.then(1, m -> m.use(lever[0], 1, lever[1]));
				s.then(30, m -> pistonDoorIs(m, true));
				s.then(1, m -> m.use(lever[0], 1, lever[1]));
				s.then(30, m -> pistonDoorIs(m, false));
			}
		});
	}

	@GameTest(maxTicks = 400)
	public void drawbridge(GameTestHelper helper) {
		Consumer<Machine> flat = m -> {
			for (int z = 2; z <= 5; z++) {
				m.open(3, 3, z, false);
				m.open(4, 3, z, false);
			}
		};
		test(helper, Buildings.DRAWBRIDGE, s -> {
			s.then(1, flat);
			s.then(1, m -> m.use(1, 4, 1));
			s.then(20, m -> {
				for (int z = 2; z <= 5; z++) {
					m.open(3, 3, z, true);
					m.open(4, 3, z, true);
				}
			});
			s.then(1, m -> m.use(1, 4, 1));
			s.then(20, flat);
		});
	}

	/** All 16 positions of the levers: only one may open the door. */
	@GameTest(maxTicks = 900)
	public void codeDoor(GameTestHelper helper) {
		test(helper, Buildings.CODE_DOOR, s -> {
			s.then(1, m -> m.open(8, 1, 3, false));
			for (int i = 1; i <= 16; i++) {
				int before = i - 1 ^ i - 1 >> 1;
				int code = i == 16 ? 0 : i ^ i >> 1;
				int lever = Integer.numberOfTrailingZeros(before ^ code) + 1;
				s.then(1, m -> m.use(lever, 2, 4));
				s.then(20, m -> m.open(8, 1, 3, code == 0b0101));
			}
			s.then(1, m -> m.use(9, 2, 2));
			s.then(5, m -> m.open(8, 1, 3, true));
			s.then(40, m -> m.open(8, 1, 3, false));
		});
	}

	@GameTest(maxTicks = 900)
	public void caneFarm(GameTestHelper helper) {
		test(helper, Buildings.CANE_FARM, s -> {
			s.then(1, m -> {
				for (int x = 1; x <= 7; x++) {
					m.check(m.state(x, 3, 2).is(Blocks.SUGAR_CANE), "cane stands at " + x);
					m.level().setBlock(m.at(x, 4, 2), Blocks.SUGAR_CANE.defaultBlockState(), Block.UPDATE_ALL);
				}
				// One grows, all are cut
				m.level().setBlock(m.at(7, 5, 2), Blocks.SUGAR_CANE.defaultBlockState(), Block.UPDATE_ALL);
			});
			s.then(400, m -> {
				for (int x = 1; x <= 7; x++) {
					m.check(m.state(x, 3, 2).is(Blocks.SUGAR_CANE) && m.state(x, 4, 2).isAir(), "cane is cut at " + x + ": " + m.state(x, 4, 2));
				}
				int got = m.count(8, 1, 4, Items.SUGAR_CANE);
				m.check(got >= 5, "cane in the chest: " + got + " of 8");
			});
		});
	}

	@GameTest(maxTicks = 700)
	public void melonFarm(GameTestHelper helper) {
		test(helper, Buildings.MELON_FARM, s -> {
			s.then(1, m -> {
				for (int x : new int[] {1, 2, 4, 5}) {
					m.check(m.state(x, 3, 2).is(Blocks.MELON_STEM) && m.state(x, 2, 2).is(Blocks.FARMLAND), "stem at " + x);
					// Like a stem does when its melon is ready
					m.level().setBlock(m.at(x, 3, 1), Blocks.MELON.defaultBlockState(), Block.UPDATE_ALL);
					m.level().setBlock(m.at(x, 3, 2), Blocks.ATTACHED_MELON_STEM.defaultBlockState()
							.setValue(BlockStateProperties.HORIZONTAL_FACING, m.rotation.rotate(Direction.NORTH)), Block.UPDATE_ALL);
				}
			});
			s.then(350, m -> {
				for (int x : new int[] {1, 2, 4, 5}) {
					m.check(m.state(x, 3, 1).isAir(), "melon is broken at " + x + ": " + m.state(x, 3, 1));
				}
				int got = m.count(3, 1, 3, Items.MELON_SLICE);
				m.check(got >= 12, "slices in the chest: " + got + ", lying around: " + m.items());
			});
		});
	}

	@GameTest(maxTicks = 500)
	public void eggFarm(GameTestHelper helper) {
		test(helper, Buildings.EGG_FARM, s -> {
			s.then(1, m -> {
				for (int x = 1; x <= 2; x++) {
					Chicken chicken = m.spawn(EntityTypes.CHICKEN, x, 2, x);
					chicken.eggTime = 20;
				}
			});
			s.then(150, m -> m.check(m.count(1, 1, 3, Items.EGG) == 2, "eggs in the chest: " + m.count(1, 1, 3, Items.EGG)));
			s.then(1, m -> m.check(m.level().getEntitiesOfClass(Chicken.class, new AABB(m.at(1, 2, 1)).minmax(new AABB(m.at(2, 3, 2)))).size() == 2,
					"the chickens are still inside"));
		});
	}

	@GameTest(maxTicks = 1800)
	public void wheatFarm(GameTestHelper helper) {
		Predicate<Machine> wet = m -> !m.state(2, 3, 1).getFluidState().isEmpty();
		test(helper, Buildings.WHEAT_FARM, s -> {
			s.then(1, m -> {
				for (int x = 1; x <= 5; x++) {
					for (int z = 1; z <= 6; z++) {
						if (x != 3 || z != 4) {
							m.check(m.state(x, 3, z).is(Blocks.WHEAT), "wheat at " + x + ", " + z);
							m.level().setBlock(m.at(x, 3, z), Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7), Block.UPDATE_ALL);
						}
					}
				}
			});
			s.then(1, m -> m.use(6, 3, 9));
			// One hopper does all: 0.4 seconds for each item, and there are more seeds than wheat
			s.then(1200, m -> {
				m.check(wet.test(m), "the water runs");
				for (int x = 1; x <= 5; x++) {
					for (int z = 1; z <= 6; z++) {
						m.check(!m.state(x, 3, z).is(Blocks.WHEAT), "wheat is washed away at " + x + ", " + z);
					}
				}
				int got = m.count(3, 1, 8, Items.WHEAT);
				m.check(got >= 24, "wheat in the chest: " + got + " of 29, lying around: " + m.items());
			});
			s.then(1, m -> m.use(6, 3, 9));
			s.then(200, m -> {
				for (int z = 1; z <= 6; z++) {
					m.check(m.state(1, 3, z).isAir() && m.state(1, 2, z).is(Blocks.FARMLAND), "dry again at " + z + ": " + m.state(1, 3, z) + m.state(1, 2, z));
				}
			});
		});
	}

	@GameTest(maxTicks = 1500)
	public void superSmelter(GameTestHelper helper) {
		test(helper, Buildings.SUPER_SMELTER, s -> {
			s.then(1, m -> {
				for (int x : new int[] {1, 3}) {
					m.put(x, 4, 1, 0, new ItemStack(Items.RAW_IRON, 4));
					m.put(x, 3, 0, 0, new ItemStack(Items.COAL, 4));
				}
			});
			s.then(1200, m -> m.check(m.count(5, 1, 1, Items.IRON_INGOT) == 8, "iron in the chest: " + m.count(5, 1, 1, Items.IRON_INGOT)));
		});
	}

	@GameTest(maxTicks = 1500)
	public void itemSorter(GameTestHelper helper) {
		test(helper, Buildings.ITEM_SORTER, s -> {
			s.then(1, m -> {
				m.put(1, 5, 3, 0, new ItemStack(Items.IRON_INGOT, 10));
				m.put(1, 5, 3, 1, new ItemStack(Items.COAL, 10));
				m.put(1, 5, 3, 2, new ItemStack(Items.DIRT, 10));
				m.put(1, 5, 3, 3, new ItemStack(Items.COBBLESTONE, 10));
			});
			s.then(1100, m -> {
				String got = "cobblestone " + m.count(1, 2, 4, Items.COBBLESTONE) + ", coal " + m.count(3, 2, 4, Items.COAL) + ", iron "
						+ m.count(5, 2, 4, Items.IRON_INGOT) + ", dirt in the last chest " + m.count(7, 4, 3, Items.DIRT);
				// Each filter hopper keeps the 18 it came with, and up to 4 more
				m.check(m.count(1, 2, 4, Items.COBBLESTONE) >= 6 && m.count(3, 2, 4, Items.COAL) >= 6 && m.count(5, 2, 4, Items.IRON_INGOT) >= 6
						&& m.count(7, 4, 3, Items.DIRT) == 10, got);
				m.check(m.count(7, 4, 3, Items.COBBLESTONE) + m.count(7, 4, 3, Items.COAL) + m.count(7, 4, 3, Items.IRON_INGOT) == 0, "sorted things in the last chest");
				for (int x : new int[] {1, 3, 5}) {
					m.check(m.count(x, 2, 4, Items.STICK) == 0 && m.count(x, 2, 4, Items.DIRT) == 0, "wrong things in chest " + x);
				}
			});
		});
	}

	@GameTest(maxTicks = 700)
	public void waterElevator(GameTestHelper helper) {
		List<Mob> pigs = new ArrayList<>();
		test(helper, Buildings.WATER_ELEVATOR, s -> {
			s.then(1, m -> {
				m.check(m.state(1, 1, 2).getFluidState().isEmpty() && m.state(1, 1, 3).isAir(), "no water outside");
				pigs.add(m.spawn(EntityTypes.PIG, 1, 1, 1));
			});
			s.then(200, m -> {
				m.check(m.state(1, 13, 1).is(Blocks.BUBBLE_COLUMN), "bubbles up to the top: " + m.state(1, 13, 1));
				m.check(pigs.stream().allMatch(pig -> pig.getY() > m.origin.getY() + 12), "pigs are at the top: " + pigs.stream().map(pig -> pig.getY() - m.origin.getY()).toList());
			});
		});
	}

	@GameTest(maxTicks = 500)
	public void targetRange(GameTestHelper helper) {
		test(helper, Buildings.TARGET_RANGE, s -> {
			s.then(1, m -> {
				BlockPos from = m.at(3, 3, 8);
				BlockPos to = m.at(3, 3, 0);
				var arrow = m.spawn(EntityTypes.ARROW, 3, 3, 8);
				arrow.setPos(from.getX() + 0.5, from.getY() + 0.6, from.getZ() + 0.5);
				arrow.shoot(to.getX() - from.getX(), 0, to.getZ() - from.getZ(), 3, 0);
			});
			s.then(8, m -> {
				m.check(m.state(3, 4, 0).getValue(BlockStateProperties.LIT), "the lamp is on");
				m.check(!m.state(1, 3, 0).getValue(BlockStateProperties.LIT), "the other lamp is off");
			});
			s.then(60, m -> m.check(!m.state(3, 4, 0).getValue(BlockStateProperties.LIT), "the lamp goes off"));
		});
	}

	@GameTest(maxTicks = 500)
	public void minecartStation(GameTestHelper helper) {
		List<Entity> carts = new ArrayList<>();
		test(helper, Buildings.MINECART_STATION, s -> {
			s.then(1, m -> carts.add(m.spawn(EntityTypes.MINECART, 2, 1, 1)));
			s.then(40, m -> m.check(carts.stream().anyMatch(cart -> cart.blockPosition().equals(m.at(2, 1, 1))), "the cart waits"));
			s.then(1, m -> m.use(3, 2, 1));
			s.then(60, m -> m.check(carts.stream().noneMatch(cart -> cart.blockPosition().closerThan(m.at(2, 1, 1), 6)), "the cart left"));
		});
	}
}
