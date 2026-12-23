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

	private static void corner(GuiGraphics g, int x, int y, int r, int u, int v, int color) {
		g.blit(RenderPipelines.GUI_TEXTURED, CIRCLE, x, y, u, v, r, r, 32, 32, 64, 64, color);
	}

	private static final Identifier N_LOGO = NightVisual.id("textures/nlogo.png");

	/** Ледяная N для ClickGUI (цвет ARGB задаёт прозрачность). */
	public static void nLogo(GuiGraphics g, int x, int y, int size, int color) {
		g.blit(RenderPipelines.GUI_TEXTURED, N_LOGO, x, y, 0, 0, size, size, size, size, color);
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
