package com.nightvisual;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Косметика для вида «Две колонки»: предметы, крылья, мечи и ножи. */
public final class CosmeticsGui extends Screen {
	private record Hit(int x, int y, int w, int h, Runnable run) {}

	private static final int W = 440, H = 264, TOP = 58, GRID_W = 272, PANEL = 292, CW = 64, CH = 66;
	private static final int ITEMS = 0, WINGS = 1, SWORDS = 2, KNIVES = 3;

	private static int tab, scroll;
	private final ClickGui data = new ClickGui();
	private final List<Hit> hits = new ArrayList<>();
	private int wing = -1, content;
	private String weapon = "";
	private float zoom = 1, ox, oy, yaw = 0.5f;
	private boolean turning;

	/** Та же вкладка, что была открыта. */
	CosmeticsGui() {
		this(tab);
	}

	CosmeticsGui(int start) {
		super(Component.literal("NightMareVisuals"));
		if (tab != start) scroll = 0;
		tab = start;
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		Config c = Config.INSTANCE;
		zoom = Math.min(1, Math.min((width - 8f) / W, (height - 8f) / H));
		ox = (width - W * zoom) / 2;
		oy = (height - H * zoom) / 2;
		int mx = (int) ((mouseX - ox) / zoom), my = (int) ((mouseY - oy) / zoom);
		int accent = 0xFF000000 | c.rgb(), second = 0xFF000000 | c.rgb2();
		hits.clear();

		g.pose().pushMatrix();
		g.pose().translate(ox, oy);
		g.pose().scale(zoom);
		Ui.gradient(g, -1, -1, W + 2, H + 2, 11, accent, second);
		Ui.round(g, 0, 0, W, H, 10, 0xFF121018);

		button(g, 8, 8, 52, c.english ? "< Back" : "< Назад", 0xFF25212F, this::onClose);
		Ui.small(g, c.english ? "Cosmetics" : "Косметика", 70, 13, 0xFFFFFFFF);
		Ui.round(g, W - 57, 7, 49, 18, 6, 0xFF1D1A28);
		Ui.gradient(g, c.english ? W - 32 : W - 55, 9, 22, 14, 5, accent, second);
		Ui.small(g, "RU", W - 49, 12, 0xFFFFFFFF);
		Ui.small(g, "EN", W - 26, 12, 0xFFFFFFFF);
		hits.add(new Hit(W - 57, 7, 24, 18, () -> c.english = false));
		hits.add(new Hit(W - 32, 7, 24, 18, () -> c.english = true));

		String[] names = c.english ? new String[]{"Items", "Wings", "Swords", "Knives"}
				: new String[]{"Предметы", "Крылья", "Мечи", "Ножи"};
		for (int i = 0; i < names.length; i++) {
			int index = i, x = 8 + i * 68;
			Ui.round(g, x, 33, 64, 18, 6, 0xFF1D1A28);
			if (i == tab) Ui.gradient(g, x, 33, 64, 18, 6, accent, second);
			Ui.small(g, names[i], x + (64 - Ui.smallWidth(names[i])) / 2, 39, 0xFFFFFFFF);
			hits.add(new Hit(x, 33, 64, 18, () -> {
				tab = index;
				scroll = 0;
				weapon = "";
			}));
		}
		if (tab != ITEMS) panel(g, accent);
		g.pose().popMatrix();

		int right = tab == ITEMS ? W - 6 : 8 + GRID_W;
		g.enableScissor((int) (ox + 6 * zoom), (int) (oy + TOP * zoom), (int) (ox + right * zoom), (int) (oy + (H - 6) * zoom));
		g.pose().pushMatrix();
		g.pose().translate(ox, oy);
		g.pose().scale(zoom);
		if (tab == ITEMS) items(g, accent);
		else grid(g, mx, my, accent);
		g.pose().popMatrix();
		g.disableScissor();
		scroll = Math.max(0, Math.min(scroll, content - (H - 6 - TOP)));
	}

	private void items(GuiGraphics g, int accent) {
		Config c = Config.INSTANCE;
		int i = 0, cw = (W - 22) / 2;
		for (ClickGui.Module m : data.modules) {
			// гардероб не нужен: крылья здесь же, на соседней вкладке
			if (m.category != 1 || m.ru.isEmpty() || m.en.equals("Wing wardrobe")) continue;
			int x = 8 + i % 2 * (cw + 6), y = TOP + i / 2 * 31 - scroll;
			i++;
			boolean on = m.on != null && m.on.getAsBoolean();
			boolean more = !m.sliders.isEmpty() || !m.toggles.isEmpty() || !m.choices.isEmpty() || m.hex != null || m.picker;
			Ui.round(g, x, y, cw, 27, 7, on ? 0xFF221D32 : 0xFF191722);
			Ui.small(g, fit(c.english ? m.en : m.ru, cw - 56), x + 8, y + 10, on ? 0xFFFFFFFF : 0xFFC2C0D2);
			click(x, y, cw, 27, () -> {
				if (m.on != null) m.click.run();
				else if (more) minecraft.setScreen(new AltGui(m.en));
				else m.click.run();
			});
			if (more) {
				g.blit(RenderPipelines.GUI_TEXTURED, NightVisual.id("textures/icons.png"), x + cw - 38, y + 9,
						5 * 64, 0, 9, 9, 64, 64, 1280, 384, 0xFF9A95AE);
				click(x + cw - 41, y, 15, 27, () -> minecraft.setScreen(new AltGui(m.en)));
			}
			if (m.on != null) {
				Ui.round(g, x + cw - 23, y + 9, 17, 9, 4, on ? accent : 0xFF3A3650);
				Ui.round(g, x + cw - (on ? 14 : 22), y + 10, 7, 7, 3, 0xFFFFFFFF);
			}
		}
		content = (i + 1) / 2 * 31;
	}

	private List<Weapons.Model> weapons() {
		List<Weapons.Model> list = new ArrayList<>();
		for (Weapons.Model m : Weapons.ALL) if (m.knife == (tab == KNIVES)) list.add(m);
		return list;
	}

	private Weapons.Model looking() {
		List<Weapons.Model> list = weapons();
		for (Weapons.Model m : list) if (m.id.equals(weapon)) return m;
		for (Weapons.Model m : list) if (m.id.equals(Config.INSTANCE.weapon)) return m;
		return list.get(0);
	}

	private int wing() {
		if (wing >= 0) return wing;
		return Math.max(0, Math.min(Config.INSTANCE.wingStyle, PackWings.count() - 1));
	}

	private void grid(GuiGraphics g, int mx, int my, int accent) {
		Config c = Config.INSTANCE;
		List<Weapons.Model> list = tab == WINGS ? null : weapons();
		int count = tab == WINGS ? PackWings.count() : list.size();
		content = (count + 3) / 4 * (CH + 4);
		for (int i = 0; i < count; i++) {
			int index = i, x = 9 + i % 4 * (CW + 4), y = TOP + 1 + i / 4 * (CH + 4) - scroll;
			if (y + CH < TOP || y > H) continue;
			Weapons.Model m = tab == WINGS ? null : list.get(i);
			boolean chosen = m == null ? i == wing() : m == looking();
			boolean worn = m == null ? c.wings && c.wingStyle == i : m.id.equals(c.weapon);
			if (chosen) Ui.round(g, x - 1, y - 1, CW + 2, CH + 2, 8, accent);
			Ui.round(g, x, y, CW, CH, 7, chosen ? 0xFF2D2440 : inside(mx, my, x, y, CW, CH) ? 0xFF24202F : 0xFF1B1924);
			String name;
			if (m == null) {
				g.blit(RenderPipelines.GUI_TEXTURED, PackWings.preview(i), x + 8, y + 3, 0, 0, 48, 48, 48, 48);
				name = PackWings.name(i, c.english);
			} else {
				Weapons.gui(g, m, x + CW / 2f, y + 27, 52, 44, 0.45f, 0);
				name = m.name;
			}
			name = fit(name, CW - 6);
			Ui.small(g, name, x + (CW - Ui.smallWidth(name)) / 2, y + 55, 0xFFE0DEEC);
			if (worn) Ui.round(g, x + CW - 9, y + 4, 5, 5, 3, accent);
			click(x, y, CW, CH, () -> {
				if (m == null) wing = index;
				else weapon = m.id;
			});
		}
	}

	/** Правая панель: крупный просмотр и кнопка «Надеть». */
	private void panel(GuiGraphics g, int accent) {
		Config c = Config.INSTANCE;
		int pw = W - PANEL - 8, middle = PANEL + pw / 2;
		Ui.round(g, PANEL, 33, pw, H - 41, 8, 0xFF191622);
		Weapons.Model m = tab == WINGS ? null : looking();
		int i = wing();
		String name = fit(m == null ? PackWings.name(i, c.english) : m.name, pw - 12);
		Ui.small(g, name, middle - Ui.smallWidth(name) / 2, 42, 0xFFFFFFFF);
		if (m == null) {
			g.blit(RenderPipelines.GUI_TEXTURED, PackWings.preview(i), middle - 55, 62, 0, 0, 110, 110, 110, 110);
		} else {
			Weapons.gui(g, m, middle, 118, pw - 24, 112, yaw, 0);
		}
		if (m != null && m.knife) {
			int left = middle - (Weapons.SKINS.length * 14 - 4) / 2;
			for (int s = 0; s < Weapons.SKINS.length; s++) {
				int skin = s, x = left + s * 14;
				if (s == Weapons.skin()) Ui.round(g, x - 1, H - 68, 12, 12, 6, 0xFFFFFFFF);
				Ui.round(g, x, H - 67, 10, 10, 5, 0xFF000000 | Weapons.SKIN_DOTS[s]);
				hits.add(new Hit(x - 1, H - 68, 12, 12, () -> Weapons.skin(skin)));
			}
		}
		boolean worn = m == null ? c.wings && c.wingStyle == i : m.id.equals(c.weapon);
		button(g, PANEL + 10, H - 50, pw - 20, worn ? (c.english ? "Unequip" : "Снять") : (c.english ? "Equip" : "Надеть"),
				worn ? 0xFF2A2A36 : accent, () -> {
					if (m == null) {
						c.wings = !worn;
						c.wingStyle = i;
					} else c.weapon = worn ? "" : m.id;
					c.save();
				});
		if (tab == WINGS || tab == KNIVES) {
			String module = tab == WINGS ? "Wings" : "Knife sounds";
			String text = tab == WINGS ? (c.english ? "Settings" : "Настройки") : (c.english ? "Sounds" : "Звуки");
			button(g, PANEL + 10, H - 30, pw - 20, text, 0xFF25212F, () -> minecraft.setScreen(new AltGui(module)));
		}
	}

	private void button(GuiGraphics g, int x, int y, int w, String text, int color, Runnable run) {
		Ui.round(g, x, y, w, 17, 6, color);
		Ui.small(g, text, x + (w - Ui.smallWidth(text)) / 2, y + 5, 0xFFFFFFFF);
		hits.add(new Hit(x, y, w, 17, run));
	}

	private void click(int x, int y, int w, int h, Runnable run) {
		if (y + h > TOP && y < H - 6) {
			int top = Math.max(y, TOP);
			hits.add(new Hit(x, top, w, Math.min(y + h, H - 6) - top, run));
		}
	}

	private static String fit(String text, int max) {
		while (text.length() > 1 && Ui.smallWidth(text) > max) text = text.substring(0, text.length() - 1);
		return text;
	}

	private static boolean inside(double px, double py, int x, int y, int w, int h) {
		return px >= x && px < x + w && py >= y && py < y + h;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double px = (event.x() - ox) / zoom, py = (event.y() - oy) / zoom;
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit hit = hits.get(i);
			if (inside(px, py, hit.x, hit.y, hit.w, hit.h)) {
				hit.run.run();
				return true;
			}
		}
		// зажатая кнопка на модели оружия — вращение
		turning = tab >= SWORDS && inside(px, py, PANEL, 55, W - PANEL - 8, 130);
		return turning;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (turning) yaw += (float) dx * 0.03f;
		return turning;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		turning = false;
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		scroll = Math.max(0, Math.min((int) (scroll - vertical * 22), content - (H - 6 - TOP)));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == 256) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	/** Назад в «Две колонки», а не в игру. */
	@Override
	public void onClose() {
		minecraft.setScreen(new AltGui());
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
