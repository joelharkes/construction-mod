package com.constructionmod.blueprint;

import com.constructionmod.ConstructionMod;
import com.constructionmod.ModContent;
import com.constructionmod.network.BuildPayload;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import org.jspecify.annotations.Nullable;

/** Server: checks the whole place first, then builds everything or nothing. */
public final class BuildingPlacer {
	/** How far from the player a building may start. The preview reaches less far, but a pinned one can be walked away from. */
	public static final int MAX_DISTANCE = 64;

	/** The blocks come from a file that is already complete: no drops, and connections are worked out at the end. */
	private static final int PLACE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	private BuildingPlacer() {
	}

	/** The player clicked with a blueprint. Never trust the client: only the place and direction come from there. */
	public static void onBuild(ServerPlayer player, BuildPayload payload) {
		ItemStack stack = player.getItemInHand(payload.hand());
		BlueprintPlan plan = stack.get(ModContent.BLUEPRINT_PLAN);
		if (!stack.is(ModContent.BLUEPRINT) || plan == null || player.isSpectator() || !player.isAlive()) {
			return;
		}
		Building building = Buildings.get(plan.building());
		Component problem;
		if (building == null) {
			problem = Component.translatable("message.construction_mod.unknown_building");
		} else if (!player.mayBuild()) {
			problem = Component.translatable("message.construction_mod.protected");
		} else if (!payload.ground().closerThan(player.blockPosition(), MAX_DISTANCE) || payload.direction().getAxis().isVertical()) {
			problem = Component.translatable("message.construction_mod.too_far");
		} else {
			problem = place((ServerLevel) player.level(), player, building, payload.ground(), payload.direction());
		}
		if (problem != null) {
			player.sendOverlayMessage(problem.copy().withStyle(ChatFormatting.RED));
			return;
		}
		player.awardStat(Stats.ITEM_USED.get(ModContent.BLUEPRINT));
		stack.consume(1, player);
	}

	/** @return null if it was built, else why not */
	private static @Nullable Component place(ServerLevel level, ServerPlayer player, Building building, BlockPos ground, Direction away) {
		StructureTemplate template = level.getStructureTemplateManager().get(building.id()).orElse(null);
		if (template == null) {
			ConstructionMod.LOGGER.warn("No structure file for building {}", building.id());
			return Component.translatable("message.construction_mod.unknown_building");
		}
		// Not the file itself: a data pack may have changed the building
		BuildingShape shape = BuildingShape.read(BuiltInRegistries.BLOCK, template.save(new CompoundTag()));
		Placement placement = Placement.find(level, player, building, shape, ground, away);
		if (placement.problem() != null) {
			return placement.problem();
		}

		for (Mob animal : placement.animals()) {
			animal.stopRiding();
			animal.teleportTo(player.getX(), player.getY(), player.getZ());
		}
		giveOres(level, player, placement, building, shape);
		BoundingBox box = placement.box();
		for (BlockPos pos : placement.foundation()) {
			level.setBlock(pos, foundationBlock(building, box, pos), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
		}
		if (!build(level, template, placement.origin(), placement.rotation())) {
			return Component.translatable("message.construction_mod.unknown_building");
		}
		level.playSound(null, ground, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.6f, 1.2f);
		return null;
	}

	/** Puts the blocks in the world, without checking anything (also used by the redstone test). */
	public static boolean build(ServerLevel level, StructureTemplate template, BlockPos origin, Rotation rotation) {
		StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation).setIgnoreEntities(true)
				.setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING);
		return template.placeInWorld(level, origin, origin, settings, level.getRandom(), PLACE_FLAGS);
	}

	/** Cobblestone on the outside, dirt inside. */
	public static BlockState foundationBlock(Building building, BoundingBox box, BlockPos pos) {
		boolean outside = pos.getX() == box.minX() || pos.getX() == box.maxX() || pos.getZ() == box.minZ() || pos.getZ() == box.maxZ();
		return (outside || building.kind() == Building.Kind.BRIDGE ? Blocks.COBBLESTONE : Blocks.DIRT).defaultBlockState();
	}

	/** A building that goes underground may dig up something valuable: that goes to the player. */
	private static void giveOres(ServerLevel level, ServerPlayer player, Placement placement, Building building, BuildingShape shape) {
		if (building.floor() == 0) {
			return;
		}
		ItemStack pickaxe = new ItemStack(Items.IRON_PICKAXE);
		for (BlockPos inside : BlockPos.betweenClosed(0, 0, 0, shape.size().getX() - 1, building.floor() - 1, shape.size().getZ() - 1)) {
			if (shape.get(inside.getX(), inside.getY(), inside.getZ()) == null) {
				continue;
			}
			BlockPos pos = placement.origin().offset(StructureTemplate.transform(inside, Mirror.NONE, placement.rotation(), BlockPos.ZERO));
			BlockState state = level.getBlockState(pos);
			if (state.is(Placement.ORES)) {
				Block.getDrops(state, level, pos, null, player, pickaxe).forEach(drop -> player.getInventory().placeItemBackInInventory(drop, Prediction.SERVER_ONLY));
			}
		}
	}
}
