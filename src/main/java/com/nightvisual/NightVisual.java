package com.nightvisual;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.resources.Identifier;

public class NightVisual implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(id("main"));
		KeyMapping menuKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.nightvisual.menu", InputConstants.Type.KEYSYM, InputConstants.KEY_RSHIFT, category));

		boolean[] windowReady = {false};
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (!windowReady[0]) {
				windowReady[0] = true;
				WindowIcon.apply();
				client.updateTitle();
			}
			while (menuKey.consumeClick()) {
				client.setScreen(ClickGui.open());
			}
			// подменяем ванильное главное меню своим
			if (Config.INSTANCE.customMenu && !NightTitle.useVanilla && client.screen != null
					&& client.screen instanceof TitleScreen) {
				client.setScreen(new NightTitle());
			}
		});

		Configs.init();
		Zoom.register(category);
		FreeLook.register(category);
		Sprint.register();
		Friends.register();
		Commands.register();
		Hud.register();
		Effects.register();
		HitColor.register();
		JumpCircleNew.register();
		KillEffect.register();
		TrailNew.register();
		Extras.register();
		Tools.register();
		WorldVisuals.register();
		Intro.register();
		ChatDrag.register();
		DiscordRpc.register();
		CosmeticSync.register();
		FakePlayer.register(); // последним: см. FakePlayer
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("nightvisual", path);
	}
}
