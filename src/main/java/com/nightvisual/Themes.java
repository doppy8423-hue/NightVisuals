package com.nightvisual;

import java.util.List;

/** Готовые темы: два цвета перехода и акцент. От них зависят меню, HUD и эффекты. */
public final class Themes {
	public record Theme(String id, String ru, String en, int a, int b, int c) {}

	public static final List<Theme> LIST = List.of(
			t("purple_night", "Пурпурная ночь", "Purple Night", 0x8A5CFF, 0x4B1FA8, 0xD9A8FF),
			t("candy", "Конфетный", "Candy", 0xFC00FF, 0x00DBDE, 0xFFB3F8),
			t("violet_blue", "Фиолетово-голубой", "Violet Blue", 0x5433FF, 0x00FFFF, 0x9FC8FF),
			t("lilac", "Сиреневый", "Lilac", 0xC8A2C8, 0xB93B8F, 0xF2D9F2),
			t("mint_raspberry", "Мятно-малиновый", "Mint Raspberry", 0x0ABFBC, 0xFC354C, 0xB8FFF2),
			t("superman", "Супермен", "Superman", 0x0099F7, 0xF11712, 0xFFD23F),
			t("ruby", "Рубиновый", "Ruby", 0xE0115F, 0x9B111E, 0xFF8AB0),
			t("cosmos", "Космос", "Cosmos", 0xC33764, 0x1D2671, 0xFF9EC4),
			t("amethyst_yellow", "Аметисто-жёлтый", "Amethyst Yellow", 0x8E43ED, 0xF0EC8B, 0xD7B3FF),
			t("peach", "Персиковый", "Peach", 0xFFCBA4, 0xF47C64, 0xFFF0E0),
			t("lavender", "Лавандовый", "Lavender", 0xB57EDC, 0x7F50C0, 0xE6CCFF),
			t("lunada", "Лунада", "Lunada", 0x5433FF, 0xA5FECB, 0x20BDFF),
			t("purple_sea", "Пурпурно-морской", "Purple Sea", 0x8360C3, 0x2EBF91, 0xC4FFE4),
			t("sunset", "Солнечный закат", "Sunset", 0xFF4500, 0xFFA500, 0xFFE08A),
			t("orange_pink", "Оранжево-розовый", "Orange Pink", 0xFF6347, 0xFF69B4, 0xFFD0C2),
			t("blueberry", "Черника", "Blueberry", 0x7C7CB0, 0x29293D, 0xC9C9F0),
			t("eucalyptus", "Эвкалипт", "Eucalyptus", 0x44D7A8, 0x006442, 0xC2FFE9),
			t("mint_choco", "Мятный шоколад", "Mint Chocolate", 0x98FB98, 0x006400, 0xE1FFD6),
			t("raspberry", "Малиновый смузи", "Raspberry Smoothie", 0xFFB6C1, 0xFF1493, 0xFFE3EC),
			t("frostbite", "Обморожение", "Frostbite", 0x00FFFF, 0x003333, 0xD6FFFF),
			t("cold_berry", "Холодная ягода", "Cold Berry", 0xD5CCEA, 0x481F7A, 0xF4EEFF),
			t("storm_sea", "Грозовое море", "Storm Sea", 0x4158D0, 0x151540, 0x8FA8FF),
			t("cyber_blue", "Кибер-синий", "Cyber Blue", 0x00C6FF, 0x0052D4, 0x7DF9FF),
			t("crimson", "Багровый", "Crimson", 0xFF1F3D, 0x2B0005, 0xFF7A7A),
			t("emerald", "Изумруд", "Emerald", 0x00C97B, 0x034D36, 0x9CFFCB),
			t("rose", "Роза", "Rose", 0xFF6FA5, 0xC2185B, 0xFFD1E1),
			t("ice", "Лёд", "Ice", 0xE8FBFF, 0x6DD5FA, 0xFFFFFF),
			t("void", "Пустота", "Void", 0x7B2FF7, 0x0B0320, 0xB98CFF),
			t("gold", "Золото", "Gold", 0xFFD700, 0x5A4300, 0xFFF3B0),
			t("aqua", "Аква", "Aqua", 0x1FE5D0, 0x1488CC, 0xC9FFF8),
			t("blood_moon", "Кровавая луна", "Blood Moon", 0xB3001B, 0x3A0012, 0xFF5E57),
			t("arctic", "Арктика", "Arctic", 0x8EC5FC, 0xAAB4C4, 0xE9F1FF),
			t("toxic", "Токсик", "Toxic", 0xB6FF00, 0x1F8A00, 0xEFFF8A),
			t("amethyst", "Аметист", "Amethyst", 0x9D50BB, 0xFF4ECD, 0xE2B0FF),
			t("galaxy", "Галактика", "Galaxy", 0x2F6BFF, 0xFF5ACD, 0x9B5CFF),
			t("aurora", "Северное сияние", "Aurora", 0x00F5A0, 0x7B2FF7, 0x00D9F5),
			t("lava", "Лава", "Lava", 0xFF8008, 0xC0001A, 0xFFD36B),
			t("vaporwave", "Вейпорвейв", "Vaporwave", 0xFF71CE, 0x01CDFE, 0xFFFB96),
			t("sakura", "Сакура", "Sakura", 0xFFD1DC, 0xE75480, 0xFFFFFF),
			t("mono", "Монохром", "Monochrome", 0xF5F5F5, 0x55555F, 0xBDBDC7));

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
