package com.constructionmod.blueprint;

import com.constructionmod.ModContent;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;

/** Right-click the ground: builds the building in front of you, with its front facing you. Used up, except in creative. */
public class BlueprintItem extends Item {
	public BlueprintItem(Properties properties) {
		super(properties);
	}

	public static ItemStack of(Building building) {
		ItemStack stack = new ItemStack(ModContent.BLUEPRINT);
		stack.set(ModContent.BLUEPRINT_PLAN, new BlueprintPlan(building.id()));
		return stack;
	}

	@Override
	public Component getName(ItemStack stack) {
		BlueprintPlan plan = stack.get(ModContent.BLUEPRINT_PLAN);
		return plan == null ? super.getName(stack)
				: Component.translatable("item.construction_mod.blueprint.of", Building.name(plan.building()));
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (!(context.getLevel() instanceof ServerLevel level) || !(context.getPlayer() instanceof ServerPlayer player)) {
			return InteractionResult.SUCCESS;
		}
		ItemStack stack = context.getItemInHand();
		BlueprintPlan plan = stack.get(ModContent.BLUEPRINT_PLAN);
		if (plan == null) {
			return fail(player, Component.translatable("message.construction_mod.empty_blueprint"));
		}
		Building building = Buildings.get(plan.building());
		if (building == null) {
			return fail(player, Component.translatable("message.construction_mod.unknown_building"));
		}
		// Clicking grass or a thin layer of snow means the ground below it
		BlockPos ground = context.getClickedPos();
		if (level.getBlockState(ground).canBeReplaced()) {
			ground = ground.below();
		}
		Component problem = BuildingPlacer.place(level, player, building, ground, context.getHorizontalDirection());
		if (problem != null) {
			return fail(player, problem);
		}
		stack.consume(1, player);
		return InteractionResult.SUCCESS;
	}

	private static InteractionResult fail(ServerPlayer player, Component message) {
		player.sendOverlayMessage(message.copy().withStyle(ChatFormatting.RED));
		return InteractionResult.FAIL;
	}
}
