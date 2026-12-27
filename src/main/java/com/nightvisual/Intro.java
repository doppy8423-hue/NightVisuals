package com.nightvisual;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;

/** Заставка при входе на сервер или в мир. */
public final class Intro {
	private static final long LENGTH = 4500;
	private static boolean waiting;
	private static long start;

	public static void register() {
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			waiting = true;
			start = 0;
		});
		// ждём, пока закроется экран загрузки
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (waiting && client.player != null && client.screen == null) {
				waiting = false;
				start = System.currentTimeMillis();
			}
		});
		HudElementRegistry.addLast(NightVisual.id("intro"), Intro::render);
	}

	private static void render(GuiGraphics g, DeltaTracker delta) {
		if (!Config.INSTANCE.intro || start == 0) return;
		long time = System.currentTimeMillis() - start;
		if (time > LENGTH) {
			start = 0;
			return;
		}
		// плавное появление и исчезновение
		float fade = Math.min(1f, Math.min(time / 700f, (LENGTH - time) / 900f));
		if (fade < 0.05f) return;
		int alpha = (int) (fade * 255) << 24;
		int accent = alpha | Config.INSTANCE.rgb();

		int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
		g.fill(0, 0, g.guiWidth(), g.guiHeight(), (int) (fade * 170) << 24);
		Ui.logo(g, cx - 32, cy - 70 + Math.round((1 - fade) * 10), 64, alpha | 0xFFFFFF);

		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		g.pose().scale(2.4f);
		int left = -Ui.width("NightMare Visuals") / 2;
		Ui.text(g, "NightMare", left, 0, alpha | 0xFFFFFF);
		Ui.text(g, "Visuals", left + Ui.width("NightMare "), 0, accent);
		g.pose().popMatrix();

		// линия растёт от центра
		int half = Math.round(70 * Math.min(1f, time / 1200f));
		g.fill(cx - half, cy + 30, cx + half, cy + 31, accent);

		if (time > 800) {
			String title = Lang.t("Начало", "The Beginning");
			String team = Lang.t("от NightMare Team", "by NightMare Team");
			Ui.text(g, title, cx - Ui.width(title) / 2, cy + 38, alpha | 0xFFFFFF);
			Ui.text(g, team, cx - Ui.width(team) / 2, cy + 52, alpha | 0x9A9AAE);
		}
	}
}
