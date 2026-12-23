package com.nightvisual;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** ClickGUI: ЛКМ включает функцию, ПКМ открывает настройки, окно таскается за шапку. */
public class ClickGui extends Screen {
	private record Slider(String ru, String en, float min, float max, Supplier<Float> get, Consumer<Float> set) {}

	/** Переключатель внутри настроек; get == null — просто кнопка. */
	private record Toggle(String ru, String en, BooleanSupplier get, Runnable flip) {}

	private record Hex(Supplier<String> get, Consumer<String> set) {}

	/** on == null: это кнопка или блок настроек, а не переключатель. */
	private static final class Module {
		final int category;
		final String ru, en;
		final BooleanSupplier on;
		final Runnable click;
		final List<Slider> sliders;
		Hex hex;
		EditBox box;
		final List<Toggle> toggles = new ArrayList<>();
		boolean alwaysOpen;
		/** Блок с настройками и своим общим выключателем. */
		boolean block;

		Module(int category, String ru, String en, BooleanSupplier on, Runnable click, List<Slider> sliders) {
			this.category = category;
			this.ru = ru;
			this.en = en;
			this.on = on;
			this.click = click;
			this.sliders = sliders;
		}
	}

	private static final String[] RU = {"HUD", "Эффекты", "Косметика", "Misc", "Тема", "Настройки"};
	private static final String[] EN = {"HUD", "Effects", "Cosmetics", "Misc", "Theme", "Settings"};
	private static final int THEME = 4;
	private static final int[] COLORS = {0x8A5CFF, 0x5B7CFF, 0x33B5FF, 0x3DDC97, 0xFFC233, 0xFF4D6D, 0xFF7AD9, 0xFFFFFF};
	private static final int W = 400, H = 234, SIDE = 104, TOP = 28, ROW = 24, SLIDER = 18;

	// запоминаются до перезапуска игры
	private static int category = 0;
	private static int offsetX = 0, offsetY = 0;

	private final List<Module> modules = new ArrayList<>();
	private final Map<String, Float> animations = new HashMap<>();
	private long lastFrame = System.currentTimeMillis();
	private float frame;
	private Module expanded;
	private Slider dragging;
	private boolean moving;
	private int scroll;

	public ClickGui() {
		super(Component.literal("Night Visual"));
		Config c = Config.INSTANCE;

		add(0, "Ватермарка", "Watermark", () -> c.watermark, () -> c.watermark = !c.watermark);
		add(0, "Координаты", "Coordinates", () -> c.info, () -> c.info = !c.info);
		add(0, "Клавиши", "Keystrokes", () -> c.keys, () -> c.keys = !c.keys);
		add(0, "Броня", "Armor", () -> c.armor, () -> c.armor = !c.armor);
		add(0, "Эффекты зелий", "Potion effects", () -> c.effects, () -> c.effects = !c.effects);
		add(0, "Target HUD", "Target HUD", () -> c.targetHud, () -> c.targetHud = !c.targetHud);
		add(0, "Список функций", "Module list", () -> c.moduleList, () -> c.moduleList = !c.moduleList);

		add(1, "Частицы удара", "Hit particles", () -> c.hitParticles, () -> c.hitParticles = !c.hitParticles,
				new Slider("Кол-во", "Count", 4, 60, () -> c.hitCount, v -> c.hitCount = Math.round(v)),
				new Slider("Размер", "Size", 0.4f, 3, () -> c.hitSize, v -> c.hitSize = v));
		add(1, "Круги при прыжке", "Jump circles", () -> c.jumpCircle, () -> c.jumpCircle = !c.jumpCircle,
				new Slider("Радиус", "Radius", 0.6f, 3, () -> c.circleRadius, v -> c.circleRadius = v));
		add(1, "Трейл (вид от 3 лица)", "Trail (third person)", () -> c.trail, () -> c.trail = !c.trail,
				new Slider("Высота", "Height", 0.2f, 1.5f, () -> c.trailHeight, v -> c.trailHeight = v),
				new Slider("Время", "Time", 0.2f, 2, () -> c.trailTime, v -> c.trailTime = v));
		add(1, "Светлячки", "Fireflies", () -> c.fireflies, () -> c.fireflies = !c.fireflies);
		add(1, "Gamma (ярко везде)", "Gamma (fullbright)", () -> c.gamma, () -> c.gamma = !c.gamma);

		Module hitbox = add(2, "Хитбоксы", "Hitboxes", () -> c.hitbox, () -> c.hitbox = !c.hitbox,
				new Slider("Дальность", "Range", 8, 64, () -> c.hitboxDistance, v -> c.hitboxDistance = Math.round(v)));
		hitbox.hex = new Hex(() -> c.hitboxColor, v -> c.hitboxColor = v);
		toggle(hitbox, "Заливка", "Fill", () -> c.hitboxFill, () -> c.hitboxFill = !c.hitboxFill);
		toggle(hitbox, "Линия взгляда", "Eye line", () -> c.hitboxEye, () -> c.hitboxEye = !c.hitboxEye);
		add(2, "Китайская шляпа", "China hat", () -> c.chinaHat, () -> c.chinaHat = !c.chinaHat,
				new Slider("Радиус", "Radius", 0.3f, 1.2f, () -> c.hatRadius, v -> c.hatRadius = v),
				new Slider("Высота", "Height", 0.05f, 0.8f, () -> c.hatHeight, v -> c.hatHeight = v));
		add(2, "Нимб", "Halo", () -> c.halo, () -> c.halo = !c.halo);
		add(2, "Свой прицел", "Crosshair", () -> c.crosshair, () -> c.crosshair = !c.crosshair,
				new Slider("Зазор", "Gap", 0, 10, () -> c.crossGap, v -> c.crossGap = Math.round(v)),
				new Slider("Длина", "Length", 1, 12, () -> c.crossLength, v -> c.crossLength = Math.round(v)));
		add(2, "Обводка блока", "Block outline", () -> c.blockOutline, () -> c.blockOutline = !c.blockOutline,
				new Slider("Толщина", "Width", 0.003f, 0.04f, () -> c.outlineWidth, v -> c.outlineWidth = v));
		add(2, "Положение рук", "Hand position", () -> c.handView, () -> c.handView = !c.handView,
				new Slider("X", "X", -0.6f, 0.6f, () -> c.handX, v -> c.handX = v),
				new Slider("Y", "Y", -0.6f, 0.6f, () -> c.handY, v -> c.handY = v),
				new Slider("Z", "Z", -0.8f, 0.4f, () -> c.handZ, v -> c.handZ = v),
				new Slider("Размер", "Scale", 0.4f, 1.5f, () -> c.handScale, v -> c.handScale = v));

		Module opt = add(3, "Оптимизация", "Optimization", () -> c.optimization, () -> c.optimization = !c.optimization,
				new Slider("Дальность мобов", "Mob range", 16, 96, () -> c.mobDistance, v -> c.mobDistance = Math.round(v)));
		toggle(opt, "Режим «Слабый ПК»", "Low-end PC preset", null, ClickGui::lowPreset);
		toggle(opt, "Убрать частицы", "No particles", () -> c.noParticles, () -> c.noParticles = !c.noParticles);
		toggle(opt, "Без частиц ломания", "No break particles", () -> c.noBreakParticles, () -> c.noBreakParticles = !c.noBreakParticles);
		toggle(opt, "Без дождя и снега", "No rain and snow", () -> c.noWeather, () -> c.noWeather = !c.noWeather);
		toggle(opt, "Без облаков", "No clouds", () -> c.noClouds, () -> c.noClouds = !c.noClouds);
		toggle(opt, "Скрыть стойки и рамки", "Hide stands and frames", () -> c.noStands, () -> c.noStands = !c.noStands);
		toggle(opt, "Скрыть дальних мобов", "Hide far mobs", () -> c.noFarMobs, () -> c.noFarMobs = !c.noFarMobs);

		Module rem = add(3, "Убрать с экрана", "Removals", () -> c.removals, () -> c.removals = !c.removals);
		opt.block = rem.block = true;
		toggle(rem, "Огонь", "Fire", () -> c.noFire, () -> c.noFire = !c.noFire);
		toggle(rem, "Вода", "Water", () -> c.noWater, () -> c.noWater = !c.noWater);
		toggle(rem, "Тыква и виньетка", "Pumpkin and vignette", () -> c.noOverlays, () -> c.noOverlays = !c.noOverlays);
		toggle(rem, "Таблица справа", "Scoreboard", () -> c.noScoreboard, () -> c.noScoreboard = !c.noScoreboard);
		toggle(rem, "Боссбар", "Boss bar", () -> c.noBossbar, () -> c.noBossbar = !c.noBossbar);
		toggle(rem, "Значки эффектов", "Effect icons", () -> c.noEffectIcons, () -> c.noEffectIcons = !c.noEffectIcons);
		toggle(rem, "Тряска при уроне", "Hurt shake", () -> c.noHurtCam, () -> c.noHurtCam = !c.noHurtCam);

		add(THEME, "Радужный цвет", "Rainbow", () -> c.rainbow, () -> c.rainbow = !c.rainbow);
		Module color = add(THEME, "Свой цвет (HEX)", "Custom color (HEX)", null, () -> {});
		color.alwaysOpen = true;
		color.hex = new Hex(() -> String.format("#%06X", c.color & 0xFFFFFF), v -> c.color = Config.hex(v));

		add(5, "Язык: Русский", "Language: English", null, () -> c.english = !c.english);
		add(5, "Своё главное меню", "Custom main menu", () -> c.customMenu, () -> {
			c.customMenu = !c.customMenu;
			NightTitle.useVanilla = false;
		});
		add(5, "Интро при входе", "Join intro", () -> c.intro, () -> c.intro = !c.intro);
		add(5, "Редактировать HUD", "Edit HUD", null, () -> Minecraft.getInstance().setScreen(new HudEditor()));
		add(5, "Сбросить HUD", "Reset HUD", null, () -> {
			c.positions.clear();
			c.sizes.clear();
			c.hudScale = 1;
		});
		Module look = add(5, "Внешний вид", "Appearance", null, () -> {},
				new Slider("Меню", "Menu", 0.25f, 1, () -> c.guiAlpha, v -> c.guiAlpha = v),
				new Slider("Размер HUD", "HUD size", 0.5f, 1.5f, () -> c.hudScale, v -> c.hudScale = v),
				new Slider("HUD фон", "HUD bg", 0.1f, 1, () -> c.hudAlpha, v -> c.hudAlpha = v),
				new Slider("Углы HUD", "Corners", 0, 12, () -> c.hudRound, v -> c.hudRound = Math.round(v)));
		look.alwaysOpen = true;
	}

	private Module add(int cat, String ru, String en, BooleanSupplier on, Runnable click, Slider... sliders) {
		Module m = new Module(cat, ru, en, on, click, List.of(sliders));
		modules.add(m);
		return m;
	}

	private void toggle(Module m, String ru, String en, BooleanSupplier get, Runnable flip) {
		m.toggles.add(new Toggle(ru, en, get, flip));
	}

	/** Есть ли что раскрывать. */
	private static boolean expandable(Module m) {
		return !m.sliders.isEmpty() || !m.toggles.isEmpty() || m.hex != null;
	}

	/** Отключает всё тяжёлое и ставит прорисовку на 6 чанков. */
	private static void lowPreset() {
		Config c = Config.INSTANCE;
		c.optimization = true;
		c.noParticles = c.noBreakParticles = c.noWeather = c.noClouds = c.noStands = true;
		c.trail = c.fireflies = c.hitParticles = false;
		Minecraft mc = Minecraft.getInstance();
		mc.options.entityShadows().set(false);
		mc.options.renderDistance().set(6);
		mc.options.save();
	}

	@Override
	protected void init() {
		for (Module m : modules) {
			if (m.hex == null) continue;
			EditBox box = new EditBox(font, 0, 0, 70, 14, Component.literal("HEX"));
			box.setMaxLength(7);
			box.setValue(m.hex.get().get());
			box.setResponder(text -> {
				if (text.matches("#?[0-9a-fA-F]{6}")) m.hex.set().accept(text.startsWith("#") ? text : "#" + text);
			});
			box.visible = false;
			m.box = box;
			addWidget(box);
		}
	}

	private int left() {
		return (width - W) / 2 + offsetX;
	}

	private int top() {
		return (height - H) / 2 + offsetY;
	}

	private boolean open(Module m) {
		return m.alwaysOpen || m == expanded;
	}

	private int rowHeight(Module m) {
		if (!open(m)) return ROW;
		return ROW + (m.toggles.size() + m.sliders.size()) * SLIDER + (m.hex != null ? SLIDER + 2 : 0);
	}

	private int contentHeight() {
		int h = category == THEME ? 30 : 0;
		for (Module m : modules) if (m.category == category) h += rowHeight(m) + 4;
		return h;
	}

	private void clampScroll() {
		scroll = Math.max(0, Math.min(scroll, contentHeight() - (H - TOP - 12)));
	}

	/** Цвет фона с учётом прозрачности меню (текст остаётся непрозрачным). */
	private static int bg(int color) {
		int alpha = (int) ((color >>> 24) * Config.INSTANCE.guiAlpha);
		return (alpha << 24) | (color & 0xFFFFFF);
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		g.fill(0, 0, width, height, bg(0x66000000));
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

		Ui.round(g, x - 1, y - 1, W + 2, H + 2, 13, Config.INSTANCE.argb(0x30));
		Ui.round(g, x, y, W, H, 12, bg(0xFF0E0E14));
		Ui.round(g, x + 5, y + 5, SIDE - 5, H - 10, 10, bg(0xFF181821));
		Ui.logo(g, x + 9, y + 8, 17);
		Ui.text(g, "Night", x + 30, y + 13, 0xFFFFFFFF);
		Ui.text(g, "Visual", x + 30 + Ui.width("Night "), y + 13, accent);
		Ui.text(g, Lang.t(RU[category], EN[category]), x + SIDE + 12, y + 10, 0xFFF2F2F7);
		String hint = Lang.t("ЛКМ вкл  ·  ПКМ настройки", "LMB toggle  ·  RMB settings");
		Ui.text(g, hint, x + W - 10 - Ui.width(hint), y + 10, 0xFF77778A);
		Ui.text(g, "v1.6", x + 14, y + H - 17, 0xFF5F5F72);

		float marker = animate("tab", category * 22);
		Ui.round(g, x + 10, y + TOP + 7 + Math.round(marker), SIDE - 15, 20, 7, Ui.mix(bg(0xFF181821), accent, 0.25f));
		Ui.round(g, x + 10, y + TOP + 12 + Math.round(marker), 2, 10, 1, accent);
		for (int i = 0; i < RU.length; i++) {
			int cy = y + TOP + 7 + i * 22;
			float h = animate("hover" + i, i == category || inside(mouseX, mouseY, x + 10, cy, SIDE - 15, 20) ? 1 : 0);
			Ui.text(g, Lang.t(RU[i], EN[i]), x + 18, cy + 6, Ui.mix(0xFF8B8B9E, 0xFFFFFFFF, h));
		}

		for (Module m : modules) if (m.box != null) m.box.visible = false;

		int mx = x + SIDE + 8, mw = W - SIDE - 16;
		g.enableScissor(mx, y + TOP + 2, mx + mw, y + H - 6);
		int my = y + TOP + 6 - scroll;
		for (Module m : modules) {
			if (m.category != category) continue;
			float on = animate(m.en, m.on == null || m.on.getAsBoolean() ? 1 : 0);
			float hover = animate("row" + m.en, inside(mouseX, mouseY, mx, my, mw, ROW) ? 1 : 0);
			Ui.round(g, mx, my, mw, rowHeight(m), 8, bg(Ui.mix(0xFF191922, 0xFF22222F, hover)));
			Ui.text(g, Lang.t(m.ru, m.en), mx + 10, my + 8, Ui.mix(0xFF8B8B9E, 0xFFFFFFFF, on));
			int tx = mx + mw - 34;
			if (m.on != null) {
				Ui.round(g, tx, my + 6, 24, 12, 6, Ui.mix(0xFF30303D, accent, on));
				Ui.round(g, tx + 2 + Math.round(12 * on), my + 8, 8, 8, 4, 0xFFFFFFFF);
				if (expandable(m)) {
					Ui.text(g, m == expanded ? "-" : "+", tx - 14, my + 8, 0xFF8B8B9E);
				}
			} else if (!m.alwaysOpen) {
				Ui.text(g, expandable(m) ? (m == expanded ? "-" : "+") : "›", tx + 16, my + 8, accent);
			}
			if (open(m)) {
				int sy = my + ROW;
				for (Toggle t : m.toggles) {
					if (t.get == null) {
						Ui.round(g, mx + 8, sy, mw - 16, 15, 6, Ui.mix(0xFF191922, accent, 0.45f));
						Ui.text(g, Lang.t(t.ru, t.en), mx + 16, sy + 4, 0xFFFFFFFF);
					} else {
						float v = animate("t" + t.en, t.get.getAsBoolean() ? 1 : 0);
						Ui.text(g, Lang.t(t.ru, t.en), mx + 12, sy + 4, Ui.mix(0xFF9A9AAE, 0xFFFFFFFF, v));
						Ui.round(g, mx + mw - 32, sy + 3, 20, 10, 5, Ui.mix(0xFF30303D, accent, v));
						Ui.round(g, mx + mw - 30 + Math.round(10 * v), sy + 5, 6, 6, 3, 0xFFFFFFFF);
					}
					sy += SLIDER;
				}
				for (Slider s : m.sliders) {
					float value = s.get.get();
					float t = Math.max(0, Math.min(1, (value - s.min) / (s.max - s.min)));
					int bx = mx + 104, bw = mw - 152;
					Ui.text(g, Lang.t(s.ru, s.en), mx + 12, sy + 4, 0xFF9A9AAE);
					Ui.round(g, bx, sy + 7, bw, 3, 1, 0xFF30303D);
					Ui.round(g, bx, sy + 7, (int) (bw * t), 3, 1, accent);
					Ui.round(g, bx + (int) (bw * t) - 4, sy + 4, 8, 8, 4, 0xFFFFFFFF);
					String text = s.max > 5 ? String.valueOf(Math.round(value)) : String.format("%.2f", value);
					Ui.text(g, text, mx + mw - 38, sy + 4, 0xFFF2F2F7);
					sy += SLIDER;
				}
				if (m.hex != null && m.box != null) {
					Ui.text(g, Lang.t("Цвет", "Color"), mx + 12, sy + 5, 0xFF9A9AAE);
					Ui.round(g, mx + 150, sy + 2, 14, 14, 4, 0xFF000000 | Config.hex(m.hex.get.get()));
					m.box.setX(mx + 72);
					m.box.setY(sy + 2);
					m.box.visible = sy >= y + TOP && sy + 16 <= y + H - 4;
					if (!m.box.isFocused() && !m.box.getValue().equalsIgnoreCase(m.hex.get.get())) {
						m.box.setValue(m.hex.get.get());
					}
					m.box.render(g, mouseX, mouseY, delta);
				}
			}
			my += rowHeight(m) + 4;
		}
		if (category == THEME) {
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

		for (Module m : modules) {
			if (m.box != null && m.box.visible && m.box.mouseClicked(event, doubleClick)) {
				setFocused(m.box);
				return true;
			}
		}
		setFocused(null);

		for (int i = 0; i < RU.length; i++) {
			if (button == 0 && inside(px, py, x + 10, y + TOP + 7 + i * 22, SIDE - 15, 20)) {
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
			if (m.category != category) continue;
			if (inside(px, py, mx, my, mw, ROW)) {
				// у блоков Misc включает только сам переключатель, остальная строка раскрывает
				boolean onSwitch = px >= mx + mw - 38;
				if (button == 0 && (m.block ? onSwitch : m.on != null || !expandable(m))) {
					m.click.run();
				}
				boolean header = m.block ? !onSwitch : m.on == null && !m.alwaysOpen;
				if ((button == 1 || header) && expandable(m)) {
					expanded = expanded == m ? null : m;
					clampScroll();
				}
				return true;
			}
			if (open(m) && button == 0) {
				int sy = my + ROW;
				for (Toggle t : m.toggles) {
					if (inside(px, py, mx, sy, mw, SLIDER)) {
						t.flip.run();
						return true;
					}
					sy += SLIDER;
				}
				for (Slider s : m.sliders) {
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
		if (category == THEME && button == 0) {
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
		int bx = left() + SIDE + 8 + 104, bw = W - SIDE - 16 - 152;
		float t = (float) Math.max(0, Math.min(1, (px - bx) / bw));
		dragging.set.accept(dragging.min + t * (dragging.max - dragging.min));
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

	private static boolean inside(double px, double py, int x, int y, int w, int h) {
		return px >= x && px < x + w && py >= y && py < y + h;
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
