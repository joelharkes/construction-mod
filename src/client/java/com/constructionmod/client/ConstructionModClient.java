package com.constructionmod.client;

import com.constructionmod.ModContent;

import net.fabricmc.api.ClientModInitializer;

import net.minecraft.client.gui.screens.MenuScreens;

public class ConstructionModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		MenuScreens.register(ModContent.DRAFTING_TABLE_MENU, DraftingTableScreen::new);
		BlueprintPreview.init();
	}
}
