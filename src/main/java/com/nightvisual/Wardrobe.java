package com.nightvisual;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;

/** Гардероб крыльев: картинки всех крыльев, клик надевает. */
public final class Wardrobe extends Screen {
	private static final int CELL = 76, ROW = 88;
	private int scroll, cols, left;

	Wardrobe() {
		super(Component.literal("Wings"));
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		Config c = Config.INSTANCE;
		var wings = PackWings.list();
		cols = Math.max(1, Math.min(6, (width - 20) / CELL));
		left = (width - cols * CELL) / 2;
		Ui.small(g, c.english ? "Wings  (click to wear, ESC to back)" : "Крылья  (клик: надеть, ESC: назад)", left, 12, 0xFFFFFFFF);
		g.enableScissor(0, 28, width, height - 6);
		for (int i = 0; i < wings.size(); i++) {
			int x = left + i % cols * CELL, y = 30 + i / cols * ROW - scroll;
			boolean on = c.wings && c.wingStyle == PackWings.FIRST + i;
			boolean hover = mouseX >= x && mouseX < x + CELL - 4 && mouseY >= y && mouseY < y + ROW - 4;
			g.fill(x, y, x + CELL - 4, y + ROW - 4, on ? 0xE0503398 : hover ? 0xE02A2440 : 0xD0161322);
			g.blit(RenderPipelines.GUI_TEXTURED, PackWings.preview(wings.get(i)), x + 4, y + 2, 0, 0, 64, 64, 64, 64);
			String name = c.english ? wings.get(i).en() : wings.get(i).ru();
			while (name.length() > 1 && Ui.smallWidth(name) > CELL - 8) name = name.substring(0, name.length() - 1);
			Ui.small(g, name, x + 4, y + 70, 0xFFFFFFFF);
		}
		g.disableScissor();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x() - left, my = event.y() - 30 + scroll;
		if (event.button() != 0 || mx < 0 || my < 0 || event.y() < 28 || (int) (mx / CELL) >= cols) return false;
		int i = (int) (my / ROW) * cols + (int) (mx / CELL);
		if (i >= PackWings.list().size()) return false;
		Config c = Config.INSTANCE;
		boolean same = c.wings && c.wingStyle == PackWings.FIRST + i;
		c.wingStyle = PackWings.FIRST + i;
		c.wings = !same;
		c.save();
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		int rows = (PackWings.list().size() + Math.max(1, cols) - 1) / Math.max(1, cols);
		scroll = Math.max(0, Math.min((int) (scroll - vertical * 24), Math.max(0, rows * ROW - (height - 36))));
		return true;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
