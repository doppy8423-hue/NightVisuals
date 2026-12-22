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

	private static final String[] CATEGORIES = {"HUD", "Эффекты", "Косметика", "Тема"};
	private static final int[] COLORS = {0x8A5CFF, 0x5B7CFF, 0x33B5FF, 0x3DDC97, 0xFFC233, 0xFF4D6D, 0xFF7AD9, 0xFFFFFF};
	private static final int W = 400, H = 230, SIDE = 104, TOP = 28, ROW = 24, SLIDER = 18;

	// запоминаются до перезапуска игры
	private static int category = 0;
	private static int offsetX = 0, offsetY = 0;

	private final java.util.Map<String, Float> animations = new java.util.HashMap<>();
	private long lastFrame = System.currentTimeMillis();
	private float frame;
	private String movingHud;
	private double grabX, grabY;
	private final List<Module> modules = new ArrayList<>();
	private Module expanded;
	private Slider dragging;
	private boolean moving;
	private int scroll;

	public ClickGui() {
		super(Component.literal("Night Visual"));
		Config c = Config.INSTANCE;
		add(0, "watermark", () -> c.watermark, () -> c.watermark = !c.watermark);
		add(0, "keys", () -> c.keys, () -> c.keys = !c.keys);
		add(0, "info", () -> c.info, () -> c.info = !c.info);
		add(0, "armor", () -> c.armor, () -> c.armor = !c.armor);
		add(0, "effects", () -> c.effects, () -> c.effects = !c.effects);
		add(1, "hitParticles", () -> c.hitParticles, () -> c.hitParticles = !c.hitParticles,
				new Slider("Кол-во", 4, 60, () -> c.hitCount, v -> c.hitCount = Math.round(v)),
				new Slider("Размер", 0.4f, 3, () -> c.hitSize, v -> c.hitSize = v));
		add(1, "jumpCircle", () -> c.jumpCircle, () -> c.jumpCircle = !c.jumpCircle,
				new Slider("Радиус", 0.6f, 3, () -> c.circleRadius, v -> c.circleRadius = v));
		add(1, "trail", () -> c.trail, () -> c.trail = !c.trail,
				new Slider("Высота", 0.2f, 1.5f, () -> c.trailHeight, v -> c.trailHeight = v),
				new Slider("Время", 0.2f, 2, () -> c.trailTime, v -> c.trailTime = v));
		add(2, "chinaHat", () -> c.chinaHat, () -> c.chinaHat = !c.chinaHat,
				new Slider("Радиус", 0.3f, 1.2f, () -> c.hatRadius, v -> c.hatRadius = v),
				new Slider("Высота", 0.05f, 0.8f, () -> c.hatHeight, v -> c.hatHeight = v));
		add(2, "crosshair", () -> c.crosshair, () -> c.crosshair = !c.crosshair,
				new Slider("Зазор", 0, 10, () -> c.crossGap, v -> c.crossGap = Math.round(v)),
				new Slider("Длина", 1, 12, () -> c.crossLength, v -> c.crossLength = Math.round(v)));
		add(2, "blockOutline", () -> c.blockOutline, () -> c.blockOutline = !c.blockOutline,
				new Slider("Толщина", 0.003f, 0.04f, () -> c.outlineWidth, v -> c.outlineWidth = v));
		add(2, "handView", () -> c.handView, () -> c.handView = !c.handView,
				new Slider("X", -0.6f, 0.6f, () -> c.handX, v -> c.handX = v),
				new Slider("Y", -0.6f, 0.6f, () -> c.handY, v -> c.handY = v),
				new Slider("Z", -0.8f, 0.4f, () -> c.handZ, v -> c.handZ = v),
				new Slider("Размер", 0.4f, 1.5f, () -> c.handScale, v -> c.handScale = v));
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

	/** Плавно двигает значение с именем id к target. */
	private float animate(String id, float target) {
		float value = animations.getOrDefault(id, target);
		value += (target - value) * Math.min(1f, frame * 14f);
		animations.put(id, value);
		return value;
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		long now = System.currentTimeMillis();
		frame = (now - lastFrame) / 1000f;
		lastFrame = now;

		int x = left(), y = top();
		int accent = Config.INSTANCE.argb(255);

		Ui.round(g, x - 1, y - 1, W + 2, H + 2, 11, 0x38FFFFFF & (0x38000000 | Config.INSTANCE.rgb()));
		Ui.round(g, x, y, W, H, 10, 0xFA0E0E14);
		Ui.round(g, x + 5, y + 5, SIDE - 5, H - 10, 8, 0xFF15151D);
		Ui.round(g, x + 14, y + 13, 8, 8, 4, accent);
		Ui.text(g, "Night", x + 27, y + 13, 0xFFFFFFFF);
		Ui.text(g, "Visual", x + 27 + Ui.width("Night "), y + 13, accent);
		Ui.text(g, CATEGORIES[category], x + SIDE + 12, y + 10, 0xFFF2F2F7);
		Ui.text(g, "ЛКМ вкл  ·  ПКМ настройки", x + W - 10 - Ui.width("ЛКМ вкл  ·  ПКМ настройки"), y + 10, 0xFF5F5F72);
		Ui.text(g, "v1.1", x + 14, y + H - 18, 0xFF5F5F72);

		float marker = animate("tab", category * 24);
		Ui.round(g, x + 10, y + TOP + 8 + Math.round(marker), SIDE - 15, 21, 6, Ui.mix(0xFF15151D, accent, 0.22f));
		Ui.round(g, x + 10, y + TOP + 13 + Math.round(marker), 2, 11, 1, accent);
		for (int i = 0; i < CATEGORIES.length; i++) {
			int cy = y + TOP + 8 + i * 24;
			boolean hover = inside(mouseX, mouseY, x + 10, cy, SIDE - 15, 21);
			float h = animate("hover" + i, i == category || hover ? 1 : 0);
			Ui.text(g, CATEGORIES[i], x + 18, cy + 6, Ui.mix(0xFF77778A, 0xFFFFFFFF, h));
		}

		int mx = x + SIDE + 8, mw = W - SIDE - 16;
		g.enableScissor(mx, y + TOP + 2, mx + mw, y + H - 6);
		int my = y + TOP + 6 - scroll;
		for (Module m : modules) {
			if (m.category() != category) continue;
			float on = animate(m.key(), m.on().getAsBoolean() ? 1 : 0);
			float hover = animate("row" + m.key(), inside(mouseX, mouseY, mx, my, mw, ROW) ? 1 : 0);
			Ui.round(g, mx, my, mw, rowHeight(m), 6, Ui.mix(0xFF17171F, 0xFF1E1E29, hover));
			String name = net.minecraft.client.resources.language.I18n.get("nightvisual." + m.key());
			Ui.text(g, name, mx + 10, my + 8, Ui.mix(0xFF8B8B9E, 0xFFFFFFFF, on));
			int tx = mx + mw - 34;
			Ui.round(g, tx, my + 6, 24, 12, 6, Ui.mix(0xFF30303D, accent, on));
			Ui.round(g, tx + 2 + Math.round(12 * on), my + 8, 8, 8, 4, 0xFFFFFFFF);
			if (!m.sliders().isEmpty()) {
				Ui.text(g, m == expanded ? "-" : "+", tx - 14, my + 8, 0xFF77778A);
			}
			if (m == expanded) {
				int sy = my + ROW;
				for (Slider s : m.sliders()) {
					float value = s.get().get();
					float t = Math.max(0, Math.min(1, (value - s.min()) / (s.max() - s.min())));
					int bx = mx + 72, bw = mw - 120;
					Ui.text(g, s.name(), mx + 12, sy + 4, 0xFF9A9AAE);
					Ui.round(g, bx, sy + 7, bw, 3, 1, 0xFF30303D);
					Ui.round(g, bx, sy + 7, (int) (bw * t), 3, 1, accent);
					Ui.round(g, bx + (int) (bw * t) - 4, sy + 4, 8, 8, 4, 0xFFFFFFFF);
					String text = s.max() > 5 ? String.valueOf(Math.round(value)) : String.format("%.2f", value);
					Ui.text(g, text, mx + mw - 38, sy + 4, 0xFFF2F2F7);
					sy += SLIDER;
				}
			}
			my += rowHeight(m) + 4;
		}
		if (category == 3) {
			for (int i = 0; i < COLORS.length; i++) {
				int cx = mx + 6 + i * 26;
				if (COLORS[i] == Config.INSTANCE.color) Ui.round(g, cx - 2, my + 4, 22, 22, 11, 0xFFFFFFFF);
				Ui.round(g, cx, my + 6, 18, 18, 9, 0xFF000000 | COLORS[i]);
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
			if (button == 0 && inside(px, py, x + 10, y + TOP + 8 + i * 24, SIDE - 12, 21)) {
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

		if (button == 0 && !inside(px, py, x, y, W, H)) {
			for (var entry : Hud.BOUNDS.entrySet()) {
				int[] b = entry.getValue();
				if (inside(px, py, b[0], b[1], b[2], b[3])) {
					movingHud = entry.getKey();
					grabX = px - b[0];
					grabY = py - b[1];
					return true;
				}
			}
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
				if (inside(px, py, mx + 6 + i * 26, my + 6, 18, 18)) {
					Config.INSTANCE.color = COLORS[i];
					return true;
				}
			}
		}
		return false;
	}

	private void slide(double px) {
		int bx = left() + SIDE + 8 + 72, bw = W - SIDE - 16 - 120;
		float t = (float) Math.max(0, Math.min(1, (px - bx) / bw));
		dragging.set().accept(dragging.min() + t * (dragging.max() - dragging.min()));
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging != null) {
			slide(event.x());
			return true;
		}
		if (movingHud != null) {
			Config.INSTANCE.positions.put(movingHud, new float[]{
					(float) ((event.x() - grabX) / width), (float) ((event.y() - grabY) / height)});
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
		movingHud = null;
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
