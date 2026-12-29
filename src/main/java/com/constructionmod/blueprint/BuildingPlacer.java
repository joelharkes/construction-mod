package com.constructionmod.blueprint;

import com.constructionmod.ConstructionMod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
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
 */
public final class BuildingPlacer {
	/** Natural ground the floor may replace. */
	public static final TagKey<Block> GROUND = TagKey.create(Registries.BLOCK, ConstructionMod.id("building_ground"));
	/** Plants a building may clear away (as well as everything you can place a block into, like short grass). */
	public static final TagKey<Block> CLEARS = TagKey.create(Registries.BLOCK, ConstructionMod.id("building_clears"));

	private static final DustParticleOptions RED_DUST = new DustParticleOptions(0xFF3030, 1.0f);
	private static final int MAX_MARKED_BLOCKS = 16;
	/** The blocks come from a file that is already complete: no drops, and connections are worked out at the end. */
	private static final int PLACE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	private BuildingPlacer() {
	}

	/**
	 * Builds with the middle of the front on {@code ground}, going away from the player.
	 *
	 * @return null if it was built, else why not
	 */
	public static @Nullable Component place(ServerLevel level, ServerPlayer player, Identifier building, BlockPos ground, Direction away) {
		StructureTemplate template = level.getStructureManager().get(building).orElse(null);
		if (template == null) {
			ConstructionMod.LOGGER.warn("No structure file for building {}", building);
			return Component.translatable("message.construction_mod.unknown_building");
		}
		StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation(away)).setIgnoreEntities(true);
		Vec3i size = template.getSize();
		BlockPos front = new BlockPos(size.getX() / 2, 0, size.getZ() - 1);
		BlockPos origin = ground.subtract(StructureTemplate.transform(front, Mirror.NONE, settings.getRotation(), BlockPos.ZERO));
		BoundingBox box = template.getBoundingBox(settings, origin);

		Component problem = check(level, player, box);
		if (problem != null) {
			return problem;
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

	private static @Nullable Component check(ServerLevel level, ServerPlayer player, BoundingBox box) {
		if (level.isOutsideBuildHeight(box.minY()) || level.isOutsideBuildHeight(box.maxY())) {
			return Component.translatable("message.construction_mod.world_height");
		}
		List<BlockPos> blocked = new ArrayList<>();
		int groundBlocks = 0;
		for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
			if (!level.isLoaded(pos)) {
				return Component.translatable("message.construction_mod.too_far");
			}
			// Spawn protection and the world border
			if (!level.mayInteract(player, pos)) {
				return Component.translatable("message.construction_mod.protected");
			}
			BlockState state = level.getBlockState(pos);
			boolean isGround = pos.getY() == box.minY() && state.is(GROUND);
			if (isGround) {
				groundBlocks++;
			}
			if (state.hasBlockEntity() || !isGround && !canClear(state)) {
				blocked.add(pos.immutable());
			}
		}
		if (!blocked.isEmpty()) {
			markBlocks(level, player, blocked);
			return Component.translatable("message.construction_mod.blocked", level.getBlockState(blocked.getFirst()).getBlock().getName());
		}
		if (groundBlocks * 2 < box.getXSpan() * box.getZSpan()) {
			return Component.translatable("message.construction_mod.no_ground");
		}
		// Nobody may end up inside a wall
		List<LivingEntity> inside = level.getEntitiesOfClass(LivingEntity.class, AABB.of(box), entity -> !entity.isSpectator());
		if (inside.contains(player)) {
			return Component.translatable("message.construction_mod.you_in_the_way");
		}
		if (!inside.isEmpty()) {
			return Component.translatable("message.construction_mod.blocked", inside.getFirst().getDisplayName());
		}
		return null;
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
