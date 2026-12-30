package com.nightvisual;

/** Своё соотношение сторон: растягивает только картинку мира, HUD и меню не меняются. */
public final class Aspect {
	static final String[] NAMES = {"4:3", "5:4", "1:1", "16:10", "16:9", "21:9"};
	private static final float[] VALUES = {4f / 3, 5f / 4, 1, 16f / 10, 16f / 9, 21f / 9};

	/** 0 — функция выключена. */
	public static float ratio() {
		Config c = Config.INSTANCE;
		if (!c.aspect) return 0;
		if (c.aspectMode >= 0 && c.aspectMode < VALUES.length) return VALUES[c.aspectMode];
		return Math.max(0.5f, Math.min(3f, c.aspectValue));
	}
}
