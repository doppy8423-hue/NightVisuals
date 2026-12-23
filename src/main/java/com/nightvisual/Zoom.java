package com.nightvisual;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** Приближение, пока держишь клавишу (по умолчанию C). Колесо меняет кратность. */
public final class Zoom {
	private static KeyMapping key;
	private static float current = 1;
	private static float level = 4;
	private static long last = System.nanoTime();
	private static boolean held, cameraBefore;

	public static void register(KeyMapping.Category category) {
		key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.nightvisual.zoom", InputConstants.Type.KEYSYM, InputConstants.KEY_C, category));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			boolean now = active();
			if (now && !held) {
				level = Config.INSTANCE.zoomLevel;
				cameraBefore = client.options.smoothCamera;
				if (Config.INSTANCE.zoomCinematic) client.options.smoothCamera = true;
			} else if (!now && held) {
				client.options.smoothCamera = cameraBefore;
			}
			held = now;
		});
	}

	public static boolean active() {
		return Config.INSTANCE.zoom && key != null && key.isDown() && Minecraft.getInstance().screen == null;
	}

	public static void scroll(double amount) {
		level = Math.max(1.5f, Math.min(30f, level * (amount > 0 ? 1.2f : 1 / 1.2f)));
	}

	/** Во сколько раз сузить поле зрения в этом кадре. */
	public static float factor() {
		long now = System.nanoTime();
		float frame = Math.min(0.1f, (now - last) / 1.0e9f);
		last = now;
		float target = active() ? (held ? level : Config.INSTANCE.zoomLevel) : 1;
		if (Config.INSTANCE.zoomSmooth) current += (target - current) * Math.min(1f, frame * 12f);
		else current = target;
		return Math.max(1f, current);
	}
}
