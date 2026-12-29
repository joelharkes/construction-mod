package com.constructionmod.blueprint;

import com.mojang.serialization.Codec;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipProvider;

import java.util.function.Consumer;

/** Item component: which building this blueprint makes. */
public record BlueprintPlan(Identifier building) implements TooltipProvider {
	public static final Codec<BlueprintPlan> CODEC = Identifier.CODEC.xmap(BlueprintPlan::new, BlueprintPlan::building);
	public static final StreamCodec<RegistryFriendlyByteBuf, BlueprintPlan> STREAM_CODEC =
			Identifier.STREAM_CODEC.map(BlueprintPlan::new, BlueprintPlan::building).cast();

	@Override
	public void addToTooltip(Item.TooltipContext context, Consumer<Component> builder, TooltipFlag flag, DataComponentGetter components) {
		Building plan = Buildings.get(building);
		if (plan != null) {
			builder.accept(Component.translatable("item.construction_mod.blueprint.size", plan.width(), plan.depth(), plan.height())
					.withStyle(ChatFormatting.BLUE));
		}
		builder.accept(Component.translatable("item.construction_mod.blueprint.use").withStyle(ChatFormatting.GRAY));
		builder.accept(Component.translatable("item.construction_mod.blueprint.pin").withStyle(ChatFormatting.GRAY));
	}
}
