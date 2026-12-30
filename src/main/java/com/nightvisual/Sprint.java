package com.nightvisual;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** Авто-спринт: сам «держит» клавишу бега. Голод, приседание и прочие правила игры остаются. */
public final class Sprint {
	private static boolean forced;

	public static void register() {
		ClientTickEvents.START_CLIENT_TICK.register(Sprint::tick);
	}

	private static void tick(Minecraft client) {
		KeyMapping key = client.options.keySprint;
		if (Config.INSTANCE.sprint && client.player != null && client.screen == null) {
			// в режиме «переключать» повторное нажатие выключило бы бег, поэтому только если не нажата
			if (!key.isDown()) key.setDown(true);
			forced = true;
		} else if (forced && client.screen == null) {
			// отпускаем один раз после выключения
			if (!client.options.toggleSprint().get()) key.setDown(false);
			else if (key.isDown()) key.setDown(true);
			forced = false;
		}
	}
}
