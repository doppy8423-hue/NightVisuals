package com.nightvisual;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;

/** Второй вид меню: разделы слева, поиск сверху, функции в две колонки. */
public final class AltGui extends Screen {
	private record Hit(int x, int y, int w, int h, boolean slider, DoubleConsumer run) {}

	/** Номера разделов ClickGui.TABS в нужном порядке; 7 — конфиги. */
	private static final int[] TABS = {0, 2, 6, 3, 5, 1, 4, 7};
	private static final int[] ICON = {8, 2, 9, 3, 4, 0, 1, 7};
	private static final int THEMES = 4, CONFIGS = 7;
	private static final Identifier ICONS = NightVisual.id("textures/icons.png");
	private static final int W = 440, H = 264, SIDE = 104, HEAD = 30, ROW = 17;

	private static int tab, scroll;
	private final ClickGui data = new ClickGui();
	private final List<Hit> hits = new ArrayList<>();
	private Hit drag;
	private ClickGui.Module settings;
	private String query = "";
	private int content, settingsContent, settingsScroll;
	private float zoom = 1, ox, oy;

	AltGui() {
		super(Component.literal("NightMareVisuals"));
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		Config c = Config.INSTANCE;
		zoom = Math.min(1, Math.min((width - 8f) / W, (height - 8f) / H));
		ox = (width - W * zoom) / 2;
		oy = (height - H * zoom) / 2;
		int mx = (int) ((mouseX - ox) / zoom), my = (int) ((mouseY - oy) / zoom);
		int accent = 0xFF000000 | c.rgb();
		hits.clear();

		g.pose().pushMatrix();
		g.pose().translate(ox, oy);
		g.pose().scale(zoom);
		Ui.round(g, 0, 0, W, H, 10, 0xF2131119);
		Ui.round(g, 0, 0, SIDE, H, 10, 0xFF191622);

		Ui.logo(g, 10, 8, 20);
		Ui.small(g, "NightMare", 34, 11, 0xFFFFFFFF);
		Ui.small(g, "VISUALS", 34, 20, accent);
		int y = 40;
		for (int index : TABS) {
			boolean active = index == tab && query.isEmpty();
			if (active) Ui.round(g, 6, y, SIDE - 12, 19, 6, 0x40000000 | c.rgb());
			else if (inside(mx, my, 6, y, SIDE - 12, 19)) Ui.round(g, 6, y, SIDE - 12, 19, 6, 0x18FFFFFF);
			int color = active ? accent : 0xFFB4B4C6;
			icon(g, ICON[index], 13, y + 5, color);
			Ui.small(g, index == CONFIGS ? "Configs" : ClickGui.TABS[index], 28, y + 6, color);
			hits.add(new Hit(6, y, SIDE - 12, 19, false, p -> open(index)));
			y += 22;
		}

		Ui.round(g, SIDE + 8, 7, W - SIDE - 90, 17, 6, 0xFF1D1A28);
		boolean caret = System.currentTimeMillis() / 500 % 2 == 0;
		String typed = query.isEmpty() ? (c.english ? "Search..." : "Поиск...") : query + (caret ? "_" : "");
		Ui.small(g, typed, SIDE + 15, 12, query.isEmpty() ? 0xFF77778A : 0xFFFFFFFF);
		String user = minecraft.getUser().getName();
		Ui.small(g, user, W - 10 - Ui.smallWidth(user), 12, 0xFFD8D8E4);
		g.pose().popMatrix();

		g.enableScissor((int) (ox + SIDE * zoom), (int) (oy + HEAD * zoom), (int) (ox + W * zoom), (int) (oy + (H - 6) * zoom));
		g.pose().pushMatrix();
		g.pose().translate(ox, oy);
		g.pose().scale(zoom);
		if (settings == null) modules(g, mx, my, accent);
		else settings(g, accent);
		g.pose().popMatrix();
		g.disableScissor();
	}

	/** Список функций раздела (или найденных поиском) в две колонки. */
	private void modules(GuiGraphics g, int mx, int my, int accent) {
		Config c = Config.INSTANCE;
		String find = query.toLowerCase(Locale.ROOT);
		List<ClickGui.Module> list = new ArrayList<>();
		for (ClickGui.Module m : data.modules) {
			if (m.ru.isEmpty()) continue;
			if (find.isEmpty() ? m.category == tab
					: (m.ru + " " + m.en).toLowerCase(Locale.ROOT).contains(find) && m.category != THEMES) list.add(m);
		}
		int cw = (W - SIDE - 24) / 2, rows = (list.size() + 1) / 2;
		content = rows * ROW + 16;
		scroll = Math.max(0, Math.min(scroll, content - (H - 6 - HEAD)));
		for (int col = 0; col < 2; col++) {
			int x = SIDE + 8 + col * (cw + 8);
			String head = !find.isEmpty() ? (c.english ? "FOUND" : "НАЙДЕНО") : ClickGui.TABS[tab].toUpperCase(Locale.ROOT);
			if (col == 0) Ui.small(g, head, x + 2, HEAD + 4 - scroll, accent);
		}
		for (int i = 0; i < list.size(); i++) {
			ClickGui.Module m = list.get(i);
			int x = SIDE + 8 + (i < rows ? 0 : cw + 8), y = HEAD + 16 + (i < rows ? i : i - rows) * ROW - scroll;
			boolean on = m.on != null && m.on.getAsBoolean();
			boolean more = !m.sliders.isEmpty() || !m.toggles.isEmpty() || !m.choices.isEmpty() || !m.modes.isEmpty()
					|| m.hex != null || m.picker || m.swatches;
			if (inside(mx, my, x, y, cw, ROW - 1)) Ui.round(g, x, y, cw, ROW - 1, 5, 0x18FFFFFF);
			String name = c.english ? m.en : m.ru;
			while (name.length() > 1 && Ui.smallWidth(name) > cw - 42) name = name.substring(0, name.length() - 1);
			Ui.small(g, name, x + 4, y + 5, on ? 0xFFFFFFFF : 0xFFAAA8BC);
			click(x, y, cw, ROW - 1, p -> {
				if (m.on == null && more) show(m);
				else m.click.run();
			});
			// шестерёнка и переключатель добавляются позже: клик по ним важнее клика по строке
			if (more) {
				icon(g, 5, x + cw - 32, y + 4, 0xFF9A95AE);
				click(x + cw - 35, y, 14, ROW - 1, p -> show(m));
			}
			if (m.on != null) {
				Ui.round(g, x + cw - 18, y + 4, 16, 8, 4, on ? accent : 0xFF3A3650);
				Ui.round(g, x + cw - (on ? 9 : 17), y + 5, 6, 6, 3, 0xFFFFFFFF);
			}
		}
	}

	/** Настройки одной функции поверх списка. */
	private void settings(GuiGraphics g, int accent) {
		Config c = Config.INSTANCE;
		ClickGui.Module m = settings;
		int x = SIDE + 10, w = W - SIDE - 20, y = HEAD + 6 - settingsScroll;
		Ui.small(g, "< " + (c.english ? m.en : m.ru), x, y, accent);
		click(x - 4, y - 4, w, 15, p -> settings = null);
		y += 18;
		for (List<ClickGui.Toggle> group : List.of(m.choices, m.modes)) {
			int cx = x;
			for (ClickGui.Toggle t : group) {
				String name = c.english ? t.en() : t.ru();
				int bw = Ui.smallWidth(name) + 10;
				if (cx + bw > x + w) { cx = x; y += 17; }
				Ui.round(g, cx, y, bw, 14, 5, t.get().getAsBoolean() ? accent : 0xFF25212F);
				Ui.small(g, name, cx + 5, y + 4, 0xFFFFFFFF);
				click(cx, y, bw, 14, p -> t.flip().run());
				cx += bw + 4;
			}
			if (!group.isEmpty()) y += 20;
		}
		for (ClickGui.Toggle t : m.toggles) {
			if (!data.isVisible(t)) continue;
			boolean on = t.get() != null && t.get().getAsBoolean();
			Ui.small(g, c.english ? t.en() : t.ru(), x, y + 3, 0xFFD8D8E4);
			if (t.get() == null) Ui.small(g, ">", x + w - 8, y + 3, 0xFF9A95AE);
			else {
				Ui.round(g, x + w - 18, y + 2, 16, 8, 4, on ? accent : 0xFF3A3650);
				Ui.round(g, x + w - (on ? 9 : 17), y + 3, 6, 6, 3, 0xFFFFFFFF);
			}
			click(x, y, w, 14, p -> t.flip().run());
			y += 15;
		}
		for (ClickGui.Slider s : m.sliders) {
			if (!data.isVisible(s)) continue;
			float value = s.get().get();
			float k = Math.max(0, Math.min(1, (value - s.min()) / (s.max() - s.min())));
			Ui.small(g, c.english ? s.en() : s.ru(), x, y + 2, 0xFFD8D8E4);
			String number = String.valueOf(Math.round(value * 100) / 100f);
			Ui.small(g, number, x + w - Ui.smallWidth(number), y + 2, 0xFF9A95AE);
			Ui.round(g, x, y + 13, w, 3, 1, 0xFF3A3650);
			Ui.round(g, x, y + 13, Math.max(3, (int) (w * k)), 3, 1, accent);
			if (y + 9 >= HEAD && y + 19 <= H - 4) hits.add(new Hit(x, y + 9, w, 11, true, px -> s.set().accept(
					s.min() + (s.max() - s.min()) * (float) Math.max(0, Math.min(1, (px - x) / w)))));
			y += 22;
		}
		if (m.hex != null || m.picker || m.swatches) {
			Ui.round(g, x, y + 2, w, 16, 6, 0xFF25212F);
			Ui.small(g, c.english ? "Colors and text (main menu)" : "Цвета и текст (в основном меню)", x + 6, y + 7, accent);
			click(x, y + 2, w, 16, p -> minecraft.setScreen(ClickGui.openMain(m.category, m)));
			y += 22;
		}
		settingsContent = y + settingsScroll - HEAD;
	}

	private void show(ClickGui.Module m) {
		settings = m;
		settingsScroll = 0;
	}

	private void open(int index) {
		// темы и конфиги — это отдельные страницы основного меню
		if (index == THEMES || index == CONFIGS) {
			minecraft.setScreen(ClickGui.openMain(index, null));
			return;
		}
		tab = index;
		scroll = 0;
		settings = null;
		query = "";
	}

	private void click(int x, int y, int w, int h, DoubleConsumer run) {
		if (y + h > HEAD && y < H - 6) hits.add(new Hit(x, y, w, h, false, run));
	}

	private static void icon(GuiGraphics g, int index, int x, int y, int color) {
		g.blit(RenderPipelines.GUI_TEXTURED, ICONS, x, y, index * 64, 0, 9, 9, 64, 64, 1280, 384, color);
	}

	private static boolean inside(double px, double py, int x, int y, int w, int h) {
		return px >= x && px < x + w && py >= y && py < y + h;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double px = (event.x() - ox) / zoom, py = (event.y() - oy) / zoom;
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit hit = hits.get(i);
			if (!inside(px, py, hit.x, hit.y, hit.w, hit.h)) continue;
			drag = hit.slider ? hit : null;
			hit.run.accept(px);
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (drag != null) drag.run.accept((event.x() - ox) / zoom);
		return drag != null;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		drag = null;
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		int view = H - 6 - HEAD;
		if (settings == null) scroll = Math.max(0, Math.min((int) (scroll - vertical * 20), content - view));
		else settingsScroll = Math.max(0, Math.min((int) (settingsScroll - vertical * 20), settingsContent - view));
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (query.length() < 24 && event.isAllowedChatCharacter()) {
			query += event.codepointAsString();
			settings = null;
			scroll = 0;
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == 259 && !query.isEmpty()) { // Backspace
			query = query.substring(0, query.length() - 1);
			return true;
		}
		if (event.key() == 256 && settings != null) { // Esc: сначала закрываются настройки
			settings = null;
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void removed() {
		Config.INSTANCE.save();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
