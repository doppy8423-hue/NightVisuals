package com.nightvisual;

/** Свой цвет неба и положение солнца. Меняется только картинка у тебя. */
public final class Sky {
	/** 0 фиолетовое, 1 ночь, 2 закат, 3 свой цвет. */
	public static int skyColor() {
		return 0xFF000000 | switch (Config.INSTANCE.skyStyle) {
			case 1 -> 0x050814;
			case 2 -> 0x5B5FB8;
			case 3 -> Config.hex(Config.INSTANCE.skyColor);
			default -> 0x2A1458;
		};
	}

	/** Цвет горизонта и дымки. */
	public static int fogColor() {
		return switch (Config.INSTANCE.skyStyle) {
			case 1 -> 0xFF0B1022;
			case 2 -> 0xFFFF8A5C;
			case 3 -> Ui.mix(skyColor(), 0xFFFFFFFF, 0.3f);
			default -> 0xFF6B3FC0;
		};
	}

	/** Угол солнца в градусах: 0 — полдень, 180 — полночь. */
	public static float sunAngle() {
		return ((Config.INSTANCE.skyHour - 12) * 15 + 360) % 360;
	}

	public static boolean night() {
		return Config.INSTANCE.skyHour < 5 || Config.INSTANCE.skyHour > 19;
	}
}
