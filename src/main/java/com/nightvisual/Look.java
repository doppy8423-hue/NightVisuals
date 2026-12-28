package com.nightvisual;

/** Косметика игрока: то, что отправляется другим. Имена полей как в Config. */
final class Look {
	boolean chinaHat, cape, wings, halo, rainbow, wingOwnColor;
	int color, wingStyle;
	float hatRadius, hatHeight, wingSize, wingSpeed, wingFlap, wingAlpha;
	String theme, customA, customB, customC, wingColor;

	static Look of(Config c) {
		Look l = new Look();
		l.chinaHat = c.chinaHat; l.cape = c.cape; l.wings = c.wings; l.halo = c.halo;
		l.rainbow = c.rainbow; l.wingOwnColor = c.wingOwnColor; l.color = c.color; l.wingStyle = c.wingStyle;
		l.hatRadius = c.hatRadius; l.hatHeight = c.hatHeight; l.wingSize = c.wingSize;
		l.wingSpeed = c.wingSpeed; l.wingFlap = c.wingFlap; l.wingAlpha = c.wingAlpha;
		l.theme = c.theme; l.customA = c.customA; l.customB = c.customB; l.customC = c.customC;
		l.wingColor = c.wingColor;
		return l;
	}

	/** Временный Config для отрисовки чужой косметики. Чужие числа ограничиваются. */
	Config toConfig() {
		Config c = new Config();
		c.chinaHat = chinaHat; c.cape = cape; c.wings = wings; c.halo = halo;
		c.rainbow = rainbow; c.wingOwnColor = wingOwnColor; c.color = color; c.wingStyle = wingStyle;
		c.hatRadius = clamp(hatRadius, 0.1f, 1.5f); c.hatHeight = clamp(hatHeight, 0.05f, 1f);
		c.wingSize = clamp(wingSize, 0.3f, 2f); c.wingSpeed = clamp(wingSpeed, 0f, 3f);
		c.wingFlap = clamp(wingFlap, 0f, 2f); c.wingAlpha = clamp(wingAlpha, 0f, 1f);
		c.theme = text(theme); c.customA = text(customA); c.customB = text(customB);
		c.customC = text(customC); c.wingColor = text(wingColor);
		return c;
	}

	private static float clamp(float v, float min, float max) {
		return Float.isNaN(v) ? min : Math.max(min, Math.min(max, v));
	}

	private static String text(String s) {
		return s == null || s.length() > 32 ? "" : s;
	}
}
