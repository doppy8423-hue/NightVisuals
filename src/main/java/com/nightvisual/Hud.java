package com.nightvisual;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

public final class Hud {
	private static final EquipmentSlot[] ARMOR = {
			EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	public static void register() {
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, NightVisual.id("hud"), Hud::render);

		HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, vanilla -> (graphics, delta) -> {
			Minecraft mc = Minecraft.getInstance();
			if (Config.INSTANCE.crosshair && mc.options.getCameraType().isFirstPerson()) {
				crosshair(graphics);
			} else {
				vanilla.render(graphics, delta);
			}
		});
	}

	private static void crosshair(GuiGraphics g) {
		int x = g.guiWidth() / 2;
		int y = g.guiHeight() / 2;
		int c = Config.INSTANCE.argb(255);
		int gap = (int) Config.INSTANCE.crossGap;
		int len = (int) Config.INSTANCE.crossLength;
		g.fill(x - gap - len, y, x - gap, y + 1, c);
		g.fill(x + gap + 1, y, x + gap + 1 + len, y + 1, c);
		g.fill(x, y - gap - len, x + 1, y - gap, c);
		g.fill(x, y + gap + 1, x + 1, y + gap + 1 + len, c);
	}

	private static void render(GuiGraphics g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.getDebugOverlay().showDebugScreen()) return;
		Config cfg = Config.INSTANCE;
		int y = 4;

		if (cfg.watermark) y = line(g, cfg.name, y, cfg.argb(255));
		if (cfg.info) {
			int ping = 0;
			if (mc.getConnection() != null) {
				PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
				if (info != null) ping = info.getLatency();
			}
			y = line(g, "FPS: " + mc.getFps() + "  Ping: " + ping + " ms", y, 0xFFFFFFFF);
			y = line(g, String.format("XYZ: %.1f %.1f %.1f",
					mc.player.getX(), mc.player.getY(), mc.player.getZ()), y, 0xFFFFFFFF);
		}
		if (cfg.effects) {
			for (MobEffectInstance e : mc.player.getActiveEffects()) {
				String time = "∞";
				if (!e.isInfiniteDuration()) {
					int s = e.getDuration() / 20;
					time = String.format("%d:%02d", s / 60, s % 60);
				}
				String text = e.getEffect().value().getDisplayName().getString()
						+ " " + (e.getAmplifier() + 1) + "  " + time;
				y = line(g, text, y, cfg.argb(255));
			}
		}
		if (cfg.armor) {
			// справа от хотбара
			int x = g.guiWidth() / 2 + 100;
			int ay = g.guiHeight() - 20;
			for (EquipmentSlot slot : ARMOR) {
				ItemStack stack = mc.player.getItemBySlot(slot);
				if (stack.isEmpty()) continue;
				g.renderItem(stack, x, ay);
				g.renderItemDecorations(mc.font, stack, x, ay);
				x += 18;
			}
		}
	}

	private static int line(GuiGraphics g, String text, int y, int color) {
		Minecraft mc = Minecraft.getInstance();
		g.fill(3, y - 1, 7 + mc.font.width(text), y + 10, 0x80000000);
		g.drawString(mc.font, text, 5, y + 1, color, true);
		return y + 12;
	}
}
