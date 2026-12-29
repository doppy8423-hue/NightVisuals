package com.nightvisual;

import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Друзья по нику. Хранятся отдельно от конфигов, чтобы загрузка .cfg их не стирала. */
public final class Friends {
	private static final Path FILE = FabricLoader.getInstance().getGameDir().resolve("nightvisual").resolve("friends.txt");
	/** ник в нижнем регистре -> как ввели */
	private static final Map<String, String> LIST = new LinkedHashMap<>();

	static void register() {
		try {
			if (Files.exists(FILE)) for (String line : Files.readAllLines(FILE)) put(line);
		} catch (IOException e) {
			System.err.println("[nightvisual] cannot read friends: " + e);
		}
		// FAIL отменяет удар на клиенте: пакет на сервер не уходит
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
				level.isClientSide() && Config.INSTANCE.noFriendDamage && entity instanceof Player other
						&& isFriend(other.getGameProfile().name()) ? InteractionResult.FAIL : InteractionResult.PASS);
	}

	private static boolean put(String name) {
		String nick = name.trim();
		if (nick.isEmpty() || nick.length() > 16 || nick.contains(" ")) return false;
		return LIST.putIfAbsent(nick.toLowerCase(Locale.ROOT), nick) == null;
	}

	static boolean add(String name) {
		if (!put(name)) return false;
		save();
		return true;
	}

	static void remove(String name) {
		if (LIST.remove(name.toLowerCase(Locale.ROOT)) != null) save();
	}

	public static boolean isFriend(String name) {
		return LIST.containsKey(name.toLowerCase(Locale.ROOT));
	}

	static List<String> list() {
		return new ArrayList<>(LIST.values());
	}

	private static void save() {
		try {
			Files.createDirectories(FILE.getParent());
			Files.write(FILE, LIST.values());
		} catch (IOException e) {
			System.err.println("[nightvisual] cannot save friends: " + e);
		}
	}
}
