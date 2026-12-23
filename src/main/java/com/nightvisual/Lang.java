package com.nightvisual;

/** Язык интерфейса мода, выбирается в настройках. */
public final class Lang {
	public static String t(String ru, String en) {
		return Config.INSTANCE.english ? en : ru;
	}
}
