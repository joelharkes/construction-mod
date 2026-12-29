package com.constructionmod.blueprint;

import net.minecraft.core.HolderGetter;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** The blocks of a structure file. Places the file says nothing about are null: the building leaves them as they are. */
public final class BuildingShape {
	private final Vec3i size;
	private final @Nullable BlockState[] states;

	private BuildingShape(Vec3i size) {
		this.size = size;
		this.states = new BlockState[size.getX() * size.getY() * size.getZ()];
	}

	public static BuildingShape read(HolderGetter<Block> blocks, CompoundTag tag) {
		ListTag size = tag.getListOrEmpty("size");
		BuildingShape shape = new BuildingShape(new Vec3i(size.getIntOr(0, 0), size.getIntOr(1, 0), size.getIntOr(2, 0)));
		List<BlockState> palette = new ArrayList<>();
		tag.getListOrEmpty("palette").compoundStream().forEach(state -> palette.add(NbtUtils.readBlockState(blocks, state)));
		tag.getListOrEmpty("blocks").compoundStream().forEach(block -> {
			ListTag pos = block.getListOrEmpty("pos");
			shape.states[shape.index(pos.getIntOr(0, 0), pos.getIntOr(1, 0), pos.getIntOr(2, 0))] = palette.get(block.getIntOr("state", 0));
		});
		return shape;
	}

	private int index(int x, int y, int z) {
		return (y * size.getZ() + z) * size.getX() + x;
	}

	public Vec3i size() {
		return size;
	}

	/** Null outside the building too. */
	public @Nullable BlockState get(int x, int y, int z) {
		if (x < 0 || y < 0 || z < 0 || x >= size.getX() || y >= size.getY() || z >= size.getZ()) {
			return null;
		}
		return states[index(x, y, z)];
	}
}
