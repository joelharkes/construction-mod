package com.constructionmod.network;

import com.constructionmod.ConstructionMod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.InteractionHand;

/** Client asks to build the blueprint in {@code hand}, with the middle of its front on {@code ground}. The server checks everything again. */
public record BuildPayload(InteractionHand hand, BlockPos ground, Direction direction) implements CustomPacketPayload {
	public static final Type<BuildPayload> TYPE = new Type<>(ConstructionMod.id("build"));
	public static final StreamCodec<RegistryFriendlyByteBuf, BuildPayload> CODEC = StreamCodec.composite(
			InteractionHand.STREAM_CODEC, BuildPayload::hand,
			BlockPos.STREAM_CODEC, BuildPayload::ground,
			Direction.STREAM_CODEC, BuildPayload::direction,
			BuildPayload::new);

	@Override
	public Type<BuildPayload> type() {
		return TYPE;
	}
}
