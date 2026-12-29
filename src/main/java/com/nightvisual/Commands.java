package com.nightvisual;

import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.util.Locale;

/** Команды визуала из чата. Всё, что начинается с ".cfg", на сервер не отправляется. */
final class Commands {
	static void register() {
		ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
			String[] words = message.trim().toLowerCase(Locale.ROOT).split("\\s+");
			if (!words[0].equals(".cfg")) return true;
			if (words.length == 2 && words[1].equals("dir")) {
				Configs.openFolder();
				say(Lang.t("Папка конфига открыта!", "Config folder opened!"));
			} else {
				say(Lang.t("Команда: .cfg dir", "Usage: .cfg dir"));
			}
			return false;
		});
	}

	private static void say(String text) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		mc.player.displayClientMessage(Component.literal("[NightMareVisuals] ").withStyle(ChatFormatting.LIGHT_PURPLE)
				.append(Component.literal(text).withStyle(ChatFormatting.WHITE)), false);
	}

	static void open(java.nio.file.Path dir) {
		Util.getPlatform().openPath(dir);
	}
}
