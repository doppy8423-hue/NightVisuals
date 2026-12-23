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

	/** Верхняя панель по центру: логотип, время, FPS, пинг, ник. */
	private static void watermark(GuiGraphics g, Minecraft mc, Config cfg, int accent) {
		int ping = 0;
		if (mc.getConnection() != null) {
			PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
			if (info != null) ping = info.getLatency();
		}
		String time = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
		String fps = String.valueOf(mc.getFps());
		String ms = String.valueOf(ping);
		String nick = mc.player.getName().getString();

		// ширина чисел округляется, чтобы панель не дёргалась
		int brand = Ui.width("NightVisual");
		int timeW = 12 + Ui.width(time);
		int fpsW = 12 + (Ui.width(fps + "fps") + 7) / 8 * 8;
		int msW = 12 + (Ui.width(ms + "ms") + 7) / 8 * 8;
		int nickW = 20 + Math.max(Ui.width(nick), Ui.width("Night Team"));
		int w = 30 + brand + timeW + fpsW + msW + nickW + 4 * 13 + 10;

		int[] b = place(g, "bar", w, 22, (g.guiWidth() - w) / 2, 5);
		int x = b[0], y = b[1];
		Ui.round(g, x - 1, y - 1, w + 2, 24, 12, cfg.argb(0x40));
		Ui.round(g, x, y, w, 22, 11, panelColor());

		Ui.logo(g, x + 8, y + 4, 14);
		int cx = x + 30;
		Ui.text(g, "Night", cx, y + 7, TEXT);
		Ui.text(g, "Visual", cx + Ui.width("Night"), y + 7, accent);
		cx = separator(g, cx + brand, y);

		// часы
		Ui.round(g, cx, y + 7, 8, 8, 4, accent);
		g.fill(cx + 4, y + 9, cx + 5, y + 12, 0xFF101016);
		g.fill(cx + 4, y + 11, cx + 6, y + 12, 0xFF101016);
		Ui.text(g, time, cx + 12, y + 7, TEXT);
		cx = separator(g, cx + timeW, y);

		// монитор
		Ui.round(g, cx, y + 7, 9, 6, 1, accent);
		g.fill(cx + 4, y + 13, cx + 5, y + 14, accent);
		g.fill(cx + 2, y + 14, cx + 7, y + 15, accent);
		Ui.text(g, fps, cx + 12, y + 7, TEXT);
		Ui.text(g, "fps", cx + 12 + Ui.width(fps), y + 7, DIM);
		cx = separator(g, cx + fpsW, y);

		// уровень сигнала
		for (int i = 0; i < 3; i++) {
			g.fill(cx + i * 3, y + 12 - i * 2, cx + i * 3 + 2, y + 15, accent);
		}
		Ui.text(g, ms, cx + 12, y + 7, TEXT);
		Ui.text(g, "ms", cx + 12 + Ui.width(ms), y + 7, DIM);
		cx = separator(g, cx + msW, y);

		face(g, mc.player, cx, y + 3, 16);
		g.pose().pushMatrix();
		g.pose().translate(cx + 20, y + 4);
		g.pose().scale(0.9f);
		Ui.text(g, nick, 0, 0, TEXT);
		g.pose().popMatrix();
		g.pose().pushMatrix();
		g.pose().translate(cx + 20, y + 13);
		g.pose().scale(0.7f);
		Ui.text(g, "Night Team", 0, 0, DIM);
		g.pose().popMatrix();
	}

	private static int separator(GuiGraphics g, int x, int y) {
		g.fill(x + 6, y + 6, x + 7, y + 16, 0x40FFFFFF);
		return x + 13;
	}

	/** Голова игрока из его скина (два слоя). */
	private static void face(GuiGraphics g, AbstractClientPlayer player, int x, int y, int size) {
		Identifier skin = player.getSkin().body().texturePath();
		g.blit(RenderPipelines.GUI_TEXTURED, skin, x, y, 8, 8, size, size, 8, 8, 64, 64, -1);
		g.blit(RenderPipelines.GUI_TEXTURED, skin, x, y, 40, 8, size, size, 8, 8, 64, 64, -1);
	}

	private static void coords(GuiGraphics g, Minecraft mc, int accent) {
		String text = String.format("%d  %d  %d", mc.player.blockPosition().getX(),
				mc.player.blockPosition().getY(), mc.player.blockPosition().getZ());
		int w = Math.max(column, Ui.width(text) + 36);
		int[] b = place(g, "coords", w, 18, 6, 6);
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
		int[] b = place(g, "effects", w, h, 6, 28);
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
		int gearWidth = gear.size() * 11;
		int w = Math.max(124, 34 + Math.max(Ui.width(name), gearWidth) + 40);
		int h = 34;
		int[] b = place(g, "target", w, h, (g.guiWidth() - w) / 2, g.guiHeight() / 2 + 40);
		int x = b[0], y = b[1];
		panel(g, x, y, w, h);

		if (entity instanceof AbstractClientPlayer player) {
			face(g, player, x + 5, y + 5, 24);
		} else {
			Ui.logo(g, x + 5, y + 5, 24);
		}

		Ui.text(g, name, x + 34, gear.isEmpty() ? y + 13 : y + 7, TEXT);
		for (int i = 0; i < gear.size(); i++) {
			g.pose().pushMatrix();
			g.pose().translate(x + 34 + i * 11, y + 19);
			g.pose().scale(0.625f);
			g.renderItem(gear.get(i), 0, 0);
			g.pose().popMatrix();
		}

		// круг здоровья из точек
		int cx = x + w - 18, cy = y + 17;
		int color = part > 0.5f ? 0xFF5CE68A : part > 0.25f ? 0xFFFFC233 : 0xFFFF4D6D;
		ring(g, cx, cy, 1f, 0x30FFFFFF);
		ring(g, cx, cy, shownHealth, color);
		String hp = String.valueOf((int) Math.ceil(health + entity.getAbsorptionAmount()));
		Ui.text(g, hp, cx - Ui.width(hp) / 2, cy - 4, TEXT);
	}

	private static void ring(GuiGraphics g, int cx, int cy, float part, int color) {
		float scale = (float) Minecraft.getInstance().getWindow().getGuiScale();
		int dot = Math.max(2, Math.round(2 * scale));
		g.pose().pushMatrix();
		g.pose().scale(1f / scale);
		int steps = Math.round(48 * part);
		for (int i = 0; i < steps; i++) {
			double angle = -Math.PI / 2 + Math.PI * 2 * i / 48;
			int px = (int) Math.round((cx + Math.cos(angle) * 11) * scale) - dot / 2;
			int py = (int) Math.round((cy + Math.sin(angle) * 11) * scale) - dot / 2;
			Ui.dot(g, px, py, dot, color);
		}
		g.pose().popMatrix();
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
