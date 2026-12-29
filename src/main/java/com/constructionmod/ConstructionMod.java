package com.constructionmod;

import com.constructionmod.blueprint.BuildingPlacer;
import com.constructionmod.network.BuildPayload;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ConstructionMod implements ModInitializer {
	public static final String MOD_ID = "construction_mod";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		ModContent.init();
		PayloadTypeRegistry.serverboundPlay().register(BuildPayload.TYPE, BuildPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(BuildPayload.TYPE, (payload, context) -> BuildingPlacer.onBuild(context.player(), payload));
		LOGGER.info("Construction Mod loaded");
	}
}
