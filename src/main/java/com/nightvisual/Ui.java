package com.nightvisual;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

/** Свой шрифт и гладкие закруглённые прямоугольники. */
public final class Ui {
	private static final Identifier CIRCLE = NightVisual.id("textures/circle.png");
	private static final Style FONT = Style.EMPTY.withFont(new FontDescription.Resource(NightVisual.id("ui")));

	// три начертания одного шрифта: обычный, заголовки и мелкий (своим размером, а не сжатием)
	private static final Style TITLE = Style.EMPTY.withFont(new FontDescription.Resource(NightVisual.id("ui_title")));
	private static final Style SMALL = Style.EMPTY.withFont(new FontDescription.Resource(NightVisual.id("ui_small")));

	public static int titleWidth(String text) {
		return Minecraft.getInstance().font.width(Component.literal(text).setStyle(TITLE));
	}

	public static void title(GuiGraphics g, String text, int x, int y, int color) {
		g.drawString(Minecraft.getInstance().font, Component.literal(text).setStyle(TITLE), x, y, color, false);
	}

	public static void titleGradient(GuiGraphics g, String text, int x, int y, int left, int right) {
		int at = x;
		for (int i = 0; i < text.length(); i++) {
			String letter = text.substring(i, i + 1);
			title(g, letter, at, y, mix(left, right, i / (float) Math.max(1, text.length() - 1)));
			at += titleWidth(letter);
		}
	}

	public static int smallWidth(String text) {
		return Minecraft.getInstance().font.width(Component.literal(text).setStyle(SMALL));
	}

	/** Мелкий текст; y задаётся как верх строки, поэтому поднимаем его относительно базовой линии игры. */
	public static void small(GuiGraphics g, String text, int x, int y, int color) {
		g.drawString(Minecraft.getInstance().font, Component.literal(text).setStyle(SMALL), x, y - 2, color, false);
	}

	public static Component styled(String text) {
		return Component.literal(text).setStyle(FONT);
	}

	public static int width(String text) {
		return Minecraft.getInstance().font.width(styled(text));
	}

	public static void text(GuiGraphics g, String text, int x, int y, int color) {
		g.drawString(Minecraft.getInstance().font, styled(text), x, y, color, false);
	}

	/** Рисуется в настоящих пикселях экрана, поэтому края ровные при любом масштабе GUI. */
	public static void round(GuiGraphics g, int x, int y, int w, int h, int radius, int color) {
		if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
		float scale = (float) Minecraft.getInstance().getWindow().getGuiScale();
		int px = Math.round(x * scale), py = Math.round(y * scale);
		int pw = Math.round(w * scale), ph = Math.round(h * scale);
		int r = Math.min(Math.round(radius * scale), Math.min(pw, ph) / 2);

		g.pose().pushMatrix();
		g.pose().scale(1f / scale);
		g.fill(px + r, py, px + pw - r, py + ph, color);
		g.fill(px, py + r, px + r, py + ph - r, color);
		g.fill(px + pw - r, py + r, px + pw, py + ph - r, color);
		if (r > 0) {
			corner(g, px, py, r, 0, 0, color);
			corner(g, px + pw - r, py, r, 32, 0, color);
			corner(g, px, py + ph - r, r, 0, 32, color);
			corner(g, px + pw - r, py + ph - r, r, 32, 32, color);
		}
		g.pose().popMatrix();
	}

	/** Закруглённый прямоугольник с переходом цвета слева направо (цвета ARGB). */
	public static void gradient(GuiGraphics g, int x, int y, int w, int h, int radius, int left, int right) {
		if (w <= 0 || h <= 0) return;
		float scale = (float) Minecraft.getInstance().getWindow().getGuiScale();
		int px = Math.round(x * scale), py = Math.round(y * scale);
		int pw = Math.round(w * scale), ph = Math.round(h * scale);
		int r = Math.min(Math.round(radius * scale), Math.min(pw, ph) / 2);

		g.pose().pushMatrix();
		g.pose().scale(1f / scale);
		int from = px + r, to = px + pw - r;
		int step = Math.max(2, Math.round(scale * 2));
		for (int i = from; i < to; i += step) {
			int end = Math.min(to, i + step);
			g.fill(i, py, end, py + ph, mix(left, right, ((i + end) / 2f - from) / Math.max(1, to - from)));
		}
		if (r > 0) {
			g.fill(px, py + r, from, py + ph - r, left);
			g.fill(to, py + r, px + pw, py + ph - r, right);
			corner(g, px, py, r, 0, 0, left);
			corner(g, to, py, r, 32, 0, right);
			corner(g, px, py + ph - r, r, 0, 32, left);
			corner(g, to, py + ph - r, r, 32, 32, right);
		}
		g.pose().popMatrix();
	}

	/** Текст, буквы которого переходят из одного цвета в другой. */
	public static void gradientText(GuiGraphics g, String text, int x, int y, int left, int right) {
		int at = x;
		for (int i = 0; i < text.length(); i++) {
			String letter = text.substring(i, i + 1);
			text(g, letter, at, y, mix(left, right, i / (float) Math.max(1, text.length() - 1)));
			at += width(letter);
		}
	}

	/** Текст, по которому всё время бежит перелив цветов темы с бликом. */
	public static void flowText(GuiGraphics g, String text, int x, int y) {
		int at = x;
		for (int i = 0; i < text.length(); i++) {
			String letter = text.substring(i, i + 1);
			text(g, letter, at, y, 0xFF000000 | Themes.shimmer(i * 0.09f));
			at += width(letter);
		}
	}

	private static void corner(GuiGraphics g, int x, int y, int r, int u, int v, int color) {
		g.blit(RenderPipelines.GUI_TEXTURED, CIRCLE, x, y, u, v, r, r, 32, 32, 64, 64, color);
	}

	private static final Identifier LOGO = NightVisual.id("textures/logo.png");

	public static void logo(GuiGraphics g, int x, int y, int size) {
		g.blit(RenderPipelines.GUI_TEXTURED, LOGO, x, y, 0, 0, size, size, size, size);
	}

	/** Логотип с прозрачностью (цвет ARGB). */
	public static void logo(GuiGraphics g, int x, int y, int size, int color) {
		g.blit(RenderPipelines.GUI_TEXTURED, LOGO, x, y, 0, 0, size, size, size, size, color);
	}

	/** Маленький сглаженный кружок (координаты в пикселях, вызывается внутри своего масштаба). */
	public static void dot(GuiGraphics g, int x, int y, int size, int color) {
		g.blit(RenderPipelines.GUI_TEXTURED, CIRCLE, x, y, 0, 0, size, size, 64, 64, 64, 64, color);
	}

	/** Смешивает два ARGB-цвета, t от 0 до 1. */
	public static int mix(int a, int b, float t) {
		int result = 0;
		for (int shift = 0; shift <= 24; shift += 8) {
			int from = (a >>> shift) & 0xFF, to = (b >>> shift) & 0xFF;
			result |= (int) (from + (to - from) * t) << shift;
		}
		return result;
	}
}
