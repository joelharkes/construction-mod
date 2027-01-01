package com.constructionmod.client;

import com.constructionmod.ModContent;

import net.fabricmc.api.ClientModInitializer;

import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.core.WritableRegistry;

public class ConstructionModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		MenuScreens.register((WritableRegistry<MenuScreens.ScreenConstructor<?, ?>>) BuiltInClientRegistries.MENU_SCREEN,
				ModContent.DRAFTING_TABLE_MENU, DraftingTableScreen::new);
		BlueprintPreview.init();
		BuildingPicture.init();
	}
}
