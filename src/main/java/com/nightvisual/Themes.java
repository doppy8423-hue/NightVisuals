package com.nightvisual;

import java.util.List;

/** Готовые темы: два цвета перехода и акцент. От них зависят меню, HUD и эффекты. */
public final class Themes {
	public record Theme(String id, String ru, String en, int a, int b, int c) {}

	public static final List<Theme> LIST = List.of(
			t("purple_night", "Пурпурная ночь", "Purple Night", 0x8A5CFF, 0x4B1FA8, 0xD9A8FF),
			t("neon_dusk", "Неоновые сумерки", "Neon Dusk", 0xFF3DCB, 0x5B2BFF, 0xFFC2F0),
			t("frozen_night", "Морозная ночь", "Frozen Night", 0x7FDBFF, 0x3A4BD8, 0xE3F8FF),
			t("nightmare", "Кошмар", "Nightmare", 0xFF2D55, 0x3B0A45, 0xFF9BB0),
			t("forest_spirit", "Лесной дух", "Forest Spirit", 0x3DF2A0, 0x0E5C63, 0xC8FFE6),
			t("molten", "Расплав", "Molten", 0xFF9F1C, 0xC1121F, 0xFFE29A),
			t("deep_abyss", "Бездна", "Deep Abyss", 0x2EC4FF, 0x0A1650, 0xA8E6FF),
			t("cotton_dream", "Ватный сон", "Cotton Dream", 0xFF9ECF, 0x8EC5FF, 0xFFF0FA),
			t("venom", "Яд", "Venom", 0xA6FF2E, 0x4B1D7A, 0xE8FFB8),
			t("royal_gold", "Королевское золото", "Royal Gold", 0xFFD15C, 0x6A2CB8, 0xFFF0C2),
			t("moonlight", "Лунный свет", "Moonlight", 0xDCE3FF, 0x5A6188, 0xFFFFFF));

	private static Theme found;

	private static Theme t(String id, String ru, String en, int a, int b, int c) {
		return new Theme(id, ru, en, a, b, c);
	}

	/** Выбранная тема; «custom» собирается из своих цветов. */
	public static Theme current() {
		Config cfg = Config.INSTANCE;
		if (cfg.theme.isEmpty()) {
			// перенос старой настройки «цвет клиента»
			if ((cfg.color & 0xFFFFFF) == 0x8A5CFF) cfg.theme = "purple_night";
			else {
				cfg.theme = "custom";
				cfg.customA = String.format("#%06X", cfg.color & 0xFFFFFF);
			}
		}
		if (cfg.theme.equals("custom")) {
			return new Theme("custom", "Своя тема", "Custom", Config.hex(cfg.customA), Config.hex(cfg.customB), Config.hex(cfg.customC));
		}
		if (found != null && found.id().equals(cfg.theme)) return found;
		for (Theme theme : LIST) {
			if (theme.id().equals(cfg.theme)) return found = theme;
		}
		return LIST.get(0);
	}

	/** Переход между двумя цветами темы, t от 0 до 1 (0xRRGGBB). */
	public static int blend(float t) {
		return Ui.mix(Config.INSTANCE.rgb(), Config.INSTANCE.rgb2(), Math.max(0, Math.min(1, t)));
	}

	/** Где точка круга в переходе: 0 — первый цвет, 1 — второй. Две половины с мягким стыком, медленно крутятся. */
	public static float side(double angle) {
		double turn = (System.currentTimeMillis() % 6000L) / 6000.0 * Math.PI * 2;
		return (float) Math.max(0, Math.min(1, 0.5 - Math.cos(angle - turn) * 2));
	}

	/** Цвет круга под этим углом (0xRRGGBB): половина одним цветом темы, половина другим. */
	public static int half(double angle) {
		return blend(side(angle));
	}

	/** Перелив двух цветов темы с бегущим светлым бликом; offset — место вдоль фигуры. */
	public static int shimmer(float offset) {
		float glint = (System.currentTimeMillis() % 2200L) / 2200f - offset;
		float shine = (float) Math.pow(0.5 + 0.5 * Math.cos(glint * Math.PI * 2), 10);
		return Ui.mix(flow(-offset), 0xFFFFFF, 0.65f * shine) & 0xFFFFFF;
	}

	/** Цвет, который со временем переливается между двумя цветами темы. */
	public static int flow(float offset) {
		float phase = (System.currentTimeMillis() % 3000L) / 3000f + offset;
		return blend(0.5f - 0.5f * (float) Math.cos(phase * Math.PI * 2));
	}
}
