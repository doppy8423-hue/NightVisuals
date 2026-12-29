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
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Supplier;

/** Второй вид меню: разделы слева, поиск сверху, функции в две колонки. */
public final class AltGui extends Screen {
	private record Hit(int x, int y, int w, int h, boolean slider, DoubleConsumer run) {}

	/** Номера разделов ClickGui.TABS в нужном порядке; 7 — конфиги. */
	private static final int[] TABS = {0, 2, 6, 3, 5, 1, 4, 7, 8};
	private static final int[] ICON = {8, 2, 9, 3, 4, 0, 1, 7, 2};
	private static final int THEMES = 4, CONFIGS = 7;
	private static final Identifier ICONS = NightVisual.id("textures/icons.png");
	private static final int W = 440, H = 264, SIDE = 104, HEAD = 30, ROW = 17;

	private static int tab, scroll;
	private final ClickGui data = new ClickGui();
	private final List<Hit> hits = new ArrayList<>();
	private Hit drag;
	private ClickGui.Module settings;
	private String query = "";
	// поле, в которое сейчас печатают (не поиск): имя конфига или текст настройки
	private String focus;
	private Supplier<String> typedGet;
	private Consumer<String> typedSet;
	private String configName = "", note = "";
	private int slot;
	private int content, settingsContent, settingsScroll;
	private float zoom = 1, ox, oy;

	private static final String[] NAMES_RU = {"Визуалы", "Косметика", "Мир", "Утилиты", "Темы", "Интерфейс", "Эффекты", "Конфиги", "Друзья"};
	private static final String[] NAMES_EN = {"Visuals", "Cosmetics", "World", "Utility", "Themes", "Interface", "Effects", "Configs", "Friends"};
	/** Настройки открыты из меню косметики: «назад» ведёт туда. */
	private boolean fromCosmetics;

	AltGui() {
		super(Component.literal("NightMareVisuals"));
	}

	/** Сразу настройки косметики с этим именем. */
	AltGui(String module) {
		this();
		for (ClickGui.Module m : data.modules) if (m.category == 1 && m.en.equals(module)) settings = m;
		fromCosmetics = true;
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
		int second = 0xFF000000 | c.rgb2();
		// рамка-градиент, тёмный фон и боковая панель
		Ui.gradient(g, -1, -1, W + 2, H + 2, 11, accent, second);
		Ui.round(g, 0, 0, W, H, 10, 0xFF121018);
		Ui.round(g, 0, 0, SIDE, H, 10, 0xFF191622);

		Ui.logo(g, 10, 8, 20);
		Ui.small(g, "NightMare", 34, 11, 0xFFFFFFFF);
		Ui.small(g, "VISUALS", 34, 20, accent);
		int y = 34;
		for (int index : TABS) {
			boolean active = index == tab && query.isEmpty();
			if (active) {
				Ui.round(g, 6, y, SIDE - 12, 19, 6, 0x35000000 | c.rgb());
				Ui.gradient(g, 6, y + 4, 2, 11, 1, accent, second);
			} else if (inside(mx, my, 6, y, SIDE - 12, 19)) Ui.round(g, 6, y, SIDE - 12, 19, 6, 0x18FFFFFF);
			int color = active ? 0xFFFFFFFF : 0xFFA5A3B8;
			icon(g, ICON[index], 14, y + 5, active ? accent : color);
			Ui.small(g, (c.english ? NAMES_EN : NAMES_RU)[index], 29, y + 6, color);
			hits.add(new Hit(6, y, SIDE - 12, 19, false, p -> open(index)));
			y += 21;
		}
		// карточка игрока
		String user = minecraft.getUser().getName();
		Ui.round(g, 6, H - 30, SIDE - 12, 24, 7, 0xFF221E2E);
		hits.add(new Hit(6, H - 30, SIDE - 12, 24, false, p -> minecraft.setScreen(new Perf.Panel(true))));
		Ui.gradient(g, 11, H - 25, 14, 14, 7, accent, second);
		Ui.small(g, user.substring(0, 1).toUpperCase(Locale.ROOT), 16, H - 21, 0xFFFFFFFF);
		Ui.small(g, fit(user, SIDE - 44), 29, H - 22, 0xFFE8E8F0);

		Ui.round(g, SIDE + 8, 7, W - SIDE - 70, 18, 6, 0xFF1D1A28);
		boolean caret = System.currentTimeMillis() / 500 % 2 == 0;
		String typed = query.isEmpty() ? (c.english ? "Search..." : "Поиск...") : query + (caret ? "_" : "");
		Ui.small(g, typed, SIDE + 15, 12, query.isEmpty() ? 0xFF9C9CB2 : 0xFFFFFFFF);
		// переключатель языка
		Ui.round(g, W - 56, 7, 49, 18, 6, 0xFF1D1A28);
		Ui.gradient(g, c.english ? W - 31 : W - 54, 9, 22, 14, 5, accent, second);
		Ui.small(g, "RU", W - 48, 12, 0xFFFFFFFF);
		Ui.small(g, "EN", W - 25, 12, 0xFFFFFFFF);
		hits.add(new Hit(W - 56, 7, 24, 18, false, p -> c.english = false));
		hits.add(new Hit(W - 31, 7, 24, 18, false, p -> c.english = true));
		g.pose().popMatrix();

		g.enableScissor((int) (ox + SIDE * zoom), (int) (oy + HEAD * zoom), (int) (ox + W * zoom), (int) (oy + (H - 6) * zoom));
		g.pose().pushMatrix();
		g.pose().translate(ox, oy);
		g.pose().scale(zoom);
		// удалённый друг: закрываем его настройки
		if (settings != null && !data.modules.contains(settings)) settings = null;
		if (settings != null) settings(g, accent);
		else if (tab == THEMES && query.isEmpty()) themes(g, mx, my, accent);
		else if (tab == CONFIGS && query.isEmpty()) configs(g, accent);
		else modules(g, mx, my, accent);
		g.pose().popMatrix();
		g.disableScissor();
	}

	/** Карточки функций раздела (или найденных поиском) в две колонки. */
	private void modules(GuiGraphics g, int mx, int my, int accent) {
		Config c = Config.INSTANCE;
		String find = query.toLowerCase(Locale.ROOT);
		List<ClickGui.Module> list = new ArrayList<>();
		int enabled = 0;
		for (ClickGui.Module m : data.modules) {
			if (m.ru.isEmpty()) continue;
			if (find.isEmpty() ? m.category != tab
					: !(m.ru + " " + m.en).toLowerCase(Locale.ROOT).contains(find) || m.category == THEMES) continue;
			list.add(m);
			if (m.on != null && m.on.getAsBoolean()) enabled++;
		}
		int cw = (W - SIDE - 22) / 2, card = 27;
		content = (list.size() + 1) / 2 * (card + 4) + 18;
		scroll = Math.max(0, Math.min(scroll, content - (H - 6 - HEAD)));
		String head = !find.isEmpty() ? (c.english ? "Found" : "Найдено") : (c.english ? NAMES_EN : NAMES_RU)[tab];
		Ui.small(g, head, SIDE + 10, HEAD + 4 - scroll, 0xFFFFFFFF);
		String count = (c.english ? "enabled " : "включено ") + enabled + " / " + list.size();
		Ui.small(g, count, W - 10 - Ui.smallWidth(count), HEAD + 4 - scroll, 0xFF9C9CB2);

		for (int i = 0; i < list.size(); i++) {
			ClickGui.Module m = list.get(i);
			int x = SIDE + 8 + i % 2 * (cw + 6), y = HEAD + 18 + i / 2 * (card + 4) - scroll;
			if (y + card < HEAD || y > H) continue;
			boolean on = m.on != null && m.on.getAsBoolean();
			boolean more = !m.sliders.isEmpty() || !m.toggles.isEmpty() || !m.choices.isEmpty() || !m.modes.isEmpty()
					|| m.hex != null || m.picker || m.swatches;
			boolean hover = inside(mx, my, x, y, cw, card);
			if (on) Ui.round(g, x - 1, y - 1, cw + 2, card + 2, 8, 0x70000000 | c.rgb());
			Ui.round(g, x, y, cw, card, 7, on ? 0xFF221D32 : hover ? 0xFF211E2C : 0xFF191722);
			Ui.round(g, x + 5, y + 6, 15, 15, 5, on ? 0x50000000 | c.rgb() : 0xFF25212F);
			icon(g, ICON[Math.min(m.category, ICON.length - 1)], x + 8, y + 9, on ? 0xFFFFFFFF : 0xFF8D8BA0);
			String about = c.english ? m.aboutEn : m.aboutRu;
			int room = cw - 66;
			Ui.small(g, fit(c.english ? m.en : m.ru, room), x + 25, y + (about.isEmpty() ? 10 : 5), on ? 0xFFFFFFFF : 0xFFC2C0D2);
			if (!about.isEmpty()) Ui.small(g, fit(about, room), x + 25, y + 16, 0xFF6F6D82);
			click(x, y, cw, card, p -> {
				if (m.on == null && more) show(m);
				else m.click.run();
			});
			// шестерёнка добавляется позже: клик по ней важнее клика по карточке
			if (more) {
				icon(g, 5, x + cw - 36, y + 9, hover ? 0xFFFFFFFF : 0xFF77758A);
				click(x + cw - 39, y, 15, card, p -> show(m));
			}
			if (m.on != null) {
				Ui.round(g, x + cw - 22, y + 9, 17, 9, 4, on ? accent : 0xFF3A3650);
				Ui.round(g, x + cw - (on ? 13 : 21), y + 10, 7, 7, 3, 0xFFFFFFFF);
			}
		}
	}

	private static String fit(String text, int max) {
		while (text.length() > 1 && Ui.smallWidth(text) > max) text = text.substring(0, text.length() - 1);
		return text;
	}

	/** Настройки одной функции поверх списка. */
	private void settings(GuiGraphics g, int accent) {
		Config c = Config.INSTANCE;
		ClickGui.Module m = settings;
		int x = SIDE + 10, w = W - SIDE - 20, y = HEAD + 6 - settingsScroll;
		Ui.small(g, "< " + (c.english ? m.en : m.ru), x, y, accent);
		click(x - 4, y - 4, w, 15, p -> back());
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
		for (ClickGui.Hex hex : new ClickGui.Hex[]{m.hex, m.hex2}) {
			if (hex == null) continue;
			if (hex.text()) y = field(g, "text" + m.en, c.english ? "Text" : "Текст", x, y, w, hex.get(), hex.set(), accent);
			else y = color(g, x, y, w, hex.get().get(), hex.set(), accent);
		}
		settingsContent = y + settingsScroll - HEAD;
	}

	/** Поле ввода: клик — и можно печатать. */
	private int field(GuiGraphics g, String id, String hint, int x, int y, int w,
			Supplier<String> get, Consumer<String> set, int accent) {
		boolean active = id.equals(focus);
		String value = get.get();
		Ui.round(g, x, y, w, 16, 6, active ? 0xFF2D2742 : 0xFF25212F);
		String shown = value.isEmpty() && !active ? hint : value + (active && System.currentTimeMillis() / 500 % 2 == 0 ? "_" : "");
		Ui.small(g, shown, x + 6, y + 5, value.isEmpty() && !active ? 0xFF9C9CB2 : 0xFFFFFFFF);
		click(x, y, w, 16, p -> {
			focus = id;
			typedGet = get;
			typedSet = set;
		});
		return y + 21;
	}

	/** Цвет: образец, HEX и три ползунка. */
	private int color(GuiGraphics g, int x, int y, int w, String value, Consumer<String> set, int accent) {
		int rgb = Config.hex(value);
		Ui.round(g, x, y + 1, 12, 12, 4, 0xFF000000 | rgb);
		Ui.small(g, String.format("#%06X", rgb & 0xFFFFFF), x + 18, y + 4, 0xFFD8D8E4);
		y += 17;
		for (int i = 0; i < 3; i++) {
			int shift = 16 - i * 8, part = rgb >> shift & 255;
			Ui.small(g, "RGB".substring(i, i + 1), x, y, 0xFF9A95AE);
			int bx = x + 12, bw = w - 12;
			Ui.round(g, bx, y + 2, bw, 3, 1, 0xFF3A3650);
			Ui.round(g, bx, y + 2, Math.max(3, bw * part / 255), 3, 1, accent);
			if (y - 2 >= HEAD && y + 9 <= H - 4) hits.add(new Hit(bx, y - 2, bw, 11, true, px -> {
				int now = (int) Math.round(255 * Math.max(0, Math.min(1, (px - bx) / bw)));
				set.accept(String.format("#%06X", rgb & ~(255 << shift) & 0xFFFFFF | now << shift));
			}));
			y += 12;
		}
		return y + 6;
	}

	/** Темы: галерея, радуга и своя тема. */
	private void themes(GuiGraphics g, int mx, int my, int accent) {
		Config c = Config.INSTANCE;
		int x = SIDE + 8, w = W - SIDE - 16, cw = (w - 12) / 3, y = HEAD + 4 - scroll;
		Ui.round(g, x, y, w, 16, 6, c.rainbow ? accent : 0xFF25212F);
		Ui.small(g, c.english ? "Rainbow" : "Радуга", x + 6, y + 5, 0xFFFFFFFF);
		click(x, y, w, 16, p -> c.rainbow = !c.rainbow);
		y += 21;
		for (int i = 0; i <= Themes.LIST.size(); i++) {
			Themes.Theme t = i < Themes.LIST.size() ? Themes.LIST.get(i) : null;
			int tx = x + i % 3 * (cw + 6), ty = y + i / 3 * 34;
			String id = t == null ? "custom" : t.id();
			if (!c.rainbow && c.theme.equals(id)) Ui.round(g, tx - 1, ty - 1, cw + 2, 32, 7, 0xFFFFFFFF);
			else if (inside(mx, my, tx, ty, cw, 30)) Ui.round(g, tx - 1, ty - 1, cw + 2, 32, 7, 0x60FFFFFF);
			Ui.gradient(g, tx, ty, cw, 30, 6, 0xFF000000 | (t == null ? Config.hex(c.customA) : t.a()),
					0xFF000000 | (t == null ? Config.hex(c.customB) : t.b()));
			Ui.small(g, t == null ? (c.english ? "Custom" : "Своя тема") : c.english ? t.en() : t.ru(), tx + 6, ty + 11, 0xFFFFFFFF);
			click(tx, ty, cw, 30, p -> {
				c.rainbow = false;
				c.theme = id;
			});
		}
		y += (Themes.LIST.size() + 3) / 3 * 34 + 4;
		if (c.theme.equals("custom")) {
			for (int i = 0; i < 3; i++) {
				int n = i, tx = x + i * (cw + 6);
				Ui.round(g, tx, y, cw, 15, 5, slot == i ? accent : 0xFF25212F);
				Ui.small(g, (c.english ? "Color " : "Цвет ") + (i + 1), tx + 6, y + 4, 0xFFFFFFFF);
				click(tx, y, cw, 15, p -> slot = n);
			}
			y += 20;
			y = color(g, x, y, w, slot == 0 ? c.customA : slot == 1 ? c.customB : c.customC, v -> {
				if (slot == 0) c.customA = v;
				else if (slot == 1) c.customB = v;
				else c.customC = v;
			}, accent);
		}
		content = y + scroll - HEAD;
		scroll = Math.max(0, Math.min(scroll, content - (H - 6 - HEAD)));
	}

	/** Конфиги: сохранить под именем, загрузить, перезаписать, удалить. */
	private void configs(GuiGraphics g, int accent) {
		boolean en = Config.INSTANCE.english;
		int x = SIDE + 8, w = W - SIDE - 16, y = HEAD + 4 - scroll;
		field(g, "config", en ? "Config name" : "Имя конфига", x, y, w - 80, () -> configName, v -> configName = v, accent);
		button(g, x + w - 74, y, 74, en ? "Save" : "Сохранить", accent, () -> {
			String name = Configs.clean(configName);
			if (name.isEmpty()) name = Configs.freeName();
			if (Configs.save(name)) configName = "";
			else note = en ? "Could not save" : "Не удалось сохранить";
		});
		y += 22;
		if (!note.isEmpty()) {
			Ui.small(g, note, x + 2, y, 0xFF9A95AE);
			y += 12;
		}
		for (String name : Configs.list()) {
			Ui.round(g, x, y, w, 24, 6, 0xFF1D1A28);
			Ui.small(g, name, x + 8, y + 9, 0xFFFFFFFF);
			button(g, x + w - 190, y + 4, 62, en ? "Load" : "Загрузить", accent, () -> {
				if (!Configs.load(name)) {
					note = en ? "Broken file" : "Ошибка в файле";
					return;
				}
				// вид меню из конфига не должен перекидывать в другое меню
				Config.INSTANCE.guiStyle = 1;
				Config.INSTANCE.save();
				minecraft.setScreen(new AltGui());
			});
			button(g, x + w - 124, y + 4, 74, en ? "Overwrite" : "Перезаписать", 0xFF3A3650, () -> {
				if (Configs.save(name)) note = (en ? "Saved: " : "Сохранён: ") + name;
			});
			button(g, x + w - 46, y + 4, 42, en ? "Delete" : "Удалить", 0xFF5A2A3A, () -> Configs.delete(name));
			y += 28;
		}
		content = y + scroll - HEAD;
		scroll = Math.max(0, Math.min(scroll, content - (H - 6 - HEAD)));
	}

	private void button(GuiGraphics g, int x, int y, int w, String text, int color, Runnable run) {
		Ui.round(g, x, y, w, 16, 6, color);
		Ui.small(g, text, x + Math.max(3, (w - Ui.smallWidth(text)) / 2), y + 5, 0xFFFFFFFF);
		click(x, y, w, 16, p -> run.run());
	}

	private void back() {
		if (fromCosmetics) minecraft.setScreen(new CosmeticsGui());
		else settings = null;
	}

	private void show(ClickGui.Module m) {
		settings = m;
		settingsScroll = 0;
	}

	private void open(int index) {
		if (index == 1) { // косметика — отдельное меню
			minecraft.setScreen(new CosmeticsGui(0));
			return;
		}
		fromCosmetics = false;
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
		focus = null;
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
		if (focus != null) {
			String value = typedGet.get();
			if (value.length() < 32 && event.isAllowedChatCharacter()) typedSet.accept(value + event.codepointAsString());
		} else if (query.length() < 24 && event.isAllowedChatCharacter()) {
			query += event.codepointAsString();
			settings = null;
			scroll = 0;
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (focus != null) {
			String value = typedGet.get();
			if (event.key() == 259 && !value.isEmpty()) typedSet.accept(value.substring(0, value.length() - 1));
			if (event.key() == 256 || event.key() == 257) focus = null;
			return true;
		}
		if (event.key() == 259 && !query.isEmpty()) { // Backspace
			query = query.substring(0, query.length() - 1);
			return true;
		}
		if (event.key() == 256 && settings != null) { // Esc: сначала закрываются настройки
			back();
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
