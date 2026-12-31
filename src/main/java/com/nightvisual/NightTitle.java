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
	/** Свой поворот персонажа: сначала лицом к игроку. Поворот из клик гуи не трогаем. */
	private float turn = 0.5f;
	private boolean turning;
	private java.util.function.Supplier<net.minecraft.world.entity.player.PlayerSkin> skin;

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
		return (width - BUTTON_W) / 2;
	}

	private int buttonY(int index) {
		return height / 2 - 55 + index * STEP;
	}

	private boolean over(double x, double y, int index) {
		return x >= buttonX() && x < buttonX() + BUTTON_W && y >= buttonY(index) && y < buttonY(index) + BUTTON_H;
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		background(g, width, height);
	}

	static void background(GuiGraphics g, int width, int height) {
		// картинка закрывает весь экран без искажения пропорций
		float scale = Math.max(width / 1600f, height / 900f);
		int w = (int) Math.ceil(1600 * scale), h = (int) Math.ceil(900 * scale);
		g.blit(RenderPipelines.GUI_TEXTURED, BACKGROUND, (width - w) / 2, height - h, 0, 0, w, h, w, h);
	}

	@Override
	protected void init() {
		skin = null; // после смены аккаунта берём скин заново
	}

	/** Голова текущего игрока в левом верхнем углу: по нажатию открываются аккаунты. */
	private void account(GuiGraphics g, int mouseX, int mouseY) {
		if (skin == null) skin = minecraft.getSkinManager().createLookup(minecraft.getGameProfile(), false);
		var texture = skin.get().body().texturePath();
		String name = Accounts.current();
		if (onAccount(mouseX, mouseY)) Ui.round(g, 4, 4, 34 + Ui.width(name), 28, 6, 0x66000000);
		g.blit(RenderPipelines.GUI_TEXTURED, texture, 8, 8, 8, 8, 20, 20, 8, 8, 64, 64);
		g.blit(RenderPipelines.GUI_TEXTURED, texture, 8, 8, 40, 8, 20, 20, 8, 8, 64, 64); // второй слой
		Ui.text(g, name, 33, 14, 0xFFF2F2F7);
	}

	private boolean onAccount(double x, double y) {
		return x >= 4 && x < 38 + Ui.width(Accounts.current()) && y >= 4 && y < 32;
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		int accent = Config.INSTANCE.argb(255);
		int x = buttonX();

		Ui.logo(g, (width - 40) / 2, buttonY(0) - 50, 40);

		account(g, mouseX, mouseY);
		character(g); // до кнопок: широкие крылья не закроют надписи

		String[] labels = labels();
		for (int i = 0; i < labels.length; i++) {
			hover[i] += ((over(mouseX, mouseY, i) ? 1 : 0) - hover[i]) * 0.25f;
			// кнопка прозрачная: только текст, контур появляется при наведении
			int by = buttonY(i);
			Ui.round(g, x, by, BUTTON_W, BUTTON_H, 6, Ui.mix(0x00000000 | (accent & 0xFFFFFF), 0x33000000 | (accent & 0xFFFFFF), hover[i]));
			outline(g, x, by, BUTTON_W, BUTTON_H, Ui.mix(accent & 0xFFFFFF, 0xE0000000 | (accent & 0xFFFFFF), hover[i]));
			Ui.text(g, labels[i], x + (BUTTON_W - Ui.width(labels[i])) / 2, by + 7, 0xFFF2F2F7);
		}
	}

	/** Контур в один пиксель со срезанными углами. */
	private static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
		g.fill(x + 3, y, x + w - 3, y + 1, color);
		g.fill(x + 3, y + h - 1, x + w - 3, y + h, color);
		g.fill(x, y + 3, x + 1, y + h - 3, color);
		g.fill(x + w - 1, y + 3, x + w, y + h - 3, color);
		// скругление: по две точки в каждом углу
		for (int i = 1; i <= 2; i++) {
			g.fill(x + i, y + 3 - i, x + i + 1, y + 4 - i, color);
			g.fill(x + w - 1 - i, y + 3 - i, x + w - i, y + 4 - i, color);
			g.fill(x + i, y + h - 4 + i, x + i + 1, y + h - 3 + i, color);
			g.fill(x + w - 1 - i, y + h - 4 + i, x + w - i, y + h - 3 + i, color);
		}
	}

	/** Место персонажа — свободная половина справа от кнопок. */
	private int sideLeft() {
		return buttonX() + BUTTON_W + 10;
	}

	private void character(GuiGraphics g) {
		int free = width - sideLeft();
		if (free < 70) return; // очень маленькое окно: персонажу некуда встать
		if (skin == null) skin = minecraft.getSkinManager().createLookup(minecraft.getGameProfile(), false);
		var own = skin.get();
		float size = Math.min(free / 2.4f, height / 5.5f);
		float centre = sideLeft() + Math.min(free / 2f, size * 0.95f);
		// ноги ставятся на снег картинки: фон растягивается так же, как в renderBackground
		float scale = Math.max(width / 1600f, height / 900f);
		float feet = Math.min(height - 10, height - (900 - 874) * scale);
		// тень под ногами, чтобы персонаж стоял, а не висел
		int w = Math.round(size * 0.9f), cx = Math.round(centre), cy = Math.round(feet);
		Ui.round(g, cx - w / 2, cy - 3, w, 8, 4, 0x55080410);
		Ui.round(g, cx - w / 3, cy - 2, w * 2 / 3, 5, 2, 0x77080410);
		Preview.draw(g, own.body().texturePath(), String.valueOf(own.model()).equalsIgnoreCase("slim"),
				turn, centre, feet, size);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (!turning) return false;
		turn += (float) dx * 0.04f;
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		turning = false;
		return true;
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
		if (onAccount(event.x(), event.y())) {
			minecraft.setScreen(new AccountScreen(this));
			return true;
		}
		turning = event.x() >= sideLeft() && width - sideLeft() >= 70;
		return turning;
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}
}
