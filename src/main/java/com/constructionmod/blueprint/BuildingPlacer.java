package com.constructionmod.blueprint;

import com.constructionmod.ConstructionMod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Checks the whole place first, then builds everything or nothing.
 * Building files have the front at the highest z (south) and their lowest layer is the floor, which sits in the ground.
 * On a hill the building digs into the ground that is higher than its floor, and gets a foundation where the ground is lower.
 */
public final class BuildingPlacer {
	/** Natural ground: the floor may replace it, and a building may dig into it. */
	public static final TagKey<Block> GROUND = TagKey.create(Registries.BLOCK, ConstructionMod.id("building_ground"));
	/** Plants a building may clear away (as well as everything you can place a block into, like short grass). */
	public static final TagKey<Block> CLEARS = TagKey.create(Registries.BLOCK, ConstructionMod.id("building_clears"));

	/** How many blocks a building may dig up or fill down: this, or a third of its longest side if that is more. */
	private static final int MIN_SLOPE = 4;

	private static final DustParticleOptions RED_DUST = new DustParticleOptions(0xFF3030, 1.0f);
	private static final int MAX_MARKED_BLOCKS = 16;
	/** The blocks come from a file that is already complete: no drops, and connections are worked out at the end. */
	private static final int PLACE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	private BuildingPlacer() {
	}

	/** Result of checking one place. {@code problem} is null if the building fits; {@code blocked} are the blocks in the way. */
	private record Site(BoundingBox box, @Nullable Component problem, List<BlockPos> blocked, List<BlockPos> foundation, List<Mob> animals) {
		static Site refused(BoundingBox box, String message) {
			return new Site(box, Component.translatable("message.construction_mod." + message), List.of(), List.of(), List.of());
		}
	}

	/**
	 * Builds with the middle of the front on {@code ground}, going away from the player.
	 *
	 * @return null if it was built, else why not
	 */
	public static @Nullable Component place(ServerLevel level, ServerPlayer player, Building building, BlockPos ground, Direction away) {
		StructureTemplate template = level.getStructureManager().get(building.id()).orElse(null);
		if (template == null) {
			ConstructionMod.LOGGER.warn("No structure file for building {}", building.id());
			return Component.translatable("message.construction_mod.unknown_building");
		}
		StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation(away)).setIgnoreEntities(true);
		Vec3i size = template.getSize();
		BlockPos front = new BlockPos(size.getX() / 2, 0, size.getZ() - 1);
		BlockPos origin = ground.subtract(StructureTemplate.transform(front, Mirror.NONE, settings.getRotation(), BlockPos.ZERO));

		Site site = check(level, player, template.getBoundingBox(settings, origin));
		if (building.snaps() && !site.blocked().isEmpty()) {
			// Something is in the way: slide sideways until it fits, but keep the clicked block inside. So a click right
			// beside a wall puts the next piece against it.
			for (int step = 1; step < size.getX() && site.problem() != null; step++) {
				for (int shift : new int[] {step, -step}) {
					if (shift > front.getX() || shift < front.getX() - size.getX() + 1) {
						continue;
					}
					BlockPos moved = origin.relative(away.getClockWise(), shift);
					Site other = check(level, player, template.getBoundingBox(settings, moved));
					if (other.problem() == null) {
						site = other;
						origin = moved;
						break;
					}
				}
			}
		}
		if (site.problem() != null) {
			markBlocks(level, player, site.blocked());
			return site.problem();
		}

		for (Mob animal : site.animals()) {
			animal.stopRiding();
			animal.teleportTo(player.getX(), player.getY(), player.getZ());
		}
		BoundingBox box = site.box();
		for (BlockPos pos : site.foundation()) {
			boolean outside = pos.getX() == box.minX() || pos.getX() == box.maxX() || pos.getZ() == box.minZ() || pos.getZ() == box.maxZ();
			level.setBlock(pos, (outside ? Blocks.COBBLESTONE : Blocks.DIRT).defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
		}
		if (!template.placeInWorld(level, origin, origin, settings, level.getRandom(), PLACE_FLAGS)) {
			return Component.translatable("message.construction_mod.unknown_building");
		}
		level.playSound(null, ground, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.6f, 1.2f);
		return null;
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

	private static Site check(ServerLevel level, ServerPlayer player, BoundingBox box) {
		if (level.isOutsideBuildHeight(box.minY()) || level.isOutsideBuildHeight(box.maxY())) {
			return Site.refused(box, "world_height");
		}
		int maxSlope = Math.max(MIN_SLOPE, Math.max(box.getXSpan(), box.getZSpan()) / 3);
		List<BlockPos> blocked = new ArrayList<>();
		List<BlockPos> foundation = new ArrayList<>();
		boolean tooSteep = false;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = box.minX(); x <= box.maxX(); x++) {
			for (int z = box.minZ(); z <= box.maxZ(); z++) {
				if (!level.isLoaded(pos.set(x, box.minY(), z))) {
					return Site.refused(box, "too_far");
				}
				// Spawn protection and the world border: the same for the whole column
				if (!level.mayInteract(player, pos)) {
					return Site.refused(box, "protected");
				}
				// From the floor up: a hill is ground without gaps. Ground above a gap could be someone's roof.
				boolean hill = true;
				for (int y = box.minY(); y <= box.maxY(); y++) {
					BlockState state = level.getBlockState(pos.setY(y));
					if (canClear(state)) {
						hill = false;
					} else if (hill && state.is(GROUND) && !state.hasBlockEntity()) {
						tooSteep |= y - box.minY() > maxSlope;
					} else {
						hill = false;
						blocked.add(pos.immutable());
					}
				}
				// Fill down to the ground. A floor that sits in the ground already only gets the block below it (over a cave).
				int depth = canClear(level.getBlockState(pos.setY(box.minY()))) ? maxSlope : 1;
				for (int y = box.minY() - 1; ; y--) {
					BlockState state = level.getBlockState(pos.setY(y));
					if (level.isOutsideBuildHeight(y)) {
						tooSteep |= depth > 1;
						break;
					}
					if (!state.getFluidState().isEmpty()) {
						blocked.add(pos.immutable());
						break;
					}
					if (!canClear(state)) {
						break;
					}
					if (box.minY() - y > depth) {
						tooSteep |= depth > 1;
						break;
					}
					foundation.add(pos.immutable());
				}
			}
		}
		if (!blocked.isEmpty()) {
			return new Site(box, inTheWay(level.getBlockState(blocked.getFirst()).getBlock().getName()), blocked, List.of(), List.of());
		}
		if (tooSteep) {
			return Site.refused(box, "too_steep");
		}
		int lowest = foundation.stream().mapToInt(BlockPos::getY).min().orElse(box.minY());
		AABB space = new AABB(box.minX(), lowest, box.minZ(), box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1);
		List<Mob> animals = new ArrayList<>();
		for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, space, entity -> !entity.isSpectator())) {
			if (entity == player) {
				return Site.refused(box, "you_in_the_way");
			}
			// Nobody may end up inside a wall. Animals and villagers are moved to the player; monsters and players are not.
			if (entity instanceof Mob mob && !(entity instanceof Enemy)) {
				animals.add(mob);
			} else {
				return new Site(box, inTheWay(entity.getDisplayName()), List.of(), List.of(), List.of());
			}
		}
		return new Site(box, null, List.of(), foundation, animals);
	}

	private static Component inTheWay(Component what) {
		return Component.translatable("message.construction_mod.blocked", what);
	}

	private static boolean canClear(BlockState state) {
		return state.isAir() || state.getFluidState().isEmpty() && (state.canBeReplaced() || state.is(CLEARS));
	}

	/** Red dust on the corners of the blocks in the way, only for this player. */
	private static void markBlocks(ServerLevel level, ServerPlayer player, List<BlockPos> blocks) {
		for (BlockPos pos : blocks.subList(0, Math.min(blocks.size(), MAX_MARKED_BLOCKS))) {
			for (int corner = 0; corner < 8; corner++) {
				level.sendParticles(player, RED_DUST, false, false, pos.getX() + (corner & 1), pos.getY() + (corner >> 1 & 1),
						pos.getZ() + (corner >> 2), 2, 0.02, 0.02, 0.02, 0);
			}
		}
	}
}
