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
	record Slider(String ru, String en, float min, float max, Supplier<Float> get, Consumer<Float> set) {}

	/** Переключатель внутри настроек; get == null — просто кнопка. */
	record Toggle(String ru, String en, BooleanSupplier get, Runnable flip) {}

	/** Поле ввода: цвет HEX или, если text, обычная строка. */
	record Hex(Supplier<String> get, Consumer<String> set, boolean text) {
		Hex(Supplier<String> get, Consumer<String> set) {
			this(get, set, false);
		}
	}

	/** Одна функция. on == null: это кнопка или блок настроек, а не переключатель. */
	static final class Module {
		final int category;
		final String ru, en;
		final BooleanSupplier on;
		final Runnable click;
		final List<Slider> sliders;
		final List<Toggle> toggles = new ArrayList<>();
		String aboutRu = "", aboutEn = "";
		Hex hex;
		EditBox box;
		// второе поле цвета, если их два
		Hex hex2;
		EditBox box2;
		boolean swatches;
		/** Палитра для выбора цвета мышкой. */
		boolean picker;
		/** Раскрывающийся список «выбери одно». */
		final List<Toggle> choices = new ArrayList<>();
		String choiceRu, choiceEn;
		// второй выпадающий список, если нужен
		final List<Toggle> modes = new ArrayList<>();
		String modeName;

		Module(int category, String ru, String en, BooleanSupplier on, Runnable click, List<Slider> sliders) {
			this.category = category;
			this.ru = ru;
			this.en = en;
			this.on = on;
			this.click = click;
			this.sliders = sliders;
		}
	}

	static final String[] TABS = {"Visuals", "Cosmetics", "World", "Utility", "Themes", "Interface", "Effects", "Configs", "Friends"};
	/** Номер значка каждого раздела в icons.png. */
	private static final int[] TAB_ICONS = {8, 2, 9, 3, 4, 0, 1, 7, 2};
	private static final int VISUALS = 0, COSMETICS = 1, WORLD = 2, UTILITY = 3, THEME = 4, INTERFACE = 5, EFFECTS = 6;
	/** Конфиги открываются кнопкой с папкой рядом с поиском. */
	private static final int CONFIGS = 7;
	private static final int FRIENDS = 8;
	private record Hit(int x, int y, int w, int h, java.util.function.DoubleConsumer run) {}

	private static final int[] COLORS = {0x8A5CFF, 0x5B7CFF, 0x33B5FF, 0x3DDC97, 0xFFC233, 0xFF4D6D, 0xFF7AD9, 0xFFFFFF};
	private static final Identifier ICONS = NightVisual.id("textures/icons.png");
	private static final int W = 460, H = 268, SIDE = 112, HEAD = 32;
	private static final int CARD_X = SIDE + 7, CARD_Y = HEAD + 5, CARDS_H = H - HEAD - 11;
	/** Узкая панель со списком функций и поиском над ней; настройки встают справа. */
	private static final int LIST_X = SIDE, LIST_W = 190, LIST_Y = 26, ROW_Y = LIST_Y + 5, ROWS_H = H - ROW_Y - 5;
	private static final int DOCK_X = LIST_X + LIST_W + 6;
	private static final int BOX_W = 162, BOX_H = 34;
	/** Окошко настроек. */
	private static final int PW = 150, PH = 250, PTOP = 22, PGAP = 8;

	// запоминаются до перезапуска игры
	private static int category = 0;
	private static int scroll;
	// окошко настроек: какая функция открыта, где стоит (от угла меню) и прокрутка
	private static String popupKey;
	// внутри окошка свои координаты от его левого верхнего угла
	private static final int popX = 0, popY = 0;
	private static int popScroll;
	/** Какая функция была открыта в каждой вкладке и какие списки раскрыты. */
	private static final Set<String> OPENED = new HashSet<>();
	
	final List<Module> modules = new ArrayList<>();
	private final Map<String, Float> animations = new HashMap<>();
	private long lastFrame = System.currentTimeMillis();
	private float frame;
	private float scale = 1;
	/** Нажимаемые места окошка: запоминаются при рисовании. */
	private final List<Hit> hits = new ArrayList<>();
	private int popContent, popHeight;
	private float popShow;
	private boolean popDrag;
	// куда тянут окошко (сама позиция плавно догоняет) и насколько меню отъехало, освобождая место
	private float wantX = Float.NaN, wantY, curX = Float.NaN, curY;
	// где окошко нарисовано на экране в этом кадре
	private float popLeft, popTop;
	private boolean pickPopup;
	// выпадающий список режимов: рисуется поверх окошка
	private record Drop(String key, List<Toggle> list, int x, int y, int w) {}
	private final List<Drop> drops = new ArrayList<>();
	private final List<Hit> dropHits = new ArrayList<>();
	private double grabX, grabY;
	private Module pickModule;
	// прогресс анимаций от 0 до 1
	private float opening, listSlide = 1;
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
	private String newFriend = "";
	private Module friendAdder;
	// галерея тем
	private Module editor;
	private static boolean customPage;
	private static int slot, themeScroll;
	private static final int AREA_X = SIDE + 7, AREA_W = W - SIDE - 14, AREA_Y = HEAD + 24, AREA_H = H - HEAD - 30;
	private static final int CARD_W = 105, CARD_H = 42, GAP = 5;

	static Screen open() {
		return Config.INSTANCE.guiStyle == 0 ? new ClickGui() : new AltGui();
	}

	/** Открывает основное меню на вкладке крыльев. */
	static void openWings() {
		if (Config.INSTANCE.guiStyle != 0) {
			Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(new CosmeticsGui(1)));
			return;
		}
		category = COSMETICS;
		cosTab = WINGS;
		popupKey = null;
		Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(new ClickGui()));
	}


	boolean isVisible(Object item) {
		BooleanSupplier when = visibleWhen.get(item);
		return when == null || when.getAsBoolean();
	}

	public ClickGui() {
		super(Component.literal("NightMareVisuals"));
		Config c = Config.INSTANCE;

		add(INTERFACE, "Ватермарка", "Watermark", () -> c.watermark, () -> c.watermark = !c.watermark);
		add(INTERFACE, "Координаты", "Coordinates", () -> c.info, () -> c.info = !c.info);
		add(INTERFACE, "Клавиши", "Keystrokes", () -> c.keys, () -> c.keys = !c.keys);
		add(INTERFACE, "Броня", "Armor", () -> c.armor, () -> c.armor = !c.armor);
		add(INTERFACE, "Эффекты зелий", "Potion effects", () -> c.effects, () -> c.effects = !c.effects);
		Module card = add(INTERFACE, "Target HUD", "Target HUD", () -> c.targetHud, () -> c.targetHud = !c.targetHud,
				only(() -> c.thStyle == 1 && c.thFollow, new Slider("Влево / вправо", "Left / right", -220, 220, () -> c.thX, v -> c.thX = v)),
				only(() -> c.thStyle == 1 && c.thFollow, new Slider("Вверх / вниз", "Up / down", -150, 150, () -> c.thY, v -> c.thY = v)));
		choice(card, "Вид", "Style", new String[]{"Классика", "Карточка"}, new String[]{"Classic", "Card"},
				() -> c.thStyle, v -> c.thStyle = v);
		when(card, () -> c.thStyle == 1, "Следовать за противником", "Follow target", () -> c.thFollow, () -> c.thFollow = !c.thFollow);
		when(card, () -> c.thStyle == 1, "Редактор карточки", "Move with mouse", () -> false, () -> {
			Minecraft.getInstance().setScreen(new TargetCard.Editor());
		});
		when(card, () -> c.thStyle == 1, "Подсказки", "Tips", () -> c.thTips, () -> c.thTips = !c.thTips);
		add(INTERFACE, "Низкое HP", "Low health", () -> c.lowHp, () -> c.lowHp = !c.lowHp,
				new Slider("При HP", "Below HP", 2, 14, () -> c.lowHpAt, v -> c.lowHpAt = Math.round(v)));
		add(INTERFACE, "Кулдауны", "Cooldowns", () -> c.cooldownHud, () -> c.cooldownHud = !c.cooldownHud);
		add(VISUALS, "Эффект тотема", "Totem effect", () -> c.totemEffect, () -> c.totemEffect = !c.totemEffect);
		Module hitS = add(UTILITY, "Звук удара", "Hit sound", () -> c.hitSound, () -> c.hitSound = !c.hitSound,
				new Slider("Громкость", "Volume", 0.1f, 1, () -> c.hitVolume, v -> c.hitVolume = v));
		choice(hitS, "Звук", "Sound", Extras.SOUNDS, Extras.SOUNDS_EN, () -> c.hitSoundType, v -> {
			c.hitSoundType = v;
			Extras.play(v, c.hitVolume);
		});
		Module killS = add(UTILITY, "Звук убийства", "Kill sound", () -> c.killSound, () -> c.killSound = !c.killSound,
				new Slider("Громкость", "Volume", 0.1f, 1, () -> c.killVolume, v -> c.killVolume = v));
		choice(killS, "Звук", "Sound", Extras.SOUNDS, Extras.SOUNDS_EN, () -> c.killSoundType, v -> {
			c.killSoundType = v;
			Extras.play(v, c.killVolume);
		});
		add(INTERFACE, "Уведомления", "Notifications", () -> c.notifications, () -> c.notifications = !c.notifications);
		add(INTERFACE, "Счётчик предметов", "Item counter", () -> c.itemCounter, () -> c.itemCounter = !c.itemCounter);
		add(INTERFACE, "Прочность брони", "Armor warning", () -> c.armorWarn, () -> c.armorWarn = !c.armorWarn,
				new Slider("При %", "Below %", 5, 60, () -> c.armorWarnAt, v -> c.armorWarnAt = Math.round(v)));
		add(INTERFACE, "CPS", "CPS", () -> c.cps, () -> c.cps = !c.cps);
		add(INTERFACE, "Hit Marker", "Hit Marker", () -> c.hitMarker, () -> c.hitMarker = !c.hitMarker);
		add(COSMETICS, "Плащ", "Cape", () -> c.cape, () -> c.cape = !c.cape);
		add(INTERFACE, "Список функций", "Module list", () -> c.moduleList, () -> c.moduleList = !c.moduleList);

		add(EFFECTS, "Частицы удара", "Hit particles", () -> c.hitParticles, () -> c.hitParticles = !c.hitParticles,
				new Slider("Кол-во", "Count", 4, 60, () -> c.hitCount, v -> c.hitCount = Math.round(v)),
				new Slider("Размер", "Size", 0.4f, 3, () -> c.hitSize, v -> c.hitSize = v));
		Module jump = add(VISUALS, "Jump Circle Old", "Jump Circle Old", () -> c.jumpCircle, () -> c.jumpCircle = !c.jumpCircle,
				new Slider("Радиус", "Radius", 0.6f, 3, () -> c.circleRadius, v -> c.circleRadius = v),
				new Slider("Время", "Time", 0.5f, 3, () -> c.circleTime, v -> c.circleTime = v),
				only(() -> c.circleSpin != 0, new Slider("Rotation Speed", "Rotation Speed", 1, 100, () -> (float) c.circleSpeed, v -> c.circleSpeed = Math.round(v))));
		choice(jump, "Стиль", "Style", new String[]{"Неон", "Двойная волна", "Надпись", "Снег"},
				new String[]{"Neon", "Double wave", "Text", "Snow"}, () -> c.circleStyle, v -> c.circleStyle = v);
		// второй список: в нём порядок OFF, RIGHT, LEFT, а в настройке 0, 1, -1
		mode(jump, "Rotation Mode", new String[]{"OFF", "RIGHT", "LEFT"},
				() -> c.circleSpin == 0 ? 0 : c.circleSpin > 0 ? 1 : 2,
				v -> c.circleSpin = v == 0 ? 0 : v == 1 ? 1 : -1);
		// клавиши, назначенные на старые названия, переезжают на новые
		Integer oldTrail = c.binds.remove("Trail"), oldCopies = c.binds.remove("Trails New");
		if (oldTrail != null) c.binds.put("Trails", oldTrail);
		if (oldCopies != null) c.binds.put("Ghost", oldCopies);
		add(VISUALS, "Trails", "Trails", () -> c.trail, () -> c.trail = !c.trail,
				new Slider("Высота", "Height", 0.2f, 1.5f, () -> c.trailHeight, v -> c.trailHeight = v),
				new Slider("Время", "Time", 0.2f, 2, () -> c.trailTime, v -> c.trailTime = v));
		Module copies = add(VISUALS, "Ghost", "Ghost", () -> c.trailNew, () -> c.trailNew = !c.trailNew,
				new Slider("Расстояние", "Spacing", 0.6f, 3, () -> c.tnSpace, v -> c.tnSpace = v),
				new Slider("Время", "Time", 0.5f, 3, () -> c.tnTime, v -> c.tnTime = v),
				new Slider("Прозрачность", "Opacity", 0.2f, 1, () -> c.tnAlpha, v -> c.tnAlpha = v));
		toggle(copies, "Голубой", "Blue", () -> c.tnIce, () -> c.tnIce = !c.tnIce);
		add(EFFECTS, "Светлячки", "Fireflies", () -> c.fireflies, () -> c.fireflies = !c.fireflies);
		add(WORLD, "Gamma", "Gamma", () -> c.gamma, () -> c.gamma = !c.gamma);

		Module hitbox = add(VISUALS, "Хитбоксы", "Hitboxes", () -> c.hitbox, () -> c.hitbox = !c.hitbox,
				new Slider("Дальность", "Range", 8, 64, () -> c.hitboxDistance, v -> c.hitboxDistance = Math.round(v)));
		// свой цвет нужен только без синхронизации с темой
		hitbox.hex = only(() -> !c.hitboxThemeSync, new Hex(() -> c.hitboxColor, v -> c.hitboxColor = v));
		toggle(hitbox, "Цвет темы (Theme Sync)", "Theme Sync", () -> c.hitboxThemeSync, () -> c.hitboxThemeSync = !c.hitboxThemeSync);
		toggle(hitbox, "Заливка", "Fill", () -> c.hitboxFill, () -> c.hitboxFill = !c.hitboxFill);
		toggle(hitbox, "Линия взгляда", "Eye line", () -> c.hitboxEye, () -> c.hitboxEye = !c.hitboxEye);
		add(COSMETICS, "Китайская шляпа", "China hat", () -> c.chinaHat, () -> c.chinaHat = !c.chinaHat,
				new Slider("Радиус", "Radius", 0.3f, 1.2f, () -> c.hatRadius, v -> c.hatRadius = v),
				new Slider("Высота", "Height", 0.05f, 0.8f, () -> c.hatHeight, v -> c.hatHeight = v));
		add(COSMETICS, "Нимб", "Halo", () -> c.halo, () -> c.halo = !c.halo);
		add(INTERFACE, "Свой прицел", "Crosshair", () -> c.crosshair, () -> c.crosshair = !c.crosshair,
				new Slider("Зазор", "Gap", 0, 10, () -> c.crossGap, v -> c.crossGap = Math.round(v)),
				new Slider("Длина", "Length", 1, 12, () -> c.crossLength, v -> c.crossLength = Math.round(v)));
		Module overlay = add(VISUALS, "Обводка блока", "Block outline", () -> c.blockOutline, () -> c.blockOutline = !c.blockOutline,
				new Slider("Толщина", "Width", 0.003f, 0.04f, () -> c.outlineWidth, v -> c.outlineWidth = v),
				only(() -> c.outlineStyle >= 1 && c.outlineStyle <= 3, new Slider("Заливка", "Fill", 0.1f, 0.8f, () -> c.outlineFill, v -> c.outlineFill = v)));
		choice(overlay, "Вид", "Style", new String[]{"Обводка", "Стекло", "Туман", "Волна", "Уголки", "Свечение"},
				new String[]{"Outline", "Glass", "Clouds", "Wave", "Corners", "Glow"}, () -> c.outlineStyle, v -> c.outlineStyle = v);
		Module view = add(VISUALS, "Положение рук", "Hand position", () -> c.handView, () -> c.handView = !c.handView,
				only(() -> ViewModel.edited == 0, new Slider("Влево / вправо", "Left / right", -0.8f, 0.8f, () -> c.handX, v -> c.handX = v)),
				only(() -> ViewModel.edited == 1, new Slider("Влево / вправо", "Left / right", -0.8f, 0.8f, () -> c.handLX, v -> c.handLX = v)),
				only(() -> ViewModel.edited == 0, new Slider("Вверх / вниз", "Up / down", -0.8f, 0.8f, () -> c.handY, v -> c.handY = v)),
				only(() -> ViewModel.edited == 1, new Slider("Вверх / вниз", "Up / down", -0.8f, 0.8f, () -> c.handLY, v -> c.handLY = v)),
				only(() -> ViewModel.edited == 0, new Slider("Ближе / дальше", "Near / far", -0.8f, 0.4f, () -> c.handZ, v -> c.handZ = v)),
				only(() -> ViewModel.edited == 1, new Slider("Ближе / дальше", "Near / far", -0.8f, 0.4f, () -> c.handLZ, v -> c.handLZ = v)),
				only(() -> ViewModel.edited == 0, new Slider("Размер", "Scale", 0.3f, 1.8f, () -> c.handScale, v -> c.handScale = v)),
				only(() -> ViewModel.edited == 1, new Slider("Размер", "Scale", 0.3f, 1.8f, () -> c.handLScale, v -> c.handLScale = v)),
				only(() -> ViewModel.edited == 0, new Slider("Поворот влево / вправо", "Turn", -180, 180, () -> c.handYaw, v -> c.handYaw = v)),
				only(() -> ViewModel.edited == 1, new Slider("Поворот влево / вправо", "Turn", -180, 180, () -> c.handLYaw, v -> c.handLYaw = v)),
				only(() -> ViewModel.edited == 0, new Slider("Наклон вперёд / назад", "Tilt", -180, 180, () -> c.handPitch, v -> c.handPitch = v)),
				only(() -> ViewModel.edited == 1, new Slider("Наклон вперёд / назад", "Tilt", -180, 180, () -> c.handLPitch, v -> c.handLPitch = v)),
				only(() -> ViewModel.edited == 0, new Slider("Наклон вбок", "Roll", -180, 180, () -> c.handRoll, v -> c.handRoll = v)),
				only(() -> ViewModel.edited == 1, new Slider("Наклон вбок", "Roll", -180, 180, () -> c.handLRoll, v -> c.handLRoll = v)));
		choice(view, "Рука", "Hand", new String[]{"Правая", "Левая"}, new String[]{"Right", "Left"},
				() -> ViewModel.edited, v -> ViewModel.edited = v);
		toggle(view, "Вернуть как в Майнкрафте", "Reset to vanilla", null, ViewModel::reset);

		Module hands = add(VISUALS, "Hands", "Hands", () -> c.hands, () -> c.hands = !c.hands,
				only(() -> c.handGlow, new Slider("Размер свечения", "Glow size", 6, 60, () -> c.handGlowSize, v -> c.handGlowSize = v)),
				only(() -> c.handGlow, new Slider("Яркость", "Glow power", 0.2f, 1.5f, () -> c.handGlowPower, v -> c.handGlowPower = v)),
				only(() -> c.handOutline, new Slider("Толщина обводки", "Outline width", 1, 6, () -> c.handOutlineWidth, v -> c.handOutlineWidth = v)),
				only(() -> c.handFill, new Slider("Прозрачность заливки", "Fill alpha", 0.05f, 0.9f, () -> c.handFillAlpha, v -> c.handFillAlpha = v)));
		toggle(hands, "Свечение", "Glow", () -> c.handGlow, () -> c.handGlow = !c.handGlow);
		toggle(hands, "Обводка", "Outline", () -> c.handOutline, () -> c.handOutline = !c.handOutline);
		toggle(hands, "Заливка", "Fill", () -> c.handFill, () -> c.handFill = !c.handFill);
		toggle(hands, "Пульсация", "Pulse", () -> c.handPulse, () -> c.handPulse = !c.handPulse);
		choice(hands, "Цвет", "Color", Hands.COLORS_RU, Hands.COLORS_EN, () -> c.handColor, v -> c.handColor = v);

		Module opt = add(UTILITY, "Оптимизация", "Optimization", () -> c.optimization, () -> c.optimization = !c.optimization,
				new Slider("Дальность мобов", "Mob range", 16, 96, () -> c.mobDistance, v -> c.mobDistance = Math.round(v)));
		toggle(opt, "Режим «Слабый ПК»", "Low-end PC preset", null, ClickGui::lowPreset);
		toggle(opt, "Буст настроек игры", "Boost game settings", null, Boost::apply);
		toggle(opt, "Вернуть настройки игры", "Restore game settings", null, Boost::restore);
		toggle(opt, "Скрыть дальний лут и опыт", "Hide far items and XP", () -> c.noFarItems, () -> c.noFarItems = !c.noFarItems);
		toggle(opt, "Скрыть картины", "Hide paintings", () -> c.noPaintings, () -> c.noPaintings = !c.noPaintings);
		toggle(opt, "Убрать частицы", "No particles", () -> c.noParticles, () -> c.noParticles = !c.noParticles);
		toggle(opt, "Без частиц ломания", "No break particles", () -> c.noBreakParticles, () -> c.noBreakParticles = !c.noBreakParticles);
		toggle(opt, "Без дождя и снега", "No rain and snow", () -> c.noWeather, () -> c.noWeather = !c.noWeather);
		toggle(opt, "Без облаков", "No clouds", () -> c.noClouds, () -> c.noClouds = !c.noClouds);
		toggle(opt, "Скрыть стойки и рамки", "Hide stands and frames", () -> c.noStands, () -> c.noStands = !c.noStands);
		toggle(opt, "Скрыть дальних мобов", "Hide far mobs", () -> c.noFarMobs, () -> c.noFarMobs = !c.noFarMobs);

		Module rem = add(UTILITY, "Убрать с экрана", "Removals", () -> c.removals, () -> c.removals = !c.removals);
		toggle(rem, "Огонь", "Fire", () -> c.noFire, () -> c.noFire = !c.noFire);
		toggle(rem, "Вода", "Water", () -> c.noWater, () -> c.noWater = !c.noWater);
		toggle(rem, "Тыква и виньетка", "Pumpkin and vignette", () -> c.noOverlays, () -> c.noOverlays = !c.noOverlays);
		toggle(rem, "Таблица справа", "Scoreboard", () -> c.noScoreboard, () -> c.noScoreboard = !c.noScoreboard);
		toggle(rem, "Боссбар", "Boss bar", () -> c.noBossbar, () -> c.noBossbar = !c.noBossbar);
		toggle(rem, "Значки эффектов", "Effect icons", () -> c.noEffectIcons, () -> c.noEffectIcons = !c.noEffectIcons);
		toggle(rem, "Тряска при уроне", "Hurt shake", () -> c.noHurtCam, () -> c.noHurtCam = !c.noHurtCam);

		// редактор своей темы: палитра и HEX для выбранного из трёх цветов
		editor = new Module(THEME, "", "", null, () -> {}, new ArrayList<>());
		editor.picker = true;
		editor.hex = new Hex(() -> slot == 0 ? c.customA : slot == 1 ? c.customB : c.customC, v -> {
			if (slot == 0) c.customA = v;
			else if (slot == 1) c.customB = v;
			else c.customC = v;
			c.theme = "custom";
		});
		modules.add(editor);

		add(INTERFACE, "Язык: Русский", "Language: English", null, () -> c.english = !c.english);
		add(INTERFACE, "Своё главное меню", "Custom main menu", () -> c.customMenu, () -> {
			c.customMenu = !c.customMenu;
			NightTitle.useVanilla = false;
		});
		add(COSMETICS, "Гардероб крыльев", "Wing wardrobe", null, () -> openWings());
		Module menus = add(INTERFACE, "Вид меню", "Menu style", null, () -> {});
		choice(menus, "Вид", "Style", new String[]{"Основное", "Две колонки"}, new String[]{"Main", "Two columns"},
				() -> Math.min(1, c.guiStyle), v -> {
					c.guiStyle = v;
					Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(open()));
				});
		add(INTERFACE, "Общая косметика", "Shared cosmetics", () -> c.sync, () -> c.sync = !c.sync);
		add(INTERFACE, "Интро при входе", "Join intro", () -> c.intro, () -> c.intro = !c.intro);
		add(INTERFACE, "Свой шрифт на HUD", "Custom HUD font", () -> c.hudFont, () -> c.hudFont = !c.hudFont);
		add(INTERFACE, "Производительность", "Performance", null, () -> Minecraft.getInstance().setScreen(new Perf.Panel(false)));
		add(INTERFACE, "Редактировать HUD", "Edit HUD", null, () -> Minecraft.getInstance().setScreen(new HudEditor()));
		add(INTERFACE, "Сбросить HUD", "Reset HUD", null, () -> {
			c.positions.clear();
			c.sizes.clear();
			c.hudScale = 1;
		});
		Module look = add(INTERFACE, "Внешний вид", "Appearance", null, () -> {},
				new Slider("Прозрачность меню", "Menu opacity", 0.25f, 1, () -> c.menuAlpha, v -> c.menuAlpha = v),
				new Slider("Размер меню", "Menu size", 0.7f, 1.5f, () -> c.menuScale, v -> c.menuScale = v),
				new Slider("Размер HUD", "HUD size", 0.5f, 1.5f, () -> c.hudScale, v -> c.hudScale = v),
				new Slider("Фон HUD", "HUD background", 0.1f, 1, () -> c.hudAlpha, v -> c.hudAlpha = v),
				new Slider("Углы HUD", "Corners", 0, 12, () -> c.hudRound, v -> c.hudRound = Math.round(v)));

		Module esp = add(VISUALS, "Target ESP", "Target ESP", () -> c.targetEsp, () -> c.targetEsp = !c.targetEsp);
		String[] styles = {"Circle", "Ghost", "Nexor", "Hologram", "Lightning", "Chains", "Shards", "Halo", "Double Seal", "Scan"};
		choice(esp, "Стиль", "Style", styles, styles, TargetEsp::style, v -> c.espStyle = v);
		BooleanSupplier ghost = () -> TargetEsp.style() == TargetEsp.GHOST, holo = () -> TargetEsp.style() == TargetEsp.HOLOGRAM;
		when(esp, holo, "Hologram Mode: Bottom", "Hologram Mode: Bottom", () -> !c.espHoloDual, () -> c.espHoloDual = false);
		when(esp, holo, "Hologram Mode: Dual", "Hologram Mode: Dual", () -> c.espHoloDual, () -> c.espHoloDual = true);
		when(esp, ghost, "Ghost: красить в цвет ESP", "Ghost: use ESP color", () -> c.espGhostTheme, () -> c.espGhostTheme = !c.espGhostTheme);
		toggle(esp, "Цвет темы (Theme Sync)", "Theme Sync", () -> c.espThemeSync, () -> c.espThemeSync = !c.espThemeSync);
		BooleanSupplier custom = () -> !c.espThemeSync;
		when(esp, custom, "RGB перелив", "RGB cycle", () -> c.espRainbow, () -> c.espRainbow = !c.espRainbow);
		List<Slider> espSliders = new ArrayList<>();
		espSliders.add(only(ghost, new Slider("Длина хвоста", "Trail length", 0.4f, 2, () -> c.espTrail, v -> c.espTrail = v)));
		espSliders.add(only(() -> TargetEsp.style() == TargetEsp.SHARDS, new Slider("Осколки (Shard Amount)", "Shard Amount", 4, 18, () -> c.espShards, v -> c.espShards = Math.round(v))));
		espSliders.add(only(() -> TargetEsp.style() == TargetEsp.LIGHTNING, new Slider("Молнии", "Bolts", 2, 6, () -> c.espBolts, v -> c.espBolts = Math.round(v))));
		espSliders.add(only(() -> TargetEsp.style() == TargetEsp.CHAINS, new Slider("Размер звеньев", "Link size", 0.7f, 1.6f, () -> c.espLink, v -> c.espLink = v)));
		espSliders.add(only(() -> TargetEsp.style() == TargetEsp.HALO, new Slider("Высота нимба", "Halo height", 0.1f, 0.8f, () -> c.espHaloHeight, v -> c.espHaloHeight = v)));
		espSliders.add(new Slider("Размер", "Size", 0.6f, 1.8f, () -> c.espSize, v -> c.espSize = v));
		espSliders.add(new Slider("Прозрачность", "Opacity", 0.2f, 1, () -> c.espAlpha, v -> c.espAlpha = v));
		espSliders.add(new Slider("Толщина", "Thickness", 1, 8, () -> c.espWidth, v -> c.espWidth = v));
		espSliders.add(new Slider("Свечение", "Glow", 0, 1, () -> c.espGlow, v -> c.espGlow = v));
		espSliders.add(new Slider("Скорость", "Speed", 0.2f, 3, () -> c.espSpeed, v -> c.espSpeed = v));
		esp.sliders.addAll(espSliders);
		esp.picker = true;
		esp.hex = new Hex(() -> c.espColor, v -> c.espColor = v);
		// палитра и HEX видны только со своим цветом
		only(custom, esp);

		Module sky = add(WORLD, "Небо", "Sky", () -> c.sky, () -> c.sky = !c.sky,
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

		Module fog = add(WORLD, "Туман", "Fog", () -> c.fog, () -> c.fog = !c.fog,
				new Slider("Дальность", "Distance", 24, 384, () -> c.fogDistance, v -> c.fogDistance = Math.round(v)));

		Module swing = add(VISUALS, "Анимация удара", "Swing animation", () -> c.swing, () -> c.swing = !c.swing,
				new Slider("Сила", "Strength", 0.3f, 1.5f, () -> c.swingPower, v -> c.swingPower = v),
				new Slider("Размер предмета", "Item size", 0.6f, 1.4f, () -> c.swingSize, v -> c.swingSize = v),
				new Slider("Длительность удара", "Swing time", 0.15f, 0.8f, () -> c.swingTime, v -> c.swingTime = v));
		choice(swing, "Вид", "Type", new String[]{"Как в 1.7", "Свайп", "Удар сверху", "Широкий взмах", "Укол", "Вращение", "Smooth"},
				new String[]{"1.7", "Swipe", "Overhead", "Wide sweep", "Stab", "Spin", "Smooth"}, () -> c.swingStyle, v -> c.swingStyle = v);

		Module wings = add(COSMETICS, "Крылья", "Wings", () -> c.wings, () -> c.wings = !c.wings,
				new Slider("Размер", "Size", 0.6f, 1.6f, () -> c.wingSize, v -> c.wingSize = v),
				new Slider("Скорость взмаха", "Flap speed", 0, 2.5f, () -> c.wingSpeed, v -> c.wingSpeed = v),
				new Slider("Размах", "Flap amount", 0, 1.8f, () -> c.wingFlap, v -> c.wingFlap = v),
				new Slider("Плотность", "Opacity", 0.2f, 1, () -> c.wingAlpha, v -> c.wingAlpha = v));
		toggle(wings, "Выбрать крылья", "Choose wings", null, () -> openWings());
		toggle(wings, "Свой цвет крыльев", "Own wing color", () -> c.wingOwnColor, () -> c.wingOwnColor = !c.wingOwnColor);
		wings.hex = new Hex(() -> c.wingColor, v -> c.wingColor = v);

		Module zoom = add(UTILITY, "Зум", "Zoom", () -> c.zoom, () -> c.zoom = !c.zoom,
				new Slider("Кратность", "Level", 2, 10, () -> c.zoomLevel, v -> c.zoomLevel = v));
		toggle(zoom, "Плавное приближение", "Smooth zoom", () -> c.zoomSmooth, () -> c.zoomSmooth = !c.zoomSmooth);
		toggle(zoom, "Плавная камера", "Cinematic camera", () -> c.zoomCinematic, () -> c.zoomCinematic = !c.zoomCinematic);

		Module chunks = add(WORLD, "Chunk Animator", "Chunk Animator", () -> c.chunkAnimator, () -> c.chunkAnimator = !c.chunkAnimator,
				new Slider("Длительность (сек)", "Duration (s)", 0.3f, 3, () -> c.chunkTime, v -> c.chunkTime = v),
				new Slider("Высота падения", "Drop height", 8, 64, () -> c.chunkHeight, v -> c.chunkHeight = Math.round(v)));
		chunks.aboutRu = "Чанки падают сверху";
		chunks.aboutEn = "Chunks drop from above";
		Module physics = add(WORLD, "Item Physics", "Item Physics", () -> c.itemPhysics, () -> c.itemPhysics = !c.itemPhysics,
				new Slider("Скорость кувырка", "Tumble speed", 0, 3, () -> c.itemSpin, v -> c.itemSpin = v));
		physics.aboutRu = "Предметы лежат на полу";
		physics.aboutEn = "Items lie on the ground";

		Module freeCam = add(UTILITY, "Free Look", "Free Look", () -> c.freeLook, () -> c.freeLook = !c.freeLook,
				new Slider("Дистанция", "Distance", 1, 12, () -> c.freeLookDistance, v -> c.freeLookDistance = v),
				new Slider("Плавность", "Smoothness", 0, 100, () -> c.freeLookSmooth, v -> c.freeLookSmooth = v),
				new Slider("Скорость отлёта", "Fly-out speed", 10, 100, () -> c.freeLookFlyOut, v -> c.freeLookFlyOut = v));
		choice(freeCam, "Режим", "Mode", new String[]{"Удерживать", "Переключать"}, new String[]{"Hold", "Toggle"},
				() -> c.freeLookMode, v -> c.freeLookMode = v);
		toggle(freeCam, "Смотреть спереди", "Start in front", () -> c.freeLookView == 1, () -> c.freeLookView = 1 - c.freeLookView);
		toggle(freeCam, "Инвертировать Y", "Invert Y", () -> c.freeLookInvert, () -> c.freeLookInvert = !c.freeLookInvert);
		toggle(freeCam, "Колесо меняет дистанцию", "Wheel zoom", () -> c.freeLookScroll, () -> c.freeLookScroll = !c.freeLookScroll);
		freeCam.aboutRu = "Левый Alt — осмотреться";
		freeCam.aboutEn = "Left Alt to look around";

		Module noDamage = add(UTILITY, "No Friend Damage", "No Friend Damage", () -> c.noFriendDamage,
				() -> c.noFriendDamage = !c.noFriendDamage);
		noDamage.aboutRu = "Нельзя ударить друга";
		noDamage.aboutEn = "Can't hit friends";

		friendAdder = add(FRIENDS, "Добавить друга", "Add friend", null, () -> {});
		friendAdder.aboutRu = "Впиши ник и нажми кнопку";
		friendAdder.aboutEn = "Type a nick, press the button";
		friendAdder.hex = new Hex(() -> newFriend, v -> newFriend = v, true);
		toggle(friendAdder, "Добавить", "Add", null, () -> {
			if (Friends.add(newFriend)) {
				Tools.note(Lang.t("Друг добавлен: ", "Friend added: ") + newFriend.trim(), true);
				newFriend = "";
				if (friendAdder.box != null) friendAdder.box.setValue("");
				refreshFriends();
			} else {
				Tools.note(Lang.t("Пустой ник или уже в друзьях", "Empty nick or already a friend"), false);
			}
		});
		refreshFriends();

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

		// Target ESP — первым в Visuals
		modules.remove(esp);
		modules.add(0, esp);

		Module shader = add(VISUALS, "Shader Sky", "Shader Sky", () -> c.shaderSky, () -> c.shaderSky = !c.shaderSky,
				new Slider("Градиент", "Gradient", 0, 1, () -> c.ssGradient, v -> c.ssGradient = v),
				new Slider("Яркость", "Brightness", 0.3f, 1.8f, () -> c.ssBright, v -> c.ssBright = v),
				new Slider("Насыщенность", "Saturation", 0, 2, () -> c.ssSat, v -> c.ssSat = v),
				new Slider("Свечение", "Glow", 0, 1.5f, () -> c.ssGlow, v -> c.ssGlow = v),
				new Slider("Скорость", "Speed", 0, 4, () -> c.ssSpeed, v -> c.ssSpeed = v),
				new Slider("Количество звёзд", "Star count", 0, 1, () -> c.ssStars, v -> c.ssStars = v),
				new Slider("Яркость звёзд", "Star opacity", 0, 1, () -> c.ssStarAlpha, v -> c.ssStarAlpha = v),
				new Slider("Облака и туман", "Clouds and nebula", 0, 1, () -> c.ssCloud, v -> c.ssCloud = v));
		shader.sliders.add(only(() -> c.ssPreset == 3, new Slider("Сияние", "Aurora", 0, 1, () -> c.ssAurora, v -> c.ssAurora = v)));
		shader.sliders.add(new Slider("Непрозрачность неба", "Sky opacity", 0.1f, 1, () -> c.ssOpacity, v -> c.ssOpacity = v));
		choice(shader, "Пресет", "Preset", ShaderSky.NAMES, ShaderSky.NAMES, () -> c.ssPreset, ShaderSky::select);
		toggle(shader, "Цвет темы (Theme Sync)", "Theme Sync", () -> c.ssThemeSync, () -> c.ssThemeSync = !c.ssThemeSync);
		toggle(shader, "Туман в цвет неба", "Match fog to sky", () -> c.ssFog, () -> c.ssFog = !c.ssFog);
		shader.hex = only(() -> !c.ssThemeSync, new Hex(() -> c.ssColorA, v -> c.ssColorA = v));
		shader.hex2 = only(() -> !c.ssThemeSync, new Hex(() -> c.ssColorB, v -> c.ssColorB = v));

		// самая последняя в Visuals
		Module fresh = add(VISUALS, "Jump Circle New", "Jump Circle New", () -> c.jcNew, () -> c.jcNew = !c.jcNew,
				new Slider("Скорость", "Speed", 0.3f, 3, () -> c.jcnSpeed, v -> c.jcnSpeed = v),
				new Slider("Свечение", "Glow", 0, 1, () -> c.jcnGlow, v -> c.jcnGlow = v),
				new Slider("Размер", "Size", 0.6f, 3, () -> c.jcnSize, v -> c.jcnSize = v),
				new Slider("Прозрачность", "Opacity", 0.2f, 1, () -> c.jcnAlpha, v -> c.jcnAlpha = v));
		choice(fresh, "Эффект", "Effect",
				new String[]{"Неон", "Двойная волна", "Надпись", "Снег", "Кристаллы", "Энергия", "Воронка", "Руны", "Frost", "Ice Rose"},
				new String[]{"Neon", "Double wave", "Text", "Snow", "Crystal", "Energy", "Vortex", "Runes", "Frost", "Ice Rose"},
				() -> c.jcnStyle, v -> c.jcnStyle = v);
		toggle(fresh, "Цвет темы (Theme Sync)", "Theme Sync", () -> c.jcnThemeSync, () -> c.jcnThemeSync = !c.jcnThemeSync);
		toggle(fresh, "Ровный круг (не лезть на блоки)", "Flat ring", () -> c.jcnFlatRing, () -> c.jcnFlatRing = !c.jcnFlatRing);
		toggle(fresh, "Лёд голубой (Frost, Ice Rose)", "Blue ice", () -> c.jcnIce, () -> c.jcnIce = !c.jcnIce);
		fresh.hex = only(() -> !c.jcnThemeSync, new Hex(() -> c.jcnColor, v -> c.jcnColor = v));
		Module hitTint = add(VISUALS, "Hit Color", "Hit Color", () -> c.hitColor, () -> c.hitColor = !c.hitColor,
				new Slider("Сила цвета", "Strength", 0.1f, 0.9f, () -> c.hitColorPower, v -> c.hitColorPower = v));
		toggle(hitTint, "Цвет темы", "Theme color", () -> c.hitColorTheme, () -> c.hitColorTheme = !c.hitColorTheme);
		hitTint.hex = only(() -> !c.hitColorTheme, new Hex(() -> c.hitColorHex, v -> c.hitColorHex = v));
		describe("Hit Color", "Цвет вспышки при уроне", "Color of the damage flash");
		Module kill = add(VISUALS, "Kill Effect", "Kill Effect", () -> c.killEffect, () -> c.killEffect = !c.killEffect,
				new Slider("Размер", "Size", 0.5f, 2, () -> c.keSize, v -> c.keSize = v),
				new Slider("Скорость", "Speed", 0.3f, 2.5f, () -> c.keSpeed, v -> c.keSpeed = v),
				new Slider("Количество частиц", "Particles", 8, 80, () -> c.keCount, v -> c.keCount = Math.round(v)),
				new Slider("Свечение", "Glow", 0, 1, () -> c.keGlow, v -> c.keGlow = v),
				new Slider("Длительность (сек)", "Duration (s)", 0.5f, 5, () -> c.keDuration, v -> c.keDuration = v),
				new Slider("Прозрачность", "Opacity", 0.2f, 1, () -> c.keAlpha, v -> c.keAlpha = v));
		choice(kill, "Эффект", "Effect", KillShapes.NAMES, KillShapes.NAMES,
				() -> Math.max(0, KillShapes.menuIndex(c.keStyle)), v -> c.keStyle = KillShapes.STYLES[v]);
		String[] ghostRu = {"Призрак: Цветной", "Призрак: Белый", "Призрак: Космо"};
		String[] ghostEn = {"Ghost: Colored", "Ghost: White", "Ghost: Cosmic"};
		for (int i = 0; i < ghostRu.length; i++) {
			int kind = i;
			when(kill, () -> c.keStyle == KillShapes.GHOST || c.keStyle == KillShapes.BLACK_HOLE, ghostRu[i], ghostEn[i], () -> c.keGhost == kind, () -> c.keGhost = kind);
		}
		when(kill, () -> c.keStyle == KillShapes.FALL, "Отлетает голова", "Head flies off", () -> c.keHead, () -> c.keHead = !c.keHead);
		String[] beamRu = {"Луч: Фиолетовый", "Луч: Зелёный", "Луч: Голубой", "Луч: Красный"};
		String[] beamEn = {"Beam: Violet", "Beam: Green", "Beam: Blue", "Beam: Red"};
		for (int i = 0; i < beamRu.length; i++) {
			int beam = i;
			when(kill, () -> c.keStyle == KillShapes.UFO, beamRu[i], beamEn[i], () -> c.keUfoColor == beam, () -> c.keUfoColor = beam);
		}
		when(kill, () -> c.keStyle != KillShapes.UFO, "Цвет темы (Theme Sync)", "Theme Sync", () -> c.keThemeSync, () -> c.keThemeSync = !c.keThemeSync);
		toggle(kill, "Показать пример", "Preview", null, KillEffect::preview);
		kill.hex = only(() -> !c.keThemeSync && c.keStyle != KillShapes.UFO, new Hex(() -> c.keColorA, v -> c.keColorA = v));
		kill.hex2 = only(() -> !c.keThemeSync && c.keStyle != KillShapes.UFO, new Hex(() -> c.keColorB, v -> c.keColorB = v));
		Module aspect = add(VISUALS, "Aspect Ratio", "Aspect Ratio", () -> c.aspect, () -> c.aspect = !c.aspect,
				only(() -> c.aspectMode == Aspect.NAMES.length,
						new Slider("Своё значение", "Custom value", 0.8f, 2.5f, () -> c.aspectValue, v -> c.aspectValue = v)));
		String[] ratiosRu = java.util.Arrays.copyOf(Aspect.NAMES, Aspect.NAMES.length + 1);
		String[] ratiosEn = ratiosRu.clone();
		ratiosRu[Aspect.NAMES.length] = "Своё";
		ratiosEn[Aspect.NAMES.length] = "Custom";
		choice(aspect, "Формат", "Ratio", ratiosRu, ratiosEn, () -> c.aspectMode, v -> c.aspectMode = v);
		describe("Aspect Ratio", "Растянутая картинка", "Stretched view");
		Module fake = add(UTILITY, "Fake Player", "Fake Player", () -> c.fakePlayer, () -> c.fakePlayer = !c.fakePlayer);
		toggle(fake, "Ходит по кругу", "Walks in a circle", () -> c.fakeWalk, () -> c.fakeWalk = !c.fakeWalk);
		toggle(fake, "Моя косметика на нём", "Wears my cosmetics", () -> c.fakeLook, () -> c.fakeLook = !c.fakeLook);
		toggle(fake, "Переставить перед собой", "Move in front of me", null, FakePlayer::place);
		describe("Fake Player", "Манекен для настройки", "Test dummy");
		add(UTILITY, "Sprint", "Sprint", () -> c.sprint, () -> c.sprint = !c.sprint);
		describe("Sprint", "Бежит сам", "Auto sprint");
		Module inv = add(INTERFACE, "Инвентарь HUD", "Inventory HUD", () -> c.inventoryHud, () -> c.inventoryHud = !c.inventoryHud);
		choice(inv, "Вид", "Style", new String[]{"HUD", "ClickGUI"}, new String[]{"HUD", "ClickGUI"},
				() -> c.inventoryStyle, v -> c.inventoryStyle = v);
		toggle(inv, "Прятать пустой", "Hide when empty", () -> c.inventoryHideEmpty, () -> c.inventoryHideEmpty = !c.inventoryHideEmpty);
		describe("Inventory HUD", "Инвентарь на экране", "Inventory on screen");
		// короткие подписи на карточках
		describe("Kill Effect", "Эффект при убийстве", "Effect on a kill");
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
		describe("Shader Sky", "Своё живое небо", "Animated shader sky");
		describe("Jump Circle New", "Круг по блокам", "Ring that follows blocks");
		describe("Jump Circle Old", "Круг под прыжком", "Ring under a jump");
		describe("Trails", "Виден от 3 лица", "Third person only");
		describe("Ghost", "Копии позади, от 3 лица", "Afterimages, third person");
		describe("Fireflies", "Огоньки вокруг тебя", "Glowing dots around");
		describe("Gamma", "Светло в темноте", "Fullbright");
		describe("Hitboxes", "Свой вид хитбоксов", "Custom hitbox look");
		describe("China hat", "Шляпа над головой", "Hat over your head");
		describe("Halo", "Кольцо над головой", "Ring over your head");
		describe("Crosshair", "Свой крестик", "Custom crosshair");
		describe("Block outline", "Рамка вокруг блока", "Frame around a block");
		describe("Hands", "Свечение и обводка руки", "Hand glow and outline");
		describe("Hand position", "Где держать предмет", "Where the item sits");
		describe("Optimization", "Больше FPS", "More FPS");
		describe("Removals", "Убрать лишнее", "Hide clutter");
		describe("Rainbow", "Цвет переливается", "Cycling color");
		describe("Custom color (HEX)", "Цвет меню и HUD", "Menu and HUD color");
		describe("Language: English", "Сменить язык", "Change language");
		describe("Custom main menu", "Фон и кнопки NightMareVisuals", "NightMareVisuals title screen");
		describe("Join intro", "Заставка на сервере", "Splash on join");
		describe("Edit HUD", "Двигать элементы", "Move elements");
		describe("Reset HUD", "Позиции и размеры", "Positions and sizes");
		describe("Appearance", "Размеры и прозрачность", "Sizes and opacity");

		add(UTILITY, "Discord Activity", "Discord Activity", () -> c.discord, () -> c.discord = !c.discord);
		describe("Discord Activity", "Статус игры в Discord", "Show your game in Discord");
		Module shulker = add(UTILITY, "Shulker Preview", "Shulker Preview", () -> c.shulkerPreview,
				() -> c.shulkerPreview = !c.shulkerPreview);
		choice(shulker, "Клавиша окна", "Window key", new String[]{"V", "R", "G", "Y"},
				new String[]{"V", "R", "G", "Y"}, () -> c.shulkerKey, v -> c.shulkerKey = v);
		describe("Shulker Preview", "Что лежит в шалкере", "See what is inside a shulker");
		knifeSound = add(COSMETICS, "Звуки ножей", "Knife sounds", null, () -> {},
				new Slider("Громкость", "Volume", 0, 1, () -> c.knifeVolume, v -> c.knifeVolume = v));
		toggle(knifeSound, "Звуки ножей", "Enable Knife Sounds", () -> c.knifeSounds, () -> c.knifeSounds = !c.knifeSounds);
		toggle(knifeSound, "Доставание", "Draw Sound", () -> c.knifeDraw, () -> c.knifeDraw = !c.knifeDraw);
		toggle(knifeSound, "Убирание", "Sheath Sound", () -> c.knifeSheath, () -> c.knifeSheath = !c.knifeSheath);
		toggle(knifeSound, "Взмах", "Slash Sound", () -> c.knifeSlash, () -> c.knifeSlash = !c.knifeSlash);
		toggle(knifeSound, "Осмотр", "Inspect Sound", () -> c.knifeInspect, () -> c.knifeInspect = !c.knifeInspect);
		choice(knifeSound, "Клавиша осмотра", "Inspect key", new String[]{"V", "R", "G", "Y"},
				new String[]{"V", "R", "G", "Y"}, () -> c.inspectKey, v -> c.inspectKey = v);
		// описания для остальных функций
		describe("Low health", "Предупреждает о низком HP", "Warns when health is low");
		describe("Cooldowns", "Перезарядка предметов", "Item cooldowns");
		describe("Totem effect", "Эффект при сносе тотема", "Effect on totem pop");
		describe("Hit sound", "Свой звук попадания", "Custom hit sound");
		describe("Kill sound", "Свой звук убийства", "Custom kill sound");
		describe("Notifications", "Сообщения о событиях", "Event pop-ups");
		describe("Item counter", "Сколько важных предметов", "Counts key items");
		describe("Armor warning", "Броня скоро сломается", "Armor is about to break");
		describe("CPS", "Клики в секунду", "Clicks per second");
		describe("Hit Marker", "Отметка попадания", "Marks your hits");
		describe("Cape", "Плащ за спиной", "Cape on your back");
		describe("Wing wardrobe", "Выбор крыльев", "Pick your wings");
		describe("Menu style", "Два вида меню", "Two menu layouts");
		describe("Shared cosmetics", "Видно косметику друг друга", "See each other's cosmetics");
		describe("Custom HUD font", "Свой шрифт на экране", "Own HUD font");
		describe("Performance", "Что и сколько тратит FPS", "What costs FPS");
		describe("Knife sounds", "Звуки при взмахе и осмотре", "Swing and inspect sounds");
	}

	private Module add(int cat, String ru, String en, BooleanSupplier on, Runnable click, Slider... sliders) {
		Module m = new Module(cat, ru, en, on, click, new ArrayList<>(List.of(sliders)));
		modules.add(m);
		return m;
	}

	private void toggle(Module m, String ru, String en, BooleanSupplier get, Runnable flip) {
		m.toggles.add(new Toggle(ru, en, get, flip));
	}

	private void refreshFriends() {
		modules.removeIf(m -> m.category == FRIENDS && m != friendAdder);
		for (String name : Friends.list()) {
			Module friend = add(FRIENDS, name, name, null, () -> {});
			friend.aboutRu = "Друг";
			friend.aboutEn = "Friend";
			toggle(friend, "Удалить из друзей", "Remove friend", null, () -> {
				Friends.remove(name);
				refreshFriends();
			});
		}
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
		Module m = pickModule;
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
		c.noFarItems = c.noPaintings = c.noFarMobs = true;
		c.shaderSky = false;
		c.trail = c.trailNew = c.fireflies = c.hitParticles = false;
		Minecraft mc = Minecraft.getInstance();
		mc.options.entityShadows().set(false);
		mc.options.renderDistance().set(6);
		mc.options.save();
	}

	private EditBox hexBox(Hex hex) {
		EditBox box = new EditBox(font, 0, 0, 70, 14, Component.literal("HEX"));
		box.setMaxLength(hex.text() ? 24 : 7);
		box.setValue(hex.get().get());
		box.setResponder(text -> {
			if (hex.text()) hex.set().accept(text);
			else if (text.matches("#?[0-9a-fA-F]{6}")) hex.set().accept(text.startsWith("#") ? text : "#" + text);
		});
		box.visible = false;
		addWidget(box);
		return box;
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
			if (m.hex != null) m.box = hexBox(m.hex);
			if (m.hex2 != null) m.box2 = hexBox(m.hex2);
		}
	}

	/** Размер меню из настроек, но не больше, чем влезает в экран. */
	private void fitScale() {
		float fit = Math.min((width - 8f) / W, (height - 8f) / H);
		float wanted = Math.min(Config.INSTANCE.menuScale, fit);
		float snapped = Ui.snap(wanted);
		// округляем только вниз, чтобы меню не вылезло за экран
		scale = snapped <= fit ? snapped : snapped - 0.25f / (float) minecraft.getWindow().getGuiScale();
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
		// меню не уезжает за экран целиком: шапку всегда можно схватить
		float x = (width - W * zoom()) / 2 + Config.INSTANCE.menuX;
		return Math.max(60 - W * zoom(), Math.min(x, width - 60));
	}

	private float originY() {
		float y = (height - H * zoom()) / 2 + Config.INSTANCE.menuY;
		return Math.max(0, Math.min(y, height - HEAD * zoom())) + 14 * (1 - ease(opening));
	}

	/** Координаты мыши внутри окна меню. */
	private double localX(double screenX) {
		return (screenX - originX()) / zoom();
	}

	private double localY(double screenY) {
		return (screenY - originY()) / zoom();
	}

	private void mode(Module m, String name, String[] names, Supplier<Integer> get, Consumer<Integer> set) {
		m.modeName = name;
		for (int i = 0; i < names.length; i++) {
			int index = i;
			m.modes.add(new Toggle(names[i], names[i], () -> get.get() == index, () -> set.accept(index)));
		}
	}

	/** Что показывать: вкладка или результаты поиска. */
	private boolean shown(Module m) {
		if (m == editor || m == knifeSound) return false;
		// крылья и гардероб есть во вкладке «Крылья», в «Основном» они не нужны
		if (query.isBlank() && m.category == COSMETICS && (m.en.equals("Wings") || m.en.equals("Wing wardrobe"))) return false;
		if (query.isBlank()) return m.category == category;
		StringBuilder text = new StringBuilder(m.ru + " " + m.en + " " + m.aboutRu + " " + m.aboutEn);
		for (Toggle t : m.toggles) text.append(' ').append(t.ru).append(' ').append(t.en);
		for (Toggle t : m.choices) text.append(' ').append(t.ru).append(' ').append(t.en);
		if (m.modeName != null) text.append(' ').append(m.modeName);
		return text.toString().toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT));
	}

	private List<Module> visible() {
		List<Module> list = new ArrayList<>();
		for (Module m : modules) if (shown(m)) list.add(m);
		return list;
	}

	private static String key(Module m) {
		return m.category + ":" + m.en;
	}

	private Module popupModule() {
		if (popupKey == null) return null;
		for (Module m : modules) if (key(m).equals(popupKey)) return m;
		return null;
	}

	private void openPopup(Module m) {
		// повторный ПКМ по той же функции закрывает настройки
		if (key(m).equals(popupKey)) {
			popupKey = null;
			OPENED.clear();
			return;
		}
		popupKey = key(m);
		OPENED.clear();
		popScroll = 0;
		popShow = 0;
	}

	private void clampScroll() {
		scroll = Math.max(0, Math.min(scroll, contentHeight() - contentView()));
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
		g.blit(RenderPipelines.GUI_TEXTURED, ICONS, x, y, index * 64, 0, size, size, 64, 64, 1280, 384, color);
	}

	/** Обрезает по ширине: заголовки меряются жирным шрифтом. */
	private static String fit(String text, int max) {
		if (Ui.titleWidth(text) <= max) return text;
		while (!text.isEmpty() && Ui.titleWidth(text + "..") > max) text = text.substring(0, text.length() - 1);
		return text + "..";
	}

	private static void small(GuiGraphics g, String text, int x, int y, int max, int color) {
		if (Ui.smallWidth(text) > max) {
			while (!text.isEmpty() && Ui.smallWidth(text + "..") > max) text = text.substring(0, text.length() - 1);
			text += "..";
		}
		Ui.small(g, text, x, y, color);
	}

	/** Поле ввода рисуем сами, чтобы и набранный текст был тем же шрифтом. */
	private static void field(GuiGraphics g, EditBox box, int color) {
		String value = box.getValue();
		Ui.text(g, value, box.getX(), box.getY(), color);
		if (box.isFocused() && System.currentTimeMillis() / 500 % 2 == 0) {
			int at = box.getX() + Ui.width(value.substring(0, Math.min(value.length(), box.getCursorPosition())));
			g.fill(at, box.getY() - 1, at + 1, box.getY() + 9, color);
		}
	}

	private static void pill(GuiGraphics g, int x, int y, float on, int accent) {
		Ui.gradient(g, x, y, 22, 11, 6, Ui.mix(0xFF30303D, accent, on),
				Ui.mix(0xFF30303D, 0xFF000000 | Config.INSTANCE.rgb2(), on));
		Ui.round(g, x + 2 + Math.round(11 * on), y + 2, 7, 7, 4, 0xFFFFFFFF);
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		long now = System.currentTimeMillis();
		frame = Math.min(0.05f, (now - lastFrame) / 1000f);
		lastFrame = now;
		opening = Math.min(1, opening + frame / 0.22f);
		listSlide = Math.min(1, listSlide + frame / 0.2f);
		popShow = Math.min(1, popShow + frame / 0.16f);
		// пока тянут ползунок, размер меню не меняем, иначе он убегает из-под мыши
		if (dragging == null) fitScale();

		int mx = (int) localX(mouseX), my = (int) localY(mouseY);
		int accent = Config.INSTANCE.argb(255);
		float ox = originX(), oy = originY(), zoom = zoom();
		search.visible = true;
		for (Module m : modules) {
			if (m.box != null) m.box.visible = false;
			if (m.box2 != null) m.box2.visible = false;
		}

		g.pose().pushMatrix();
		g.pose().translate(ox, oy);
		g.pose().scale(zoom);
		int panel = bg(Ui.mix(0xFF101015, 0xFF000000 | Config.INSTANCE.rgb(), 0.05f));
		Ui.round(g, 0, 0, SIDE - 6, H, 10, panel);
		if (wide()) Ui.round(g, SIDE, 0, W - SIDE, H, 10, panel);
		else Ui.round(g, LIST_X, LIST_Y, LIST_W, H - LIST_Y, 10, panel);
		sidebar(g, mx, my, accent);
		header(g, mouseX, mouseY, delta, accent);
		g.pose().popMatrix();

		if (category == THEME) {
			themes(g, ox, oy, zoom, mx, my, mouseX, mouseY, delta);
		} else if (category == CONFIGS && query.isBlank()) {
			configs(g, ox, oy, zoom, mx, my);
		} else {
			if (weaponsOpen() && cosTab == WINGS) wingGrid(g, ox, oy, zoom, mx, my, accent);
			else if (weaponsOpen()) weaponGrid(g, ox, oy, zoom, mx, my, accent);
			else cards(g, ox, oy, zoom, mx, my, accent);
			if (cosmeticsOpen()) weaponTabs(g, ox, oy, zoom, mx, my, accent);
		}
		if (showPreview()) preview(g, ox, oy, zoom);
		popup(g, zoom, mouseX, mouseY, delta, accent);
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

	/** Широкая страница (темы и конфиги) вместо узкого списка. */
	private boolean wide() {
		return category == THEME || category == CONFIGS && query.isBlank();
	}

	/** Строка списка: функция и её y от начала списка. */
	private record Row(Module module, int y) {}

	private List<Row> rows() {
		List<Module> list = visible();
		list.sort((a, b) -> Lang.t(a.ru, a.en).compareToIgnoreCase(Lang.t(b.ru, b.en)));
		List<Row> rows = new ArrayList<>();
		int y = 0;
		for (Module m : list) {
			rows.add(new Row(m, y));
			y += 17;
		}
		return rows;
	}

	private int contentHeight() {
		if (category == CONFIGS && query.isBlank()) return (files().size() + 1) / 2 * 43;
		List<Row> rows = rows();
		return rows.isEmpty() ? 0 : rows.get(rows.size() - 1).y + 17;
	}

	private int contentView() {
		return category == CONFIGS && query.isBlank() ? H - 66 : rowsHeight();
	}

	private void cards(GuiGraphics g, float ox, float oy, float zoom, int mx, int my, int accent) {
		List<Row> rows = rows();
		clampScroll();
		int top = rowsTop();
		clip(g, ox, oy, zoom, LIST_X, top, LIST_W, rowsHeight());
		if (rows.isEmpty()) Ui.text(g, Lang.t("Ничего не найдено", "Nothing found"), LIST_X + 10, ROW_Y + 6, 0xFF9C9CB2);
		for (Row row : rows) {
			int y = top + row.y - scroll + Math.round((1 - ease(listSlide)) * 14);
			if (y + 17 < top || y > top + rowsHeight()) continue;
			Module m = row.module;
			float on = animate(key(m), m.on != null && m.on.getAsBoolean() ? 1 : 0);
			float hover = animate("row" + key(m), inside(mx, my, LIST_X + 4, y, LIST_W - 8, 16) ? 1 : 0);
			if (key(m).equals(popupKey)) Ui.round(g, LIST_X + 4, y, LIST_W - 8, 16, 5, 0x30000000 | (accent & 0xFFFFFF));
			else if (hover > 0.05f) Ui.round(g, LIST_X + 4, y, LIST_W - 8, 16, 5, (int) (0x18 * hover) << 24 | 0xFFFFFF);
			int color = Ui.mix(m.on == null ? 0xFFF2F2F7 : 0xFFC2C2D4, accent, on);
			icon(g, TAB_ICONS[Math.min(m.category, TAB_ICONS.length - 1)], LIST_X + 10, y + 4, 8, color);
			small(g, Lang.t(m.ru, m.en), LIST_X + 23, y + 5, LIST_W - 76, color);
			if (expandable(m)) icon(g, 5, LIST_X + LIST_W - 49, y + 4, 8, Ui.mix(0xFF9C9CB2, 0xFFFFFFFF, hover));
			if (m.on != null) pill(g, LIST_X + LIST_W - 33, y + 3, on, accent);
			else small(g, ">", LIST_X + LIST_W - 20, y + 5, 10, 0xFF9C9CB2);
		}
		scrollbar(g, LIST_X + LIST_W - 4, top, rowsHeight(), contentHeight(), scroll, accent);
		unclip(g);
	}

	// ---------- персонаж в косметике ----------

	private boolean turning;

	private boolean showPreview() {
		return cosmeticsOpen() && (cosTab > 0 || minecraft.player != null);
	}

	private void preview(GuiGraphics g, float ox, float oy, float zoom) {
		g.pose().pushMatrix();
		g.pose().translate(ox, oy);
		g.pose().scale(zoom);
		Ui.round(g, DOCK_X, LIST_Y, W - DOCK_X, H - LIST_Y, 10,
				bg(Ui.mix(0xFF101015, 0xFF000000 | Config.INSTANCE.rgb(), 0.05f)));
		if (weaponsOpen()) {
			if (cosTab == WINGS) wingPanel(g);
			else weaponPanel(g);
			g.pose().popMatrix();
			return;
		}
		Preview.draw(g, minecraft.player, (DOCK_X + W) / 2f, H - 34, 75);
		String hint = Lang.t("Потяни, чтобы осмотреть", "Drag to rotate");
		small(g, hint, (DOCK_X + W - Ui.smallWidth(hint)) / 2, H - 16, W - DOCK_X - 8, 0xFF9C9CB2);
		g.pose().popMatrix();
	}

	// ---------- мечи и ножи ----------

	/** 0 — прошлая косметика, 1 — мечи, 2 — ножи, 3 — крылья. */
	private static int cosTab;
	private static final int WINGS = 3;
	/** Порядок вкладок слева направо. */
	private static final int[] COS_TABS = {0, WINGS, 1, 2};
	private static int wingScroll, wingLooking = -1;
	/** Что показано справа в большом окне. */
	private static String looking = "";
	private static float weaponYaw = 0.5f, weaponShow = 1;
	private static long picked;
	private Module knifeSound;

	private boolean cosmeticsOpen() {
		return category == COSMETICS && query.isBlank();
	}

	private boolean weaponsOpen() {
		return cosmeticsOpen() && cosTab > 0;
	}

	private int rowsTop() {
		return cosmeticsOpen() ? ROW_Y + 18 : ROW_Y;
	}

	private int rowsHeight() {
		return cosmeticsOpen() ? ROWS_H - 18 : ROWS_H;
	}

	private List<Weapons.Model> weaponList() {
		List<Weapons.Model> list = new ArrayList<>();
		for (Weapons.Model m : Weapons.ALL) if (m.knife == (cosTab == 2)) list.add(m);
		return list;
	}

	private Weapons.Model lookingAt() {
		List<Weapons.Model> list = weaponList();
		for (Weapons.Model m : list) if (m.id.equals(looking)) return m;
		for (Weapons.Model m : list) if (m.id.equals(Config.INSTANCE.weapon)) return m;
		return list.get(0);
	}

	private void weaponTabs(GuiGraphics g, float ox, float oy, float zoom, int mx, int my, int accent) {
		g.pose().pushMatrix();
		g.pose().translate(ox, oy);
		g.pose().scale(zoom);
		int y = LIST_Y + 5;
		Ui.round(g, LIST_X + 6, y, 178, 15, 6, 0x22FFFFFF);
		int place = 0;
		for (int i = 0; i < COS_TABS.length; i++) if (COS_TABS[i] == cosTab) place = i;
		float at = animate("cosTab", place);
		Ui.round(g, LIST_X + 6 + Math.round(at * 44.5f), y, 45, 15, 6, 0x66000000 | (accent & 0xFFFFFF));
		String[] names = {Lang.t("Основное", "Main"), Lang.t("Крылья", "Wings"), "Swords", "Knives"};
		for (int i = 0; i < names.length; i++) {
			int x = LIST_X + 6 + Math.round(i * 44.5f);
			int color = COS_TABS[i] == cosTab ? 0xFFFFFFFF : inside(mx, my, x, y, 44, 15) ? 0xFFD8D8E4 : 0xFFB0B0C4;
			small(g, names[i], x + Math.max(1, (45 - Ui.smallWidth(names[i])) / 2), y + 5, 43, color);
		}
		g.pose().popMatrix();
	}

	private void weaponGrid(GuiGraphics g, float ox, float oy, float zoom, int mx, int my, int accent) {
		g.pose().pushMatrix();
		g.pose().translate(ox, oy);
		g.pose().scale(zoom);
		List<Weapons.Model> list = weaponList();
		Weapons.Model current = lookingAt();
		int slide = Math.round((1 - ease(listSlide)) * 10);
		for (int i = 0; i < list.size(); i++) {
			Weapons.Model m = list.get(i);
			int x = LIST_X + 6 + i % 2 * 91, y = 50 + i / 2 * 65 + slide;
			float hover = animate("weapon" + m.id, inside(mx, my, x, y, 87, 61) ? 1 : 0);
			boolean chosen = m == current, worn = m.id.equals(Config.INSTANCE.weapon);
			if (chosen) Ui.round(g, x - 1, y - 1, 89, 63, 8, 0xFF000000 | (accent & 0xFFFFFF));
			Ui.round(g, x, y, 87, 61, 7, Ui.mix(0xFF1B1B25, 0xFF2D2440, chosen ? 1 : hover));
			Weapons.gui(g, m, x + 43.5f, y + 25, 74 + hover * 6, 42 + hover * 3, 0.45f, 0);
			small(g, m.name, x + Math.max(4, (87 - Ui.smallWidth(m.name)) / 2), y + 50, 79, chosen ? 0xFFFFFFFF : 0xFFB4B4C6);
			if (worn) Ui.round(g, x + 77, y + 5, 5, 5, 3, 0xFF000000 | (accent & 0xFFFFFF));
		}
		if (cosTab == 2) {
			Ui.round(g, LIST_X + 6, H - 20, 178, 15, 6, inside(mx, my, LIST_X + 6, H - 20, 178, 15) ? 0xFF2D2440 : 0xFF1B1B25);
			String name = Lang.t("Звуки и осмотр", "Sounds and inspect");
			small(g, name, LIST_X + 95 - Ui.smallWidth(name) / 2, H - 15, 170, 0xFFD8D8E4);
		}
		g.pose().popMatrix();
	}

	// ---------- крылья ----------

	private static final int WING_TOP = 47, WING_VIEW = H - WING_TOP - 6, WING_W = 57, WING_H = 60;

	private int wingLooking() {
		if (wingLooking >= 0 && wingLooking < PackWings.count()) return wingLooking;
		return Math.max(0, Math.min(Config.INSTANCE.wingStyle, PackWings.count() - 1));
	}

	private static int wingMaxScroll() {
		return Math.max(0, (PackWings.count() + 2) / 3 * (WING_H + 3) - WING_VIEW);
	}

	private void wingGrid(GuiGraphics g, float ox, float oy, float zoom, int mx, int my, int accent) {
		Config c = Config.INSTANCE;
		wingScroll = Math.max(0, Math.min(wingScroll, wingMaxScroll()));
		clip(g, ox, oy, zoom, LIST_X, WING_TOP, LIST_W, WING_VIEW);
		for (int i = 0; i < PackWings.count(); i++) {
			int x = LIST_X + 6 + i % 3 * 60, y = WING_TOP + 1 + i / 3 * (WING_H + 3) - wingScroll;
			if (y + WING_H < WING_TOP || y > H) continue;
			float hover = animate("wing" + i, inside(mx, my, x, y, WING_W, WING_H) ? 1 : 0);
			boolean chosen = i == wingLooking(), worn = c.wings && c.wingStyle == i;
			if (chosen) Ui.round(g, x - 1, y - 1, WING_W + 2, WING_H + 2, 8, 0xFF000000 | (accent & 0xFFFFFF));
			Ui.round(g, x, y, WING_W, WING_H, 7, Ui.mix(0xFF1B1B25, 0xFF2D2440, chosen ? 1 : hover));
			g.blit(RenderPipelines.GUI_TEXTURED, PackWings.preview(i), x + 6, y + 2, 0, 0, 45, 45, 45, 45);
			String name = PackWings.name(i, c.english);
			small(g, name, x + Math.max(3, (WING_W - Ui.smallWidth(name)) / 2), y + 49, WING_W - 6, chosen ? 0xFFFFFFFF : 0xFFB4B4C6);
			if (worn) Ui.round(g, x + WING_W - 9, y + 4, 5, 5, 3, 0xFF000000 | (accent & 0xFFFFFF));
		}
		scrollbar(g, LIST_X + LIST_W - 4, WING_TOP, WING_VIEW, WING_VIEW + wingMaxScroll(), wingScroll, accent);
		unclip(g);
	}

	private void wingPanel(GuiGraphics g) {
		Config c = Config.INSTANCE;
		int i = wingLooking(), middle = (DOCK_X + W) / 2, width = W - DOCK_X;
		String name = fit(PackWings.name(i, c.english), width - 16);
		Ui.title(g, name, middle - Ui.titleWidth(name) / 2, LIST_Y + 10, 0xFFF2F2F7);
		String kind = Lang.t("Крылья", "Wings");
		small(g, kind, middle - Ui.smallWidth(kind) / 2, LIST_Y + 23, width - 16, 0xFF9C9CB2);
		int size = width - 24;
		g.blit(RenderPipelines.GUI_TEXTURED, PackWings.preview(i), middle - size / 2, 62, 0, 0, size, size, size, size);
		boolean worn = c.wings && c.wingStyle == i;
		Ui.round(g, DOCK_X + 16, H - 48, width - 32, 18, 7, worn ? 0xFF2A2A36 : 0xFF000000 | c.rgb());
		String button = worn ? Lang.t("Снять", "Unequip") : Lang.t("Надеть", "Equip");
		Ui.text(g, button, middle - Ui.width(button) / 2, H - 43, 0xFFFFFFFF);
		Ui.round(g, DOCK_X + 16, H - 26, width - 32, 16, 7, 0xFF1B1B25);
		String settings = Lang.t("Настройки крыльев", "Wing settings");
		small(g, settings, middle - Math.min(Ui.smallWidth(settings), width - 36) / 2, H - 21, width - 36, 0xFFD8D8E4);
	}

	private void wingClick(double px, double py) {
		Config c = Config.INSTANCE;
		int width = W - DOCK_X;
		if (inside(px, py, LIST_X, WING_TOP, LIST_W, WING_VIEW)) {
			for (int i = 0; i < PackWings.count(); i++) {
				int x = LIST_X + 6 + i % 3 * 60, y = WING_TOP + 1 + i / 3 * (WING_H + 3) - wingScroll;
				if (inside(px, py, x, y, WING_W, WING_H)) wingLooking = i;
			}
		} else if (inside(px, py, DOCK_X + 16, H - 48, width - 32, 18)) {
			int i = wingLooking();
			c.wings = !(c.wings && c.wingStyle == i);
			c.wingStyle = i;
			c.save();
		} else if (inside(px, py, DOCK_X + 16, H - 26, width - 32, 16)) {
			for (Module m : modules) if (m.category == COSMETICS && m.en.equals("Wings")) openPopup(m);
		}
	}

	/** Большой просмотр справа; вызывается уже в координатах окна. */
	private void weaponPanel(GuiGraphics g) {
		Weapons.Model m = lookingAt();
		weaponShow = Math.min(1, weaponShow + frame / 0.22f);
		float grow = 0.6f + 0.4f * ease(weaponShow);
		int middle = (DOCK_X + W) / 2, width = W - DOCK_X;
		int accent = Config.INSTANCE.argb(255);
		Ui.title(g, fit(m.name, width - 16), middle - Ui.titleWidth(fit(m.name, width - 16)) / 2, LIST_Y + 10, 0xFFF2F2F7);
		String kind = m.knife ? Lang.t("Нож", "Knife") : Lang.t("Меч", "Sword");
		small(g, kind, middle - Ui.smallWidth(kind) / 2, LIST_Y + 23, width - 16, 0xFF9C9CB2);
		float open = (System.currentTimeMillis() - picked) / 800f;
		float folded = m.id.equals("butterfly") && open >= 0 && open < 1
				? (float) (180 * (1 - open) * (1 - open) + 45 * Math.sin(open * Math.PI * 3) * (1 - open)) : 0;
		Weapons.gui(g, m, middle, m.knife ? 124 : 132, (width - 22) * grow, (m.knife ? 118 : 140) * grow, weaponYaw, folded);
		if (m.knife) {
			// выбор скина: кружки под моделью
			int skin = Weapons.skin();
			small(g, Weapons.SKINS[skin], middle - Ui.smallWidth(Weapons.SKINS[skin]) / 2, H - 76, width - 16, 0xFFD8D8E4);
			for (int i = 0; i < Weapons.SKINS.length; i++) {
				int x = skinX(i);
				if (i == skin) Ui.round(g, x - 2, H - 68, 16, 16, 8, 0xFFFFFFFF);
				Ui.round(g, x, H - 66, 12, 12, 6, 0xFF000000 | Weapons.SKIN_DOTS[i]);
			}
		}
		boolean worn = m.id.equals(Config.INSTANCE.weapon);
		Ui.round(g, DOCK_X + 16, H - 48, width - 32, 18, 7, worn ? 0xFF2A2A36 : 0xFF000000 | (accent & 0xFFFFFF));
		String button = worn ? Lang.t("Снять", "Unequip") : Lang.t("Надеть", "Equip");
		Ui.text(g, button, middle - Ui.width(button) / 2, H - 43, 0xFFFFFFFF);
		String hint = Lang.t("Потяни, чтобы повернуть", "Drag to rotate");
		small(g, hint, middle - Math.min(Ui.smallWidth(hint), width - 8) / 2, H - 20, width - 8, 0xFF9C9CB2);
	}

	private static int skinX(int i) {
		return (DOCK_X + W) / 2 - (Weapons.SKINS.length * 20 - 8) / 2 + i * 20;
	}

	/** Клики по переключателю, карточкам и кнопке. true — клик обработан. */
	private boolean weaponClick(double px, double py) {
		if (!cosmeticsOpen()) return false;
		for (int i = 0; i < COS_TABS.length; i++) {
			if (inside(px, py, LIST_X + 6 + Math.round(i * 44.5f), LIST_Y + 5, 44, 15)) {
				if (cosTab != COS_TABS[i]) {
					cosTab = COS_TABS[i];
					looking = "";
					listSlide = 0;
					weaponShow = 0;
					scroll = 0;
					popupKey = null;
					OPENED.clear();
				}
				return true;
			}
		}
		if (!weaponsOpen()) return false;
		if (cosTab == WINGS) {
			wingClick(px, py);
			// чужие клики (боковая панель, поиск) идут дальше
			return inside(px, py, LIST_X, LIST_Y, LIST_W, H - LIST_Y) || inside(px, py, DOCK_X, LIST_Y, W - DOCK_X, H - LIST_Y);
		}
		List<Weapons.Model> list = weaponList();
		for (int i = 0; i < list.size(); i++) {
			if (inside(px, py, LIST_X + 6 + i % 2 * 91, 50 + i / 2 * 65, 87, 61)) {
				looking = list.get(i).id;
				picked = System.currentTimeMillis();
				weaponShow = 0;
				weaponYaw = 0.5f;
				return true;
			}
		}
		if (cosTab == 2 && inside(px, py, LIST_X + 6, H - 20, 178, 15)) {
			openPopup(knifeSound);
			return true;
		}
		if (lookingAt().knife) {
			for (int i = 0; i < Weapons.SKINS.length; i++) {
				if (inside(px, py, skinX(i) - 2, H - 68, 16, 16)) {
					Weapons.skin(i);
					return true;
				}
			}
		}
		if (inside(px, py, DOCK_X + 16, H - 48, W - DOCK_X - 32, 18)) {
			Config c = Config.INSTANCE;
			Weapons.Model m = lookingAt();
			looking = m.id;
			c.weapon = m.id.equals(c.weapon) ? "" : m.id;
			picked = System.currentTimeMillis();
			c.save();
			return true;
		}
		// пустое место в списке не должно включать скрытые под ним функции
		return inside(px, py, LIST_X, LIST_Y, LIST_W, H - LIST_Y);
	}

	// ---------- конфиги ----------

	private List<Module> files() {
		List<Module> list = new ArrayList<>();
		for (Module m : modules) if (m.category == CONFIGS && m != creator) list.add(m);
		return list;
	}

	private void configs(GuiGraphics g, float ox, float oy, float zoom, int mx, int my) {
		int accent = Config.INSTANCE.argb(255);
		g.pose().pushMatrix();
		g.pose().translate(ox, oy);
		g.pose().scale(zoom);
		Ui.round(g, CARD_X, 32, 190, 18, 6, bg(0xFF22222C));
		if (creator.box != null) {
			creator.box.setX(CARD_X + 8);
			creator.box.setY(37);
			creator.box.setWidth(174);
			creator.box.visible = true;
			field(g, creator.box, 0xFFF2F2F7);
			if (creator.box.getValue().isEmpty() && !creator.box.isFocused()) {
				Ui.text(g, Lang.t("Имя конфига", "Config name"), CARD_X + 8, 37, 0xFF5F5F72);
			}
		}
		button(g, CARD_X + 196, 32, 72, 18, Lang.t("Сохранить", "Save"), accent);
		g.pose().popMatrix();

		List<Module> files = files();
		clampScroll();
		clip(g, ox, oy, zoom, CARD_X, 56, W - CARD_X - 4, H - 66);
		for (int i = 0; i < files.size(); i++) {
			Module file = files.get(i);
			int x = CARD_X + i % 2 * 167, y = 56 + i / 2 * 43 - scroll;
			if (y + 40 < 56 || y > H - 10) continue;
			Ui.round(g, x, y, 162, 39, 7, bg(inside(mx, my, x, y, 162, 39) ? 0xFF26262F : 0xFF1C1C25));
			small(g, file.en, x + 8, y + 5, 100, 0xFFF2F2F7);
			small(g, Lang.t(file.aboutRu, file.aboutEn), x + 8, y + 14, 146, 0xFF9C9CB2);
			button(g, x + 6, y + 23, 54, 13, Lang.t("Загрузить", "Load"), accent);
			button(g, x + 64, y + 23, 62, 13, Lang.t("Перезапись", "Overwrite"), bg(0xFF33333F));
			button(g, x + 130, y + 23, 26, 13, "×", bg(0xFF33333F));
		}
		scrollbar(g, W - 5, 56, H - 66, contentHeight(), scroll, accent);
		unclip(g);
	}

	private static void button(GuiGraphics g, int x, int y, int w, int h, String text, int color) {
		Ui.round(g, x, y, w, h, 5, color);
		small(g, text, x + (w - Ui.smallWidth(text)) / 2, y + (h - 8) / 2 + 1, w, 0xFFFFFFFF);
	}

	private void configClick(double px, double py) {
		if (inside(px, py, CARD_X + 196, 32, 72, 18)) {
			creator.toggles.get(0).flip.run();
			return;
		}
		if (!inside(px, py, CARD_X, 56, W - CARD_X - 4, H - 66)) return;
		List<Module> files = files();
		for (int i = 0; i < files.size(); i++) {
			int x = CARD_X + i % 2 * 167, y = 56 + i / 2 * 43 - scroll;
			// кнопки идут в том же порядке, что и действия файла
			if (inside(px, py, x + 6, y + 23, 54, 13)) files.get(i).toggles.get(0).flip.run();
			else if (inside(px, py, x + 64, y + 23, 62, 13)) files.get(i).toggles.get(1).flip.run();
			else if (inside(px, py, x + 130, y + 23, 26, 13)) files.get(i).toggles.get(2).flip.run();
			else continue;
			return;
		}
	}

	/** Разделы боковой панели: заголовки и где стоит каждый пункт. */
	private static final int[] SIDE_TABS = {VISUALS, WORLD, EFFECTS, UTILITY, INTERFACE, COSMETICS, THEME, CONFIGS, FRIENDS};
	private static final int[] SIDE_Y = {40, 57, 74, 91, 108, 142, 159, 195, 212};

	private void sidebar(GuiGraphics g, int mx, int my, int accent) {
		Ui.logo(g, 9, 7, 16);
		Ui.title(g, "NightMare", 26, 9, 0xFFFFFFFF);
		small(g, "VISUALS", 27, 19, 60, accent);
		small(g, Lang.t("Модули", "Modules"), 10, 29, SIDE - 24, 0xFF9494A8);
		small(g, Lang.t("Кастомизация", "Customization"), 10, 130, SIDE - 24, 0xFF9494A8);
		small(g, Lang.t("Конфиги", "Configs"), 10, 183, SIDE - 24, 0xFF9494A8);
		for (int i = 0; i < SIDE_TABS.length; i++) {
			int tab = SIDE_TABS[i], y = SIDE_Y[i];
			boolean active = tab == category && query.isBlank();
			float h = animate("hover" + tab, inside(mx, my, 5, y, SIDE - 16, 16) ? 1 : 0);
			int color = active ? accent : Ui.mix(0xFFB0B0C4, 0xFFFFFFFF, h);
			String name = tab == CONFIGS ? "Configs" : TABS[tab];
			icon(g, tab == CONFIGS ? 7 : TAB_ICONS[tab], 12, y + 3, 10, color);
			Ui.text(g, name, 27, y + 4, color);
			int after = 31 + Ui.width(name);
			if (active && after < SIDE - 12) g.fill(after, y + 8, SIDE - 10, y + 9, accent);
		}

		// профиль внизу
		Minecraft mc = Minecraft.getInstance();
		Ui.round(g, 5, H - 33, SIDE - 16, 28, 7, inside(mx, my, 5, H - 33, SIDE - 16, 28) ? 0x2EFFFFFF : 0x14FFFFFF);
		if (mc.player != null) Hud.face(g, mc.player, 10, H - 28, 18);
		else Ui.logo(g, 10, H - 28, 18);
		Ui.title(g, fit(mc.getUser().getName(), SIDE - 48), 33, H - 29, 0xFFF2F2F7);
		small(g, "NightMare 3.29", 33, H - 17, SIDE - 48, 0xFF9494A8);
	}

	private void header(GuiGraphics g, int mouseX, int mouseY, float delta, int accent) {
		boolean wide = wide();
		if (wide) {
			Ui.title(g, category == CONFIGS && query.isBlank() ? Lang.t("Конфиги", "Configs") : TABS[THEME], CARD_X, 12, 0xFFF2F2F7);
		}
		int sx = wide ? W - 150 : LIST_X, w = wide ? 142 : LIST_W, y = wide ? 7 : 0, h = wide ? 18 : 22;
		Ui.round(g, sx, y, w, h, 7, bg(wide ? 0xFF22222C : 0xFF131319));
		icon(g, 6, sx + 7, y + (h - 10) / 2, 10, search.isFocused() ? accent : 0xFF9C9CB2);
		search.setX(sx + 22);
		search.setY(y + (h - 8) / 2);
		field(g, search, 0xFFF2F2F7);
		if (query.isEmpty() && !search.isFocused()) {
			Ui.text(g, Lang.t("Поиск", "Search"), sx + 22, y + (h - 8) / 2, 0xFF5F5F72);
		}
	}

	// ---------- окошко настроек ----------

	private void popup(GuiGraphics g, float zoom, int mouseX, int mouseY, float delta, int accent) {
		hits.clear();
		dropHits.clear();
		drops.clear();
		Module m = popupModule();
		if (m == null) return;
		int second = 0xFF000000 | Config.INSTANCE.rgb2();
		popHeight = Math.max(PTOP + 20, Math.min(PH, PTOP + popContent + 5));

		Config cfg = Config.INSTANCE;
		if (!cfg.popupMoved) {
			// в «Косметике» справа стоит персонаж, поэтому настройки встают слева
			wantX = originX() + (showPreview() ? 0 : DOCK_X * zoom);
			wantY = originY() + LIST_Y * zoom;
			if (Float.isNaN(curX)) {
				curX = wantX;
				curY = wantY;
			}
		} else if (Float.isNaN(wantX) || Float.isNaN(curX)) {
			wantX = curX = cfg.popupX;
			wantY = curY = cfg.popupY;
		}
		// не даём окошку уехать за край экрана
		float maxX = Math.max(2, width - PW * zoom - 2), maxY = Math.max(2, height - popHeight * zoom - 2);
		float goalX = Math.max(2, Math.min(wantX, maxX)), goalY = Math.max(2, Math.min(wantY, maxY));
		// мягкое догоняние, одинаковое при любом FPS
		float follow = 1 - (float) Math.exp(-frame * 10);
		curX += (goalX - curX) * follow;
		curY += (goalY - curY) * follow;
		popScroll = Math.max(0, Math.min(popScroll, popContent + 5 - (popHeight - PTOP)));

		// выезд при открытии
		float px = popLeft = curX - (1 - ease(popShow)) * 14 * zoom;
		float py = popTop = curY;
		int x = popX, y = popY;

		g.nextStratum();
		g.pose().pushMatrix();
		g.pose().translate(px, py);
		g.pose().scale(zoom);
		// та же тёмная панель, что и у меню: без яркой шапки
		Ui.round(g, x - 1, y - 1, PW + 2, popHeight + 2, 11, 0x30000000 | (accent & 0xFFFFFF));
		Ui.round(g, x, y, PW, popHeight, 10, Ui.mix(0xFF101015, 0xFF000000 | Config.INSTANCE.rgb(), 0.05f));
		g.fill(x + 8, y + PTOP - 2, x + PW - 8, y + PTOP - 1, 0x22FFFFFF);
		icon(g, 5, x + 9, y + 6, 10, accent);
		String title = fit(Lang.t(m.ru, m.en), PW - 48);
		Ui.title(g, title, x + 24, y + 7, 0xFFF2F2F7);
		g.pose().pushMatrix();
		g.pose().translate(x + PW - 16, y + 4);
		g.pose().scale(1.6f);
		Ui.text(g, "×", 0, 0, 0xFFBDBDD0);
		g.pose().popMatrix();
		g.pose().popMatrix();

		int top = y + PTOP, view = popHeight - PTOP - 2;
		clip(g, px, py, zoom, x, top, PW, view);
		popContent = body(g, m, x, top + 3 - popScroll, top, view, mouseX, mouseY, delta, accent, second) - (top + 3 - popScroll) + 2;
		scrollbar(g, x + PW - 3, top + 2, view - 4, popContent + 5, popScroll, accent);
		unclip(g);
		dropdowns(g, px, py, zoom, mouseX, mouseY, accent, second);
	}

	/** Выпадающие списки одним цветным блоком: сверху выбранный, ниже остальные. */
	private void dropdowns(GuiGraphics g, float px, float py, float zoom, int mouseX, int mouseY, int accent, int second) {
		// открытый список рисуется последним, чтобы лежать поверх соседнего
		drops.sort((one, two) -> Boolean.compare(OPENED.contains(one.key), OPENED.contains(two.key)));
		for (Drop drop : drops) dropdown(g, drop, px, py, zoom, mouseX, mouseY, accent, second);
	}

	private void dropdown(GuiGraphics g, Drop d, float px, float py, float zoom, int mouseX, int mouseY,
			int accent, int second) {
		boolean opened = OPENED.contains(d.key);
		float show = animate("drop" + d.key, opened ? 1 : 0);
		List<Toggle> others = new ArrayList<>();
		String picked = "";
		for (Toggle t : d.list) {
			if (t.get.getAsBoolean()) picked = Lang.t(t.ru, t.en);
			else others.add(t);
		}
		int height = 14 + Math.round((others.size() * 13 + 2) * show);

		g.nextStratum();
		g.pose().pushMatrix();
		g.pose().translate(px, py);
		g.pose().scale(zoom);
		Ui.round(g, d.x - 1, d.y - 1, d.w + 2, height + 2, 7, opened ? 0xFF000000 | (accent & 0xFFFFFF) : 0x30FFFFFF);
		Ui.round(g, d.x, d.y, d.w, height, 6, 0xFF1B1B25);
		small(g, picked, d.x + 5, d.y + 4, d.w - 18, 0xFFFFFFFF);
		// стрелочка
		int ax = d.x + d.w - 8, ay = d.y + 6;
		for (int i = 0; i < 3; i++) {
			int line = opened ? i : 2 - i;
			g.fill(ax - line, ay + i, ax + line + 1, ay + i + 1, 0xFFFFFFFF);
		}
		double mx = (mouseX - px) / zoom, my = (mouseY - py) / zoom;
		int y = d.y + 14;
		for (Toggle t : others) {
			if (y + 13 > d.y + height) break;
			if (inside(mx, my, d.x, y, d.w, 13)) Ui.round(g, d.x + 2, y, d.w - 4, 13, 4, 0x66000000 | (accent & 0xFFFFFF));
			small(g, Lang.t(t.ru, t.en), d.x + 5, y + 3, d.w - 10, 0xFFFFFFFF);
			dropHits.add(new Hit(d.x, y, d.w, 13, at -> {
				t.flip.run();
				OPENED.remove(d.key);
			}));
			y += 13;
		}
		dropHits.add(new Hit(d.x, d.y, d.w, 14, at -> {
			// открыт может быть только один список
			boolean was = OPENED.contains(d.key);
			OPENED.clear();
			if (!was) OPENED.add(d.key);
		}));
		g.pose().popMatrix();
	}

	/** Рисует настройки и запоминает, куда можно нажать. Возвращает нижний край. */
	private int body(GuiGraphics g, Module m, int x, int y, int top, int view,
			int mouseX, int mouseY, float delta, int accent, int second) {
		int w = PW;
		if (!m.choices.isEmpty()) {
			small(g, Lang.t(m.choiceRu, m.choiceEn), x + 9, y + 6, 46, 0xFFC9C9DA);
			if (y >= top && y + 16 <= top + view) drops.add(new Drop(m.en, m.choices, x + w - 98, y + 2, 90));
			y += 20;
		}
		if (m.modeName != null) {
			small(g, m.modeName, x + 9, y + 6, 64, 0xFFC9C9DA);
			if (y >= top && y + 16 <= top + view) drops.add(new Drop(m.en + "#mode", m.modes, x + w - 74, y + 2, 66));
			y += 20;
		}
		List<Toggle> toggles = active(m.toggles);
		if (!toggles.isEmpty()) {
			if (!m.choices.isEmpty()) y = section(g, Lang.t("Параметры", "Options"), x, y, accent, second);
			for (Toggle t : toggles) {
				if (t.get == null) {
					Ui.round(g, x + 8, y + 1, w - 16, 14, 6, 0x66000000 | (accent & 0xFFFFFF));
					small(g, Lang.t(t.ru, t.en), x + 14, y + 5, w - 28, 0xFFFFFFFF);
				} else {
					float v = animate("t" + t.en, t.get.getAsBoolean() ? 1 : 0);
					small(g, Lang.t(t.ru, t.en), x + 8, y + 5, w - 40, Ui.mix(0xFFC2C2D4, 0xFFFFFFFF, v));
					pill(g, x + w - 30, y + 3, v, accent);
				}
				hit(x, y, w, 17, top, view, px -> t.flip.run());
				y += 17;
			}
		}
		List<Slider> sliders = active(m.sliders);
		if (!sliders.isEmpty()) {
			if (!m.choices.isEmpty() || !toggles.isEmpty()) y = section(g, Lang.t("Настройки", "Settings"), x, y, accent, second);
			for (Slider s : sliders) {
				float t = Math.max(0, Math.min(1, (s.get.get() - s.min) / (s.max - s.min)));
				int bw = w - 18;
				small(g, Lang.t(s.ru, s.en), x + 9, y + 2, w - 52, 0xFFC9C9DA);
				String value = number(s, s.get.get());
				small(g, value, x + w - 9 - Ui.smallWidth(value), y + 2, 40, 0xFFFFFFFF);
				Ui.round(g, x + 9, y + 13, bw, 3, 1, 0xFF55556A);
				Ui.gradient(g, x + 9, y + 13, (int) (bw * t), 3, 1, accent, second);
				Ui.round(g, x + 9 + (int) (bw * t) - 3, y + 11, 7, 7, 4, 0xFFFFFFFF);
				// края диапазона под полоской
				String max = number(s, s.max);
				small(g, number(s, s.min), x + 9, y + 20, 30, 0xFF9C9CB2);
				small(g, max, x + w - 9 - Ui.smallWidth(max), y + 20, 30, 0xFF9C9CB2);
				hit(x, y + 6, w, 16, top, view, px -> {
					dragging = s;
					dragX = popX + 9;
					OPENED.clear();
					dragW = bw;
					slide(px);
				});
				y += 29;
			}
		}
		boolean colors = visibleNow(m) && (m.picker || m.hex != null && visibleNow(m.hex));
		if (colors && !(m.hex != null && m.hex.text())) y = section(g, Lang.t("Цвет", "Color"), x, y, accent, second);
		if (m.picker && visibleNow(m)) {
			int px0 = x + 8, py0 = y + 2, pw = w - 16;
			picker(g, m, px0, py0, pw);
			hit(px0, py0, pw, PICK_H, top, view, at -> startPick(m, 1, px0, py0, pw, at));
			hit(px0, py0 + PICK_H + 3, pw, 10, top, view, at -> startPick(m, 2, px0, py0, pw, at));
			y += PICK_H + 16;
		}
		if (m.hex != null && m.box != null && visibleNow(m) && visibleNow(m.hex)) {
			if (m.hex.text()) {
				small(g, Lang.t("Имя", "Name"), x + 8, y + 6, 56, 0xFFC2C2D4);
			} else {
				small(g, Lang.t("Цвет HEX", "HEX color"), x + 8, y + 6, 56, 0xFFC2C2D4);
				Ui.round(g, x + w - 22, y + 2, 14, 14, 4, 0xFF000000 | Config.hex(m.hex.get.get()));
			}
			m.box.setX(x + w - 98);
			m.box.setY(y + 2);
			m.box.visible = y >= top && y + 16 <= top + view;
			if (!m.box.isFocused() && !m.box.getValue().equalsIgnoreCase(m.hex.get.get())) {
				m.box.setValue(m.hex.get.get());
			}
			field(g, m.box, 0xFFF2F2F7);
			y += 20;
		}
		if (m.hex2 != null && m.box2 != null && visibleNow(m) && visibleNow(m.hex2)) {
			small(g, Lang.t("Второй", "Second"), x + 8, y + 6, 56, 0xFFC2C2D4);
			Ui.round(g, x + w - 22, y + 2, 14, 14, 4, 0xFF000000 | Config.hex(m.hex2.get.get()));
			m.box2.setX(x + w - 98);
			m.box2.setY(y + 2);
			m.box2.visible = y >= top && y + 16 <= top + view;
			if (!m.box2.isFocused() && !m.box2.getValue().equalsIgnoreCase(m.hex2.get.get())) {
				m.box2.setValue(m.hex2.get.get());
			}
			field(g, m.box2, 0xFFF2F2F7);
			y += 20;
		}
		return y;
	}

	/** Заголовок раздела с линиями по бокам. */
	private static int section(GuiGraphics g, String name, int x, int y, int accent, int second) {
		small(g, name, x + 8, y + 5, 80, 0xFF9C9CB2);
		int from = x + 14 + Math.min(80, Ui.smallWidth(name));
		g.fill(from, y + 8, x + PW - 8, y + 9, 0x22FFFFFF);
		return y + 17;
	}

	private static String number(Slider s, float value) {
		return s.max > 5 ? String.valueOf(Math.round(value)) : String.format("%.2f", value);
	}

	/** Запоминает нажимаемое место, только если оно сейчас видно. */
	private void hit(int x, int y, int w, int h, int top, int view, java.util.function.DoubleConsumer run) {
		int from = Math.max(y, top), to = Math.min(y + h, top + view);
		if (to > from) hits.add(new Hit(x, from, w, to - from, run));
	}

	private double pickPressY;

	private void startPick(Module m, int part, int x, int y, int w, double px) {
		pickModule = m;
		pickDrag = part;
		pickPopup = true;
		pickX = x;
		pickY = y;
		pickW = w;
		syncPicker(m);
		pick(px, pickPressY);
	}

	// ---------- галерея тем ----------

	/** Темы с учётом поиска; null в конце — карточка своей темы. */
	private List<Themes.Theme> gallery() {
		String text = query.trim().toLowerCase(Locale.ROOT);
		List<Themes.Theme> list = new ArrayList<>();
		for (Themes.Theme t : Themes.LIST) {
			if (text.isEmpty() || (t.ru() + " " + t.en()).toLowerCase(Locale.ROOT).contains(text)) list.add(t);
		}
		list.add(null);
		return list;
	}

	private int themeHeight() {
		return (gallery().size() + 2) / 3 * (CARD_H + GAP);
	}

	private void themes(GuiGraphics g, float ox, float oy, float zoom, int mx, int my, int mouseX, int mouseY, float delta) {
		Config c = Config.INSTANCE;
		int accent = c.argb(255), second = 0xFF000000 | c.rgb2();
		g.pose().pushMatrix();
		g.pose().translate(ox, oy);
		g.pose().scale(zoom);
		String[] tabs = {Lang.t("Галерея", "Gallery"), Lang.t("Своя тема", "Custom"), Lang.t("Радуга", "Rainbow")};
		for (int i = 0; i < 3; i++) {
			int x = AREA_X + i * 66;
			boolean on = i == 2 ? c.rainbow : customPage == (i == 1);
			if (on) Ui.gradient(g, x, HEAD + 4, 62, 15, 5, accent, second);
			else Ui.round(g, x, HEAD + 4, 62, 15, 5, bg(inside(mx, my, x, HEAD + 4, 62, 15) ? 0xFF2A2A36 : 0xFF1C1C25));
			small(g, tabs[i], x + 8, HEAD + 9, 52, 0xFFFFFFFF);
		}
		g.pose().popMatrix();

		if (customPage) {
			g.pose().pushMatrix();
			g.pose().translate(ox, oy);
			g.pose().scale(zoom);
			customPage(g, mouseX, mouseY, delta);
			g.pose().popMatrix();
			return;
		}

		List<Themes.Theme> list = gallery();
		themeScroll = Math.max(0, Math.min(themeScroll, themeHeight() - AREA_H));
		clip(g, ox, oy, zoom, AREA_X - 2, AREA_Y, AREA_W + 4, AREA_H);
		for (int i = 0; i < list.size(); i++) {
			int x = AREA_X + i % 3 * (CARD_W + GAP), y = AREA_Y + 2 + i / 3 * (CARD_H + GAP) - themeScroll;
			if (y + CARD_H < AREA_Y || y > AREA_Y + AREA_H) continue;
			Themes.Theme t = list.get(i);
			boolean custom = t == null;
			int a = 0xFF000000 | (custom ? Config.hex(c.customA) : t.a());
			int b = 0xFF000000 | (custom ? Config.hex(c.customB) : t.b());
			boolean picked = !c.rainbow && c.theme.equals(custom ? "custom" : t.id());
			float hover = animate("card" + i, inside(mx, my, x, y, CARD_W, CARD_H) && my >= AREA_Y ? 1 : 0);
			int lift = Math.round(2 * hover);
			if (picked) Ui.round(g, x - 2, y - 2 - lift, CARD_W + 4, CARD_H + 4, 9, 0xFFFFFFFF);
			Ui.gradient(g, x, y - lift, CARD_W, CARD_H, 7, a, b);
			// затемнение снизу и блик сверху
			Ui.round(g, x, y - lift + CARD_H - 19, CARD_W, 19, 7, 0x30000000);
			g.fill(x + 7, y - lift, x + CARD_W - 7, y - lift + 1, (int) (0x40 + 0x80 * hover) << 24 | 0xFFFFFF);

			String name = custom ? Lang.t("+ Своя тема", "+ Custom") : Lang.t(t.ru(), t.en());
			label(g, name, x + 6, y - lift + 6, CARD_W - 22);
			label(g, String.format("#%06X", a & 0xFFFFFF), x + 6, y - lift + 24, 50);
			label(g, String.format("#%06X", b & 0xFFFFFF), x + 6, y - lift + 33, 50);
			Ui.round(g, x + CARD_W - 13, y - lift + 5, 8, 8, 4, 0xFFFFFFFF);
			Ui.round(g, x + CARD_W - 12, y - lift + 6, 6, 6, 3, 0xFF000000 | (custom ? Config.hex(c.customC) : t.c()));
			Ui.round(g, x + CARD_W - 19, y - lift + 25, 14, 12, 4, 0xF0FFFFFF);
			String number = picked ? "✓" : custom ? "*" : String.valueOf(Themes.LIST.indexOf(t) + 1);
			small(g, number, x + CARD_W - 12 - Ui.smallWidth(number) / 2, y - lift + 28, 14, 0xFF15151C);
		}
		scrollbar(g, AREA_X + AREA_W - 2, AREA_Y, AREA_H, themeHeight(), themeScroll, accent);
		unclip(g);
	}

	/** Белая подпись с тенью: читается и на светлой карточке. */
	private static void label(GuiGraphics g, String text, int x, int y, int max) {
		small(g, text, x + 1, y + 1, max, 0x90000000);
		small(g, text, x, y, max, 0xFFFFFFFF);
	}

	/** Свои три цвета, палитра и живой предпросмотр. */
	private void customPage(GuiGraphics g, int mouseX, int mouseY, float delta) {
		Config c = Config.INSTANCE;
		String[] names = {Lang.t("Основной", "Main"), Lang.t("Второй", "Second"), Lang.t("Акцент", "Accent")};
		String[] values = {c.customA, c.customB, c.customC};
		for (int i = 0; i < 3; i++) {
			int x = AREA_X + i * 62;
			if (i == slot) Ui.round(g, x - 1, AREA_Y - 1, 60, 30, 7, 0xFFFFFFFF);
			Ui.round(g, x, AREA_Y, 58, 28, 6, 0xFF000000 | Config.hex(values[i]));
			label(g, names[i], x + 5, AREA_Y + 5, 50);
			label(g, values[i], x + 5, AREA_Y + 17, 50);
		}
		picker(g, editor, AREA_X, AREA_Y + 36, 182);
		int hexY = AREA_Y + 36 + PICK_H + 18;
		small(g, Lang.t("Цвет HEX", "HEX color"), AREA_X, hexY + 4, 56, 0xFFC2C2D4);
		if (editor.box != null) {
			editor.box.setX(AREA_X + 56);
			editor.box.setY(hexY);
			editor.box.visible = true;
			if (!editor.box.isFocused() && !editor.box.getValue().equalsIgnoreCase(editor.hex.get.get())) {
				editor.box.setValue(editor.hex.get.get());
			}
			field(g, editor.box, 0xFFF2F2F7);
		}
		Ui.round(g, AREA_X, hexY + 22, 182, 15, 5, bg(0xFF262632));
		small(g, Lang.t("Скопировать цвета из выбранной темы", "Copy colors from current theme"), AREA_X + 7, hexY + 27, 170, 0xFFFFFFFF);
		small(g, Lang.t("Сохраняется само", "Saved automatically"), AREA_X, hexY + 43, 170, 0xFF9494A8);

		// предпросмотр: кусочек меню и HUD в этих цветах
		int x = AREA_X + 192, w = AREA_W - 192;
		int a = 0xFF000000 | Config.hex(c.customA), b = 0xFF000000 | Config.hex(c.customB), acc = 0xFF000000 | Config.hex(c.customC);
		Ui.gradient(g, x - 1, AREA_Y - 1, w + 2, AREA_H - 2, 9, a, b);
		Ui.round(g, x, AREA_Y, w, AREA_H - 4, 8, Ui.mix(0xFF101015, a, 0.06f));
		Ui.text(g, "NightMare", x + 10, AREA_Y + 10, 0xFFFFFFFF);
		Ui.gradientText(g, "Visuals", x + 10 + Ui.width("NightMare"), AREA_Y + 10, a, b);
		Ui.gradient(g, x + 8, AREA_Y + 28, w - 16, 18, 6, a, b);
		small(g, "Target ESP", x + 14, AREA_Y + 34, w - 28, 0xFFFFFFFF);
		Ui.gradient(g, x + 8, AREA_Y + 56, 22, 11, 6, a, b);
		Ui.round(g, x + 21, AREA_Y + 58, 7, 7, 4, 0xFFFFFFFF);
		Ui.round(g, x + 36, AREA_Y + 60, w - 46, 3, 1, 0xFF30303D);
		Ui.gradient(g, x + 36, AREA_Y + 60, (w - 46) * 2 / 3, 3, 1, a, b);
		Ui.gradient(g, x + 8, AREA_Y + 78, w - 16, 44, 9, a, b);
		Ui.round(g, x + 9, AREA_Y + 79, w - 18, 42, 8, 0xF00E0E14);
		small(g, "Player", x + 18, AREA_Y + 87, w - 36, 0xFFF2F2F7);
		small(g, "20 HP", x + 18, AREA_Y + 98, w - 36, acc);
		Ui.gradient(g, x + 18, AREA_Y + 110, w - 36, 4, 2, a, b);
		Ui.round(g, x + w / 2 - 8, AREA_Y + 134, 16, 16, 8, acc);
	}

	private void themeClick(double px, double py) {
		Config c = Config.INSTANCE;
		for (int i = 0; i < 3; i++) {
			if (!inside(px, py, AREA_X + i * 66, HEAD + 4, 62, 15)) continue;
			if (i == 2) c.rainbow = !c.rainbow;
			else customPage = i == 1;
			return;
		}
		if (customPage) {
			for (int i = 0; i < 3; i++) {
				if (inside(px, py, AREA_X + i * 62, AREA_Y, 58, 28)) slot = i;
			}
			pickX = AREA_X;
			pickY = AREA_Y + 36;
			pickModule = editor;
			pickW = 182;
			syncPicker(editor);
			pickPopup = false;
			if (inside(px, py, pickX, pickY, pickW, PICK_H)) pickDrag = 1;
			else if (inside(px, py, pickX, pickY + PICK_H + 2, pickW, 12)) pickDrag = 2;
			if (pickDrag != 0) {
				c.rainbow = false;
				pick(px, py);
			}
			if (inside(px, py, AREA_X, AREA_Y + 36 + PICK_H + 40, 182, 15) && !c.theme.equals("custom")) {
				Themes.Theme t = Themes.current();
				c.customA = String.format("#%06X", t.a());
				c.customB = String.format("#%06X", t.b());
				c.customC = String.format("#%06X", t.c());
				c.theme = "custom";
			}
			return;
		}
		if (!inside(px, py, AREA_X, AREA_Y, AREA_W, AREA_H)) return;
		List<Themes.Theme> list = gallery();
		for (int i = 0; i < list.size(); i++) {
			int x = AREA_X + i % 3 * (CARD_W + GAP), y = AREA_Y + 2 + i / 3 * (CARD_H + GAP) - themeScroll;
			if (!inside(px, py, x, y, CARD_W, CARD_H)) continue;
			Themes.Theme t = list.get(i);
			c.rainbow = false;
			c.theme = t == null ? "custom" : t.id();
			if (t == null) customPage = true;
			c.save();
		}
	}

	private void open(int tab) {
		if (category == tab && query.isBlank()) return;
		category = tab;
		popupKey = null;
		OPENED.clear();
		search.setValue("");
		scroll = 0;
		listSlide = 0;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double px = localX(event.x()), py = localY(event.y());
		int button = event.button();
		float zoom = zoom();
		double qx = (event.x() - popLeft) / zoom, qy = (event.y() - popTop) / zoom;

		// открытый список режимов лежит поверх всего
		if (popupModule() != null) {
			for (int i = dropHits.size() - 1; i >= 0; i--) {
				Hit hit = dropHits.get(i);
				if (inside(qx, qy, hit.x, hit.y, hit.w, hit.h)) {
					if (button == 0) hit.run.accept(qx);
					return true;
				}
			}
			if (!OPENED.isEmpty()) {
				OPENED.clear();
				return true;
			}
		}
		// окошко настроек лежит поверх меню
		if (popupModule() != null && inside(qx, qy, popX, popY, PW, popHeight)) {
			for (Module m : modules) {
				EditBox b = m == popupModule() ? m.box : null;
				if (b != null && b.visible && inside(qx, qy, b.getX(), b.getY(), b.getWidth(), b.getHeight())) {
					setFocused(b);
					return true;
				}
			}
			Module shownModule = popupModule();
			EditBox two = shownModule.box2;
			if (two != null && two.visible && inside(qx, qy, two.getX(), two.getY(), two.getWidth(), two.getHeight())) {
				setFocused(two);
				return true;
			}
			setFocused(null);
			if (inside(qx, qy, popX + PW - 20, popY, 20, PTOP)) {
				popupKey = null;
			} else if (qy < popY + PTOP) {
				popDrag = true;
				grabX = event.x() - curX;
				grabY = event.y() - curY;
			} else if (button == 0) {
				pickPressY = qy;
				for (Hit hit : hits) {
					if (inside(qx, qy, hit.x, hit.y, hit.w, hit.h)) {
						hit.run.accept(qx);
						break;
					}
				}
			}
			return true;
		}
		// поле поиска
		boolean wide = wide();
		if (button == 0 && (wide ? inside(px, py, W - 150, 7, 142, 18) : inside(px, py, LIST_X, 0, LIST_W, 22))) {
			setFocused(search);
			return true;
		}
		for (Module m : modules) {
			EditBox b = m == popupModule() ? null : m.box;
			if (b != null && b.visible && inside(px, py, b.getX() - 8, b.getY() - 5, b.getWidth() + 16, 18)) {
				setFocused(b);
				return true;
			}
		}
		setFocused(null);

		if (button == 0 && weaponClick(px, py)) return true;
		if (button == 0 && showPreview() && inside(px, py, DOCK_X, LIST_Y, W - DOCK_X, H - LIST_Y)) {
			turning = true;
			return true;
		}
		if (button == 0 && inside(px, py, 5, H - 33, SIDE - 16, 28)) {
			Minecraft.getInstance().setScreen(new Perf.Panel(true));
			return true;
		}
		for (int i = 0; i < SIDE_TABS.length; i++) {
			if (button == 0 && inside(px, py, 5, SIDE_Y[i], SIDE - 16, 16)) {
				open(SIDE_TABS[i]);
				return true;
			}
		}
		if (button == 0 && inside(px, py, 0, 0, wide ? W : SIDE - 6, 28)) {
			moving = true;
			return true;
		}

		if (category == THEME) {
			if (button == 0) themeClick(px, py);
			return true;
		}
		if (category == CONFIGS && query.isBlank()) {
			if (button == 0) configClick(px, py);
			return true;
		}

		if (weaponsOpen()) return true;
		if (inside(px, py, LIST_X + 4, rowsTop(), LIST_W - 8, rowsHeight())) {
			for (Row row : rows()) {
				Module m = row.module;
				if (!inside(px, py, LIST_X + 4, rowsTop() + row.y - scroll, LIST_W - 8, 16)) continue;
				boolean gear = expandable(m) && px >= LIST_X + LIST_W - 53 && px < LIST_X + LIST_W - 37;
				// ПКМ или значок — настройки, ЛКМ — включить или выполнить
				if (button == 1 || gear || (m.on == null && expandable(m))) {
					if (expandable(m)) openPopup(m);
				} else if (button == 2 && m.on != null) {
					// колёсико — назначить клавишу
					binding = m;
					Tools.note("Нажми клавишу (Esc — убрать)", true);
				} else if (button == 0) {
					run(m);
				}
				break;
			}
		}
		return true;
	}

	private void slide(double px) {
		float t = (float) Math.max(0, Math.min(1, (px - dragX) / dragW));
		dragging.set.accept(dragging.min + t * (dragging.max - dragging.min));
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (popDrag) {
			// сразу зажимаем в экран, чтобы у края не копился «запас»
			float zoom = zoom();
			wantX = (float) Math.max(2, Math.min(event.x() - grabX, width - PW * zoom - 2));
			wantY = (float) Math.max(2, Math.min(event.y() - grabY, height - popHeight * zoom - 2));
			Config.INSTANCE.popupMoved = true;
			Config.INSTANCE.popupX = wantX;
			Config.INSTANCE.popupY = wantY;
			return true;
		}
		if (pickDrag != 0) {
			if (pickPopup) pick((event.x() - popLeft) / zoom(), (event.y() - popTop) / zoom());
			else pick(localX(event.x()), localY(event.y()));
			return true;
		}
		if (turning) {
			if (weaponsOpen()) weaponYaw += (float) dx * 0.04f;
			else Preview.yaw += (float) dx * 0.04f;
			return true;
		}
		if (dragging != null) {
			slide((event.x() - popLeft) / zoom());
			return true;
		}
		if (moving) {
			Config c = Config.INSTANCE;
			c.menuX = Math.max(-width / 2f - W * zoom() / 2 + 60, Math.min(c.menuX + (float) dx, width / 2f + W * zoom() / 2 - 60));
			float centre = (height - H * zoom()) / 2;
			c.menuY = Math.max(-centre, Math.min(c.menuY + (float) dy, height - HEAD * zoom() - centre));
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragging = null;
		popDrag = false;
		pickDrag = 0;
		moving = false;
		turning = false;
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		if (popupModule() != null && inside((mouseX - popLeft) / zoom(), (mouseY - popTop) / zoom(), popX, popY, PW, popHeight)) {
			popScroll = Math.max(0, popScroll - (int) (vertical * 18));
			return true;
		}
		if (category == THEME) {
			themeScroll = Math.max(0, Math.min(themeScroll - (int) (vertical * 24), themeHeight() - AREA_H));
			return true;
		}
		if (weaponsOpen() && cosTab == WINGS) {
			wingScroll = Math.max(0, Math.min(wingScroll - (int) (vertical * 24), wingMaxScroll()));
			return true;
		}
		scroll -= (int) (vertical * 24);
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

	private Module binding;

	private void run(Module m) {
		m.click.run();
		if (m.on != null && Config.INSTANCE.notifications) {
			boolean on = m.on.getAsBoolean();
			Tools.note(Lang.t(m.ru, m.en) + (on ? " включено" : " выключено"), on);
		}
	}

	/** Переключить функцию по клавише. */
	void toggleByName(String name) {
		for (Module m : modules) {
			if (m.on != null && m.en.equals(name)) {
				run(m);
				Config.INSTANCE.save();
				return;
			}
		}
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
		if (binding == null) return super.keyPressed(event);
		if (event.key() == 256) {
			Config.INSTANCE.binds.remove(binding.en);
			Tools.note(Lang.t(binding.ru, binding.en) + ": клавиша убрана", false);
		} else {
			Config.INSTANCE.binds.put(binding.en, event.key());
			Tools.held(binding.en);
			Tools.note(Lang.t(binding.ru, binding.en) + ": клавиша назначена", true);
		}
		binding = null;
		Config.INSTANCE.save();
		return true;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
