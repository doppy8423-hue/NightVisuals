package com.nightvisual;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Своё главное меню с фоном NightMareVisuals. */
public class NightTitle extends Screen {
	/** true до перезапуска игры, если выбрано «Обычное меню». */
	public static boolean useVanilla;

	private static final Identifier BACKGROUND = NightVisual.id("textures/menu.png");
	private static final int BUTTON_W = 150, BUTTON_H = 22, STEP = 27;
	private final float[] hover = new float[6];

	public NightTitle() {
		super(Component.literal("NightMareVisuals"));
	}

	private static String[] labels() {
		return new String[]{
				Lang.t("Одиночная игра", "Singleplayer"),
				Lang.t("Сетевая игра", "Multiplayer"),
				Lang.t("Настройки", "Options"),
				"NightMareVisuals",
				Lang.t("Обычное меню", "Vanilla menu"),
				Lang.t("Выйти из игры", "Quit game")};
	}

	private int buttonX() {
		return Math.max(20, width / 10);
	}

	private int buttonY(int index) {
		return height / 2 - 55 + index * STEP;
	}

	private boolean over(double x, double y, int index) {
		return x >= buttonX() && x < buttonX() + BUTTON_W && y >= buttonY(index) && y < buttonY(index) + BUTTON_H;
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		// картинка закрывает весь экран без искажения пропорций
		float scale = Math.max(width / 1600f, height / 900f);
		int w = (int) Math.ceil(1600 * scale), h = (int) Math.ceil(900 * scale);
		g.blit(RenderPipelines.GUI_TEXTURED, BACKGROUND, (width - w) / 2, (height - h) / 2, 0, 0, w, h, w, h);
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		int accent = Config.INSTANCE.argb(255);
		int x = buttonX();

		Ui.logo(g, x, buttonY(0) - 50, 40);

		g.pose().pushMatrix();
		g.pose().translate(x + 48, buttonY(0) - 40);
		g.pose().scale(2.4f);
		Ui.text(g, "NightMare", 0, 0, 0xFFFFFFFF);
		Ui.text(g, "Visuals", Ui.width("NightMare "), 0, accent);
		g.pose().popMatrix();

		String[] labels = labels();
		for (int i = 0; i < labels.length; i++) {
			hover[i] += ((over(mouseX, mouseY, i) ? 1 : 0) - hover[i]) * 0.25f;
			int bx = x + Math.round(hover[i] * 5);
			Ui.round(g, bx, buttonY(i), BUTTON_W, BUTTON_H, 8, Ui.mix(0xA614101F, 0xE62A1F45, hover[i]));
			Ui.round(g, bx + 5, buttonY(i) + 6, 2, 10, 1, Ui.mix(0x00000000 | (accent & 0xFFFFFF), accent, hover[i]));
			Ui.text(g, labels[i], bx + 14, buttonY(i) + 7, 0xFFF2F2F7);
		}
		Ui.text(g, "NightMareVisuals 3.29  ·  Minecraft 1.21.11", 8, height - 14, 0xFFB0B0C4);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() != 0) return false;
		for (int i = 0; i < 6; i++) {
			if (!over(event.x(), event.y(), i)) continue;
			switch (i) {
				case 0 -> minecraft.setScreen(new SelectWorldScreen(this));
				case 1 -> minecraft.setScreen(new JoinMultiplayerScreen(this));
				case 2 -> minecraft.setScreen(new OptionsScreen(this, minecraft.options));
				case 3 -> minecraft.setScreen(new ClickGui());
				case 4 -> {
					useVanilla = true;
					minecraft.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
				}
				default -> minecraft.stop();
			}
			return true;
		}
		return false;
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}
}
