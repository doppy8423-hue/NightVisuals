package com.nightvisual;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Экран, где HUD перетаскивается мышкой. ESC — назад в меню. */
public class HudEditor extends Screen {
	public HudEditor() {
		super(Component.literal("HUD"));
	}

	@Override
	protected void init() {
		Hud.editing = true;
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		g.fill(0, 0, width, height, 0x55000000);
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		for (int[] b : Hud.BOUNDS.values()) {
			int color = Config.INSTANCE.argb(255);
			g.fill(b[0] - 2, b[1] - 2, b[0] + b[2] + 2, b[1] - 1, color);
			g.fill(b[0] - 2, b[1] + b[3] + 1, b[0] + b[2] + 2, b[1] + b[3] + 2, color);
			g.fill(b[0] - 2, b[1] - 1, b[0] - 1, b[1] + b[3] + 1, color);
			g.fill(b[0] + b[2] + 1, b[1] - 1, b[0] + b[2] + 2, b[1] + b[3] + 1, color);
		}
		String hint = Lang.t("Тащи мышкой  ·  колесо — размер  ·  ESC — назад", "Drag to move  ·  wheel to resize  ·  ESC to go back");
		int w = Ui.width(hint) + 20;
		Ui.round(g, (width - w) / 2, height / 2 - 40, w, 20, 8, 0xE60E0E14);
		Ui.text(g, hint, (width - w) / 2 + 10, height / 2 - 34, 0xFFFFFFFF);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		return Hud.startDrag(event.x(), event.y());
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		return Hud.drag(event.x(), event.y(), width, height);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		Hud.stopDrag();
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		return Hud.resize(mouseX, mouseY, vertical);
	}

	@Override
	public void removed() {
		Hud.editing = false;
		Config.INSTANCE.save();
	}

	@Override
	public void onClose() {
		minecraft.setScreen(new ClickGui());
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
