package com.constructionmod.client;

import com.constructionmod.ConstructionMod;
import com.constructionmod.ModContent;
import com.constructionmod.blueprint.BlueprintItem;
import com.constructionmod.blueprint.BlueprintPlan;
import com.constructionmod.blueprint.Building;
import com.constructionmod.blueprint.BuildingPlacer;
import com.constructionmod.blueprint.BuildingShape;
import com.constructionmod.blueprint.Buildings;
import com.constructionmod.blueprint.Placement;
import com.constructionmod.network.BuildPayload;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.InvalidateRenderStateCallback;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Shows the building where you look while you hold a blueprint: green if it fits, red if not. Right-click builds what you
 * see. Sneak + right-click pins the preview, so you can walk around it first; sneak + right-click again lets it go.
 */
public final class BlueprintPreview {
	/** How far you can point. */
	private static final double REACH = 24;
	/** The world can change while you look at the same place: check again after this many ticks. */
	private static final int CHECK_EVERY = 5;
	/** After building in creative you still hold the blueprint: first show the new building, not a red preview over it. */
	private static final int HIDE_AFTER_BUILDING = 40;
	private static final int ALPHA = 150;
	private static final int MAX_MARKED_BLOCKS = 16;
	private static final DustParticleOptions RED_DUST = new DustParticleOptions(0xFF3030, 1.0f);

	/** What you point at. */
	private record Target(Building building, InteractionHand hand, BlockPos ground, Direction direction) {
	}

	private record ModelKey(Building building, Rotation rotation) {
	}

	private static final Map<Building, Optional<BuildingShape>> SHAPES = new HashMap<>();
	private static final Map<ModelKey, GhostModel> MODELS = new HashMap<>();
	private static @Nullable GhostModel cobblestone;

	private static @Nullable Target target;
	private static @Nullable Placement placement;
	private static @Nullable Level pinnedIn;
	private static int ticks;
	private static int hiddenTicks;

	private BlueprintPreview() {
	}

	static void init() {
		BlueprintItem.clientClick = BlueprintPreview::click;
		ClientTickEvents.END_CLIENT_TICK.register(BlueprintPreview::tick);
		LevelRenderEvents.COLLECT_SUBMITS.register(BlueprintPreview::draw);
		// Resource reload: the old faces point at the old textures
		InvalidateRenderStateCallback.EVENT.register(() -> {
			MODELS.clear();
			cobblestone = null;
		});
	}

	/** What is shown now, or null (also used by the screenshot test). */
	public static @Nullable Placement placement() {
		return placement;
	}

	public static boolean isPinned() {
		return pinnedIn != null;
	}

	private static void clear() {
		target = null;
		placement = null;
		pinnedIn = null;
	}

	private static void tick(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		if (player == null || player.isSpectator()) {
			clear();
			return;
		}
		InteractionHand hand = held(player, InteractionHand.MAIN_HAND) != null ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
		Building building = held(player, hand);
		if (isPinned() && (target == null || pinnedIn != player.level() || building != target.building()
				|| !target.ground().closerThan(player.blockPosition(), BuildingPlacer.MAX_DISTANCE))) {
			clear();
		}
		if (building == null || hiddenTicks > 0) {
			hiddenTicks = Math.max(0, hiddenTicks - 1);
			clear();
			return;
		}
		Target now = isPinned() ? target : pointAt(player, building, hand);
		boolean check = ++ticks % CHECK_EVERY == 0;
		if (check || !Objects.equals(now, target)) {
			update(player, now);
		}
		if (check && placement != null) {
			if (placement.problem() != null) {
				player.sendOverlayMessage(placement.problem().copy().withStyle(ChatFormatting.RED));
				markBlocks(player.level(), placement.blocked());
			} else if (isPinned()) {
				player.sendOverlayMessage(Component.translatable("message.construction_mod.pinned"));
			}
		}
	}

	private static void update(LocalPlayer player, @Nullable Target now) {
		target = now;
		BuildingShape shape = now == null ? null : shape(now.building());
		placement = shape == null ? null : Placement.find(player.level(), player, now.building(), shape, now.ground(), now.direction());
	}

	private static @Nullable Building held(LocalPlayer player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		BlueprintPlan plan = stack.is(ModContent.BLUEPRINT) ? stack.get(ModContent.BLUEPRINT_PLAN) : null;
		return plan == null ? null : Buildings.get(plan.building());
	}

	private static @Nullable Target pointAt(LocalPlayer player, Building building, InteractionHand hand) {
		Vec3 eye = player.getEyePosition();
		// Ships and bridges go on the water, not on the bottom
		boolean onWater = building.kind() == Building.Kind.SHIP || building.kind() == Building.Kind.BRIDGE;
		ClipContext.Fluid fluid = onWater ? ClipContext.Fluid.SOURCE_ONLY : ClipContext.Fluid.NONE;
		BlockHitResult hit = player.level().clip(new ClipContext(eye, eye.add(player.getViewVector(1).scale(REACH)), ClipContext.Block.OUTLINE, fluid, player));
		if (hit.getType() != HitResult.Type.BLOCK) {
			return null;
		}
		return new Target(building, hand, Placement.ground(player.level(), hit.getBlockPos()), player.getDirection());
	}

	/** Right-click with a blueprint. */
	private static void click(InteractionHand hand) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || held(player, hand) == null) {
			return;
		}
		if (player.isShiftKeyDown() && isPinned()) {
			clear();
			player.sendOverlayMessage(Component.translatable("message.construction_mod.unpinned"));
			return;
		}
		// Where you look now, not where you looked a tick ago
		update(player, isPinned() ? target : pointAt(player, held(player, hand), hand));
		if (target == null || placement == null) {
			player.sendOverlayMessage(Component.translatable("message.construction_mod.point_at_ground"));
			return;
		}
		if (player.isShiftKeyDown()) {
			pinnedIn = player.level();
			player.sendOverlayMessage(Component.translatable("message.construction_mod.pinned"));
			return;
		}
		ClientPlayNetworking.send(new BuildPayload(hand, target.ground(), target.direction()));
		if (placement.problem() == null) {
			clear();
			hiddenTicks = HIDE_AFTER_BUILDING;
		}
	}

	/** Red dust on the corners of the blocks in the way. */
	private static void markBlocks(Level level, List<BlockPos> blocks) {
		for (BlockPos pos : blocks.subList(0, Math.min(blocks.size(), MAX_MARKED_BLOCKS))) {
			for (int corner = 0; corner < 8; corner++) {
				level.addParticle(RED_DUST, pos.getX() + (corner & 1), pos.getY() + (corner >> 1 & 1), pos.getZ() + (corner >> 2), 0, 0, 0);
			}
		}
	}

	/** The mod is on both sides, so the client has the building files too. */
	static @Nullable BuildingShape shape(Building building) {
		return SHAPES.computeIfAbsent(building, b -> {
			String file = "data/" + b.id().getNamespace() + "/structure/" + b.id().getPath() + ".nbt";
			Path path = FabricLoader.getInstance().getModContainer(ConstructionMod.MOD_ID).orElseThrow().findPath(file).orElse(null);
			if (path == null) {
				ConstructionMod.LOGGER.warn("No preview, missing {}", file);
				return Optional.empty();
			}
			try (InputStream in = Files.newInputStream(path)) {
				// The files are from an older Minecraft: update them like vanilla does, or the blocks can't be read
				CompoundTag tag = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
				tag = DataFixTypes.STRUCTURE.updateToCurrentVersion(Minecraft.getInstance().getFixerUpper(), tag, NbtUtils.getDataVersion(tag));
				return Optional.of(BuildingShape.read(BuiltInRegistries.BLOCK, tag));
			} catch (IOException e) {
				ConstructionMod.LOGGER.warn("No preview, can't read {}", file, e);
				return Optional.empty();
			}
		}).orElse(null);
	}

	/** The same model for the Drafting Table, seen from the front. */
	static GhostModel picture(Building building, BuildingShape shape) {
		return MODELS.computeIfAbsent(new ModelKey(building, Rotation.NONE), key -> GhostModel.of(shape, key.rotation()));
	}

	private static void draw(LevelSubmitContext context) {
		Placement shown = placement;
		Target at = target;
		BuildingShape shape = at == null ? null : shape(at.building());
		if (shown == null || shape == null) {
			return;
		}
		GhostModel model = MODELS.computeIfAbsent(new ModelKey(at.building(), shown.rotation()), key -> GhostModel.of(shape, key.rotation()));
		if (cobblestone == null) {
			cobblestone = GhostModel.ofBlock(Blocks.COBBLESTONE.defaultBlockState());
		}
		GhostModel outside = cobblestone;
		boolean fits = shown.problem() == null;
		float red = fits ? 0.7f : 1;
		float green = fits ? 1 : 0.35f;
		float blue = fits ? 0.75f : 0.35f;
		Vec3 camera = context.levelState().cameraRenderState.pos;
		context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.translucentMovingBlock(), (pose, buffer) -> {
			// A bit higher, so the floor doesn't flicker through the grass
			model.draw(pose, buffer, (float) (shown.origin().getX() - camera.x), (float) (shown.origin().getY() - camera.y + 0.02),
					(float) (shown.origin().getZ() - camera.z), red, green, blue, ALPHA);
			for (BlockPos pos : shown.foundation()) {
				// The dirt inside can't be seen
				if (BuildingPlacer.foundationBlock(at.building(), shown.box(), pos).is(Blocks.COBBLESTONE)) {
					outside.draw(pose, buffer, (float) (pos.getX() - camera.x), (float) (pos.getY() - camera.y), (float) (pos.getZ() - camera.z),
							red, green, blue, ALPHA);
				}
			}
		});
	}
}
