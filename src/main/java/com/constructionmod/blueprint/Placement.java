package com.constructionmod.blueprint;

import com.constructionmod.ConstructionMod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Where a building goes and whether it fits there. Only looks, changes nothing: the server uses it to build and the client
 * for the preview, so both always agree. (The client doesn't know about spawn protection.)
 *
 * <p>Building files have the front at the highest z (south). On a hill the building digs into ground that is higher than its
 * floor, and gets a foundation where the ground is lower.
 *
 * @param problem    why it can't be built here, or null
 * @param blocked    the blocks in the way
 * @param foundation blocks to add below the floor
 * @param animals    mobs to move out first
 */
public record Placement(BlockPos origin, Rotation rotation, BoundingBox box, @Nullable Component problem, List<BlockPos> blocked,
		List<BlockPos> foundation, List<Mob> animals) {
	/** Natural ground: the floor may replace it, and a building may dig into it. */
	public static final TagKey<Block> GROUND = tag("building_ground");
	/** Plants a building may clear away (as well as everything you can place a block into, like short grass). */
	public static final TagKey<Block> CLEARS = tag("building_clears");
	/** What the part below the floor may dig through, as well as ground. */
	public static final TagKey<Block> UNDERGROUND = tag("building_underground");

	/** Ores: given to the player when dug up. */
	public static final TagKey<Block> ORES = tag("building_ores");

	/** How many blocks a building may dig up or fill down: this, or a third of its longest side if that is more. */
	private static final int MIN_SLOPE = 4;
	/** A bridge pillar goes down this far. Is there no ground, then there is no pillar. */
	private static final int MAX_PILLAR = 24;

	private static TagKey<Block> tag(String name) {
		return TagKey.create(Registries.BLOCK, ConstructionMod.id(name));
	}

	/** Clicking grass or a thin layer of snow means the ground below it. */
	public static BlockPos ground(Level level, BlockPos clicked) {
		BlockState state = level.getBlockState(clicked);
		return state.canBeReplaced() && state.getFluidState().isEmpty() ? clicked.below() : clicked;
	}

	/** The middle of the front goes on {@code ground}, the building goes away from the player. */
	public static Placement find(Level level, Player player, Building building, BuildingShape shape, BlockPos ground, Direction away) {
		Finder finder = new Finder(level, player, building, shape, rotation(away));
		int width = shape.size().getX();
		BlockPos front = new BlockPos(width / 2, building.floor(), shape.size().getZ() - 1);
		BlockPos origin = ground.subtract(finder.turn(front));
		Placement first = finder.check(origin);
		return switch (building.kind()) {
			case WALL -> {
				if (first.blocked().isEmpty()) {
					yield first;
				}
				// Slide sideways until it fits, but keep the clicked block inside. So a click right beside a wall puts the
				// next piece against it.
				for (int step = 1; step < width; step++) {
					for (int shift : new int[] {step, -step}) {
						if (shift <= front.getX() && shift > front.getX() - width) {
							Placement moved = finder.check(origin.relative(away.getClockWise(), shift));
							if (moved.problem() == null) {
								yield moved;
							}
						}
					}
				}
				yield first;
			}
			case ROAD, BRIDGE -> {
				// Look for the end of a road just before or just behind the clicked block, and go on from there.
				// Also lower down: a click can hit a lamppost or the side of a bridge.
				for (int down = 0; down < shape.size().getY() - building.floor(); down++) {
					for (int forward = 0; forward <= shape.size().getZ(); forward++) {
						for (int step = 0; step <= width / 2; step++) {
							for (int shift : new int[] {step, -step}) {
								BlockPos moved = origin.below(down).relative(away, forward).relative(away.getClockWise(), shift);
								if (finder.goesOn(moved)) {
									yield finder.check(moved);
								}
							}
						}
					}
				}
				yield first;
			}
			default -> first;
		};
	}

	/** The files are made for a player looking north (at a front that faces south). */
	private static Rotation rotation(Direction away) {
		return switch (away) {
			case EAST -> Rotation.CLOCKWISE_90;
			case SOUTH -> Rotation.CLOCKWISE_180;
			case WEST -> Rotation.COUNTERCLOCKWISE_90;
			default -> Rotation.NONE;
		};
	}

	/** Air and plants, without water. */
	private static boolean canClear(BlockState state) {
		return state.isAir() || state.getFluidState().isEmpty() && (state.canBeReplaced() || state.is(CLEARS));
	}

	/** Water, also with water plants in it. */
	private static boolean isWater(BlockState state) {
		return state.getFluidState().is(FluidTags.WATER) && (state.canBeReplaced() || state.is(CLEARS));
	}

	private record Finder(Level level, Player player, Building building, BuildingShape shape, Rotation rotation) {
		BlockPos turn(BlockPos pos) {
			return StructureTemplate.transform(pos, Mirror.NONE, rotation, BlockPos.ZERO);
		}

		/** Is the row before our front the same as our front row? Then this piece goes on from the piece that is there. */
		boolean goesOn(BlockPos origin) {
			int front = shape.size().getZ() - 1;
			for (int x = 0; x < shape.size().getX(); x++) {
				BlockState ours = shape.get(x, building.floor(), front);
				BlockPos before = origin.offset(turn(new BlockPos(x, building.floor(), front + 1)));
				BlockPos first = origin.offset(turn(new BlockPos(x, building.floor(), front)));
				if (ours == null || !level.getBlockState(before).is(ours.getBlock()) || level.getBlockState(first).is(ours.getBlock())) {
					return false;
				}
			}
			return true;
		}

		private Placement refused(BlockPos origin, BoundingBox box, String message) {
			return new Placement(origin, rotation, box, Component.translatable("message.construction_mod." + message), List.of(), List.of(), List.of());
		}

		private Placement inTheWay(BlockPos origin, BoundingBox box, Component what, List<BlockPos> blocked) {
			return new Placement(origin, rotation, box, Component.translatable("message.construction_mod.blocked", what), blocked, List.of(), List.of());
		}

		Placement check(BlockPos origin) {
			int width = shape.size().getX();
			int height = shape.size().getY();
			int depth = shape.size().getZ();
			int floor = building.floor();
			BoundingBox box = BoundingBox.fromCorners(origin, origin.offset(turn(new BlockPos(width - 1, height - 1, depth - 1))));
			if (level.isOutsideBuildHeight(box.minY()) || level.isOutsideBuildHeight(box.maxY())) {
				return refused(origin, box, "world_height");
			}
			boolean wet = building.kind() == Building.Kind.BRIDGE || building.kind() == Building.Kind.SHIP;
			int maxSlope = Math.max(MIN_SLOPE, Math.max(width, depth) / 3);
			List<BlockPos> blocked = new ArrayList<>();
			List<BlockPos> foundation = new ArrayList<>();
			boolean tooSteep = false;
			for (int x = 0; x < width; x++) {
				for (int z = 0; z < depth; z++) {
					BlockPos column = origin.offset(turn(new BlockPos(x, 0, z)));
					if (!level.isLoaded(column)) {
						return refused(origin, box, "too_far");
					}
					// Spawn protection and the world border: the same for the whole column
					if (!level.mayInteract(player, column)) {
						return refused(origin, box, "protected");
					}
					for (int y = 0; y < floor; y++) {
						if (shape.get(x, y, z) != null) {
							BlockState state = level.getBlockState(column.above(y));
							boolean dig = !state.hasBlockEntity() && (state.is(GROUND) || state.is(UNDERGROUND));
							// Water and lava too: underground parts have walls all around, so nothing flows in
							if (!canClear(state) && !dig && !isWater(state) && !(state.getBlock() instanceof LiquidBlock)) {
								blocked.add(column.above(y));
							}
						}
					}
					// From the floor up: a hill is ground without gaps. Ground above a gap could be someone's roof.
					boolean hill = true;
					for (int y = floor; y < height; y++) {
						boolean ours = shape.get(x, y, z) != null;
						if (!ours && !hill) {
							continue;
						}
						BlockState state = level.getBlockState(column.above(y));
						if (canClear(state) || wet && isWater(state)) {
							hill = false;
						} else if (hill && state.is(GROUND) && !state.hasBlockEntity()) {
							tooSteep |= ours && y - floor > maxSlope;
						} else {
							hill = false;
							if (ours) {
								blocked.add(column.above(y));
							}
						}
					}
					BlockState bottom = shape.get(x, floor, z);
					if (building.kind() == Building.Kind.BRIDGE) {
						// Its lowest layer only has the tops of the pillars
						if (shape.get(x, 0, z) != null) {
							addPillar(column, foundation);
						}
					} else if (building.kind() != Building.Kind.SHIP && bottom != null && shape.get(x, floor - 1, z) == null) {
						tooSteep |= !fill(column.above(floor), maxSlope, blocked, foundation);
					}
				}
			}
			if (!blocked.isEmpty()) {
				return inTheWay(origin, box, level.getBlockState(blocked.getFirst()).getBlock().getName(), blocked);
			}
			if (tooSteep) {
				return refused(origin, box, "too_steep");
			}
			return checkMobs(origin, box, foundation);
		}

		/** Fills down to the ground. False if that is too far. */
		private boolean fill(BlockPos floor, int maxSlope, List<BlockPos> blocked, List<BlockPos> foundation) {
			// A floor that sits in the ground already only gets the block below it (over a cave)
			boolean onAir = canClear(level.getBlockState(floor));
			int depth = onAir ? maxSlope : 1;
			for (int down = 1; ; down++) {
				BlockPos pos = floor.below(down);
				if (level.isOutsideBuildHeight(pos)) {
					return !onAir;
				}
				BlockState state = level.getBlockState(pos);
				if (!state.getFluidState().isEmpty()) {
					blocked.add(pos);
					return true;
				}
				if (!canClear(state)) {
					return true;
				}
				if (down > depth) {
					return !onAir;
				}
				foundation.add(pos);
			}
		}

		private void addPillar(BlockPos top, List<BlockPos> foundation) {
			List<BlockPos> pillar = new ArrayList<>();
			for (int down = 1; down <= MAX_PILLAR; down++) {
				BlockPos pos = top.below(down);
				BlockState state = level.getBlockState(pos);
				if (level.isOutsideBuildHeight(pos)) {
					return;
				}
				if (!canClear(state) && !isWater(state)) {
					foundation.addAll(pillar);
					return;
				}
				pillar.add(pos);
			}
		}

		/** Nobody may end up inside a wall. Animals and villagers can be moved; monsters and players can not. */
		private Placement checkMobs(BlockPos origin, BoundingBox box, List<BlockPos> foundation) {
			int lowest = foundation.stream().mapToInt(BlockPos::getY).min().orElse(box.minY());
			AABB space = new AABB(box.minX(), Math.min(lowest, box.minY()), box.minZ(), box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1);
			List<LivingEntity> inside = level.getEntitiesOfClass(LivingEntity.class, space, entity -> !entity.isSpectator());
			List<Mob> animals = new ArrayList<>();
			if (!inside.isEmpty()) {
				Set<BlockPos> touched = new HashSet<>(foundation);
				for (BlockPos pos : BlockPos.betweenClosed(BlockPos.ZERO, new BlockPos(shape.size().getX() - 1, shape.size().getY() - 1, shape.size().getZ() - 1))) {
					if (shape.get(pos.getX(), pos.getY(), pos.getZ()) != null) {
						touched.add(origin.offset(turn(pos)));
					}
				}
				for (LivingEntity entity : inside) {
					if (BlockPos.betweenClosedStream(entity.getBoundingBox().deflate(1.0E-3)).noneMatch(touched::contains)) {
						continue;
					}
					if (entity == player) {
						return refused(origin, box, "you_in_the_way");
					}
					if (entity instanceof Mob mob && !(entity instanceof Enemy)) {
						animals.add(mob);
					} else {
						return inTheWay(origin, box, entity.getDisplayName(), List.of());
					}
				}
			}
			return new Placement(origin, rotation, box, null, List.of(), foundation, animals);
		}
	}
}
