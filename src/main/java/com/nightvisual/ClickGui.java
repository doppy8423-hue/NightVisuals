package com.nightvisual;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** ClickGUI: ЛКМ включает функцию, ПКМ открывает настройки, окно таскается за шапку. */
public class ClickGui extends Screen {
	private record Slider(String name, float min, float max, Supplier<Float> get, Consumer<Float> set) {}

	private record Module(int category, String key, BooleanSupplier on, Runnable toggle, List<Slider> sliders) {}

	private static final String[] CATEGORIES = {"HUD", "Effects", "Cosmetics", "Theme"};
	private static final int[] COLORS = {0x8A5CFF, 0x5B7CFF, 0x33B5FF, 0x3DDC97, 0xFFC233, 0xFF4D6D, 0xFF7AD9, 0xFFFFFF};
	private static final int W = 380, H = 230, SIDE = 92, TOP = 28, ROW = 24, SLIDER = 18;

	// запоминаются до перезапуска игры
	private static int category = 0;
	private static int offsetX = 0, offsetY = 0;

	private final List<Module> modules = new ArrayList<>();
	private Module expanded;
	private Slider dragging;
	private boolean moving;
	private int scroll;

	public ClickGui() {
		super(Component.literal("Night Visual"));
		Config c = Config.INSTANCE;
		add(0, "watermark", () -> c.watermark, () -> c.watermark = !c.watermark);
		add(0, "info", () -> c.info, () -> c.info = !c.info);
		add(0, "armor", () -> c.armor, () -> c.armor = !c.armor);
		add(0, "effects", () -> c.effects, () -> c.effects = !c.effects);
		add(1, "hitParticles", () -> c.hitParticles, () -> c.hitParticles = !c.hitParticles,
				new Slider("Count", 4, 60, () -> c.hitCount, v -> c.hitCount = Math.round(v)),
				new Slider("Size", 0.4f, 3, () -> c.hitSize, v -> c.hitSize = v));
		add(1, "jumpCircle", () -> c.jumpCircle, () -> c.jumpCircle = !c.jumpCircle,
				new Slider("Radius", 0.6f, 3, () -> c.circleRadius, v -> c.circleRadius = v));
		add(1, "trail", () -> c.trail, () -> c.trail = !c.trail,
				new Slider("Size", 0.4f, 3, () -> c.trailSize, v -> c.trailSize = v));
		add(2, "chinaHat", () -> c.chinaHat, () -> c.chinaHat = !c.chinaHat,
				new Slider("Radius", 0.3f, 1.2f, () -> c.hatRadius, v -> c.hatRadius = v),
				new Slider("Height", 0.05f, 0.8f, () -> c.hatHeight, v -> c.hatHeight = v));
		add(2, "crosshair", () -> c.crosshair, () -> c.crosshair = !c.crosshair,
				new Slider("Gap", 0, 10, () -> c.crossGap, v -> c.crossGap = Math.round(v)),
				new Slider("Length", 1, 12, () -> c.crossLength, v -> c.crossLength = Math.round(v)));
		add(2, "blockOutline", () -> c.blockOutline, () -> c.blockOutline = !c.blockOutline,
				new Slider("Width", 0.003f, 0.04f, () -> c.outlineWidth, v -> c.outlineWidth = v));
		add(2, "handView", () -> c.handView, () -> c.handView = !c.handView,
				new Slider("X", -0.6f, 0.6f, () -> c.handX, v -> c.handX = v),
				new Slider("Y", -0.6f, 0.6f, () -> c.handY, v -> c.handY = v),
				new Slider("Z", -0.8f, 0.4f, () -> c.handZ, v -> c.handZ = v),
				new Slider("Scale", 0.4f, 1.5f, () -> c.handScale, v -> c.handScale = v));
		add(3, "rainbow", () -> c.rainbow, () -> c.rainbow = !c.rainbow);
	}

	private void add(int cat, String key, BooleanSupplier on, Runnable toggle, Slider... sliders) {
		modules.add(new Module(cat, key, on, toggle, List.of(sliders)));
	}

	private int left() {
		return (width - W) / 2 + offsetX;
	}

	private int top() {
		return (height - H) / 2 + offsetY;
	}

	private int rowHeight(Module m) {
		return ROW + (m == expanded ? m.sliders().size() * SLIDER : 0);
	}

	private int contentHeight() {
		int h = 0;
		for (Module m : modules) if (m.category() == category) h += rowHeight(m) + 4;
		if (category == 3) h += 24;
		return h;
	}

	private void clampScroll() {
		scroll = Math.max(0, Math.min(scroll, contentHeight() - (H - TOP - 12)));
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		g.fill(0, 0, width, height, 0x66000000); // затемнение без размытия
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		int x = left(), y = top();
		int accent = Config.INSTANCE.argb(255);

		box(g, x, y, W, H, 0xF20F0F14);
		box(g, x, y, SIDE, H, 0xFF15151C);
		g.fill(x + SIDE, y + TOP - 1, x + W, y + TOP, 0xFF23232E);
		g.drawString(font, "Night", x + 12, y + 10, 0xFFFFFFFF, false);
		g.drawString(font, "Visual", x + 12 + font.width("Night "), y + 10, accent, false);
		g.drawString(font, CATEGORIES[category], x + SIDE + 10, y + 10, 0xFF9A9AAE, false);

		for (int i = 0; i < CATEGORIES.length; i++) {
			int cy = y + TOP + 6 + i * 22;
			boolean selected = i == category;
			if (selected || inside(mouseX, mouseY, x + 6, cy, SIDE - 12, 20)) {
				box(g, x + 6, cy, SIDE - 12, 20, selected ? 0xFF22222E : 0xFF1C1C26);
			}
			if (selected) g.fill(x + 6, cy + 4, x + 8, cy + 16, accent);
			g.drawString(font, CATEGORIES[i], x + 14, cy + 6, selected ? 0xFFFFFFFF : 0xFF8B8B9E, false);
		}

		int mx = x + SIDE + 8, mw = W - SIDE - 16;
		g.enableScissor(mx, y + TOP + 4, mx + mw, y + H - 6);
		int my = y + TOP + 6 - scroll;
		for (Module m : modules) {
			if (m.category() != category) continue;
			boolean on = m.on().getAsBoolean();
			box(g, mx, my, mw, rowHeight(m), 0xFF191921);
			g.drawString(font, Component.translatable("nightvisual." + m.key()), mx + 9, my + 8,
					on ? 0xFFFFFFFF : 0xFF8B8B9E, false);
			// переключатель
			int tx = mx + mw - 32;
			box(g, tx, my + 6, 24, 12, on ? accent : 0xFF33333F);
			box(g, on ? tx + 13 : tx + 1, my + 7, 10, 10, 0xFFFFFFFF);
			if (!m.sliders().isEmpty()) {
				g.drawString(font, m == expanded ? "-" : "+", tx - 14, my + 8, 0xFF8B8B9E, false);
			}
			if (m == expanded) {
				int sy = my + ROW;
				for (Slider s : m.sliders()) {
					float value = s.get().get();
					float t = Math.max(0, Math.min(1, (value - s.min()) / (s.max() - s.min())));
					int bx = mx + 64, bw = mw - 112;
					g.drawString(font, s.name(), mx + 12, sy + 4, 0xFF9A9AAE, false);
					g.fill(bx, sy + 7, bx + bw, sy + 9, 0xFF33333F);
					g.fill(bx, sy + 7, bx + (int) (bw * t), sy + 9, accent);
					box(g, bx + (int) (bw * t) - 2, sy + 4, 5, 8, 0xFFFFFFFF);
					String text = s.max() > 5 ? String.valueOf(Math.round(value)) : String.format("%.2f", value);
					g.drawString(font, text, mx + mw - 40, sy + 4, 0xFFFFFFFF, false);
					sy += SLIDER;
				}
			}
			my += rowHeight(m) + 4;
		}
		if (category == 3) {
			for (int i = 0; i < COLORS.length; i++) {
				int cx = mx + 4 + i * 24;
				if (COLORS[i] == Config.INSTANCE.color) box(g, cx - 2, my + 2, 22, 22, 0xFFFFFFFF);
				box(g, cx, my + 4, 18, 18, 0xFF000000 | COLORS[i]);
			}
		}
		g.disableScissor();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double px = event.x(), py = event.y();
		int button = event.button();
		int x = left(), y = top();

		for (int i = 0; i < CATEGORIES.length; i++) {
			if (button == 0 && inside(px, py, x + 6, y + TOP + 6 + i * 22, SIDE - 12, 20)) {
				category = i;
				expanded = null;
				scroll = 0;
				return true;
			}
		}
		if (button == 0 && inside(px, py, x, y, W, TOP)) {
			moving = true;
			return true;
		}

		int mx = x + SIDE + 8, mw = W - SIDE - 16;
		if (!inside(px, py, mx, y + TOP + 4, mw, H - TOP - 10)) return false;
		int my = y + TOP + 6 - scroll;
		for (Module m : modules) {
			if (m.category() != category) continue;
			if (inside(px, py, mx, my, mw, ROW)) {
				if (button == 0) {
					m.toggle().run();
				} else if (button == 1 && !m.sliders().isEmpty()) {
					expanded = expanded == m ? null : m;
					clampScroll();
				}
				return true;
			}
			if (m == expanded && button == 0) {
				int sy = my + ROW;
				for (Slider s : m.sliders()) {
					if (inside(px, py, mx, sy, mw, SLIDER)) {
						dragging = s;
						slide(px);
						return true;
					}
					sy += SLIDER;
				}
			}
			my += rowHeight(m) + 4;
		}
		if (category == 3 && button == 0) {
			for (int i = 0; i < COLORS.length; i++) {
				if (inside(px, py, mx + 4 + i * 24, my + 4, 18, 18)) {
					Config.INSTANCE.color = COLORS[i];
					return true;
				}
			}
		}
		return false;
	}

	private void slide(double px) {
		int bx = left() + SIDE + 8 + 64, bw = W - SIDE - 16 - 112;
		float t = (float) Math.max(0, Math.min(1, (px - bx) / bw));
		dragging.set().accept(dragging.min() + t * (dragging.max() - dragging.min()));
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging != null) {
			slide(event.x());
			return true;
		}
		if (moving) {
			offsetX += (int) Math.round(dx);
			offsetY += (int) Math.round(dy);
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragging = null;
		moving = false;
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		scroll -= (int) (vertical * 16);
		clampScroll();
		return true;
	}

	/** Прямоугольник со срезанными углами. */
	private static void box(GuiGraphics g, int x, int y, int w, int h, int color) {
		g.fill(x + 2, y, x + w - 2, y + h, color);
		g.fill(x, y + 2, x + 2, y + h - 2, color);
		g.fill(x + w - 2, y + 2, x + w, y + h - 2, color);
	}

	private static boolean inside(double px, double py, int x, int y, int w, int h) {
		return px >= x && px < x + w && py >= y && py < y + h;
	}

	@Override
	public void onClose() {
		Config.INSTANCE.save();
		super.onClose();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
