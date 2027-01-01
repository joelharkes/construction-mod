package com.constructionmod.client;

import com.constructionmod.blueprint.Building;
import com.constructionmod.blueprint.BuildingShape;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;

import org.jspecify.annotations.Nullable;

/** A building in 3D in a screen, from above at an angle. The game draws it to a picture first ("picture in picture"). */
final class BuildingPicture extends PictureInPictureRenderer<BuildingPicture.State> {
	/** How far we look down on it, in degrees. */
	private static final float TILT = 30;

	/** @param turn in degrees; 0 = straight at the front */
	record State(GhostModel model, Vec3i size, float turn, int x0, int y0, int x1, int y1, float scale, @Nullable ScreenRectangle scissorArea,
			@Nullable ScreenRectangle bounds) implements PictureInPictureRenderState {
	}

	static void init() {
		PictureInPictureRendererRegistry.register(context -> new BuildingPicture());
	}

	/** Adds it to the screen that is being drawn. As big as fits, however it is turned. */
	static void add(Building building, float turn, int x0, int y0, int x1, int y1) {
		BuildingShape shape = BlueprintPreview.shape(building);
		if (shape == null) {
			return;
		}
		Vec3i size = shape.size();
		float across = Mth.sqrt(size.getX() * size.getX() + size.getZ() * size.getZ());
		float high = size.getY() * Mth.cos(TILT * Mth.DEG_TO_RAD) + across * Mth.sin(TILT * Mth.DEG_TO_RAD);
		float scale = 0.95f * Math.min((x1 - x0) / across, (y1 - y0) / high);
		Minecraft.getInstance().gameRenderer.gameRenderState().guiRenderState.addPicturesInPictureState(new State(BlueprintPreview.picture(building, shape),
				size, turn, x0, y0, x1, y1, scale, null, PictureInPictureRenderState.getBounds(x0, y0, x1, y1, null)));
	}

	@Override
	public Class<State> getRenderStateClass() {
		return State.class;
	}

	@Override
	protected void renderToTexture(State state, PoseStack pose, SubmitNodeCollector collector) {
		// The picture's y goes down, the building's up
		pose.scale(1, -1, -1);
		pose.rotateDegrees(Axis.XP, TILT);
		pose.rotateDegrees(Axis.YP, state.turn());
		Vec3i size = state.size();
		collector.submitCustomGeometry(pose, RenderTypes.cutoutMovingBlock(), (at, buffer) ->
				state.model().draw(at, buffer, -size.getX() / 2f, -size.getY() / 2f, -size.getZ() / 2f, 1, 1, 1, 255));
	}

	@Override
	protected float getTranslateY(int height, int guiScale) {
		return height / 2f;
	}

	@Override
	protected String getTextureLabel() {
		return "construction_mod building";
	}
}
