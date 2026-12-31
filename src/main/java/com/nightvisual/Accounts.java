package com.nightvisual;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.ProfileResult;
import com.nightvisual.mixin.SessionAccessor;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportEnvironment;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
import net.minecraft.client.telemetry.ClientTelemetryManager;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Смена ника без перезапуска игры (только пиратские/offline аккаунты).
 * Хранятся одни ники; пароли и токены мод не спрашивает и не записывает.
 */
public final class Accounts {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("nightvisual-accounts.txt");
	private static List<String> names;
	/** Аккаунт, с которым игру запустил лаунчер: запоминается перед первой сменой. */
	private static Runnable restore;
	private static String launcher;

	static List<String> names() {
		if (names == null) {
			names = new ArrayList<>();
			try {
				if (Files.exists(FILE)) {
					for (String line : Files.readAllLines(FILE, StandardCharsets.UTF_8)) {
						if (valid(line.trim()) && !names.contains(line.trim())) names.add(line.trim());
					}
				}
			} catch (IOException ignored) {
				// список просто будет пустым
			}
		}
		return names;
	}

	static boolean valid(String name) {
		return name.matches("[A-Za-z0-9_]{3,16}");
	}

	static void add(String name) {
		if (!names().contains(name)) names.add(name);
		save();
	}

	static void remove(String name) {
		names().remove(name);
		save();
	}

	private static void save() {
		try {
			Files.write(FILE, names, StandardCharsets.UTF_8);
		} catch (IOException ignored) {
			// не записалось — список останется до выхода из игры
		}
	}

	static String current() {
		return Minecraft.getInstance().getUser().getName();
	}

	/** Ник из лаунчера, если сейчас выбран другой; иначе null. */
	static String launcher() {
		return restore == null || current().equals(launcher) ? null : launcher;
	}

	static void backToLauncher() {
		if (restore != null) restore.run();
	}

	static void use(String name) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null || !valid(name)) return; // только из главного меню
		SessionAccessor session = (SessionAccessor) mc;
		if (restore == null) remember(mc, session);
		// такой же UUID, какой даёт игроку пиратский сервер
		UUID id = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
		User user = new User(name, id, "0", Optional.empty(), Optional.empty());
		UserApiService api = UserApiService.OFFLINE;
		session.nv$setUser(user);
		session.nv$setProfile(CompletableFuture.<ProfileResult>completedFuture(null));
		session.nv$setApi(api);
		session.nv$setProperties(CompletableFuture.completedFuture(UserApiService.OFFLINE_PROPERTIES));
		session.nv$setSocial(new PlayerSocialManager(mc, api));
		session.nv$setTelemetry(new ClientTelemetryManager(mc, api, user));
		session.nv$setKeys(ProfileKeyPairManager.EMPTY_KEY_MANAGER);
		session.nv$setReporting(ReportingContext.create(ReportEnvironment.local(), api));
		mc.updateTitle();
	}

	private static void remember(Minecraft mc, SessionAccessor s) {
		var user = s.nv$user();
		var profile = s.nv$profile();
		var api = s.nv$api();
		var properties = s.nv$properties();
		var social = s.nv$social();
		var telemetry = s.nv$telemetry();
		var keys = s.nv$keys();
		var reporting = s.nv$reporting();
		launcher = user.getName();
		restore = () -> {
			if (mc.level != null) return;
			s.nv$setUser(user);
			s.nv$setProfile(profile);
			s.nv$setApi(api);
			s.nv$setProperties(properties);
			s.nv$setSocial(social);
			s.nv$setTelemetry(telemetry);
			s.nv$setKeys(keys);
			s.nv$setReporting(reporting);
			mc.updateTitle();
		};
	}

	private Accounts() {}
}
