package com.constructionmod.blueprint;

import com.constructionmod.ModContent;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * Hold it to see where the building comes, right-click to build it. Used up, except in creative.
 * The client decides where (what you see in the preview) and asks the server to build there: see BlueprintPreview and
 * {@link BuildingPlacer#onBuild}. So clicking does nothing here on the server.
 */
public class BlueprintItem extends Item {
	/** Set by the client: a click with a blueprint in this hand. */
	public static Consumer<InteractionHand> clientClick = hand -> { };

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
		return click(context.getLevel(), context.getHand());
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		return click(level, hand);
	}

	private static InteractionResult click(Level level, InteractionHand hand) {
		if (level.isClientSide()) {
			clientClick.accept(hand);
		}
		return InteractionResult.CONSUME;
	}
}
