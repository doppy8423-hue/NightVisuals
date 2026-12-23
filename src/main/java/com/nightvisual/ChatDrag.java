package com.nightvisual;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.screens.ChatScreen;

/** Перетаскивание HUD мышкой, пока открыт чат. */
public final class ChatDrag {
	public static void register() {
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!(screen instanceof ChatScreen)) return;
			// false = чат этот клик не получает
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) ->
					!(event.button() == 0 && Hud.startDrag(event.x(), event.y())));
			ScreenMouseEvents.allowMouseDrag(screen).register((s, event, dx, dy) ->
					!Hud.drag(event.x(), event.y(), s.width, s.height));
			ScreenMouseEvents.allowMouseRelease(screen).register((s, event) -> {
				Hud.stopDrag();
				return true;
			});
			// колесо над элементом меняет размер, в остальных местах листает чат
			ScreenMouseEvents.allowMouseScroll(screen).register((s, mouseX, mouseY, horizontal, vertical) ->
					!Hud.resize(mouseX, mouseY, vertical));
			ScreenEvents.remove(screen).register(s -> Hud.stopDrag());
		});
	}
}
