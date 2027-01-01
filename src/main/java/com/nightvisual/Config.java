package com.nightvisual;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Настройки, сохраняются в config/nightvisual.json */
public class Config {
	public boolean watermark = true;
	public boolean info = true;
	public boolean armor = true;
	public boolean effects = true;
	public boolean hitParticles = true;
	public boolean jumpCircle = true;
	public boolean trail = false;
	public boolean chinaHat = true;
	/** Обмен косметикой с другими игроками. */
	public boolean sync = true;
	/** Вид меню: 0 основное, 1 панель слева, 2 компактное. */
	public int guiStyle = 0;
	public boolean crosshair = true;
	public boolean blockOutline = true;
	public boolean handView = false;
	public boolean hands = false;
	public boolean handGlow = true;
	public boolean handOutline = false;
	public boolean handFill = false;
	public boolean handPulse = false;
	public int handColor = 0;
	public float handGlowSize = 20;
	public float handGlowPower = 0.8f;
	public float handOutlineWidth = 2;
	public float handFillAlpha = 0.35f;
	public boolean rainbow = false;

	public String name = "NightMareVisuals";
	public int color = 0x8A5CFF;
	public String theme = "";
	public String customA = "#8A5CFF";
	public String customB = "#00DBDE";
	public String customC = "#FFB3F8";
	// сдвиг и размер предмета в руке (меняются прямо в json)
	public float handX = 0.0f;
	public float handY = -0.05f;
	public float handZ = -0.15f;
	public float handScale = 0.9f;
	// поворот правой руки и всё для левой
	public float handYaw, handPitch, handRoll;
	public float handLX = 0.0f;
	public float handLY = -0.05f;
	public float handLZ = -0.15f;
	public float handLScale = 0.9f;
	public float handLYaw, handLPitch, handLRoll;
	public float hitCount = 24;
	public float hitSize = 1.2f;
	public float circleRadius = 1.5f;
	public float circleTime = 1.4f;
	/** 0 неон, 1 двойная волна, 2 надпись, 3 снег. */
	public int circleStyle = 2;
	// вращение круга: 0 выключено, 1 вправо, -1 влево; скорость 1..100 (60 = один оборот в секунду)
	public int circleSpin = 1;
	public int circleSpeed = 30;
	public float trailSize = 1.0f;
	public float hatRadius = 0.6f;
	public float hatHeight = 0.3f;
	public float crossGap = 3;
	public float crossLength = 4;
	public float outlineWidth = 0.008f;
	// свои мечи и ножи: какой надет и звуки ножей
	public String weapon = "";
	public boolean knifeSounds = true, knifeDraw = true, knifeSheath = true, knifeSlash = true, knifeInspect = true;
	public float knifeVolume = 0.6f;
	public int inspectKey = 0;
	// Shulker Preview
	public boolean shulkerPreview = true;
	public int shulkerKey = 0;
	public int outlineStyle = 0;
	public float outlineFill = 0.35f;
	public boolean keys = true;
	public boolean english = false;
	public boolean customMenu = true;
	public boolean intro = true;
	public float menuAlpha = 0.82f;
	public float hudAlpha = 0.75f;
	public float hudRound = 8;
	// визуалы
	public boolean targetHud = true;
	public int thStyle = 1;
	public boolean thFollow = true;
	public boolean thTips = true;
	public float thX = -110;
	public float thY = 0;
	TargetCard.Layout thLayout;
	java.util.List<TargetCard.Layout> thSaved = new java.util.ArrayList<>();
	public boolean moduleList = false;
	public boolean halo = false;
	public boolean fireflies = false;
	public boolean gamma = false;
	public double previousGamma = 0.5;
	public boolean gammaApplied = false;
	// хитбоксы
	public boolean hitbox = false;
	public boolean hitboxFill = true;
	public boolean hitboxEye = false;
	public String hitboxColor = "#FFFFFF";
	public boolean hitboxThemeSync = true;
	public float hitboxDistance = 32;
	public boolean chunkAnimator = false;
	public float chunkTime = 1f;
	public float chunkHeight = 24f;
	public boolean itemPhysics = false;
	public float itemSpin = 1f;
	public boolean noFriendDamage = false;
	public boolean freeLook = true;
	public int freeLookMode = 0;
	public int freeLookView = 0;
	public float freeLookDistance = 4f;
	public boolean freeLookInvert = false;
	public boolean freeLookScroll = true;
	public float freeLookSmooth = 50f;
	public float freeLookFlyOut = 50f;
	// общие выключатели блоков Misc
	public boolean optimization = true;
	public boolean removals = true;
	// размер HUD: общий и отдельный для каждого элемента
	public float hudScale = 1.0f;
	public float menuScale = 1.0f;
	// где стоят меню и окошко настроек: независимо друг от друга
	public float menuX, menuY;
	public float popupX, popupY;
	public boolean popupPlaced, popupMoved;
	// Jump Circle New
	public boolean jcNew = false;
	public int jcnStyle = 4;
	public float jcnSpeed = 1;
	public float jcnGlow = 0.6f;
	public float jcnSize = 1.8f;
	public float jcnAlpha = 0.9f;
	public boolean jcnThemeSync = true;
	public String jcnColor = "#8A5CFF";
	public boolean jcnFlatRing = false;
	public boolean jcnIce = true;
	// Kill Effect
	public boolean killEffect = false;
	public int keStyle = 8;
	public int keGhost = 0;
	public boolean keHead = true;
	public float keSize = 1;
	public float keSpeed = 1;
	public float keCount = 36;
	public float keGlow = 0.7f;
	public float keDuration = 2;
	public float keAlpha = 1;
	public boolean keThemeSync = true;
	public String keColorA = "#8A3DFF";
	public String keColorB = "#FFFFFF";
	/** Цвет луча UFO Abduction: 0 фиолетовый, 1 зелёный, 2 голубой, 3 красный. */
	public int keUfoColor = 0;
	/** Свой шрифт на HUD; выключен — обычный шрифт игры, он легче для слабых ПК. */
	public boolean hudFont = false;
	// Shader Sky
	public boolean shaderSky = false;
	public int ssPreset = 0;
	public boolean ssThemeSync = true;
	public boolean ssFog = true;
	public String ssColorA = "#8A3DFF";
	public String ssColorB = "#2F8CFF";
	public float ssGradient = 0.5f;
	public float ssBright = 1;
	public float ssSat = 1;
	public float ssGlow = 0.7f;
	public float ssSpeed = 1;
	public float ssStars = 0.6f;
	public float ssStarAlpha = 1;
	public float ssCloud = 0.8f;
	public float ssAurora = 1;
	public float ssOpacity = 1;
	// соотношение сторон: 0 = 4:3, 1 = 5:4, 2 = 1:1, 3 = 16:10, 4 = 16:9, 5 = 21:9, 6 = своё
	public boolean aspect = false;
	public int aspectMode = 0;
	public float aspectValue = 1.33f;
	// манекен для настройки визуалов; после перезапуска всегда выключен
	public transient boolean fakePlayer = false;
	public boolean fakeWalk = false;
	public boolean fakeLook = true;
	// авто-спринт
	public boolean sprint = false;
	// инвентарь на HUD: 0 как HUD, 1 как ClickGUI
	public boolean inventoryHud = false;
	public int inventoryStyle = 1;
	public boolean inventoryHideEmpty = false;
	// зум
	public boolean zoom = true;
	public float zoomLevel = 4;
	public boolean zoomSmooth = true;
	public boolean zoomCinematic = false;
	// небо
	public boolean sky = false;
	/** 0 фиолетовое, 1 ночь, 2 закат, 3 свой цвет. */
	public int skyStyle = 0;
	public String skyColor = "#3A2A7A";
	public boolean skyFog = true;
	public boolean skyTime = false;
	public float skyHour = 0;
	public boolean fog = false;
	public float fogDistance = 128;
	// анимация удара: 0 рубящий, 1 плавный, 2 вращение, 3 выпад, 4 сбоку
	public boolean swing = false;
	public int swingStyle = 0;
	public float swingPower = 1;
	public float swingTime = 0.35f;
	public float swingSize = 1;
	// крылья: 0 демон, 1 ангел, 2 неон
	public boolean wings = false;
	public int wingStyle = 0;
	// Target ESP: 0 квадрат, 1 копии, 2 голограмма, 3 шлейфы по кругу
	public boolean targetEsp = false;
	public int espMode = 0;
	public String espColor = "#8A5CFF";
	public boolean espRainbow = false;
	public float espAlpha = 0.9f;
	public float espWidth = 3;
	public float espGlow = 0.6f;
	public float espRound = 0.45f;
	public boolean espBox = false;
	public boolean espFill = true;
	public float espTrail = 1;
	/** Ghost красится в цвет Target ESP; выключено — бело-голубой. */
	public boolean espGhostTheme = false;
	public int espStyle = -1;
	public boolean espThemeSync = true;
	public boolean espHoloDual = false;
	public float espShards = 10;
	public float espBolts = 4;
	public float espLink = 1;
	public float espHaloHeight = 0.3f;
	public float espParticles = 24;
	public float espSpeed = 1;
	public float espSize = 1;
	public boolean espRotate = true;
	public boolean espHurt = true;
	public float wingSize = 1;
	public float wingSpeed = 1;
	public float wingFlap = 1;
	public float wingAlpha = 1;
	public boolean wingOwnColor = false;
	public String wingColor = "#8A5CFF";
	/** Статус в Discord. */
	public boolean discord = false;
	public java.util.Map<String, Float> sizes = new java.util.HashMap<>();
	// убрать
	public boolean noFire, noWater, noOverlays, noScoreboard, noBossbar, noEffectIcons, noHurtCam;
	// оптимизация
	public boolean noParticles, noBreakParticles, noWeather, noClouds, noStands, noFarMobs;
	public float mobDistance = 40;
	// свой цвет вспышки при уроне
	public boolean hitColor = false;
	public boolean hitColorTheme = true;
	public String hitColorHex = "#8A5CFF";
	public float hitColorPower = 0.5f;
	public boolean noFarItems, noPaintings;
	public float trailHeight = 0.5f;
	public float trailTime = 0.8f;
	public java.util.Map<String, Integer> binds = new java.util.HashMap<>();
	public boolean notifications = false;
	public boolean itemCounter = false;
	public boolean armorWarn = false;
	public float armorWarnAt = 20;
	public boolean cps = false;
	public boolean hitMarker = false;
	public boolean cape = false;
	public boolean hitSound = false;
	public int hitSoundType = 0;
	public float hitVolume = 0.6f;
	public boolean killSound = false;
	public int killSoundType = 5;
	public float killVolume = 0.8f;
	public boolean lowHp = false;
	public float lowHpAt = 8;
	public boolean cooldownHud = false;
	public boolean totemEffect = false;
	public boolean trailNew = false;
	public float tnSpace = 1.3f;
	public float tnTime = 1.4f;
	public float tnAlpha = 0.85f;
	public boolean tnIce = true;
	/** Позиции HUD-элементов (доли экрана), меняются перетаскиванием. */
	public java.util.Map<String, float[]> positions = new java.util.HashMap<>();

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("nightvisual.json");
	public static Config INSTANCE = load();

	/** Главный цвет темы без прозрачности (0xRRGGBB). */
	public int rgb() {
		if (!rainbow) return Themes.current().a();
		return hue(0);
	}

	/** Второй цвет темы: вместе с первым даёт переход. */
	public int rgb2() {
		if (!rainbow) return Themes.current().b();
		return hue(0.2f);
	}

	/** Акцент темы для бликов. */
	public int rgb3() {
		if (!rainbow) return Themes.current().c();
		return hue(0.4f);
	}

	private static int hue(float offset) {
		float hue = (System.currentTimeMillis() % 4000L) / 4000f + offset;
		return java.awt.Color.HSBtoRGB(hue, 0.7f, 1f) & 0xFFFFFF;
	}

	/** "#RRGGBB" в число; если код неверный — белый. */
	public static int hex(String text) {
		String s = text.startsWith("#") ? text.substring(1) : text;
		try {
			return s.length() == 6 ? Integer.parseInt(s, 16) : 0xFFFFFF;
		} catch (NumberFormatException e) {
			return 0xFFFFFF;
		}
	}

	public int argb(int alpha) {
		return (alpha << 24) | rgb();
	}

	private static Config load() {
		try {
			if (Files.exists(FILE)) {
				Config c = GSON.fromJson(Files.readString(FILE), Config.class);
				if (c != null) return c;
			}
		} catch (IOException | RuntimeException e) {
			System.err.println("[nightvisual] bad config: " + e);
		}
		return new Config();
	}

	public void save() {
		try {
			Files.writeString(FILE, GSON.toJson(this));
		} catch (IOException e) {
			System.err.println("[nightvisual] cannot save config: " + e);
		}
	}
}
