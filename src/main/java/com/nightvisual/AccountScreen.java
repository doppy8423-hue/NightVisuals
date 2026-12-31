package com.nightvisual;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Список ников: добавить, выбрать, удалить. */
public class AccountScreen extends Screen {
	private static final int W = 180, H = 20, STEP = 23;
	private final Screen parent;
	private EditBox input;
	private int page;

	public AccountScreen(Screen parent) {
		super(Component.literal("Accounts"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		input = new EditBox(font, left(), 50, W - 26, H, Component.literal("Nick"));
		input.setMaxLength(16);
		addRenderableWidget(input);
		setInitialFocus(input);
	}

	private int left() {
		return (width - W) / 2;
	}

	/** Сколько ников помещается на экране. */
	private int rows() {
		return Math.max(1, (height - 82 - 60) / STEP);
	}

	private int pages() {
		return Math.max(1, (Accounts.names().size() + rows() - 1) / rows());
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		NightTitle.background(g, width, height);
		g.fill(0, 0, width, height, 0x66000000);
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		super.render(g, mouseX, mouseY, delta); // поле ввода
		page = Math.min(page, pages() - 1);
		title(g, Lang.t("Аккаунты", "Accounts"), 18, 0xFFFFFFFF);
		title(g, Lang.t("Сейчас: ", "Current: ") + Accounts.current(), 32, Config.INSTANCE.argb(255));
		button(g, "+", left() + W - 22, 50, 22, mouseX, mouseY);
		var names = Accounts.names();
		for (int i = 0; i < rows(); i++) {
			int index = page * rows() + i;
			if (index >= names.size()) break;
			int y = 78 + i * STEP;
			button(g, names.get(index), left(), y, W - 26, mouseX, mouseY);
			button(g, "×", left() + W - 22, y, 22, mouseX, mouseY);
		}
		if (names.isEmpty()) title(g, Lang.t("Напиши ник и нажми +", "Type a nick and press +"), 84, 0xFFB9B4CC);
		int bottom = height - 30;
		if (pages() > 1) {
			button(g, "<", left() - 26, bottom, 22, mouseX, mouseY);
			button(g, ">", left() + W + 4, bottom, 22, mouseX, mouseY);
		}
		String launcher = Accounts.launcher();
		if (launcher != null) button(g, Lang.t("Вернуть ", "Restore ") + launcher, left(), bottom - STEP, W, mouseX, mouseY);
		button(g, Lang.t("Назад", "Back"), left(), bottom, W, mouseX, mouseY);
	}

	private void title(GuiGraphics g, String text, int y, int color) {
		Ui.text(g, text, (width - Ui.width(text)) / 2, y, color);
	}

	private static boolean inside(double mx, double my, int x, int y, int w) {
		return mx >= x && mx < x + w && my >= y && my < y + H;
	}

	private void button(GuiGraphics g, String text, int x, int y, int w, int mouseX, int mouseY) {
		boolean over = inside(mouseX, mouseY, x, y, w);
		Ui.round(g, x, y, w, H, 6, over ? 0xE62A1F45 : 0xA614101F);
		Ui.text(g, text, x + (w - Ui.width(text)) / 2, y + 6, 0xFFF2F2F7);
	}

	private void add() {
		String name = input.getValue().trim();
		if (!Accounts.valid(name)) return; // 3–16 латинских букв, цифр или _
		Accounts.add(name);
		Accounts.use(name);
		input.setValue("");
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == 257 || event.key() == 335) {
			add();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == 0) {
			double mx = event.x(), my = event.y();
			int bottom = height - 30;
			if (inside(mx, my, left() + W - 22, 50, 22)) {
				add();
				return true;
			}
			var names = Accounts.names();
			for (int i = 0; i < rows(); i++) {
				int index = page * rows() + i;
				if (index >= names.size()) break;
				if (inside(mx, my, left(), 78 + i * STEP, W - 26)) {
					Accounts.use(names.get(index));
					return true;
				}
				if (inside(mx, my, left() + W - 22, 78 + i * STEP, 22)) {
					Accounts.remove(names.get(index));
					return true;
				}
			}
			if (pages() > 1 && inside(mx, my, left() - 26, bottom, 22)) {
				page = (page + pages() - 1) % pages();
				return true;
			}
			if (pages() > 1 && inside(mx, my, left() + W + 4, bottom, 22)) {
				page = (page + 1) % pages();
				return true;
			}
			if (Accounts.launcher() != null && inside(mx, my, left(), bottom - STEP, W)) {
				Accounts.backToLauncher();
				return true;
			}
			if (inside(mx, my, left(), bottom, W)) {
				onClose();
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}
}
