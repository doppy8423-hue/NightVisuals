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

/** ClickGUI: категории слева, модули карточками в две колонки. ЛКМ включает, ПКМ раскрывает настройки, окно таскается за шапку. */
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
		/** Клик не включает, а только показывает настройки справа. */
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
	private static final int W = 456, H = 264, SIDE = 104, TOP = 34;
	private static final int GRID_X = SIDE + 8, GRID_W = W - GRID_X - 8, GAP = 6, CARD_W = (GRID_W - GAP) / 2;
	private static final int CARD = 32, TOGGLE = 18, SLIDER = 26, BODY = H - TOP - 6;
	private static final int SEARCH_X = W - 140, SEARCH_Y = 8, SEARCH_W = 132, SEARCH_H = 19;

	/** Описания под названиями: ключ — английское имя модуля, дальше ru и en. */
	private static final Map<String, String[]> ABOUT = new HashMap<>();
	static {
		ABOUT.put("Watermark", new String[]{"Логотип клиента на экране", "Client logo on screen"});
		ABOUT.put("Coordinates", new String[]{"Где ты сейчас находишься", "Your current position"});
		ABOUT.put("Keystrokes", new String[]{"Нажатые кнопки на экране", "Pressed keys on screen"});
		ABOUT.put("Armor", new String[]{"Прочность твоей брони", "Armor durability"});
		ABOUT.put("Potion effects", new String[]{"Активные зелья и время", "Active effects and time"});
		ABOUT.put("Target HUD", new String[]{"Информация о цели", "Info about your target"});
		ABOUT.put("Module list", new String[]{"Включённые функции", "Enabled modules"});
		ABOUT.put("Hit particles", new String[]{"Частицы при ударе", "Particles on hit"});
		ABOUT.put("Jump circles", new String[]{"Круг под ногами при прыжке", "Circle when you jump"});
		ABOUT.put("Trail (third person)", new String[]{"След за персонажем", "Trail behind you"});
		ABOUT.put("Fireflies", new String[]{"Светящиеся точки вокруг", "Glowing dots around you"});
		ABOUT.put("Gamma (fullbright)", new String[]{"Видно всё в темноте", "See in the dark"});
		ABOUT.put("Hitboxes", new String[]{"Подсветка хитбоксов", "Shows hitboxes"});
		ABOUT.put("China hat", new String[]{"Шляпа над головой", "Hat above your head"});
		ABOUT.put("Halo", new String[]{"Кольцо над головой", "Ring above your head"});
		ABOUT.put("Crosshair", new String[]{"Настройка прицела", "Custom crosshair"});
		ABOUT.put("Block outline", new String[]{"Подсветка блока", "Highlights the block"});
		ABOUT.put("Hand position", new String[]{"Где рука и предмет", "Hand and item placement"});
		ABOUT.put("Optimization", new String[]{"Больше FPS", "More FPS"});
		ABOUT.put("Removals", new String[]{"Убрать лишнее с экрана", "Hide screen clutter"});
		ABOUT.put("Rainbow", new String[]{"Переливающийся акцент", "Cycling accent color"});
		ABOUT.put("Custom color (HEX)", new String[]{"Акцентный цвет", "Accent color"});
		ABOUT.put("Language: English", new String[]{"Сменить язык меню", "Change menu language"});
		ABOUT.put("Custom main menu", new String[]{"Меню NightVisual", "NightVisual title screen"});
		ABOUT.put("Join intro", new String[]{"Анимация при входе", "Animation on join"});
		ABOUT.put("Edit HUD", new String[]{"Двигать элементы HUD", "Move HUD elements"});
		ABOUT.put("Reset HUD", new String[]{"Вернуть всё на место", "Restore default layout"});
		ABOUT.put("Menu decorations", new String[]{"Снег, фон и свечение", "Snow, logo and glow"});
		ABOUT.put("Appearance", new String[]{"Прозрачность и размеры", "Opacity and sizes"});
	}

	/** Где сейчас стоит карточка модуля. */
	private record Card(Module module, int x, int y, int h) {}

	// запоминаются до перезапуска игры
	private static int category = 0;
	private static int offsetX = 0, offsetY = 0;

	private final List<Module> modules = new ArrayList<>();
	private final Map<String, Float> animations = new HashMap<>();
	private long lastFrame = System.currentTimeMillis();
	private float frame;
	private Module expanded;
	private Slider dragging;
	private int dragX;
	private boolean moving, closing;
	private int scroll;
	private String query = "";
	private EditBox search;
	/** Прогресс анимаций от 0 до 1: открытие окна и смена категории. */
	private float openAnim, listAnim;
	/** Текущая прозрачность всего, что рисуется. */
	private float fade;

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
		Module deco = add(5, "Оформление меню", "Menu decorations", null, () -> {});
		deco.alwaysOpen = true;
		toggle(deco, "Снег", "Snow", () -> c.menuSnow, () -> c.menuSnow = !c.menuSnow);
		toggle(deco, "Большая N на фоне", "Big N background", () -> c.menuLogo, () -> c.menuLogo = !c.menuLogo);
		toggle(deco, "Свечение", "Glow", () -> c.menuGlow, () -> c.menuGlow = !c.menuGlow);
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

	private static boolean hasSettings(Module m) {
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
		search = new EditBox(font, SEARCH_X + 8, SEARCH_Y + 6, SEARCH_W - 14, 12, Component.literal("Search"));
		search.setBordered(false);
		search.setMaxLength(24);
		search.setValue(query);
		search.setResponder(text -> {
			query = text;
			scroll = 0;
		});
		addWidget(search);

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

	// ---------- раскладка ----------

	private boolean shown(Module m) {
		if (query.isBlank()) return m.category == category;
		String q = query.trim().toLowerCase();
		return m.ru.toLowerCase().contains(q) || m.en.toLowerCase().contains(q);
	}

	/** Высота настроек в раскрытом виде. */
	private static int extra(Module m) {
		if (!hasSettings(m)) return 0;
		int h = 4 + m.toggles.size() * TOGGLE + m.sliders.size() * SLIDER;
		if (m.hex != null) h += m.category == THEME ? 22 + 56 : 22;
		return h;
	}

	/** Насколько карточка раскрыта, от 0 до 1. */
	private float opened(Module m) {
		return animations.getOrDefault("exp" + m.en, m.alwaysOpen ? 1f : 0f);
	}

	/** Карточки по очереди идут в левую и правую колонку. */
	private List<Card> layout() {
		List<Card> cards = new ArrayList<>();
		int[] y = {TOP - scroll, TOP - scroll};
		int i = 0;
		for (Module m : modules) {
			if (!shown(m)) continue;
			int col = i++ % 2;
			int h = CARD + Math.round(extra(m) * opened(m));
			cards.add(new Card(m, GRID_X + col * (CARD_W + GAP), y[col], h));
			y[col] += h + GAP;
		}
		return cards;
	}

	private int contentHeight() {
		int bottom = TOP - scroll;
		for (Card c : layout()) bottom = Math.max(bottom, c.y + c.h);
		return bottom - (TOP - scroll);
	}

	private void clampScroll() {
		scroll = Math.max(0, Math.min(scroll, contentHeight() - BODY));
	}

	// ---------- координаты: окно рисуется от (0, 0), сдвиг и масштаб задаёт матрица ----------

	private static float ease(float t) {
		float k = 1 - t;
		return 1 - k * k * k;
	}

	/** На маленьком экране окно целиком уменьшается. */
	private float zoom() {
		float fit = Math.min(1f, Math.min((width - 8f) / W, (height - 8f) / H));
		return fit * (0.92f + 0.08f * ease(openAnim));
	}

	private double localX(double px) {
		return (px - (width / 2 + offsetX)) / zoom() + W / 2.0;
	}

	private double localY(double py) {
		return (py - (height / 2 + offsetY)) / zoom() + H / 2.0;
	}

	// ---------- рисование с учётом прозрачности ----------

	private int faded(int color) {
		int alpha = (int) ((color >>> 24) * fade);
		return (alpha << 24) | (color & 0xFFFFFF);
	}

	/** Фон панелей: учитывает ползунок прозрачности меню. */
	private int bg(int color) {
		int alpha = (int) ((color >>> 24) * Config.INSTANCE.guiAlpha);
		return faded((alpha << 24) | (color & 0xFFFFFF));
	}

	private void rect(GuiGraphics g, int x, int y, int w, int h, int radius, int color) {
		Ui.round(g, x, y, w, h, radius, faded(color));
	}

	private void panel(GuiGraphics g, int x, int y, int w, int h, int radius, int color) {
		Ui.round(g, x, y, w, h, radius, bg(color));
	}

	private void label(GuiGraphics g, String text, int x, int y, int color) {
		int c = faded(color);
		if ((c >>> 24) > 8) Ui.text(g, text, x, y, c);
	}

	/** Переключатель, v — положение кружка от 0 до 1. */
	private void pill(GuiGraphics g, int x, int y, float v, int accent) {
		rect(g, x, y, 22, 12, 6, Ui.mix(0xFF2F2350, accent, v));
		rect(g, x + 2 + Math.round(10 * v), y + 2, 8, 8, 4, 0xFFFFFFFF);
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		g.fill(0, 0, width, height, (int) (0x90 * ease(openAnim)) << 24 | 0x08021A);
		fade = ease(openAnim);
		snow(g, 0, 0, width, height, 70);
	}

	/** Плавно двигает значение с именем id к target (не зависит от FPS). */
	private float animate(String id, float target) {
		float value = animations.getOrDefault(id, target);
		value += (target - value) * (1f - (float) Math.exp(-frame * 14f));
		animations.put(id, value);
		return value;
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		long now = System.currentTimeMillis();
		frame = Math.min(0.05f, (now - lastFrame) / 1000f);
		lastFrame = now;

		openAnim = Math.max(0, Math.min(1, openAnim + (closing ? -frame / 0.14f : frame / 0.22f)));
		listAnim = Math.min(1, listAnim + frame / 0.22f);
		fade = ease(openAnim);
		for (Module m : modules) {
			animate("exp" + m.en, m.alwaysOpen || m == expanded ? 1 : 0);
			if (m.box != null) m.box.visible = false;
		}
		clampScroll();

		int mouseLX = (int) localX(mouseX), mouseLY = (int) localY(mouseY);
		int accent = Config.INSTANCE.argb(255);

		g.pose().pushMatrix();
		g.pose().translate(width / 2 + offsetX, height / 2 + offsetY);
		g.pose().scale(zoom());
		g.pose().translate(-W / 2f, -H / 2f);

		// фиолетовое свечение вокруг окна
		if (Config.INSTANCE.menuGlow) for (int i = 6; i >= 1; i--) rect(g, -i, -i, W + i * 2, H + i * 2, 12 + i, Config.INSTANCE.argb(0x0E));
		panel(g, 0, 0, W, H, 12, 0xF00C0818);
		panel(g, 3, 3, SIDE - 6, H - 6, 9, 0x70241646);
		if (Config.INSTANCE.menuLogo) Ui.nLogo(g, GRID_X + (GRID_W - 200) / 2, TOP + 12, 200, faded(0x38FFFFFF));
		snow(g, 0, 0, W, H, 34);
		rect(g, SIDE, 1, 1, H - 2, 0, 0x22FFFFFF);
		rect(g, SIDE + 8, TOP - 3, GRID_W, 1, 0, 0x18FFFFFF);

		drawSide(g, mouseLX, mouseLY, accent);
		drawHeader(g, mouseLX, mouseLY, delta, accent);
		drawCards(g, mouseLX, mouseLY, delta, accent);

		g.pose().popMatrix();
	}

	/** Падающий снег: положение каждой снежинки считается из времени, хранить ничего не нужно. */
	private void snow(GuiGraphics g, int left, int top, int w, int h, int count) {
		if (!Config.INSTANCE.menuSnow) return;
		float time = (System.currentTimeMillis() % 3_600_000L) / 1000f;
		for (int i = 0; i < count; i++) {
			float speed = 7 + (i * 7 % 11);
			int y = top + 3 + (int) ((i * 53 + time * speed) % (h - 10));
			int x = left + 6 + (int) ((i * 97) % (w - 16) + Math.sin(time * 0.8f + i) * 4);
			int color = i % 3 == 0 ? 0x90E8DCFF : 0x609A70FF;
			if (i % 8 == 0) { // крупная снежинка
				rect(g, x, y + 2, 5, 1, 0, color);
				rect(g, x + 2, y, 1, 5, 0, color);
				rect(g, x + 1, y + 1, 3, 3, 1, color);
			} else {
				int size = 1 + i % 2;
				rect(g, x, y, size, size, 0, color);
			}
		}
	}

	private void drawSide(GuiGraphics g, int mouseX, int mouseY, int accent) {
		Ui.nLogo(g, 4, 3, 30, faded(0xFFFFFFFF));
		label(g, "Night", 36, 14, 0xFFFFFFFF);
		label(g, "Visual", 36 + Ui.width("Night "), 14, accent);

		float marker = animate("tab", category * 25);
		if (query.isBlank()) rect(g, 7, TOP + 8 + Math.round(marker), SIDE - 14, 21, 7, accent);
		for (int i = 0; i < RU.length; i++) {
			int y = TOP + 8 + i * 25;
			boolean active = query.isBlank() && i == category;
			float h = animate("hover" + i, active || inside(mouseX, mouseY, 7, y, SIDE - 14, 21) ? 1 : 0);
			int color = Ui.mix(0xFF8F8D99, 0xFFFFFFFF, h);
			icon(g, i, 15, y + 6, color);
			label(g, Lang.t(RU[i], EN[i]), 30, y + 7, color);
		}

		rect(g, 8, H - 34, SIDE - 16, 1, 0, 0x18FFFFFF);
		Ui.nLogo(g, 7, H - 30, 24, faded(0xFFFFFFFF));
		String name = Minecraft.getInstance().getUser().getName();
		while (name.length() > 1 && Ui.width(name) > SIDE - 40) name = name.substring(0, name.length() - 1);
		label(g, name, 33, H - 27, 0xFFFFFFFF);
		label(g, "v1.8", 33, H - 16, 0xFF6C6A76);
	}

	/** Простые значки категорий 9×9 из прямоугольников. */
	private void icon(GuiGraphics g, int i, int x, int y, int color) {
		switch (i) {
			case 0 -> { // монитор
				rect(g, x, y, 9, 6, 1, color);
				rect(g, x + 3, y + 7, 3, 2, 0, color);
			}
			case 1 -> { // искра
				rect(g, x + 4, y, 1, 9, 0, color);
				rect(g, x, y + 4, 9, 1, 0, color);
				rect(g, x + 3, y + 3, 3, 3, 1, color);
			}
			case 2 -> { // шляпа
				rect(g, x + 2, y + 1, 5, 5, 2, color);
				rect(g, x, y + 6, 9, 2, 1, color);
			}
			case 3 -> { // четыре точки
				for (int k = 0; k < 4; k++) rect(g, x + (k % 2) * 5, y + (k / 2) * 5, 4, 4, 1, color);
			}
			case 4 -> rect(g, x, y, 9, 9, 4, color); // цвет
			default -> { // ползунки
				for (int k = 0; k < 3; k++) {
					rect(g, x, y + 1 + k * 3, 9, 1, 0, color);
					rect(g, x + (k == 1 ? 6 : 2), y + k * 3, 2, 3, 0, color);
				}
			}
		}
	}

	private void drawHeader(GuiGraphics g, int mouseX, int mouseY, float delta, int accent) {
		String title = query.isBlank() ? Lang.t(RU[category], EN[category]) : Lang.t("Поиск", "Search");
		label(g, title, GRID_X + 4, 14, 0xFFFFFFFF);

		if (search.isFocused()) rect(g, SEARCH_X - 1, SEARCH_Y - 1, SEARCH_W + 2, SEARCH_H + 2, 7, accent);
		rect(g, SEARCH_X, SEARCH_Y, SEARCH_W, SEARCH_H, 6, 0xFF1A1230);
		if (query.isEmpty() && !search.isFocused()) {
			label(g, Lang.t("Поиск", "Search"), SEARCH_X + 8, SEARCH_Y + 6, 0xFF6C6A76);
		} else if (fade > 0.9f) {
			search.render(g, mouseX, mouseY, delta);
		}
	}

	private void drawCards(GuiGraphics g, int mouseX, int mouseY, float delta, int accent) {
		float base = fade;
		float in = ease(listAnim);
		int slide = Math.round(10 * (1 - in));
		g.enableScissor(GRID_X, TOP, GRID_X + GRID_W, TOP + BODY);
		fade = base * in;
		List<Card> cards = layout();
		for (Card c : cards) {
			Module m = c.module;
			int x = c.x, y = c.y + slide;
			float on = animate(m.en, m.on != null && m.on.getAsBoolean() ? 1 : 0);
			float hover = animate("row" + m.en,
					inside(mouseX, mouseY, x, y, CARD_W, CARD) && mouseY >= TOP && mouseY < TOP + BODY ? 1 : 0);

			panel(g, x, y, CARD_W, c.h, 8, Ui.mix(0xC0191030, 0xE02B1B52, hover));
			label(g, Lang.t(m.ru, m.en), x + 9, y + 7, Ui.mix(0xFFC9C7D1, 0xFFFFFFFF, on));
			String[] about = ABOUT.get(m.en);
			if (about != null) label(g, Lang.t(about[0], about[1]), x + 9, y + 19, 0xFF8D7FB0);

			if (m.on != null) pill(g, x + CARD_W - 30, y + 5, on, accent);
			else if (!m.alwaysOpen) label(g, "›", x + CARD_W - 14, y + 8, accent);
			if (hasSettings(m) && !m.alwaysOpen) {
				label(g, m == expanded ? "-" : "+", x + CARD_W - 40, y + 7, 0xFF8F8D99);
			}
		}
		// настройки рисуются отдельным проходом, чтобы обрезаться по своей карточке
		for (Card c : cards) {
			if (c.h <= CARD) continue;
			g.enableScissor(c.x, Math.max(TOP, c.y + slide + CARD), c.x + CARD_W, Math.max(TOP, Math.min(TOP + BODY, c.y + slide + c.h)));
			drawSettings(g, c.module, c.x, c.y + slide, mouseX, mouseY, delta, accent);
			g.disableScissor();
		}
		if (cards.isEmpty()) label(g, Lang.t("Ничего не найдено", "Nothing found"), GRID_X + 4, TOP + 8, 0xFF8D7FB0);
		fade = base;
		g.disableScissor();
	}

	private void drawSettings(GuiGraphics g, Module m, int x, int top, int mouseX, int mouseY, float delta, int accent) {
		rect(g, x + 9, top + CARD - 1, CARD_W - 18, 1, 0, 0x18FFFFFF);
		int y = top + CARD + 2;
		for (Toggle t : m.toggles) {
			if (t.get == null) {
				rect(g, x + 7, y + 1, CARD_W - 14, 15, 6, Ui.mix(0xFF191030, accent, 0.45f));
				label(g, Lang.t(t.ru, t.en), x + 13, y + 5, 0xFFFFFFFF);
			} else {
				float v = animate("t" + t.en, t.get.getAsBoolean() ? 1 : 0);
				label(g, Lang.t(t.ru, t.en), x + 9, y + 5, Ui.mix(0xFF9C99A8, 0xFFFFFFFF, v));
				pill(g, x + CARD_W - 30, y + 3, v, accent);
			}
			y += TOGGLE;
		}
		for (Slider s : m.sliders) {
			float value = s.get.get();
			float t = Math.max(0, Math.min(1, (value - s.min) / (s.max - s.min)));
			float pos = dragging == s ? t : animate("s" + m.en + s.en, t);
			if (dragging == s) animations.put("s" + m.en + s.en, t);
			String text = s.max > 5 ? String.valueOf(Math.round(value)) : String.format("%.2f", value);
			int bw = CARD_W - 20, fill = Math.round(bw * pos);
			label(g, Lang.t(s.ru, s.en), x + 9, y + 4, 0xFF9C99A8);
			label(g, text, x + CARD_W - 9 - Ui.width(text), y + 4, accent);
			rect(g, x + 10, y + 17, bw, 3, 1, 0xFF2F2350);
			rect(g, x + 10, y + 17, fill, 3, 1, accent);
			rect(g, x + 6 + fill, y + 14, 8, 8, 4, 0xFFFFFFFF);
			y += SLIDER;
		}
		if (m.hex != null && m.box != null) {
			label(g, Lang.t("Цвет", "Color"), x + 9, y + 7, 0xFF9C99A8);
			rect(g, x + CARD_W - 23, y + 3, 14, 14, 4, 0xFF000000 | Config.hex(m.hex.get.get()));
			m.box.setX(x + 62);
			m.box.setY(y + 3);
			m.box.visible = fade > 0.9f && opened(m) > 0.95f && y >= TOP && y + 18 <= TOP + BODY;
			if (!m.box.isFocused() && !m.box.getValue().equalsIgnoreCase(m.hex.get.get())) {
				m.box.setValue(m.hex.get.get());
			}
			if (m.box.visible) m.box.render(g, mouseX, mouseY, delta);
			y += 22;
			if (m.category == THEME) {
				for (int i = 0; i < COLORS.length; i++) {
					int cx = x + swatchX(i), cy = y + swatchY(i);
					if (COLORS[i] == Config.INSTANCE.color) rect(g, cx - 2, cy - 2, 22, 22, 11, 0xFFFFFFFF);
					rect(g, cx, cy, 18, 18, 9, 0xFF000000 | COLORS[i]);
				}
			}
		}
	}

	/** Палитра в два ряда по четыре цвета. */
	private static int swatchX(int i) {
		return 12 + (i % 4) * 30;
	}

	private static int swatchY(int i) {
		return 6 + (i / 4) * 28;
	}

	// ---------- мышь ----------

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (closing) return true;
		double px = localX(event.x()), py = localY(event.y());
		int button = event.button();

		for (Module m : modules) {
			if (m.box != null && m.box.visible && inside(px, py, m.box.getX(), m.box.getY(), 70, 14)) {
				setFocused(m.box);
				return true;
			}
		}
		setFocused(null);
		if (inside(px, py, SEARCH_X, SEARCH_Y, SEARCH_W, SEARCH_H)) {
			setFocused(search);
			return true;
		}

		for (int i = 0; i < RU.length; i++) {
			if (button == 0 && inside(px, py, 7, TOP + 8 + i * 25, SIDE - 14, 21)) {
				if (category != i || !query.isBlank()) {
					category = i;
					search.setValue("");
					expanded = null;
					scroll = 0;
					listAnim = 0;
				}
				return true;
			}
		}
		if (button == 0 && inside(px, py, 0, 0, W, TOP)) {
			moving = true;
			return true;
		}
		if (!inside(px, py, GRID_X, TOP, GRID_W, BODY)) return true;

		for (Card c : layout()) {
			if (!inside(px, py, c.x, c.y, CARD_W, c.h)) continue;
			if (py < c.y + CARD) {
				clickModule(c.module, button, px - c.x);
			} else if (button == 0 && opened(c.module) > 0.95f) {
				clickSettings(c.module, c.x, c.y, px, py);
			}
			break;
		}
		return true;
	}

	/** dx — где кликнули по ширине карточки. */
	private void clickModule(Module m, int button, double dx) {
		boolean onSwitch = dx >= CARD_W - 32;
		boolean onPlus = dx >= CARD_W - 46 && !onSwitch;
		if (hasSettings(m) && !m.alwaysOpen && (button == 1 || onPlus || (m.block && !onSwitch))) {
			expanded = expanded == m ? null : m;
			return;
		}
		if (button == 0 && !m.alwaysOpen && (!m.block || onSwitch)) m.click.run();
	}

	private void clickSettings(Module m, int x, int top, double px, double py) {
		int y = top + CARD + 2;
		for (Toggle t : m.toggles) {
			if (inside(px, py, x, y, CARD_W, TOGGLE)) {
				t.flip.run();
				return;
			}
			y += TOGGLE;
		}
		for (Slider s : m.sliders) {
			if (inside(px, py, x, y, CARD_W, SLIDER)) {
				dragging = s;
				dragX = x;
				slide(px);
				return;
			}
			y += SLIDER;
		}
		if (m.category == THEME && m.hex != null) {
			y += 22;
			for (int i = 0; i < COLORS.length; i++) {
				if (inside(px, py, x + swatchX(i), y + swatchY(i), 18, 18)) {
					Config.INSTANCE.color = COLORS[i];
					return;
				}
			}
		}
	}

	private void slide(double px) {
		int bx = dragX + 10, bw = CARD_W - 20;
		float t = (float) Math.max(0, Math.min(1, (px - bx) / bw));
		dragging.set.accept(dragging.min + t * (dragging.max - dragging.min));
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging != null) {
			slide(localX(event.x()));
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
		scroll -= (int) (vertical * 18);
		clampScroll();
		return true;
	}

	private static boolean inside(double px, double py, int x, int y, int w, int h) {
		return px >= x && px < x + w && py >= y && py < y + h;
	}

	// ---------- закрытие с анимацией ----------

	@Override
	public void onClose() {
		closing = true;
		dragging = null;
		moving = false;
		setFocused(null);
	}

	@Override
	public void tick() {
		if (closing && openAnim <= 0) super.onClose();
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
