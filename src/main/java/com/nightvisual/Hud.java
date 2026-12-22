package com.nightvisual;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Hud {
	private static final EquipmentSlot[] ARMOR = {
			EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final int PANEL = 0xE6101016;
	private static final int TEXT = 0xFFF2F2F7;
	private static final int DIM = 0xFF9A9AAE;

	/** Где сейчас нарисованы элементы {x, y, w, h} — нужно для перетаскивания. */
	public static final Map<String, int[]> BOUNDS = new LinkedHashMap<>();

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

	/** Позиция элемента: сохранённая или стандартная, всегда в пределах экрана. */
	private static int[] place(GuiGraphics g, String id, int w, int h, int defX, int defY) {
		float[] saved = Config.INSTANCE.positions.get(id);
		int x = saved == null ? defX : Math.round(saved[0] * g.guiWidth());
		int y = saved == null ? defY : Math.round(saved[1] * g.guiHeight());
		x = Math.max(0, Math.min(x, g.guiWidth() - w));
		y = Math.max(0, Math.min(y, g.guiHeight() - h));
		int[] bounds = {x, y, w, h};
		BOUNDS.put(id, bounds);
		return bounds;
	}

	private static void panel(GuiGraphics g, int x, int y, int w, int h) {
		Ui.round(g, x, y, w, h, 5, PANEL);
	}

	private static void render(GuiGraphics g, DeltaTracker delta) {
		BOUNDS.clear();
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.getDebugOverlay().showDebugScreen()) return;
		Config cfg = Config.INSTANCE;
		int accent = cfg.argb(255);

		if (cfg.watermark) watermark(g, mc, cfg, accent);
		if (cfg.info) coords(g, mc, accent);
		if (cfg.effects) effects(g, mc, accent);
		if (cfg.armor) armor(g, mc, accent);
		if (cfg.keys) keys(g, mc, accent);
	}

	private static void watermark(GuiGraphics g, Minecraft mc, Config cfg, int accent) {
		int ping = 0;
		if (mc.getConnection() != null) {
			PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
			if (info != null) ping = info.getLatency();
		}
		String stats = mc.getFps() + " fps   " + ping + " ms";
		int nameWidth = Ui.width(cfg.name);
		int w = nameWidth + Ui.width(stats) + 34;
		int[] b = place(g, "watermark", w, 18, 6, 6);
		int x = b[0], y = b[1];
		panel(g, x, y, w, 18);
		Ui.round(g, x + 7, y + 6, 6, 6, 3, accent);
		Ui.text(g, cfg.name, x + 17, y + 5, TEXT);
		g.fill(x + nameWidth + 22, y + 5, x + nameWidth + 23, y + 13, 0xFF33333F);
		Ui.text(g, stats, x + nameWidth + 28, y + 5, DIM);
	}

	private static void coords(GuiGraphics g, Minecraft mc, int accent) {
		String text = String.format("%d  %d  %d", mc.player.blockPosition().getX(),
				mc.player.blockPosition().getY(), mc.player.blockPosition().getZ());
		int w = Ui.width(text) + 36;
		int[] b = place(g, "coords", w, 18, 6, g.guiHeight() - 40);
		panel(g, b[0], b[1], w, 18);
		Ui.text(g, "XYZ", b[0] + 7, b[1] + 5, accent);
		Ui.text(g, text, b[0] + 29, b[1] + 5, TEXT);
	}

	private static void effects(GuiGraphics g, Minecraft mc, int accent) {
		List<String[]> rows = new ArrayList<>();
		List<MobEffectInstance> list = new ArrayList<>(mc.player.getActiveEffects());
		int w = 100;
		for (MobEffectInstance e : list) {
			String name = e.getEffect().value().getDisplayName().getString() + " " + (e.getAmplifier() + 1);
			String time = "∞";
			if (!e.isInfiniteDuration()) {
				int s = e.getDuration() / 20;
				time = String.format("%d:%02d", s / 60, s % 60);
			}
			rows.add(new String[]{name, time});
			w = Math.max(w, Ui.width(name) + Ui.width(time) + 40);
		}
		if (rows.isEmpty()) return;

		int h = 18 + rows.size() * 14 + 3;
		int[] b = place(g, "effects", w, h, 6, 30);
		int x = b[0], y = b[1];
		panel(g, x, y, w, h);
		Ui.text(g, "Эффекты", x + 7, y + 5, TEXT);
		Ui.round(g, x + 7, y + 16, w - 14, 1, 0, accent);
		for (int i = 0; i < rows.size(); i++) {
			int ry = y + 20 + i * 14;
			g.blitSprite(RenderPipelines.GUI_TEXTURED, Gui.getMobEffectSprite(list.get(i).getEffect()), x + 7, ry, 10, 10);
			Ui.text(g, rows.get(i)[0], x + 21, ry + 1, TEXT);
			Ui.text(g, rows.get(i)[1], x + w - 7 - Ui.width(rows.get(i)[1]), ry + 1, DIM);
		}
	}

	private static void armor(GuiGraphics g, Minecraft mc, int accent) {
		List<ItemStack> items = new ArrayList<>();
		for (EquipmentSlot slot : ARMOR) {
			ItemStack stack = mc.player.getItemBySlot(slot);
			if (!stack.isEmpty()) items.add(stack);
		}
		if (items.isEmpty()) return;

		int w = items.size() * 22 + 6;
		int[] b = place(g, "armor", w, 28, g.guiWidth() / 2 + 98, g.guiHeight() - 30);
		int x = b[0], y = b[1];
		panel(g, x, y, w, 28);
		for (int i = 0; i < items.size(); i++) {
			ItemStack stack = items.get(i);
			int ix = x + 6 + i * 22;
			g.renderItem(stack, ix, y + 4);
			if (stack.isDamageableItem()) {
				float left = 1f - stack.getDamageValue() / (float) stack.getMaxDamage();
				Ui.round(g, ix, y + 22, 16, 2, 1, 0xFF33333F);
				Ui.round(g, ix, y + 22, Math.round(16 * left), 2, 1, left > 0.3f ? accent : 0xFFFF4D6D);
			}
		}
	}

	private static void keys(GuiGraphics g, Minecraft mc, int accent) {
		int[] b = place(g, "keys", 64, 58, g.guiWidth() - 70, 6);
		int x = b[0], y = b[1];
		key(g, mc.options.keyUp, "W", x + 22, y, 20, accent);
		key(g, mc.options.keyLeft, "A", x, y + 22, 20, accent);
		key(g, mc.options.keyDown, "S", x + 22, y + 22, 20, accent);
		key(g, mc.options.keyRight, "D", x + 44, y + 22, 20, accent);
		Ui.round(g, x, y + 44, 64, 14, 4, mc.options.keyJump.isDown() ? accent : PANEL);
		Ui.round(g, x + 20, y + 50, 24, 2, 1, TEXT);
	}

	private static void key(GuiGraphics g, KeyMapping mapping, String label, int x, int y, int size, int accent) {
		Ui.round(g, x, y, size, size, 4, mapping.isDown() ? accent : PANEL);
		Ui.text(g, label, x + (size - Ui.width(label)) / 2, y + 6, TEXT);
	}
}
