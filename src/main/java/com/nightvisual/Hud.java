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
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.function.BooleanSupplier;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Hud {
	private static final EquipmentSlot[] ARMOR = {
			EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	/** true, пока открыт редактор HUD: показываем примеры пустых элементов. */
	public static boolean editing;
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

		hideable(VanillaHudElements.SCOREBOARD, () -> Config.INSTANCE.noScoreboard);
		hideable(VanillaHudElements.BOSS_BAR, () -> Config.INSTANCE.noBossbar);
		hideable(VanillaHudElements.STATUS_EFFECTS, () -> Config.INSTANCE.noEffectIcons);
		hideable(VanillaHudElements.MISC_OVERLAYS, () -> Config.INSTANCE.noOverlays);
	}

	/** Оборачивает ванильный элемент: не рисует его, если включено «убрать». */
	private static void hideable(Identifier id, BooleanSupplier hidden) {
		HudElementRegistry.replaceElement(id, vanilla -> (graphics, delta) -> {
			if (!hidden.getAsBoolean()) vanilla.render(graphics, delta);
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

	private static int panelColor() {
		return ((int) (Config.INSTANCE.hudAlpha * 255) << 24) | 0x0E0E14;
	}

	private static void panel(GuiGraphics g, int x, int y, int w, int h) {
		int r = (int) Config.INSTANCE.hudRound;
		Ui.round(g, x - 1, y - 1, w + 2, h + 2, r + 1, Config.INSTANCE.argb(0x30));
		Ui.round(g, x, y, w, h, r, panelColor());
	}

	private static void render(GuiGraphics g, DeltaTracker delta) {
		BOUNDS.clear();
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		Config cfg = Config.INSTANCE;
		int accent = cfg.argb(255);

		if (cfg.watermark) watermark(g, mc, cfg, accent);
		if (cfg.info) coords(g, mc, accent);
		if (cfg.effects) effects(g, mc, accent);
		if (cfg.armor) armor(g, mc, accent);
		if (cfg.keys) keys(g, mc, accent);
		if (cfg.targetHud) target(g, mc, accent);
		if (cfg.moduleList) modules(g, cfg, accent);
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
		Ui.logo(g, x + 3, y + 3, 12);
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
		if (rows.isEmpty() && !editing) return;

		int h = 18 + rows.size() * 14 + 3;
		int[] b = place(g, "effects", w, h, 6, 30);
		int x = b[0], y = b[1];
		panel(g, x, y, w, h);
		Ui.text(g, Lang.t("Эффекты", "Effects"), x + 7, y + 5, TEXT);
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
		if (items.isEmpty() && editing) items.add(new ItemStack(Items.DIAMOND_CHESTPLATE));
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
		Ui.round(g, x, y + 44, 64, 14, 4, mc.options.keyJump.isDown() ? accent : panelColor());
		Ui.round(g, x + 20, y + 50, 24, 2, 1, TEXT);
	}

	private static void target(GuiGraphics g, Minecraft mc, int accent) {
		LivingEntity entity = Effects.target;
		boolean alive = entity != null && entity.isAlive() && !entity.isInvisible()
				&& System.currentTimeMillis() - Effects.targetTime < 4000;
		if (!alive && !editing) return;
		if (!alive) entity = mc.player;

		String name = entity.getDisplayName().getString();
		float health = entity.getHealth();
		float part = Math.max(0, Math.min(1, health / entity.getMaxHealth()));
		int w = Math.max(120, Ui.width(name) + 20);
		int[] b = place(g, "target", w, 34, g.guiWidth() / 2 + 20, g.guiHeight() / 2 + 20);
		int x = b[0], y = b[1];
		panel(g, x, y, w, 34);
		Ui.text(g, name, x + 9, y + 7, TEXT);
		Ui.text(g, String.format("%.1f HP", health), x + 9, y + 18, DIM);
		Ui.round(g, x + 9, y + 28, w - 18, 3, 1, 0xFF33333F);
		Ui.round(g, x + 9, y + 28, Math.round((w - 18) * part), 3, 1, accent);
	}

	private static void modules(GuiGraphics g, Config c, int accent) {
		List<String> on = new ArrayList<>();
		if (c.gamma) on.add("Gamma");
		if (c.hitbox) on.add("Hitboxes");
		if (c.trail) on.add("Trail");
		if (c.chinaHat) on.add("China Hat");
		if (c.halo) on.add("Halo");
		if (c.jumpCircle) on.add("Jump Circle");
		if (c.hitParticles) on.add("Hit Particles");
		if (c.fireflies) on.add("Fireflies");
		if (on.isEmpty()) return;
		on.sort((p, q) -> Ui.width(q) - Ui.width(p));
		int w = Ui.width(on.get(0)) + 16;
		int[] b = place(g, "modules", w, on.size() * 14, g.guiWidth() - w - 4, g.guiHeight() / 2 - 100);
		for (int i = 0; i < on.size(); i++) {
			int y = b[1] + i * 14;
			Ui.round(g, b[0], y, w, 13, 4, panelColor());
			Ui.round(g, b[0] + w - 3, y + 3, 2, 7, 1, accent);
			Ui.text(g, on.get(i), b[0] + 6, y + 3, TEXT);
		}
	}

	private static void key(GuiGraphics g, KeyMapping mapping, String label, int x, int y, int size, int accent) {
		Ui.round(g, x, y, size, size, 4, mapping.isDown() ? accent : panelColor());
		Ui.text(g, label, x + (size - Ui.width(label)) / 2, y + 6, TEXT);
	}
}
