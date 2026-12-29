package com.constructionmod.table;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Right-click opens the list of blueprints you can make. */
public class DraftingTableBlock extends Block {
	public static final MapCodec<DraftingTableBlock> CODEC = simpleCodec(DraftingTableBlock::new);
	private static final Component TITLE = Component.translatable("container.construction_mod.drafting_table");

	public DraftingTableBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected MapCodec<DraftingTableBlock> codec() {
		return CODEC;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
		if (!level.isClientSide()) {
			player.openMenu(state.getMenuProvider(level, pos));
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
		return new SimpleMenuProvider((containerId, inventory, player) ->
				new DraftingTableMenu(containerId, inventory, ContainerLevelAccess.create(level, pos)), TITLE);
	}
}
