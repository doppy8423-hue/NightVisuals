package com.nightvisual;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.*;

/** Обмен косметикой между игроками с этим модом (сервер: папка server/). */
public final class CosmeticSync {
	/** Адрес твоего Worker, например https://nightvisual-sync.ИМЯ.workers.dev/sync */
	private static final String URL = "https://nightvisual-sync.llvf2911.workers.dev/sync";

	private static final Gson GSON = new Gson();
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
	/** Готовые настройки других игроков. Заменяется целиком. */
	private static volatile Map<UUID, Config> others = Map.of();
	private static String secret;
	private static int wait = 100;
	private static boolean busy;

	static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(CosmeticSync::tick);
	}

	static Config look(UUID id) {
		// на манекене показываем свою же косметику, чтобы видеть её со стороны
		if (FakePlayer.ID.equals(id)) return Config.INSTANCE.fakeLook ? Config.INSTANCE : null;
		return Config.INSTANCE.sync ? others.get(id) : null;
	}

	/** Показывать ли значок в табе. */
	public static boolean uses(UUID id) {
		Minecraft mc = Minecraft.getInstance();
		return (mc.player != null && mc.player.getUUID().equals(id)) || look(id) != null;
	}

	public static net.minecraft.network.chat.Component withBadge(net.minecraft.network.chat.Component name) {
		var badge = net.minecraft.network.chat.Component.literal("\uE000").withStyle(net.minecraft.network.chat.Style.EMPTY
				.withFont(new net.minecraft.network.chat.FontDescription.Resource(NightVisual.id("badge"))).withColor(0xFFFFFF));
		return net.minecraft.network.chat.Component.empty().append(badge).append(" ").append(name);
	}

	private static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null || mc.getConnection() == null) {
			others = Map.of();
			wait = 100;
			return;
		}
		if (URL.isEmpty() || !Config.INSTANCE.sync || busy || --wait > 0) return;
		wait = 600; // раз в 30 секунд

		// сначала те, кто рядом, потом остальные из таба
		Set<UUID> want = new LinkedHashSet<>();
		mc.level.players().forEach(p -> want.add(p.getUUID()));
		mc.getConnection().getOnlinePlayers().forEach(p -> want.add(p.getProfile().id()));
		want.remove(mc.player.getUUID());
		want.remove(FakePlayer.ID);

		Map<String, Object> body = new HashMap<>();
		body.put("uuid", mc.player.getUUID().toString());
		body.put("secret", secret());
		body.put("look", Look.of(Config.INSTANCE));
		body.put("want", want.stream().limit(200).map(UUID::toString).toList());

		HttpRequest request = HttpRequest.newBuilder(URI.create(URL))
				.timeout(Duration.ofSeconds(8))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body)))
				.build();
		busy = true;
		HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString())
				.whenComplete((response, error) -> mc.execute(() -> {
					busy = false;
					if (error != null || response.statusCode() != 200) return;
					try {
						Map<String, Look> looks = GSON.fromJson(response.body(), new TypeToken<Map<String, Look>>() {}.getType());
						Map<UUID, Config> next = new HashMap<>();
						looks.forEach((id, l) -> next.put(UUID.fromString(id), l.toConfig()));
						others = next;
					} catch (RuntimeException e) {
						System.err.println("[nightvisual] bad sync answer: " + e);
					}
				}));
	}

	/** Случайный ключ: сервер запоминает его, чтобы никто другой не менял твою косметику. */
	private static String secret() {
		if (secret != null) return secret;
		Path file = FabricLoader.getInstance().getConfigDir().resolve("nightvisual-sync.key");
		try {
			if (Files.exists(file)) secret = Files.readString(file).trim();
			if (secret == null || secret.length() < 32) {
				secret = UUID.randomUUID().toString() + UUID.randomUUID();
				Files.writeString(file, secret);
			}
		} catch (IOException e) {
			secret = UUID.randomUUID().toString() + UUID.randomUUID();
		}
		return secret;
	}
}
