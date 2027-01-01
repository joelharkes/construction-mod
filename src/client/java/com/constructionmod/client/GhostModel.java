package com.constructionmod.client;

import com.constructionmod.blueprint.BuildingShape;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** The visible faces of a building, worked out once and then drawn see-through every frame. */
final class GhostModel {
	private static final Map<Direction, BooleanProperty> SIDES = Map.of(Direction.NORTH, BlockStateProperties.NORTH, Direction.EAST, BlockStateProperties.EAST,
			Direction.SOUTH, BlockStateProperties.SOUTH, Direction.WEST, BlockStateProperties.WEST);
	/** Plants and grass get their colour from the biome; one green is good enough here. */
	private static final int GRASS = 0x8AB85A;

	private record Face(int x, int y, int z, BakedQuad quad, float red, float green, float blue) {
	}

	private final List<Face> faces = new ArrayList<>();

	static GhostModel of(BuildingShape shape, Rotation rotation) {
		GhostModel model = new GhostModel();
		for (int y = 0; y < shape.size().getY(); y++) {
			for (int z = 0; z < shape.size().getZ(); z++) {
				for (int x = 0; x < shape.size().getX(); x++) {
					BlockState state = shape.get(x, y, z);
					if (state == null || state.isAir()) {
						continue;
					}
					BlockPos pos = new BlockPos(x, y, z);
					BlockState turned = joined(shape, pos, state).rotate(rotation);
					model.add(StructureTemplate.transform(pos, Mirror.NONE, rotation, BlockPos.ZERO), turned, direction -> {
						Direction before = unrotate(rotation, direction);
						BlockState next = shape.get(pos.getX() + before.getStepX(), pos.getY() + before.getStepY(), pos.getZ() + before.getStepZ());
						return next != null && (next.isSolidRender() || next.is(state.getBlock()) && !state.isSolidRender() && state.isCollisionShapeFullBlock(
								EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
					});
				}
			}
		}
		return model;
	}

	static GhostModel ofBlock(BlockState state) {
		GhostModel model = new GhostModel();
		model.add(BlockPos.ZERO, state, direction -> false);
		return model;
	}

	private static Direction unrotate(Rotation rotation, Direction direction) {
		return switch (rotation) {
			case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90.rotate(direction);
			case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90.rotate(direction);
			default -> rotation.rotate(direction);
		};
	}

	/** The files don't say how fences and panes are joined: the game does that when the building is placed. */
	private static BlockState joined(BuildingShape shape, BlockPos pos, BlockState state) {
		if (!state.hasProperty(BlockStateProperties.NORTH) || !state.hasProperty(BlockStateProperties.WATERLOGGED)) {
			return state;
		}
		for (Map.Entry<Direction, BooleanProperty> side : SIDES.entrySet()) {
			BlockPos to = pos.relative(side.getKey());
			BlockState next = shape.get(to.getX(), to.getY(), to.getZ());
			state = state.trySetValue(side.getValue(), next != null && (next.isSolidRender() || next.is(state.getBlock())));
		}
		return state;
	}

	/** Chests and water are not drawn from a block model: show something like them. */
	private static BlockState standIn(BlockState state) {
		if (state.getBlock() instanceof ChestBlock) {
			return Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, state.getValue(ChestBlock.FACING));
		}
		if (state.getBlock() instanceof LiquidBlock || state.is(Blocks.BUBBLE_COLUMN)) {
			return Blocks.STAINED_GLASS.pick(DyeColor.BLUE).defaultBlockState();
		}
		return state;
	}

	private void add(BlockPos pos, BlockState original, Predicate<Direction> hidden) {
		BlockState state = standIn(original);
		int tint = state.is(Blocks.REDSTONE_WIRE) ? RedstoneWireBlock.getColorForPower(state.getValue(BlockStateProperties.POWER)) : GRASS;
		BlockStateModelSet models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
		List<BlockStateModelPart> parts = new ArrayList<>();
		models.get(state).collectParts(RandomSource.create(state.getSeed(pos)), parts);
		for (BlockStateModelPart part : parts) {
			part.getQuads(null).forEach(quad -> add(pos, quad, tint));
			for (Direction direction : Direction.values()) {
				if (!hidden.test(direction)) {
					part.getQuads(direction).forEach(quad -> add(pos, quad, tint));
				}
			}
		}
	}

	private void add(BlockPos pos, BakedQuad quad, int tint) {
		float shade = switch (quad.direction()) {
			case UP -> 1.0f;
			case DOWN -> 0.5f;
			case NORTH, SOUTH -> 0.8f;
			case EAST, WEST -> 0.6f;
		};
		int color = quad.materialInfo().isTinted() ? tint : 0xFFFFFF;
		faces.add(new Face(pos.getX(), pos.getY(), pos.getZ(), quad,
				shade * (color >> 16 & 255), shade * (color >> 8 & 255), shade * (color & 255)));
	}

	/** Draws it with its origin at (x, y, z), in the colours times red/green/blue (0 to 1). */
	void draw(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float red, float green, float blue, int alpha) {
		Vector3f at = new Vector3f();
		for (Face face : faces) {
			int color = alpha << 24 | (int) (face.red * red) << 16 | (int) (face.green * green) << 8 | (int) (face.blue * blue);
			Vector3fc normal = face.quad.direction().getUnitVec3f();
			for (int i = 0; i < 4; i++) {
				Vector3fc corner = face.quad.position(i);
				long uv = face.quad.packedUV(i);
				pose.pose().transformPosition(x + face.x + corner.x(), y + face.y + corner.y(), z + face.z + corner.z(), at);
				buffer.addVertex(at.x, at.y, at.z, color, UVPair.unpackU(uv), UVPair.unpackV(uv), OverlayTexture.NO_OVERLAY,
						LightCoordsUtil.FULL_BRIGHT, normal.x(), normal.y(), normal.z());
			}
		}
	}
}
