package com.nightvisual;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public class NightVisual implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(id("main"));
		KeyMapping menuKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.nightvisual.menu", InputConstants.Type.KEYSYM, InputConstants.KEY_RSHIFT, category));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (menuKey.consumeClick()) {
				client.setScreen(new ClickGui());
			}
		});

		Hud.register();
		Effects.register();
		WorldVisuals.register();
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("nightvisual", path);
	}
}
