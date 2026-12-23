package com.nightvisual;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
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

	/** Общая ширина левой колонки, чтобы панели стояли ровно. */
	private static int column = 130;
	private static String moving;
	private static double grabX, grabY;
	private static float shownHealth = 1, lagHealth = 1;

	/** Начать перетаскивание, если под курсором есть элемент HUD. */
	public static boolean startDrag(double px, double py) {
		for (var entry : BOUNDS.entrySet()) {
			int[] b = entry.getValue();
			if (px >= b[0] && px < b[0] + b[2] && py >= b[1] && py < b[1] + b[3]) {
				moving = entry.getKey();
				grabX = px - b[0];
				grabY = py - b[1];
				return true;
			}
		}
		return false;
	}

	/** Тащит элемент и «прилипает» к краям экрана и соседним элементам. */
	public static boolean drag(double px, double py, int screenW, int screenH) {
		int[] self = moving == null ? null : BOUNDS.get(moving);
		if (self == null) return false;
		int w = self[2], h = self[3];
		List<Integer> xs = new ArrayList<>(List.of(6, screenW - w - 6, (screenW - w) / 2));
		List<Integer> ys = new ArrayList<>(List.of(6, screenH - h - 6, (screenH - h) / 2));
		BOUNDS.forEach((id, b) -> {
			if (id.equals(moving)) return;
			xs.add(b[0]);
			xs.add(b[0] + b[2] - w);
			ys.add(b[1]);
			ys.add(b[1] + b[3] + 4);
			ys.add(b[1] - h - 4);
		});
		int x = snap((int) Math.round(px - grabX), xs);
		int y = snap((int) Math.round(py - grabY), ys);
		Config.INSTANCE.positions.put(moving, new float[]{x / (float) screenW, y / (float) screenH});
		return true;
	}

	private static int snap(int value, List<Integer> points) {
		for (int point : points) {
			if (Math.abs(value - point) <= 4) return point;
		}
		return value;
	}

	public static void stopDrag() {
		if (moving != null) {
			moving = null;
			Config.INSTANCE.save();
		}
	}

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

		column = 130;
		if (cfg.watermark) watermark(g, mc, cfg, accent);
		if (cfg.info) coords(g, mc, accent);
		if (cfg.effects) effects(g, mc, accent);
		if (cfg.armor) armor(g, mc, accent);
		if (cfg.keys) keys(g, mc, accent);
		if (cfg.targetHud) target(g, mc, accent);
		if (cfg.moduleList) modules(g, cfg, accent);
		// в чате показываем рамки: элементы можно таскать
		if (mc.screen instanceof ChatScreen) {
			for (int[] b : BOUNDS.values()) {
				int c = cfg.argb(0x90);
				g.fill(b[0], b[1] - 1, b[0] + b[2], b[1], c);
				g.fill(b[0], b[1] + b[3], b[0] + b[2], b[1] + b[3] + 1, c);
				g.fill(b[0] - 1, b[1], b[0], b[1] + b[3], c);
				g.fill(b[0] + b[2], b[1], b[0] + b[2] + 1, b[1] + b[3], c);
			}
		}
	}

	private static void watermark(GuiGraphics g, Minecraft mc, Config cfg, int accent) {
		int ping = 0;
		if (mc.getConnection() != null) {
			PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
			if (info != null) ping = info.getLatency();
		}
		String stats = mc.getFps() + " fps   " + ping + " ms";
		int nameWidth = Ui.width(cfg.name);
		int w = Math.max(130, (nameWidth + Ui.width(stats) + 34 + 7) / 8 * 8);
		column = w;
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
		int w = Math.max(column, Ui.width(text) + 36);
		int[] b = place(g, "coords", w, 18, 6, 28);
		panel(g, b[0], b[1], w, 18);
		Ui.text(g, "XYZ", b[0] + 7, b[1] + 5, accent);
		Ui.text(g, text, b[0] + 29, b[1] + 5, TEXT);
	}

	private static void effects(GuiGraphics g, Minecraft mc, int accent) {
		List<String[]> rows = new ArrayList<>();
		List<MobEffectInstance> list = new ArrayList<>(mc.player.getActiveEffects());
		// скрытое ночное зрение от Gamma не показываем
		list.removeIf(e -> e.getEffect().equals(MobEffects.NIGHT_VISION) && !e.showIcon());
		int w = column;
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
		int[] b = place(g, "effects", w, h, 6, 50);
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

		int w = items.size() * 28 + 6;
		int[] b = place(g, "armor", w, 40, g.guiWidth() / 2 + 98, g.guiHeight() - 44);
		int x = b[0], y = b[1];
		panel(g, x, y, w, 40);
		for (int i = 0; i < items.size(); i++) {
			ItemStack stack = items.get(i);
			int ix = x + 4 + i * 28;
			Ui.round(g, ix, y + 4, 26, 32, 5, 0x40FFFFFF);
			// иконка чуть крупнее обычной
			g.pose().pushMatrix();
			g.pose().translate(ix + 3, y + 5);
			g.pose().scale(1.25f);
			g.renderItem(stack, 0, 0);
			g.pose().popMatrix();

			float left = stack.isDamageableItem()
					? 1f - stack.getDamageValue() / (float) stack.getMaxDamage() : 1f;
			// неломаемые вещи (частые в китах) помечаем знаком бесконечности
			String label = stack.isDamageableItem() ? Math.round(left * 100) + "%" : "∞";
			int color = left > 0.5f ? 0xFF7CFFB0 : left > 0.25f ? 0xFFFFC233 : 0xFFFF4D6D;
			g.pose().pushMatrix();
			g.pose().translate(ix + 13, y + 27);
			g.pose().scale(0.75f);
			Ui.text(g, label, -Ui.width(label) / 2, 0, color);
			g.pose().popMatrix();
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
		long now = System.currentTimeMillis();
		// цель: на кого смотришь в упор или кого недавно ударил
		if (mc.crosshairPickEntity instanceof LivingEntity looked && !looked.isInvisible()
				&& looked.getType() != EntityType.ARMOR_STAND) {
			if (looked != Effects.target) shownHealth = lagHealth = looked.getHealth() / looked.getMaxHealth();
			Effects.target = looked;
			Effects.targetTime = now;
		}
		LivingEntity entity = Effects.target;
		boolean alive = entity != null && entity.isAlive() && !entity.isInvisible() && now - Effects.targetTime < 3000;
		if (!alive && !editing && !(mc.screen instanceof ChatScreen)) return;
		if (!alive) entity = mc.player;

		float health = entity.getHealth();
		float part = Math.max(0, Math.min(1, health / entity.getMaxHealth()));
		shownHealth += (part - shownHealth) * 0.2f;
		lagHealth = Math.max(shownHealth, lagHealth + (part - lagHealth) * 0.04f);

		List<ItemStack> gear = new ArrayList<>();
		for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.MAINHAND, EquipmentSlot.HEAD,
				EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND}) {
			ItemStack stack = entity.getItemBySlot(slot);
			if (!stack.isEmpty()) gear.add(stack);
		}

		String name = entity.getName().getString();
		int w = Math.max(150, Ui.width(name) + 54);
		int h = gear.isEmpty() ? 46 : 64;
		int[] b = place(g, "target", w, h, g.guiWidth() / 2 + 20, g.guiHeight() / 2 + 16);
		int x = b[0], y = b[1];
		panel(g, x, y, w, h);

		if (entity instanceof AbstractClientPlayer player) {
			Identifier skin = player.getSkin().body().texturePath();
			g.blit(RenderPipelines.GUI_TEXTURED, skin, x + 7, y + 7, 8, 8, 32, 32, 8, 8, 64, 64, -1);
			g.blit(RenderPipelines.GUI_TEXTURED, skin, x + 7, y + 7, 40, 8, 32, 32, 8, 8, 64, 64, -1);
		} else {
			Ui.logo(g, x + 7, y + 7, 32);
		}

		Ui.text(g, name, x + 46, y + 8, TEXT);
		String info = String.format("%.1f HP", health);
		if (entity.getAbsorptionAmount() > 0) info += String.format("  +%.1f", entity.getAbsorptionAmount());
		Ui.text(g, info, x + 46, y + 20, DIM);
		if (entity != mc.player) {
			String distance = String.format("%.1f m", mc.player.distanceTo(entity));
			Ui.text(g, distance, x + w - 8 - Ui.width(distance), y + 20, DIM);
		}
		int bar = w - 54;
		Ui.round(g, x + 46, y + 33, bar, 5, 2, 0xFF2A2A36);
		Ui.round(g, x + 46, y + 33, Math.round(bar * lagHealth), 5, 2, 0x99FFFFFF);
		Ui.round(g, x + 46, y + 33, Math.round(bar * shownHealth), 5, 2, accent);
		for (int i = 0; i < gear.size(); i++) {
			g.renderItem(gear.get(i), x + 8 + i * 20, y + 44);
			g.renderItemDecorations(mc.font, gear.get(i), x + 8 + i * 20, y + 44);
		}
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
