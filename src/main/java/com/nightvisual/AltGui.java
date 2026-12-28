package com.nightvisual;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Другие виды меню: 1 — боковая панель и две колонки, 2 — вкладки сверху и одна колонка. */
public final class AltGui extends Screen {
	private record Hit(int x, int y, int w, int h, java.util.function.DoubleConsumer run) {}

	private static int tab, scroll;
	private final ClickGui data = new ClickGui();
	private final List<Hit> hits = new ArrayList<>();
	private Hit drag;
	private int content, view;

	AltGui() {
		super(Component.literal("NightMareVisuals"));
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		Config c = Config.INSTANCE;
		boolean side = c.guiStyle == 1;
		int w = Math.min(side ? 420 : 260, width - 10), h = Math.min(250, height - 10);
		int x = (width - w) / 2, y = (height - h) / 2;
		int accent = 0xFF000000 | c.rgb();
		hits.clear();
		g.fill(x, y, x + w, y + h, 0xF0100E18);
		g.blit(RenderPipelines.GUI_TEXTURED, NightVisual.id("textures/font/badge.png"), x + 8, y + 6, 0, 0, 24, 24, 24, 24);
		int left = x + 8, top = y + 36;
		int tx = x + 8, ty = y + 40;
		for (int i = 0; i < ClickGui.TABS.length; i++) {
			if (i == 4) continue; // темы с палитрой есть только в основном меню
			int index = i;
			String name = ClickGui.TABS[i];
			int bw = side ? 86 : Ui.smallWidth(name) + 6;
			if (tab == i) g.fill(tx, ty - 3, tx + bw, ty + 12, 0xFF2D2742);
			Ui.small(g, name, tx + 3, ty, tab == i ? accent : 0xFFB9B4CC);
			hits.add(new Hit(tx, ty - 3, bw, 15, p -> { tab = index; scroll = 0; }));
			if (side) ty += 18;
			else tx += bw + 1;
		}
		if (side) { left = x + 102; top = y + 30; } else top = y + 56;
		button(g, x + w - 62, y + 8, 54, c.english ? "Style" : "Вид меню", accent, () -> {
			c.guiStyle = (c.guiStyle + 1) % 3;
			minecraft.setScreen(ClickGui.open());
		});
		button(g, x + w - 120, y + 8, 54, c.english ? "Wings" : "Крылья", accent, () -> minecraft.setScreen(new Wardrobe()));

		int columns = side ? 2 : 1;
		int cw = (x + w - 8 - left - (columns - 1) * 6) / columns;
		int[] heights = new int[columns];
		view = y + h - 6 - top;
		g.enableScissor(left, top, x + w - 6, top + view);
		for (ClickGui.Module m : data.modules) {
			if (m.category != tab || m.ru.isEmpty()) continue;
			int col = columns == 2 && heights[1] < heights[0] ? 1 : 0;
			List<ClickGui.Slider> sliders = m.sliders.stream().filter(data::isVisible).toList();
			List<ClickGui.Toggle> toggles = m.toggles.stream().filter(data::isVisible).toList();
			int ch = 18 + sliders.size() * 20 + toggles.size() * 13 + (m.choices.isEmpty() ? 0 : 14);
			int cx = left + col * (cw + 6), cy = top + heights[col] - scroll;
			heights[col] += ch + 6;
			g.fill(cx, cy, cx + cw, cy + ch, 0xFF1A1726);
			Ui.small(g, c.english ? m.en : m.ru, cx + 6, cy + 5, 0xFFFFFFFF);
			if (m.on != null) g.fill(cx + cw - 18, cy + 5, cx + cw - 6, cy + 13, m.on.getAsBoolean() ? accent : 0xFF3A3650);
			add(cx, cy, cw, 18, top, p -> m.click.run());
			int row = cy + 18;
			if (!m.choices.isEmpty()) {
				int now = 0;
				for (int i = 0; i < m.choices.size(); i++) if (m.choices.get(i).get().getAsBoolean()) now = i;
				ClickGui.Toggle t = m.choices.get(now), next = m.choices.get((now + 1) % m.choices.size());
				Ui.small(g, "< " + (c.english ? t.en() : t.ru()) + " >", cx + 6, row, accent);
				add(cx, row - 2, cw, 13, top, p -> next.flip().run());
				row += 14;
			}
			for (ClickGui.Toggle t : toggles) {
				boolean on = t.get() != null && t.get().getAsBoolean();
				Ui.small(g, c.english ? t.en() : t.ru(), cx + 6, row, on ? accent : 0xFF9A95AE);
				add(cx, row - 2, cw, 13, top, p -> t.flip().run());
				row += 13;
			}
			for (ClickGui.Slider s : sliders) {
				float value = s.get().get();
				float k = Math.max(0, Math.min(1, (value - s.min()) / (s.max() - s.min())));
				Ui.small(g, (c.english ? s.en() : s.ru()) + ": " + Math.round(value * 100) / 100f, cx + 6, row, 0xFFB9B4CC);
				int bar = cw - 12;
				g.fill(cx + 6, row + 12, cx + 6 + bar, row + 15, 0xFF3A3650);
				g.fill(cx + 6, row + 12, cx + 6 + (int) (bar * k), row + 15, accent);
				add(cx + 6, row + 8, bar, 11, top, mx -> s.set().accept(
						s.min() + (s.max() - s.min()) * (float) Math.max(0, Math.min(1, (mx - cx - 6) / bar))));
				row += 20;
			}
		}
		g.disableScissor();
		content = Math.max(heights[0], heights[columns - 1]);
	}

	private void add(int x, int y, int w, int h, int top, java.util.function.DoubleConsumer run) {
		if (y >= top && y + h <= top + view + 4) hits.add(new Hit(x, y, w, h, run));
	}

	private void button(GuiGraphics g, int x, int y, int w, String text, int color, Runnable run) {
		g.fill(x, y, x + w, y + 16, 0xFF2D2742);
		Ui.small(g, text, x + 5, y + 3, color);
		hits.add(new Hit(x, y, w, 16, p -> run.run()));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		for (Hit hit : hits) {
			if (event.x() >= hit.x && event.x() < hit.x + hit.w && event.y() >= hit.y && event.y() < hit.y + hit.h) {
				hit.run.accept(event.x());
				drag = hit.h == 11 ? hit : null;
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (drag != null) drag.run.accept(event.x());
		return drag != null;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		drag = null;
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		scroll = Math.max(0, Math.min((int) (scroll - vertical * 20), Math.max(0, content - view)));
		return true;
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
