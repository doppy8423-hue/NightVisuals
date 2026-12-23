package com.nightvisual;

/** Темы неба и тумана. Меняется только картинка у тебя. */
public final class Sky {
	/** Номер темы «свой цвет». */
	public static final int CUSTOM = 3;

	/** {название, name, небо, туман, яркость звёзд}. Порядок не менять: номер хранится в настройках. */
	public record Theme(String ru, String en, int sky, int fog, float stars) {}

	public static final Theme[] THEMES = {
			new Theme("Фиолетовая", "Purple", 0x2A1458, 0x6B3FC0, 0),
			new Theme("Звёздная ночь", "Starry night", 0x050814, 0x0B1022, 1),
			new Theme("Закат", "Sunset", 0x5B5FB8, 0xFF8A5C, 0),
			new Theme("Свой цвет (HEX)", "Custom (HEX)", 0, 0, 0),
			new Theme("Кровавая ночь", "Blood night", 0x1A0306, 0x6E0F1A, 0.6f),
			new Theme("Сакура", "Sakura", 0xC98BD8, 0xFFC2DD, 0),
			new Theme("Изумруд", "Emerald", 0x06291F, 0x2FAE7E, 0.3f),
			new Theme("Океан", "Ocean", 0x0B3D91, 0x57C7E8, 0),
			new Theme("Неон", "Synthwave", 0x16063A, 0xFF3FA4, 0.7f),
			new Theme("Золотой час", "Golden hour", 0x6F8FD0, 0xFFC763, 0),
			new Theme("Бездна", "Void", 0x000000, 0x000000, 1),
			new Theme("Лёд", "Ice", 0x8FC7F2, 0xE8F6FF, 0)};

	private static Theme theme() {
		int i = Config.INSTANCE.skyStyle;
		return THEMES[i >= 0 && i < THEMES.length ? i : 0];
	}

	public static int skyColor() {
		int rgb = Config.INSTANCE.skyStyle == CUSTOM ? Config.hex(Config.INSTANCE.skyColor) : theme().sky();
		return 0xFF000000 | rgb;
	}

	/** Цвет горизонта и дымки. */
	public static int fogColor() {
		if (Config.INSTANCE.skyStyle == CUSTOM) return Ui.mix(skyColor(), 0xFFFFFFFF, 0.3f);
		return 0xFF000000 | theme().fog();
	}

	public static int cloudColor() {
		return 0xCC000000 | (Ui.mix(fogColor(), 0xFFFFFFFF, 0.25f) & 0xFFFFFF);
	}

	public static float stars() {
		return theme().stars();
	}

	/** Угол солнца в градусах: 0 — полдень, 180 — полночь. */
	public static float sunAngle() {
		return ((Config.INSTANCE.skyHour - 12) * 15 + 360) % 360;
	}

	public static boolean night() {
		return Config.INSTANCE.skyHour < 5 || Config.INSTANCE.skyHour > 19;
	}
}
