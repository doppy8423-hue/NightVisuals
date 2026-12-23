package com.nightvisual;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** ClickGUI: категории слева, список функций по центру, настройки выбранной справа. */
public class ClickGui extends Screen {
	private record Slider(String ru, String en, float min, float max, Supplier<Float> get, Consumer<Float> set) {}

	/** Переключатель внутри настроек; get == null — просто кнопка. */
	private record Toggle(String ru, String en, BooleanSupplier get, Runnable flip) {}

	/** Поле ввода: цвет HEX или, если text, обычная строка. */
	private record Hex(Supplier<String> get, Consumer<String> set, boolean text) {
		Hex(Supplier<String> get, Consumer<String> set) {
			this(get, set, false);
		}
	}

	/** Одна функция. on == null: это кнопка или блок настроек, а не переключатель. */
	private static final class Module {
		final int category;
		final String ru, en;
		final BooleanSupplier on;
		final Runnable click;
		final List<Slider> sliders;
		final List<Toggle> toggles = new ArrayList<>();
		String aboutRu = "", aboutEn = "";
		Hex hex;
		EditBox box;
		boolean swatches;
		/** Палитра для выбора цвета мышкой. */
		boolean picker;
		/** Раскрывающийся список «выбери одно». */
		final List<Toggle> choices = new ArrayList<>();
		String choiceRu, choiceEn;

		Module(int category, String ru, String en, BooleanSupplier on, Runnable click, List<Slider> sliders) {
			this.category = category;
			this.ru = ru;
			this.en = en;
			this.on = on;
			this.click = click;
			this.sliders = sliders;
		}
	}

	private static final String[] RU = {"HUD", "Эффекты", "Косметика", "Misc", "Тема", "Настройки", "Конфиги"};
	private static final String[] EN = {"HUD", "Effects", "Cosmetics", "Misc", "Theme", "Settings", "Configs"};
	private static final int THEME = 4;
	private static final int CONFIGS = 6;
	private static final int[] COLORS = {0x8A5CFF, 0x5B7CFF, 0x33B5FF, 0x3DDC97, 0xFFC233, 0xFF4D6D, 0xFF7AD9, 0xFFFFFF};
	private static final Identifier ICONS = NightVisual.id("textures/icons.png");
	private static final int W = 460, H = 268, SIDE = 112, HEAD = 32;
	private static final int ROW = 31, TOGGLE = 17, SLIDER = 23;
	private static final int LIST_X = SIDE + 7, LIST_W = 160, LIST_Y = HEAD + 5, LIST_H = H - HEAD - 11;
	private static final int SET_X = LIST_X + LIST_W + 8, SET_W = W - SET_X - 7;
	/** Высота шапки правой панели (название и описание). */
	private static final int SET_HEAD = 34;

	// запоминаются до перезапуска игры
	private static int category = 0;
	private static int scroll, setScroll;
	/** Какая функция была открыта в каждой вкладке и какие списки раскрыты. */
	private static final Map<Integer, String> REMEMBERED = new HashMap<>();
	private static final Set<String> OPENED = new HashSet<>();
	private static int offsetX = 0, offsetY = 0;

	private final List<Module> modules = new ArrayList<>();
	private final Map<String, Float> animations = new HashMap<>();
	private long lastFrame = System.currentTimeMillis();
	private float frame;
	private float scale = 1;
	private Module selected;
	// прогресс анимаций от 0 до 1
	private float opening, listSlide = 1, setSlide = 1;
	private Slider dragging;
	private int dragX, dragW;
	/** Настройки, которые видны только в своём режиме. */
	private final Map<Object, BooleanSupplier> visibleWhen = new IdentityHashMap<>();
	// палитра: 0 не тянем, 1 квадрат, 2 полоса оттенков
	private int pickDrag, pickX, pickY, pickW;
	private final float[] hsv = new float[3];
	private int hsvFor = -1;
	private static final int PICK_H = 52;
	private boolean moving;
	private EditBox search;
	private String query = "";
	private String newName = "";
	private Module creator;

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
		Module jump = add(1, "Круги при прыжке", "Jump circles", () -> c.jumpCircle, () -> c.jumpCircle = !c.jumpCircle,
				new Slider("Радиус", "Radius", 0.6f, 3, () -> c.circleRadius, v -> c.circleRadius = v),
				new Slider("Время", "Time", 0.5f, 3, () -> c.circleTime, v -> c.circleTime = v));
		choice(jump, "Стиль", "Style", new String[]{"Неон", "Двойная волна", "Надпись", "Снег"},
				new String[]{"Neon", "Double wave", "Text", "Snow"}, () -> c.circleStyle, v -> c.circleStyle = v);
		add(1, "Трейл", "Trail", () -> c.trail, () -> c.trail = !c.trail,
				new Slider("Высота", "Height", 0.2f, 1.5f, () -> c.trailHeight, v -> c.trailHeight = v),
				new Slider("Время", "Time", 0.2f, 2, () -> c.trailTime, v -> c.trailTime = v));
		add(1, "Светлячки", "Fireflies", () -> c.fireflies, () -> c.fireflies = !c.fireflies);
		add(1, "Gamma", "Gamma", () -> c.gamma, () -> c.gamma = !c.gamma);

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
		toggle(rem, "Огонь", "Fire", () -> c.noFire, () -> c.noFire = !c.noFire);
		toggle(rem, "Вода", "Water", () -> c.noWater, () -> c.noWater = !c.noWater);
		toggle(rem, "Тыква и виньетка", "Pumpkin and vignette", () -> c.noOverlays, () -> c.noOverlays = !c.noOverlays);
		toggle(rem, "Таблица справа", "Scoreboard", () -> c.noScoreboard, () -> c.noScoreboard = !c.noScoreboard);
		toggle(rem, "Боссбар", "Boss bar", () -> c.noBossbar, () -> c.noBossbar = !c.noBossbar);
		toggle(rem, "Значки эффектов", "Effect icons", () -> c.noEffectIcons, () -> c.noEffectIcons = !c.noEffectIcons);
		toggle(rem, "Тряска при уроне", "Hurt shake", () -> c.noHurtCam, () -> c.noHurtCam = !c.noHurtCam);

		add(THEME, "Радужный цвет", "Rainbow", () -> c.rainbow, () -> c.rainbow = !c.rainbow);
		Module color = add(THEME, "Цвет клиента", "Custom color (HEX)", null, () -> {});
		color.swatches = true;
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
				new Slider("Прозрачность меню", "Menu opacity", 0.25f, 1, () -> c.menuAlpha, v -> c.menuAlpha = v),
				new Slider("Размер меню", "Menu size", 0.7f, 1.5f, () -> c.menuScale, v -> c.menuScale = v),
				new Slider("Размер HUD", "HUD size", 0.5f, 1.5f, () -> c.hudScale, v -> c.hudScale = v),
				new Slider("Фон HUD", "HUD background", 0.1f, 1, () -> c.hudAlpha, v -> c.hudAlpha = v),
				new Slider("Углы HUD", "Corners", 0, 12, () -> c.hudRound, v -> c.hudRound = Math.round(v)));

		Module esp = add(1, "Target ESP", "Target ESP", () -> c.targetEsp, () -> c.targetEsp = !c.targetEsp);
		choice(esp, "Режим", "Mode", new String[]{"Square (рамка)", "Ghosts (призраки)", "Hologram (голограмма)"},
				new String[]{"Square", "Ghosts", "Hologram"}, () -> c.espMode, v -> c.espMode = v);
		BooleanSupplier square = () -> c.espMode == 0, ghost = () -> c.espMode == 1, holo = () -> c.espMode == 2;
		when(esp, square, "Объёмная (3D)", "3D box", () -> c.espBox, () -> c.espBox = !c.espBox);
		when(esp, () -> c.espMode == 0 && c.espBox, "Заливка", "Fill", () -> c.espFill, () -> c.espFill = !c.espFill);
		when(esp, square, "Вращать уголки", "Spin corners", () -> c.espSpin, () -> c.espSpin = !c.espSpin);
		when(esp, square, "Краснеть при ударе", "Red when hit", () -> c.espHurt, () -> c.espHurt = !c.espHurt);
		toggle(esp, "RGB перелив", "RGB cycle", () -> c.espRainbow, () -> c.espRainbow = !c.espRainbow);
		List<Slider> espSliders = new ArrayList<>(List.of(
				new Slider("Прозрачность", "Opacity", 0.2f, 1, () -> c.espAlpha, v -> c.espAlpha = v),
				new Slider("Толщина", "Thickness", 1, 8, () -> c.espWidth, v -> c.espWidth = v),
				new Slider("Свечение", "Glow", 0, 1, () -> c.espGlow, v -> c.espGlow = v),
				new Slider("Скорость", "Speed", 0.2f, 3, () -> c.espSpeed, v -> c.espSpeed = v)));
		espSliders.add(only(square, new Slider("Скругление", "Rounding", 0, 1, () -> c.espRound, v -> c.espRound = v)));
		espSliders.add(only(ghost, new Slider("Копии", "Copies", 2, 8, () -> c.espGhosts, v -> c.espGhosts = Math.round(v))));
		espSliders.add(only(ghost, new Slider("Задержка", "Delay", 0.04f, 0.35f, () -> c.espGhostDelay, v -> c.espGhostDelay = v)));
		espSliders.add(only(square, new Slider("Размер", "Size", 0.6f, 1.8f, () -> c.espSize, v -> c.espSize = v)));
		espSliders.add(only(() -> c.espMode != 1, new Slider("Частицы", "Particles", 0, 60, () -> c.espParticles, v -> c.espParticles = Math.round(v))));
		esp.sliders.addAll(espSliders);
		esp.picker = true;
		esp.hex = new Hex(() -> c.espColor, v -> c.espColor = v);

		Module sky = add(1, "Небо", "Sky", () -> c.sky, () -> c.sky = !c.sky,
				new Slider("Час", "Hour", 0, 24, () -> c.skyHour, v -> c.skyHour = Math.round(v)));
		String[] themeRu = new String[Sky.THEMES.length], themeEn = new String[Sky.THEMES.length];
		for (int i = 0; i < Sky.THEMES.length; i++) {
			themeRu[i] = Sky.THEMES[i].ru();
			themeEn[i] = Sky.THEMES[i].en();
		}
		choice(sky, "Тема", "Theme", themeRu, themeEn, () -> c.skyStyle, v -> c.skyStyle = v);
		toggle(sky, "Красить горизонт и облака", "Tint horizon and clouds", () -> c.skyFog, () -> c.skyFog = !c.skyFog);
		toggle(sky, "Солнце по ползунку «Час»", "Sun follows the Hour slider", () -> c.skyTime, () -> c.skyTime = !c.skyTime);
		sky.hex = new Hex(() -> c.skyColor, v -> c.skyColor = v);

		Module fog = add(1, "Туман", "Fog", () -> c.fog, () -> c.fog = !c.fog,
				new Slider("Дальность", "Distance", 24, 384, () -> c.fogDistance, v -> c.fogDistance = Math.round(v)));

		Module swing = add(2, "Анимация удара", "Swing animation", () -> c.swing, () -> c.swing = !c.swing,
				new Slider("Сила", "Strength", 0.3f, 1.5f, () -> c.swingPower, v -> c.swingPower = v));
		choice(swing, "Вид", "Type", new String[]{"Рубящий", "Плавный", "Вращение", "Выпад", "Взмах сбоку"},
				new String[]{"Chop", "Smooth", "Spin", "Thrust", "Side sweep"}, () -> c.swingStyle, v -> c.swingStyle = v);

		Module wings = add(2, "Крылья", "Wings", () -> c.wings, () -> c.wings = !c.wings,
				new Slider("Размер", "Size", 0.6f, 1.6f, () -> c.wingSize, v -> c.wingSize = v),
				new Slider("Скорость взмаха", "Flap speed", 0, 2.5f, () -> c.wingSpeed, v -> c.wingSpeed = v),
				new Slider("Размах", "Flap amount", 0, 1.8f, () -> c.wingFlap, v -> c.wingFlap = v),
				new Slider("Плотность", "Opacity", 0.2f, 1, () -> c.wingAlpha, v -> c.wingAlpha = v));
		choice(wings, "Вид", "Type", new String[]{"Демон", "Ангел", "Неон", "Чёрные", "Фиолетовые", "Прозрачные"},
				new String[]{"Demon", "Angel", "Neon", "Black", "Purple", "Glass"}, () -> c.wingStyle, v -> c.wingStyle = v);
		toggle(wings, "Свой цвет крыльев", "Own wing color", () -> c.wingOwnColor, () -> c.wingOwnColor = !c.wingOwnColor);
		wings.hex = new Hex(() -> c.wingColor, v -> c.wingColor = v);

		Module zoom = add(1, "Зум", "Zoom", () -> c.zoom, () -> c.zoom = !c.zoom,
				new Slider("Кратность", "Level", 2, 10, () -> c.zoomLevel, v -> c.zoomLevel = v));
		toggle(zoom, "Плавное приближение", "Smooth zoom", () -> c.zoomSmooth, () -> c.zoomSmooth = !c.zoomSmooth);
		toggle(zoom, "Плавная камера", "Cinematic camera", () -> c.zoomCinematic, () -> c.zoomCinematic = !c.zoomCinematic);

		creator = add(CONFIGS, "Новый конфиг", "New config", null, () -> {});
		toggle(creator, "Сохранить текущие настройки", "Save current settings", null, () -> {
			String name = Configs.clean(newName);
			if (name.isEmpty()) name = Configs.freeName();
			if (Configs.save(name)) {
				newName = "";
				if (creator.box != null) creator.box.setValue("");
				refreshConfigs();
			}
		});
		creator.hex = new Hex(() -> newName, v -> newName = v, true);
		refreshConfigs();

		// короткие подписи на карточках
		describe("Target ESP", "Подсветка твоей цели", "Highlights your target");
		describe("Sky", "Темы неба и солнце", "Sky themes and sun");
		describe("Fog", "Своя дальность дымки", "Custom haze distance");
		describe("Swing animation", "Удар от 1 лица", "First person swing");
		describe("Wings", "Видны от 3 лица", "Third person only");
		describe("Zoom", "Держи C, колесо — сила", "Hold C, wheel to adjust");
		describe("New config", "Имя впиши внизу", "Type a name below");
		describe("Watermark", "Верхняя панель с FPS", "Top bar with FPS");
		describe("Coordinates", "Твои координаты XYZ", "Your XYZ position");
		describe("Keystrokes", "Нажатия WASD", "Shows WASD presses");
		describe("Armor", "Надетая броня", "Armor you wear");
		describe("Potion effects", "Зелья и их время", "Potions and timers");
		describe("Target HUD", "Карточка противника", "Opponent card");
		describe("Module list", "Что сейчас включено", "Enabled features");
		describe("Hit particles", "Искры при ударе", "Sparks on hit");
		describe("Jump circles", "Круг под прыжком", "Ring under a jump");
		describe("Trail", "Виден от 3 лица", "Third person only");
		describe("Fireflies", "Огоньки вокруг тебя", "Glowing dots around");
		describe("Gamma", "Светло в темноте", "Fullbright");
		describe("Hitboxes", "Свой вид хитбоксов", "Custom hitbox look");
		describe("China hat", "Шляпа над головой", "Hat over your head");
		describe("Halo", "Кольцо над головой", "Ring over your head");
		describe("Crosshair", "Свой крестик", "Custom crosshair");
		describe("Block outline", "Рамка вокруг блока", "Frame around a block");
		describe("Hand position", "Где держать предмет", "Where the item sits");
		describe("Optimization", "Больше FPS", "More FPS");
		describe("Removals", "Убрать лишнее", "Hide clutter");
		describe("Rainbow", "Цвет переливается", "Cycling color");
		describe("Custom color (HEX)", "Цвет меню и HUD", "Menu and HUD color");
		describe("Language: English", "Сменить язык", "Change language");
		describe("Custom main menu", "Фон и кнопки Night Visual", "Night Visual title screen");
		describe("Join intro", "Заставка на сервере", "Splash on join");
		describe("Edit HUD", "Двигать элементы", "Move elements");
		describe("Reset HUD", "Позиции и размеры", "Positions and sizes");
		describe("Appearance", "Размеры и прозрачность", "Sizes and opacity");
	}

	private Module add(int cat, String ru, String en, BooleanSupplier on, Runnable click, Slider... sliders) {
		Module m = new Module(cat, ru, en, on, click, new ArrayList<>(List.of(sliders)));
		modules.add(m);
		return m;
	}

	private void toggle(Module m, String ru, String en, BooleanSupplier get, Runnable flip) {
		m.toggles.add(new Toggle(ru, en, get, flip));
	}

	/** Заново строит список файлов на вкладке «Конфиги». */
	private void refreshConfigs() {
		modules.removeIf(m -> m.category == CONFIGS && m != creator);
		for (String name : Configs.list()) {
			Module file = add(CONFIGS, name, name, null, () -> {});
			file.aboutRu = file.aboutEn = name + ".cfg";
			toggle(file, "Загрузить", "Load", null, () -> {
				file.aboutRu = Configs.load(name) ? "Загружен" : "Ошибка в файле";
				file.aboutEn = file.aboutRu.equals("Загружен") ? "Loaded" : "Broken file";
			});
			toggle(file, "Перезаписать", "Overwrite", null, () -> {
				if (Configs.save(name)) {
					file.aboutRu = "Сохранён";
					file.aboutEn = "Saved";
				}
			});
			toggle(file, "Удалить", "Delete", null, () -> {
				Configs.delete(name);
				refreshConfigs();
			});
		}
	}

	/** Список вариантов, из которых выбран всегда один. */
	private void choice(Module m, String ru, String en, String[] namesRu, String[] namesEn,
			Supplier<Integer> get, Consumer<Integer> set) {
		m.choiceRu = ru;
		m.choiceEn = en;
		for (int i = 0; i < namesRu.length; i++) {
			int index = i;
			m.choices.add(new Toggle(namesRu[i], namesEn[i], () -> get.get() == index, () -> set.accept(index)));
		}
	}

	private <T> T only(BooleanSupplier visible, T setting) {
		visibleWhen.put(setting, visible);
		return setting;
	}

	private void when(Module m, BooleanSupplier visible, String ru, String en, BooleanSupplier get, Runnable flip) {
		m.toggles.add(only(visible, new Toggle(ru, en, get, flip)));
	}

	private boolean visibleNow(Object setting) {
		BooleanSupplier visible = visibleWhen.get(setting);
		return visible == null || visible.getAsBoolean();
	}

	private <T> List<T> active(List<T> settings) {
		List<T> list = new ArrayList<>();
		for (T s : settings) if (visibleNow(s)) list.add(s);
		return list;
	}

	/** Перечитывает HSV, только если цвет поменяли не палитрой: так не теряется оттенок. */
	private void syncPicker(Module m) {
		int rgb = Config.hex(m.hex.get.get());
		if (rgb == hsvFor) return;
		java.awt.Color.RGBtoHSB(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, hsv);
		hsvFor = rgb;
	}

	private void pick(double px, double py) {
		Module m = current();
		if (m == null || m.hex == null) return;
		float x = (float) Math.max(0, Math.min(1, (px - pickX) / pickW));
		if (pickDrag == 1) {
			hsv[1] = x;
			hsv[2] = 1 - (float) Math.max(0, Math.min(1, (py - pickY) / PICK_H));
		} else {
			hsv[0] = Math.min(0.999f, x);
		}
		hsvFor = java.awt.Color.HSBtoRGB(hsv[0], hsv[1], hsv[2]) & 0xFFFFFF;
		m.hex.set.accept(String.format("#%06X", hsvFor));
	}

	private void picker(GuiGraphics g, Module m, int x, int y, int w) {
		syncPicker(m);
		// квадрат: по горизонтали насыщенность, по вертикали яркость
		for (int i = 0; i < w; i++) {
			int top = 0xFF000000 | java.awt.Color.HSBtoRGB(hsv[0], i / (float) (w - 1), 1);
			g.fillGradient(x + i, y, x + i + 1, y + PICK_H, top, 0xFF000000);
		}
		for (int i = 0; i < w; i++) {
			g.fill(x + i, y + PICK_H + 5, x + i + 1, y + PICK_H + 11, 0xFF000000 | java.awt.Color.HSBtoRGB(i / (float) w, 0.85f, 1));
		}
		int cx = x + Math.round(hsv[1] * (w - 1)), cy = y + Math.round((1 - hsv[2]) * (PICK_H - 1));
		Ui.round(g, cx - 4, cy - 4, 8, 8, 4, 0xFFFFFFFF);
		Ui.round(g, cx - 2, cy - 2, 4, 4, 2, 0xFF000000 | hsvFor);
		Ui.round(g, x + Math.round(hsv[0] * (w - 3)), y + PICK_H + 3, 3, 10, 1, 0xFFFFFFFF);
	}

	private void describe(String en, String aboutRu, String aboutEn) {
		for (Module m : modules) {
			if (!m.en.equals(en)) continue;
			m.aboutRu = aboutRu;
			m.aboutEn = aboutEn;
		}
	}

	/** Есть ли что раскрывать. */
	private static boolean expandable(Module m) {
		return !m.sliders.isEmpty() || !m.toggles.isEmpty() || !m.choices.isEmpty() || m.hex != null;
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
		fitScale();
		clampScroll();
		search = new EditBox(font, 0, 0, 120, 10, Component.literal("Search"));
		search.setBordered(false);
		search.setMaxLength(24);
		search.setValue(query);
		search.setResponder(text -> {
			query = text;
			scroll = 0;
			listSlide = 0;
		});
		addWidget(search);
		for (Module m : modules) {
			if (m.hex == null) continue;
			EditBox box = new EditBox(font, 0, 0, 70, 14, Component.literal("HEX"));
			box.setMaxLength(m.hex.text() ? 24 : 7);
			box.setValue(m.hex.get().get());
			box.setResponder(text -> {
				if (m.hex.text()) m.hex.set().accept(text);
				else if (text.matches("#?[0-9a-fA-F]{6}")) m.hex.set().accept(text.startsWith("#") ? text : "#" + text);
			});
			box.visible = false;
			m.box = box;
			addWidget(box);
		}
	}

	/** Размер меню из настроек, но не больше, чем влезает в экран. */
	private void fitScale() {
		float fit = Math.min((width - 8f) / W, (height - 8f) / H);
		scale = Math.min(Config.INSTANCE.menuScale, fit);
	}

	/** Плавность: быстро в начале, мягко в конце. */
	private static float ease(float t) {
		return 1 - (1 - t) * (1 - t) * (1 - t);
	}

	/** Масштаб с учётом анимации открытия. */
	private float zoom() {
		return scale * (0.9f + 0.1f * ease(opening));
	}

	private float originX() {
		return (width - W * zoom()) / 2 + offsetX;
	}

	private float originY() {
		return (height - H * zoom()) / 2 + offsetY + 14 * (1 - ease(opening));
	}

	/** Координаты мыши внутри окна меню. */
	private double localX(double screenX) {
		return (screenX - originX()) / zoom();
	}

	private double localY(double screenY) {
		return (screenY - originY()) / zoom();
	}

	/** Что показывать: вкладка или результаты поиска. */
	private boolean shown(Module m) {
		if (query.isBlank()) return m.category == category;
		StringBuilder text = new StringBuilder(m.ru + " " + m.en + " " + m.aboutRu + " " + m.aboutEn);
		for (Toggle t : m.toggles) text.append(' ').append(t.ru).append(' ').append(t.en);
		for (Toggle t : m.choices) text.append(' ').append(t.ru).append(' ').append(t.en);
		return text.toString().toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT));
	}

	private List<Module> visible() {
		List<Module> list = new ArrayList<>();
		for (Module m : modules) if (shown(m)) list.add(m);
		return list;
	}

	/** Выбранная функция; если её нет в списке — первая. */
	private Module current() {
		List<Module> list = visible();
		if (selected != null && list.contains(selected)) return selected;
		// после повторного открытия меню возвращаемся туда, где были
		String name = REMEMBERED.get(category);
		for (Module m : list) if (m.en.equals(name)) return m;
		return list.isEmpty() ? null : list.get(0);
	}

	private void select(Module m) {
		boolean same = current() == m;
		selected = m;
		if (query.isBlank()) REMEMBERED.put(category, m.en);
		if (same) return;
		setScroll = 0;
		setSlide = 0;
	}

	/** Прокручивает список так, чтобы запомненная функция была видна. */
	private void reveal() {
		int index = visible().indexOf(current());
		scroll = Math.max(0, (index + 1) * ROW - LIST_H);
	}

	private int settingsHeight(Module m) {
		int choices = m.choices.isEmpty() ? 0 : TOGGLE + (OPENED.contains(m.en) ? m.choices.size() * TOGGLE : 0);
		return choices + (m.on != null ? TOGGLE : 0) + active(m.toggles).size() * TOGGLE + active(m.sliders).size() * SLIDER
				+ (m.picker ? PICK_H + 16 : 0)
				+ (m.swatches ? 44 : 0) + (m.hex != null ? 20 : 0);
	}

	private void clampScroll() {
		scroll = Math.max(0, Math.min(scroll, visible().size() * ROW - LIST_H));
		Module m = current();
		int content = m == null ? 0 : settingsHeight(m);
		setScroll = Math.max(0, Math.min(setScroll, content - (LIST_H - SET_HEAD - 4)));
	}

	/** Цвет фона с учётом прозрачности меню (текст остаётся непрозрачным). */
	private static int bg(int color) {
		int alpha = (int) ((color >>> 24) * Config.INSTANCE.menuAlpha);
		return (alpha << 24) | (color & 0xFFFFFF);
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		g.fill(0, 0, width, height, (int) (0x66 * ease(opening)) << 24);
	}

	/** Плавно двигает значение с именем id к target. */
	private float animate(String id, float target) {
		float value = animations.getOrDefault(id, target);
		value += (target - value) * Math.min(1f, frame * 14f);
		animations.put(id, value);
		return value;
	}

	private static void icon(GuiGraphics g, int index, int x, int y, int size, int color) {
		g.blit(RenderPipelines.GUI_TEXTURED, ICONS, x, y, index * 64, 0, size, size, 64, 64, 512, 64, color);
	}

	private static String fit(String text, int max) {
		if (Ui.width(text) <= max) return text;
		while (!text.isEmpty() && Ui.width(text + "..") > max) text = text.substring(0, text.length() - 1);
		return text + "..";
	}

	private static void small(GuiGraphics g, String text, int x, int y, int max, int color) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(0.75f);
		Ui.text(g, fit(text, (int) (max / 0.75f)), 0, 0, color);
		g.pose().popMatrix();
	}

	private static void pill(GuiGraphics g, int x, int y, float on, int accent) {
		Ui.round(g, x, y, 22, 11, 6, Ui.mix(0xFF30303D, accent, on));
		Ui.round(g, x + 2 + Math.round(11 * on), y + 2, 7, 7, 4, 0xFFFFFFFF);
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		long now = System.currentTimeMillis();
		frame = Math.min(0.05f, (now - lastFrame) / 1000f);
		lastFrame = now;
		opening = Math.min(1, opening + frame / 0.22f);
		listSlide = Math.min(1, listSlide + frame / 0.2f);
		setSlide = Math.min(1, setSlide + frame / 0.2f);
		// пока тянут ползунок, размер меню не меняем, иначе он убегает из-под мыши
		if (dragging == null) fitScale();

		int mx = (int) localX(mouseX), my = (int) localY(mouseY);
		int accent = Config.INSTANCE.argb(255);
		float ox = originX(), oy = originY(), zoom = zoom();
		search.visible = true;
		for (Module m : modules) if (m.box != null) m.box.visible = false;

		g.pose().pushMatrix();
		g.pose().translate(ox, oy);
		g.pose().scale(zoom);
		Ui.round(g, -1, -1, W + 2, H + 2, 11, Config.INSTANCE.argb(0x50));
		Ui.round(g, 0, 0, W, H, 10, bg(0xFF101015));
		g.fill(SIDE, 6, SIDE + 1, H - 6, 0x18FFFFFF);
		g.fill(SIDE + 7, HEAD - 1, W - 7, HEAD, 0x18FFFFFF);
		Ui.round(g, SET_X, LIST_Y, SET_W, LIST_H, 8, bg(0xFF17171F));
		sidebar(g, mx, my, accent);
		header(g, mouseX, mouseY, delta, accent);
		g.pose().popMatrix();

		list(g, ox, oy, zoom, mx, my, accent);
		settings(g, ox, oy, zoom, mouseX, mouseY, delta, accent);
	}

	/** Включает обрезку (в координатах экрана) и переходит в координаты окна. */
	private static void clip(GuiGraphics g, float ox, float oy, float zoom, int x, int y, int w, int h) {
		g.enableScissor((int) (ox + x * zoom), (int) (oy + y * zoom),
				(int) Math.ceil(ox + (x + w) * zoom), (int) Math.ceil(oy + (y + h) * zoom));
		g.pose().pushMatrix();
		g.pose().translate(ox, oy);
		g.pose().scale(zoom);
	}

	private static void unclip(GuiGraphics g) {
		g.pose().popMatrix();
		g.disableScissor();
	}

	private static void scrollbar(GuiGraphics g, int x, int y, int view, int content, int at, int accent) {
		if (content <= view) return;
		int bar = Math.max(14, view * view / content);
		Ui.round(g, x, y + (view - bar) * at / (content - view), 2, bar, 1, accent);
	}

	/** Средняя колонка: список функций. */
	private void list(GuiGraphics g, float ox, float oy, float zoom, int mx, int my, int accent) {
		List<Module> list = visible();
		Module current = current();
		clip(g, ox, oy, zoom, LIST_X, LIST_Y, LIST_W, LIST_H);
		if (list.isEmpty()) {
			Ui.text(g, Lang.t("Ничего не найдено", "Nothing found"), LIST_X + 4, LIST_Y + 8, 0xFF77778A);
		} else {
			// подсветка плавно переезжает к выбранной строке
			float mark = animate("mark", list.indexOf(current) * ROW);
			Ui.round(g, LIST_X, LIST_Y + Math.round(mark) - scroll, LIST_W - 4, ROW - 3, 7,
					Ui.mix(bg(0xFF23232D), accent, 0.22f));
		}
		for (int i = 0; i < list.size(); i++) {
			Module m = list.get(i);
			// строки выезжают по очереди
			float in = ease(Math.max(0, Math.min(1, listSlide * 1.6f - i * 0.08f)));
			int x = LIST_X - Math.round((1 - in) * LIST_W);
			int y = LIST_Y + i * ROW - scroll;
			if (y + ROW < LIST_Y || y > LIST_Y + LIST_H) continue;
			float on = animate(m.en, m.on == null || m.on.getAsBoolean() ? 1 : 0);
			float hover = animate("row" + m.en, inside(mx, my, x, y, LIST_W - 4, ROW - 3) ? 1 : 0);
			if (m != current) {
				Ui.round(g, x, y, LIST_W - 4, ROW - 3, 7, bg(Ui.mix(0xFF191921, 0xFF26262F, hover)));
			} else {
				Ui.round(g, x, y + 8, 2, 12, 1, accent);
			}
			int room = LIST_W - (m.on != null ? 44 : 26);
			Ui.text(g, fit(Lang.t(m.ru, m.en), room), x + 8, y + 5, Ui.mix(0xFF9A9AAE, 0xFFFFFFFF, on));
			small(g, Lang.t(m.aboutRu, m.aboutEn), x + 8, y + 17, room, 0xFF6F6F82);
			if (m.on != null) pill(g, x + LIST_W - 32, y + 9, on, accent);
			else Ui.text(g, "›", x + LIST_W - 18, y + 10, accent);
		}
		scrollbar(g, LIST_X + LIST_W - 2, LIST_Y, LIST_H, list.size() * ROW, scroll, accent);
		unclip(g);
	}

	private void sidebar(GuiGraphics g, int mx, int my, int accent) {
		Ui.logo(g, 10, 9, 18);
		Ui.text(g, "Night", 33, 14, 0xFFFFFFFF);
		Ui.text(g, "Visual", 33 + Ui.width("Night"), 14, accent);

		float marker = animate("tab", category * 24);
		if (query.isBlank()) Ui.round(g, 7, HEAD + 8 + Math.round(marker), SIDE - 14, 20, 6, accent);
		for (int i = 0; i < RU.length; i++) {
			int y = HEAD + 8 + i * 24;
			boolean active = i == category && query.isBlank();
			float h = animate("hover" + i, active || inside(mx, my, 7, y, SIDE - 14, 20) ? 1 : 0);
			int color = Ui.mix(0xFF8B8B9E, 0xFFFFFFFF, h);
			// в картинке под номером 6 лежит лупа, папка — под номером 7
			icon(g, i == CONFIGS ? 7 : i, 14, y + 5, 10, color);
			Ui.text(g, Lang.t(RU[i], EN[i]), 30, y + 6, color);
		}

		// профиль внизу
		Minecraft mc = Minecraft.getInstance();
		g.fill(10, H - 36, SIDE - 10, H - 35, 0x18FFFFFF);
		if (mc.player != null) Hud.face(g, mc.player, 11, H - 28, 18);
		else Ui.logo(g, 11, H - 28, 18);
		Ui.text(g, fit(mc.getUser().getName(), SIDE - 42), 34, H - 29, 0xFFF2F2F7);
		small(g, "Night Visual 2.5", 34, H - 17, SIDE - 42, 0xFF6F6F82);
	}

	private void header(GuiGraphics g, int mouseX, int mouseY, float delta, int accent) {
		String title = query.isBlank() ? Lang.t(RU[category], EN[category]) : Lang.t("Поиск", "Search");
		Ui.text(g, title, SIDE + 12, 12, 0xFFF2F2F7);
		int sx = W - 150;
		Ui.round(g, sx, 7, 142, 18, 6, bg(0xFF1E1E25));
		icon(g, 6, sx + 6, 11, 10, search.isFocused() ? accent : 0xFF77778A);
		search.setX(sx + 21);
		search.setY(12);
		search.render(g, mouseX, mouseY, delta);
		if (query.isEmpty() && !search.isFocused()) {
			Ui.text(g, Lang.t("Поиск", "Search"), sx + 21, 12, 0xFF5F5F72);
		}
	}

	/** Правая колонка: настройки выбранной функции. */
	private void settings(GuiGraphics g, float ox, float oy, float zoom, int mouseX, int mouseY, float delta, int accent) {
		Module m = current();
		if (m == null) return;
		int x = SET_X + Math.round((1 - ease(setSlide)) * 40);
		int w = SET_W;

		clip(g, ox, oy, zoom, SET_X, LIST_Y, SET_W, LIST_H);
		Ui.text(g, fit(Lang.t(m.ru, m.en), w - 16), x + 8, LIST_Y + 8, 0xFFFFFFFF);
		small(g, Lang.t(m.aboutRu, m.aboutEn), x + 8, LIST_Y + 21, w - 16, 0xFF7C7C90);
		g.fill(x + 8, LIST_Y + SET_HEAD - 2, x + w - 8, LIST_Y + SET_HEAD - 1, accent);
		unclip(g);

		int top = LIST_Y + SET_HEAD, view = LIST_H - SET_HEAD - 4;
		clip(g, ox, oy, zoom, SET_X, top, SET_W, view);
		int y = top + 1 - setScroll;
		if (m.on != null) {
			float v = animate("t" + m.en, m.on.getAsBoolean() ? 1 : 0);
			small(g, Lang.t("Включено", "Enabled"), x + 8, y + 5, w - 40, Ui.mix(0xFF9A9AAE, 0xFFFFFFFF, v));
			pill(g, x + w - 30, y + 3, v, accent);
			y += TOGGLE;
		}
		if (!m.choices.isEmpty()) {
			boolean opened = OPENED.contains(m.en);
			String picked = "";
			for (Toggle t : m.choices) if (t.get.getAsBoolean()) picked = Lang.t(t.ru, t.en);
			Ui.round(g, x + 5, y + 1, w - 10, 15, 5, bg(0xFF262632));
			small(g, Lang.t(m.choiceRu, m.choiceEn) + ": " + picked, x + 10, y + 5, w - 34, 0xFFFFFFFF);
			Ui.text(g, opened ? "-" : "+", x + w - 16, y + 4, accent);
			y += TOGGLE;
			if (opened) {
				for (Toggle t : m.choices) {
					boolean on = t.get.getAsBoolean();
					if (on) Ui.round(g, x + 12, y + 1, w - 20, 14, 5, Ui.mix(bg(0xFF23232D), accent, 0.35f));
					Ui.round(g, x + 17, y + 6, 4, 4, 2, on ? accent : 0xFF55556A);
					small(g, Lang.t(t.ru, t.en), x + 26, y + 5, w - 36, on ? 0xFFFFFFFF : 0xFF9A9AAE);
					y += TOGGLE;
				}
			}
		}
		for (Toggle t : active(m.toggles)) {
			if (t.get == null) {
				Ui.round(g, x + 6, y + 1, w - 12, 14, 5, Ui.mix(0xFF17171F, accent, 0.5f));
				small(g, Lang.t(t.ru, t.en), x + 12, y + 5, w - 24, 0xFFFFFFFF);
			} else {
				float v = animate("t" + t.en, t.get.getAsBoolean() ? 1 : 0);
				small(g, Lang.t(t.ru, t.en), x + 8, y + 5, w - 40, Ui.mix(0xFF9A9AAE, 0xFFFFFFFF, v));
				pill(g, x + w - 30, y + 3, v, accent);
			}
			y += TOGGLE;
		}
		for (Slider s : active(m.sliders)) {
			float value = s.get.get();
			float t = Math.max(0, Math.min(1, (value - s.min) / (s.max - s.min)));
			int bw = w - 16;
			String text = s.max > 5 ? String.valueOf(Math.round(value)) : String.format("%.2f", value);
			small(g, Lang.t(s.ru, s.en), x + 8, y + 4, w - 48, 0xFF9A9AAE);
			small(g, text, x + w - 8 - Ui.width(text) * 3 / 4, y + 4, 40, accent);
			Ui.round(g, x + 8, y + 15, bw, 3, 1, 0xFF30303D);
			Ui.round(g, x + 8, y + 15, (int) (bw * t), 3, 1, accent);
			Ui.round(g, x + 8 + (int) (bw * t) - 3, y + 13, 7, 7, 4, 0xFFFFFFFF);
			y += SLIDER;
		}
		if (m.swatches) {
			for (int i = 0; i < COLORS.length; i++) {
				int sx = x + 8 + i % 4 * 24, sy = y + 3 + i / 4 * 20;
				if (COLORS[i] == Config.INSTANCE.color) Ui.round(g, sx - 2, sy - 2, 20, 20, 10, 0xFFFFFFFF);
				Ui.round(g, sx, sy, 16, 16, 8, 0xFF000000 | COLORS[i]);
			}
			y += 44;
		}
		if (m.picker) {
			picker(g, m, x + 8, y + 4, w - 16);
			y += PICK_H + 16;
		}
		if (m.hex != null && m.box != null) {
			if (m.hex.text()) {
				small(g, Lang.t("Имя", "Name"), x + 8, y + 6, 56, 0xFF9A9AAE);
			} else {
				small(g, Lang.t("Цвет HEX", "HEX color"), x + 8, y + 6, 56, 0xFF9A9AAE);
				Ui.round(g, x + w - 22, y + 2, 14, 14, 4, 0xFF000000 | Config.hex(m.hex.get.get()));
			}
			m.box.setX(x + w - 98);
			m.box.setY(y + 2);
			m.box.visible = y >= top && y + 16 <= top + view;
			if (!m.box.isFocused() && !m.box.getValue().equalsIgnoreCase(m.hex.get.get())) {
				m.box.setValue(m.hex.get.get());
			}
			m.box.render(g, mouseX, mouseY, delta);
		}
		scrollbar(g, SET_X + SET_W - 4, top, view, settingsHeight(m), setScroll, accent);
		unclip(g);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double px = localX(event.x()), py = localY(event.y());
		int button = event.button();

		// поле поиска
		if (button == 0 && inside(px, py, W - 150, 7, 142, 18)) {
			setFocused(search);
			return true;
		}
		for (Module m : modules) {
			EditBox b = m.box;
			if (b != null && b.visible && inside(px, py, b.getX(), b.getY(), b.getWidth(), b.getHeight())) {
				setFocused(b);
				return true;
			}
		}
		setFocused(null);

		for (int i = 0; i < RU.length; i++) {
			if (button == 0 && inside(px, py, 7, HEAD + 8 + i * 24, SIDE - 14, 20)) {
				if (category != i || !query.isBlank()) {
					category = i;
					search.setValue("");
					selected = null;
					setScroll = 0;
					reveal();
					listSlide = setSlide = 0;
					animations.remove("mark");
				}
				return true;
			}
		}
		if (button == 0 && inside(px, py, 0, 0, W, HEAD)) {
			moving = true;
			return true;
		}

		if (inside(px, py, LIST_X, LIST_Y, LIST_W - 4, LIST_H)) {
			List<Module> list = visible();
			int i = (int) ((py - LIST_Y + scroll) / ROW);
			if (i < 0 || i >= list.size()) return true;
			Module m = list.get(i);
			select(m);
			// переключатель включает, остальная строка только выбирает
			boolean onSwitch = m.on != null && px >= LIST_X + LIST_W - 36;
			if (button == 0 && (onSwitch || (m.on == null && !expandable(m)))) m.click.run();
			return true;
		}

		Module m = current();
		int top = LIST_Y + SET_HEAD;
		if (m == null || button != 0 || !inside(px, py, SET_X, top, SET_W, LIST_H - SET_HEAD - 4)) return false;
		int y = top + 1 - setScroll;
		if (m.on != null) {
			if (py >= y && py < y + TOGGLE) {
				m.click.run();
				return true;
			}
			y += TOGGLE;
		}
		if (!m.choices.isEmpty()) {
			if (py >= y && py < y + TOGGLE) {
				if (!OPENED.remove(m.en)) OPENED.add(m.en);
				clampScroll();
				return true;
			}
			y += TOGGLE;
			if (OPENED.contains(m.en)) {
				for (Toggle t : m.choices) {
					if (py >= y && py < y + TOGGLE) {
						t.flip.run();
						return true;
					}
					y += TOGGLE;
				}
			}
		}
		for (Toggle t : active(m.toggles)) {
			if (py >= y && py < y + TOGGLE) {
				t.flip.run();
				return true;
			}
			y += TOGGLE;
		}
		for (Slider s : active(m.sliders)) {
			if (py >= y && py < y + SLIDER) {
				dragging = s;
				dragX = SET_X + 8;
				dragW = SET_W - 16;
				slide(px);
				return true;
			}
			y += SLIDER;
		}
		if (m.swatches) {
			for (int i = 0; i < COLORS.length; i++) {
				if (inside(px, py, SET_X + 8 + i % 4 * 24, y + 3 + i / 4 * 20, 16, 16)) Config.INSTANCE.color = COLORS[i];
			}
			y += 44;
		}
		if (m.picker) {
			pickX = SET_X + 8;
			pickY = y + 4;
			pickW = SET_W - 16;
			syncPicker(m);
			if (inside(px, py, pickX, pickY, pickW, PICK_H)) pickDrag = 1;
			else if (inside(px, py, pickX, pickY + PICK_H + 2, pickW, 12)) pickDrag = 2;
			if (pickDrag != 0) pick(px, py);
		}
		return true;
	}

	private void slide(double px) {
		float t = (float) Math.max(0, Math.min(1, (px - dragX) / dragW));
		dragging.set.accept(dragging.min + t * (dragging.max - dragging.min));
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (pickDrag != 0) {
			pick(localX(event.x()), localY(event.y()));
			return true;
		}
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
		pickDrag = 0;
		moving = false;
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		// колесо листает ту колонку, над которой мышь
		if (localX(mouseX) >= SET_X) setScroll -= (int) (vertical * 18);
		else scroll -= (int) (vertical * 18);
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
