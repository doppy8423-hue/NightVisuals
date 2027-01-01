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
			// сначала элементы HUD, потом руки
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) ->
					!(event.button() == 0 && Hud.startDrag(event.x(), event.y()))
							&& !ViewModel.press(event.x(), event.y(), event.button(), s.width, s.height));
			ScreenMouseEvents.allowMouseDrag(screen).register((s, event, dx, dy) ->
					!Hud.drag(event.x(), event.y(), s.width, s.height) && !ViewModel.drag(event.x(), event.y(), s.height));
			ScreenMouseEvents.allowMouseRelease(screen).register((s, event) -> {
				Hud.stopDrag();
				ViewModel.release();
				return true;
			});
			// колесо над элементом меняет размер, в остальных местах листает чат
			ScreenMouseEvents.allowMouseScroll(screen).register((s, mouseX, mouseY, horizontal, vertical) ->
					!Hud.resize(mouseX, mouseY, vertical)
							&& !ViewModel.scroll(mouseX, mouseY, vertical != 0 ? vertical : horizontal, s.width, s.height));
			ScreenEvents.remove(screen).register(s -> {
				Hud.stopDrag();
				ViewModel.release();
			});
		});
	}
}
