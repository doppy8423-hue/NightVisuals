package com.nightvisual;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** Конфиги: файлы .cfg в папке .minecraft/nightvisual/configs */
public final class Configs {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path DIR = FabricLoader.getInstance().getGameDir().resolve("nightvisual").resolve("configs");

	/** Создаёт папку при запуске и кладёт в неё стандартный конфиг. */
	public static void init() {
		try {
			Files.createDirectories(DIR);
			if (!Files.exists(file("default"))) Files.writeString(file("default"), GSON.toJson(new Config()));
		} catch (IOException e) {
			System.err.println("[nightvisual] cannot create configs folder: " + e);
		}
	}

	private static Path file(String name) {
		return DIR.resolve(name + ".cfg");
	}

	static void openFolder() {
		try {
			Files.createDirectories(DIR);
		} catch (IOException e) {
			System.err.println("[nightvisual] cannot create configs folder: " + e);
		}
		Commands.open(DIR);
	}

	/** Убирает из имени всё, что нельзя в названии файла. */
	public static String clean(String name) {
		return name.replaceAll("[^\\p{L}\\p{N} _-]", "").trim();
	}

	public static List<String> list() {
		List<String> names = new ArrayList<>();
		try (Stream<Path> files = Files.list(DIR)) {
			files.map(p -> p.getFileName().toString())
					.filter(n -> n.endsWith(".cfg"))
					.sorted()
					.forEach(n -> names.add(n.substring(0, n.length() - 4)));
		} catch (IOException e) {
			System.err.println("[nightvisual] cannot list configs: " + e);
		}
		return names;
	}

	/** Первое свободное имя вида config-1. */
	public static String freeName() {
		int i = 1;
		while (Files.exists(file("config-" + i))) i++;
		return "config-" + i;
	}

	public static boolean save(String name) {
		try {
			Files.createDirectories(DIR);
			Files.writeString(file(name), GSON.toJson(Config.INSTANCE));
			return true;
		} catch (IOException e) {
			System.err.println("[nightvisual] cannot save " + name + ": " + e);
			return false;
		}
	}

	/** Переносит настройки из файла в действующие. */
	public static boolean load(String name) {
		try {
			Config loaded = GSON.fromJson(Files.readString(file(name)), Config.class);
			if (loaded == null) return false;
			for (Field field : Config.class.getDeclaredFields()) {
				if (Modifier.isStatic(field.getModifiers())) continue;
				Object value = field.get(loaded);
				if (value != null) field.set(Config.INSTANCE, value);
			}
			Config.INSTANCE.save();
			return true;
		} catch (IOException | ReflectiveOperationException | RuntimeException e) {
			System.err.println("[nightvisual] cannot load " + name + ": " + e);
			return false;
		}
	}

	/** Не стирает совсем: переименовывает в .bak, чтобы можно было вернуть. */
	public static void delete(String name) {
		try {
			Files.move(file(name), DIR.resolve(name + ".bak"), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			System.err.println("[nightvisual] cannot delete " + name + ": " + e);
		}
	}
}
