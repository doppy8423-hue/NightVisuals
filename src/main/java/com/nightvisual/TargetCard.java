package com.nightvisual;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Target HUD «Карточка»: лицо, ник, пинг, что делает противник, полоска здоровья и подсказка.
 * Берётся только то, что и так видно в игре.
 */
final class TargetCard {
	private static final int BG = 0, HEAD = 1, NICK = 2, PING = 3, ACTION = 4, HEALTH = 5, ITEMS = 6, PARTS = 7;
	private static final float RANGE = 5;

	private static LivingEntity last;
	private static ItemStack used = ItemStack.EMPTY, held = ItemStack.EMPTY;
	private static int usedTicks;
	private static boolean swung;
	private static String event = "";
	private static long eventUntil;
	private static boolean eventWeak;

	private TargetCard() {}

	/** Расположение частей: у каждой x, y, ширина, высота и видимость (1 или 0). У фона это размер карточки. */
	static final class Layout {
		float[][] parts;
		/** Скругление головы, доля от половины стороны. */
		float headRound = 0.2f;
		/** Где выезжает подсказка: снизу, сверху, слева, справа, в строке действий. */
		int tip = 0;

		Layout() {}

		Layout(int tip, float[]... parts) {
			this.tip = tip;
			this.parts = parts;
		}

		Layout copy() {
			Layout l = new Layout();
			l.headRound = headRound;
			l.tip = tip;
			l.parts = new float[PARTS][];
			for (int i = 0; i < PARTS; i++) l.parts[i] = parts[i].clone();
			return l;
		}
	}

	private static float[] p(float x, float y, float w, float h, int on) {
		return new float[]{x, y, w, h, on};
	}

	/** Заводские: классика, компакт, портрет, файтинг. */
	static Layout preset(int n) {
		return switch (n) {
			case 1 -> new Layout(3, p(0, 0, 130, 28, 1), p(5, 4, 20, 20, 1), p(30, 5, 66, 9, 1), p(96, 5, 30, 9, 1),
					p(30, 16, 90, 9, 0), p(30, 17, 94, 6, 1), p(30, 18, 72, 12, 0));
			case 2 -> new Layout(0, p(0, 0, 170, 64, 1), p(6, 6, 52, 52, 1), p(64, 7, 66, 9, 1), p(134, 7, 30, 9, 1),
					p(64, 19, 100, 9, 1), p(64, 52, 100, 6, 1), p(64, 32, 96, 16, 1));
			case 3 -> new Layout(1, p(0, 0, 164, 50, 1), p(6, 17, 28, 28, 1), p(40, 19, 80, 9, 1), p(128, 19, 30, 9, 1),
					p(40, 32, 118, 9, 1), p(6, 5, 152, 9, 1), p(40, 32, 72, 12, 0));
			default -> new Layout(0, p(0, 0, 156, 46, 1), p(6, 6, 28, 28, 1), p(40, 8, 76, 9, 1), p(120, 8, 30, 9, 1),
					p(40, 21, 110, 9, 1), p(6, 36, 144, 7, 1), p(40, 21, 72, 12, 0));
		};
	}

	static Layout layout() {
		Layout l = Config.INSTANCE.thLayout;
		if (l == null || l.parts == null || l.parts.length != PARTS) Config.INSTANCE.thLayout = l = preset(0);
		return l;
	}

	/** idle — противника нет, карточка показана только чтобы её подвинуть. */
	static void draw(GuiGraphics g, Minecraft mc, LivingEntity entity, boolean idle, float shown, float lag) {
		long now = System.currentTimeMillis();
		if (entity != last) {
			last = entity;
			used = ItemStack.EMPTY;
			held = ItemStack.EMPTY;
			event = "";
			eventUntil = 0;
			swung = false;
		}
		watch(entity, now);

		float part = Math.max(0, Math.min(1, entity.getHealth() / entity.getMaxHealth()));
		String status;
		if (idle) status = "Ищем противника";
		else if (now < eventUntil) status = event;
		else if (entity.isUsingItem()) status = using(entity.getUseItem());
		else status = entity.hurtTime > 0 ? "Получает урон" : "Спокоен";

		String tip = null;
		int tipColor = 0xFF5CE68A;
		float own = mc.player.getHealth() + mc.player.getAbsorptionAmount();
		if (!idle) {
			if (own <= 7) {
				tip = "Опасно, мало HP";
				tipColor = 0xFFFF4D6D;
			} else if (part <= 0.3f) {
				tip = "Добивай!";
			} else if (now < eventUntil && eventWeak) {
				tip = event + ", атакуй";
			} else if (entity.isUsingItem() && healing(entity.getUseItem())) {
				tip = status + ", атакуй";
			}
		}

		Config c = Config.INSTANCE;
		boolean other = !idle && entity != mc.player;
		// дальше пяти блоков карточка не нужна
		if (other && mc.player.distanceTo(entity) > RANGE) return;
		Layout l = layout();
		int cw = Math.round(l.parts[BG][2]), ch = Math.round(l.parts[BG][3]);
		boolean follow = other && c.thFollow && mc.options.getCameraType().isFirstPerson();
		if (follow) {
			// отвернулся или противник за стеной — не показываем вовсе
			if (!place(g, mc, entity, cw, ch)) return;
		} else {
			Hud.begin(g, "target", cw, ch, (g.guiWidth() - Hud.scaled(cw, "target")) / 2, g.guiHeight() / 2 + 40);
		}

		float hp = entity.getHealth() + entity.getAbsorptionAmount();
		ItemStack[] items = {entity.getMainHandItem(), entity.getOffhandItem(), entity.getItemBySlot(EquipmentSlot.HEAD),
				entity.getItemBySlot(EquipmentSlot.CHEST), entity.getItemBySlot(EquipmentSlot.LEGS),
				entity.getItemBySlot(EquipmentSlot.FEET)};
		PlayerInfo info = idle || mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(entity.getUUID());
		paint(g, l, entity, new View(idle ? "Target" : entity.getName().getString(), status, c.thTips ? tip : null, tipColor,
				info == null ? -1 : info.getLatency(), shown, lag, String.valueOf((int) Math.ceil(hp)), items));
		g.pose().popMatrix();
	}

	/** Что именно показать на карточке. */
	private record View(String name, String status, String tip, int tipColor, int ping, float shown, float lag,
			String hp, ItemStack[] items) {}

	/** Сама карточка в точке (0, 0). */
	private static void paint(GuiGraphics g, Layout l, LivingEntity entity, View v) {
		float[][] parts = l.parts;
		int w = Math.round(parts[BG][2]), h = Math.round(parts[BG][3]);
		if (parts[BG][4] > 0) Hud.panel(g, 0, 0, w, h);
		for (int i = HEAD; i < PARTS; i++) {
			float[] r = parts[i];
			if (r[4] <= 0) continue;
			g.pose().pushMatrix();
			g.pose().translate(r[0], r[1]);
			if (i == HEAD) {
				int size = Math.round(r[2]);
				if (entity instanceof AbstractClientPlayer player) head(g, player, size, l.headRound);
				else Ui.logo(g, 0, 0, size);
			} else if (i == NICK) {
				g.pose().scale(r[3] / 9);
				Ui.text(g, v.name, 0, 0, Hud.TEXT);
			} else if (i == PING && v.ping >= 0) {
				g.pose().scale(r[3] / 9);
				int color = v.ping < 80 ? 0xFF5CE68A : v.ping < 160 ? 0xFFFFC233 : 0xFFFF4D6D;
				for (int b = 0; b < 4; b++) g.fill(b * 3, 6 - b * 2, 2 + b * 3, 8, color);
				Ui.text(g, String.valueOf(v.ping), 15, 0, color);
			} else if (i == ACTION) {
				g.pose().scale(r[3] / 9);
				boolean tip = l.tip == 4 && v.tip != null;
				Ui.text(g, tip ? v.tip : v.status, 0, 0, tip ? v.tipColor : 0xFFB8B8C8);
			} else if (i == HEALTH) {
				int color = v.shown > 0.5f ? 0xFFC8F040 : v.shown > 0.25f ? 0xFFFFA630 : 0xFFFF4D6D;
				int bar = Math.max(10, Math.round(r[2]) - 22), th = Math.max(2, Math.round(r[3]) - 2);
				Ui.round(g, 0, 1, bar, th, th / 2, 0x35FFFFFF);
				Ui.round(g, 0, 1, Math.round(bar * Math.max(0, Math.min(1, v.lag))), th, th / 2, 0x80FFFFFF);
				Ui.round(g, 0, 1, Math.round(bar * Math.max(0, Math.min(1, v.shown))), th, th / 2, color);
				Ui.text(g, v.hp, Math.round(r[2]) - Ui.width(v.hp), Math.round(r[3] / 2) - 4, Hud.TEXT);
			} else if (i == ITEMS) {
				g.pose().scale(r[3] / 16);
				for (int n = 0; n < v.items.length; n++) {
					Ui.round(g, n * 16, 0, 15, 16, 3, 0x30FFFFFF);
					if (!v.items[n].isEmpty()) g.renderItem(v.items[n], n * 16, 0);
				}
			}
			g.pose().popMatrix();
		}

		if (v.tip != null && l.tip != 4) {
			int tw = Ui.width(v.tip) + 22;
			int tx = l.tip == 2 ? -tw - 4 : l.tip == 3 ? w + 4 : 4;
			int ty = l.tip == 0 ? h + 4 : l.tip == 1 ? -18 : (h - 14) / 2;
			Hud.panel(g, tx, ty, tw, 14);
			Ui.round(g, tx + 6, ty + 5, 4, 4, 2, v.tipColor);
			Ui.text(g, v.tip, tx + 14, ty + 3, Hud.TEXT);
		}
	}

	/** Лицо и слой шапки построчно: так можно скруглить углы. */
	private static void head(GuiGraphics g, AbstractClientPlayer player, int size, float round) {
		Identifier skin = player.getSkin().body().texturePath();
		int radius = Math.round(size / 2f * Math.max(0, Math.min(1, round)));
		for (int layer = 0; layer < 2; layer++) {
			int u = layer == 0 ? size : size * 5;
			for (int row = 0; row < size; ) {
				int edge = Math.min(row, size - 1 - row), inset = 0, rows = 1;
				if (edge < radius) {
					double d = radius - edge - 0.5;
					inset = (int) Math.round(radius - Math.sqrt(Math.max(0, radius * radius - d * d)));
				} else {
					rows = Math.max(1, size - radius - row);
				}
				g.blit(RenderPipelines.GUI_TEXTURED, skin, inset, row, u + inset, size + row,
						size - inset * 2, rows, size * 8, size * 8);
				row += rows;
			}
		}
	}

	/** Редактор карточки: что показывать, где и какого размера; где она стоит в игре. */
	static final class Editor extends Screen {
		private static final com.google.gson.Gson GSON = new com.google.gson.Gson();
		private static final String[] NAMES = {"Фон", "Голова", "Ник", "Пинг", "Строка действий", "Здоровье", "Предметы"};
		private static final String[] PRESETS = {"Классика", "Компакт", "Портрет", "Файтинг"};
		private static final String[] STATES = {"Покой", "Бой", "Отхил", "Добивай", "Опасно"};
		private static final int[] STATE_COLORS = {0xFFA0A0B0, 0xFFFF5C5C, 0xFF5CB8FF, 0xFF5CE68A, 0xFFFF4D6D};
		private static final String[] SIDES = {"Снизу", "Сверху", "Слева", "Справа", "В строке"};

		/** Кнопки этого кадра: что нарисовано, то и нажимается. */
		private record Button(int x, int y, int w, int h, Runnable left, Runnable right) {}

		private record Slide(int x, int y, int w, float min, float max, java.util.function.Consumer<Float> set) {}

		private final List<Button> buttons = new ArrayList<>();
		private final List<Slide> slides = new ArrayList<>();
		private final Deque<String> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
		private boolean world;
		private int state = 3, selected = HEAD;
		private int drag; // 1 часть, 2 уголок, 3 карточка в мире
		private double grabX, grabY;
		private Slide sliding;

		Editor() {
			super(Component.literal("Target HUD"));
			Config.INSTANCE.thStyle = 1;
		}

		private float zoom() {
			return Math.max(0.8f, Math.min(1.5f, (width - 220) / layout().parts[BG][2]));
		}

		private float left() {
			Layout l = layout();
			if (world) return width / 2f + Config.INSTANCE.thX - l.parts[BG][2] * Hud.scale("target") / 2;
			return width / 2f - l.parts[BG][2] * zoom() / 2;
		}

		private float top() {
			Layout l = layout();
			if (world) return height / 2f - 20 + Config.INSTANCE.thY - l.parts[BG][3] * Hud.scale("target") / 2;
			return height / 2f - 14 - l.parts[BG][3] * zoom() / 2;
		}

		private void remember() {
			undo.push(GSON.toJson(layout()));
			if (undo.size() > 40) undo.removeLast();
			redo.clear();
		}

		private void step(Deque<String> from, Deque<String> to) {
			if (from.isEmpty()) return;
			to.push(GSON.toJson(layout()));
			Config.INSTANCE.thLayout = GSON.fromJson(from.pop(), Layout.class);
		}

		private void apply(Layout l) {
			remember();
			Config.INSTANCE.thLayout = l.copy();
		}

		@Override
		public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
			g.fill(0, 0, width, height, 0x99000000);
		}

		private void button(GuiGraphics g, int x, int y, int w, String text, boolean chosen, Runnable click) {
			Ui.round(g, x, y, w, 12, 4, chosen ? Config.INSTANCE.argb(0xC8) : 0x30FFFFFF);
			Ui.text(g, text, x + (w - Ui.width(text)) / 2, y + 2, 0xFFFFFFFF);
			buttons.add(new Button(x, y, w, 12, click, null));
		}

		private void slider(GuiGraphics g, int x, int y, int w, String name, float value, float min, float max,
				java.util.function.Consumer<Float> set) {
			Ui.text(g, name, x, y, 0xFFD8D4E4);
			int sx = x + 50;
			float part = Math.max(0, Math.min(1, (value - min) / (max - min)));
			Ui.round(g, sx, y + 3, w, 3, 1, 0x40FFFFFF);
			Ui.round(g, sx, y + 3, Math.round(w * part), 3, 1, Config.INSTANCE.argb(0xFF));
			Ui.dot(g, sx + Math.round(w * part) - 3, y + 1, 7, 0xFFFFFFFF);
			Ui.text(g, String.format(java.util.Locale.ROOT, max <= 2 ? "%.2f" : "%.0f", value), sx + w + 6, y, 0xFFB9B4C8);
			slides.add(new Slide(sx, y - 1, w, min, max, set));
		}

		@Override
		public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null) return;
			buttons.clear();
			slides.clear();
			Ui.plain = !Config.INSTANCE.hudFont;
			try {
				Layout l = layout();
				if (world) worldTab(g, mc);
				card(g, mc, l);
				if (!world) partsTab(g, l);

				button(g, 4, 4, 48, "Элементы", !world, () -> world = false);
				button(g, 54, 4, 40, "В игре", world, () -> world = true);

				int sx = Math.max(100, width / 2 - 112);
				for (int i = 0; i < STATES.length; i++) {
					int n = i;
					button(g, sx + i * 46, 4, 44, STATES[i], state == i, () -> state = n);
					Ui.round(g, sx + i * 46 + 2, 9, 3, 3, 1, STATE_COLORS[i]);
				}

				int bx = width - 214, by = height - 42;
				Ui.round(g, bx - 4, by - 13, 214, 52, 6, 0xE6100E18);
				Ui.text(g, "Подсказка выезжает", bx, by - 10, 0xFFBDB9CC);
				for (int i = 0; i < SIDES.length; i++) {
					int n = i;
					button(g, bx + i * 41, by, 40, SIDES[i], l.tip == i, () -> {
						remember();
						layout().tip = n;
					});
				}
				button(g, bx, by + 16, 50, "Отменить", false, () -> step(undo, redo));
				button(g, bx + 52, by + 16, 46, "Вернуть", false, () -> step(redo, undo));
				button(g, bx + 100, by + 16, 52, "Сбросить", false, () -> {
					apply(preset(0));
					Config.INSTANCE.thX = -110;
					Config.INSTANCE.thY = 0;
					Config.INSTANCE.sizes.remove("target");
				});
				button(g, bx + 154, by + 16, 52, "Готово", true, this::onClose);
			} finally {
				Ui.plain = false;
			}
		}

		private void card(GuiGraphics g, Minecraft mc, Layout l) {
			if (world) {
				Identifier skin = mc.player.getSkin().body().texturePath();
				int x = width / 2 - 24, y = height / 2 - 49;
				limb(g, skin, x + 12, y, 8, 8, 8, 8);
				limb(g, skin, x + 12, y, 40, 8, 8, 8);
				limb(g, skin, x + 12, y + 24, 20, 20, 8, 12);
				limb(g, skin, x, y + 24, 44, 20, 4, 12);
				limb(g, skin, x + 36, y + 24, 36, 52, 4, 12);
				limb(g, skin, x + 12, y + 60, 4, 20, 4, 12);
				limb(g, skin, x + 24, y + 60, 20, 52, 4, 12);
			}
			String[] status = {"Спокоен", "Получает урон", "Пьёт зелье", "Минус тотем", "Мало HP"};
			String[] tips = {null, "Держи дистанцию", "Пьёт зелье, атакуй", "Добивай!", "Опасно, мало HP"};
			float[] hp = {1, 0.65f, 0.5f, 0.2f, 0.8f};
			ItemStack[] items = {new ItemStack(Items.NETHERITE_SWORD), new ItemStack(Items.TOTEM_OF_UNDYING),
					new ItemStack(Items.NETHERITE_HELMET), new ItemStack(Items.NETHERITE_CHESTPLATE),
					new ItemStack(Items.NETHERITE_LEGGINGS), new ItemStack(Items.NETHERITE_BOOTS)};
			float size = world ? Hud.scale("target") : zoom();
			g.pose().pushMatrix();
			g.pose().translate(left(), top());
			g.pose().scale(size);
			paint(g, l, mc.player, new View("Target", status[state], tips[state], STATE_COLORS[state], 74, hp[state],
					hp[state], String.valueOf(Math.round(hp[state] * 20)), items));
			if (!world) {
				float[] r = l.parts[selected];
				if (r[4] > 0) {
					int x = selected == BG ? 0 : Math.round(r[0]), y = selected == BG ? 0 : Math.round(r[1]);
					int w = Math.round(r[2]), h = Math.round(r[3]);
					int c = Config.INSTANCE.argb(0xFF);
					g.fill(x - 1, y - 1, x + w + 1, y, c);
					g.fill(x - 1, y + h, x + w + 1, y + h + 1, c);
					g.fill(x - 1, y, x, y + h, c);
					g.fill(x + w, y, x + w + 1, y + h, c);
					Ui.dot(g, x + w - 3, y + h - 3, 7, 0xFFFFFFFF);
				}
			}
			g.pose().popMatrix();
		}

		private void partsTab(GuiGraphics g, Layout l) {
			Config c = Config.INSTANCE;
			Ui.round(g, 4, 20, 92, height - 24, 6, 0xE6100E18);
			Ui.text(g, "Части", 9, 23, 0xFFBDB9CC);
			for (int i = 0; i < PARTS; i++) {
				int n = i, y = 33 + i * 11;
				boolean on = l.parts[i][4] > 0;
				if (selected == i) Ui.round(g, 6, y - 1, 88, 11, 3, c.argb(0x60));
				Ui.text(g, NAMES[i], 9, y, on ? 0xFFFFFFFF : 0xFF6A6678);
				Ui.dot(g, 83, y + 2, 5, on ? 0xFFFFFFFF : 0x40FFFFFF);
				buttons.add(new Button(78, y - 1, 16, 11, () -> {
					remember();
					float[] r = layout().parts[n];
					r[4] = r[4] > 0 ? 0 : 1;
					selected = n;
				}, null));
				buttons.add(new Button(6, y - 1, 72, 11, () -> selected = n, null));
			}
			Ui.text(g, "Заводские", 9, 113, 0xFFBDB9CC);
			for (int i = 0; i < PRESETS.length; i++) {
				int n = i;
				button(g, 8, 123 + i * 13, 84, PRESETS[i], false, () -> apply(preset(n)));
			}
			Ui.text(g, "Свои (ПКМ — удалить)", 9, 177, 0xFFBDB9CC);
			int y = 187;
			for (int i = 0; i < c.thSaved.size(); i++) {
				int n = i;
				button(g, 8, y, 84, "Моя " + (i + 1), false, () -> apply(c.thSaved.get(n)));
				Button b = buttons.remove(buttons.size() - 1);
				buttons.add(new Button(b.x, b.y, b.w, b.h, b.left, () -> c.thSaved.remove(n)));
				y += 13;
			}
			if (c.thSaved.size() < 3) button(g, 8, y, 84, "+ Сохранить", false, () -> c.thSaved.add(layout().copy()));

			// настройки выбранной части
			float[] r = l.parts[selected];
			int px = Math.max(100, width / 2 - 70), py = height - 82;
			Ui.round(g, px - 4, py - 5, 148, selected == HEAD ? 30 : 30, 6, 0xE6100E18);
			if (selected == BG) {
				slider(g, px, py, 70, "Ширина", r[2], 90, 220, v -> resize(v, layout().parts[BG][3]));
				slider(g, px, py + 12, 70, "Высота", r[3], 20, 90, v -> resize(layout().parts[BG][2], v));
			} else if (selected == HEAD) {
				slider(g, px, py, 70, "Размер", r[2], 10, 64, v -> resize(v, v));
				slider(g, px, py + 12, 70, "Углы", l.headRound * 100, 0, 100, v -> layout().headRound = v / 100);
			} else if (selected == HEALTH) {
				slider(g, px, py, 70, "Длина", r[2], 40, 210, v -> resize(v, layout().parts[HEALTH][3]));
				slider(g, px, py + 12, 70, "Толщина", r[3], 4, 16, v -> resize(layout().parts[HEALTH][2], v));
			} else {
				slider(g, px, py, 70, "Размер", r[3], 6, 24, v -> resize(layout().parts[selected][2], v));
				Ui.text(g, "Тащи мышкой по карточке", px, py + 12, 0xFFBDB9CC);
			}
		}

		private void worldTab(GuiGraphics g, Minecraft mc) {
			Config c = Config.INSTANCE;
			int x = width - 150;
			Ui.round(g, x - 4, 20, 150, 92, 6, 0xE6100E18);
			Ui.text(g, "Карточка в мире", x, 23, 0xFFBDB9CC);
			button(g, x, 34, 68, "На экране", !c.thFollow, () -> c.thFollow = false);
			button(g, x + 72, 34, 68, "У цели", c.thFollow, () -> c.thFollow = true);
			if (c.thFollow) {
				slider(g, x, 52, 66, "Вбок", c.thX, -220, 220, v -> c.thX = v);
				slider(g, x, 66, 66, "Высота", c.thY, -150, 150, v -> c.thY = v);
			} else {
				Ui.text(g, "Место: «Редактировать HUD»", x, 56, 0xFFB9B4C8);
			}
			slider(g, x, 80, 66, "Размер", c.sizes.getOrDefault("target", 1f), 0.5f, 2, v -> c.sizes.put("target", v));
			if (c.thFollow) Ui.text(g, "Карточку можно тащить", x, 96, 0xFFBDB9CC);
		}

		/** Меняет размер выбранной части и не даёт ей вылезти за карточку. */
		private void resize(float w, float h) {
			Layout l = layout();
			float[] r = l.parts[selected];
			if (selected == BG) {
				r[2] = Math.max(90, Math.min(220, w));
				r[3] = Math.max(20, Math.min(90, h));
				for (int i = HEAD; i < PARTS; i++) move(i, l.parts[i][0], l.parts[i][1]);
				return;
			}
			if (selected == HEAD) {
				r[2] = r[3] = Math.max(10, Math.min(64, w));
			} else if (selected == HEALTH) {
				r[2] = Math.max(40, Math.min(210, w));
				r[3] = Math.max(4, Math.min(16, h));
			} else {
				float height = Math.max(6, Math.min(24, h));
				r[2] *= height / r[3];
				r[3] = height;
			}
			move(selected, r[0], r[1]);
		}

		private void move(int i, float x, float y) {
			Layout l = layout();
			float[] r = l.parts[i];
			r[0] = Math.round(Math.max(0, Math.min(x, l.parts[BG][2] - r[2])));
			r[1] = Math.round(Math.max(0, Math.min(y, l.parts[BG][3] - r[3])));
		}

		private static void limb(GuiGraphics g, Identifier skin, int x, int y, int u, int v, int w, int h) {
			g.blit(RenderPipelines.GUI_TEXTURED, skin, x, y, u, v, w * 3, h * 3, w, h, 64, 64, -1);
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			double mx = event.x(), my = event.y();
			for (Button b : buttons) {
				if (mx >= b.x && mx < b.x + b.w && my >= b.y && my < b.y + b.h) {
					Runnable run = event.button() == 1 ? b.right : b.left;
					if (run != null) run.run();
					return true;
				}
			}
			for (Slide s : slides) {
				if (mx >= s.x - 4 && mx <= s.x + s.w + 4 && my >= s.y && my <= s.y + 11) {
					if (!world) remember();
					sliding = s;
					slide(mx);
					return true;
				}
			}
			Layout l = layout();
			float size = world ? Hud.scale("target") : zoom();
			double x = (mx - left()) / size, y = (my - top()) / size;
			boolean inside = x >= 0 && x <= l.parts[BG][2] && y >= 0 && y <= l.parts[BG][3];
			if (world) {
				if (inside && Config.INSTANCE.thFollow) {
					drag = 3;
					grabX = mx - Config.INSTANCE.thX;
					grabY = my - Config.INSTANCE.thY;
				}
				return true;
			}
			// уголок выбранной части
			float[] r = l.parts[selected];
			double cx = (selected == BG ? 0 : r[0]) + r[2], cy = (selected == BG ? 0 : r[1]) + r[3];
			if (r[4] > 0 && Math.abs(x - cx) <= 4 && Math.abs(y - cy) <= 4) {
				remember();
				drag = 2;
				return true;
			}
			for (int i = PARTS - 1; i > BG; i--) {
				float[] q = l.parts[i];
				if (q[4] > 0 && x >= q[0] && x <= q[0] + q[2] && y >= q[1] && y <= q[1] + q[3]) {
					remember();
					selected = i;
					drag = 1;
					grabX = x - q[0];
					grabY = y - q[1];
					return true;
				}
			}
			if (inside) selected = BG;
			return true;
		}

		private void slide(double mx) {
			float part = (float) Math.max(0, Math.min(1, (mx - sliding.x) / sliding.w));
			sliding.set.accept(sliding.min + (sliding.max - sliding.min) * part);
		}

		@Override
		public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
			if (sliding != null) {
				slide(event.x());
				return true;
			}
			if (drag == 3) {
				Config.INSTANCE.thX = (float) Math.max(-220, Math.min(220, event.x() - grabX));
				Config.INSTANCE.thY = (float) Math.max(-150, Math.min(150, event.y() - grabY));
				return true;
			}
			if (drag == 0) return false;
			double x = (event.x() - left()) / zoom(), y = (event.y() - top()) / zoom();
			float[] r = layout().parts[selected];
			if (drag == 1) move(selected, (float) (x - grabX), (float) (y - grabY));
			else if (selected == BG) resize((float) x, (float) y);
			else resize((float) (x - r[0]), (float) (y - r[1]));
			return true;
		}

		@Override
		public boolean mouseReleased(MouseButtonEvent event) {
			drag = 0;
			sliding = null;
			return true;
		}

		@Override
		public void removed() {
			Config.INSTANCE.save();
		}

		@Override
		public void onClose() {
			minecraft.setScreen(new ClickGui());
		}

		@Override
		public boolean isPauseScreen() {
			return false;
		}
	}

	/** Следит, что противник пьёт, ест и кидает. */
	private static void watch(LivingEntity e, long now) {
		ItemStack hand = e.getMainHandItem();
		if (e.isUsingItem()) {
			used = e.getUseItem().copy();
			usedTicks = e.getTicksUsingItem();
		} else if (!used.isEmpty()) {
			// зелье и яблоко занимают 32 тика: бросил раньше — не допил
			if (healing(used)) {
				boolean apple = !used.is(Items.POTION);
				boolean broke = usedTicks < 28;
				say(broke ? (apple ? "Не доел яблоко" : "Не допил зелье") : (apple ? "Съел яблоко" : "Выпил зелье"), broke, now);
			}
			used = ItemStack.EMPTY;
		}
		if (e.swinging && !swung) {
			// последний предмет из стопки пропадает из руки раньше, чем виден замах
			ItemStack thrown = hand.isEmpty() ? held : hand;
			if (thrown.is(Items.ENDER_PEARL)) say("Кинул перл", false, now);
			else if (thrown.is(Items.SPLASH_POTION) || thrown.is(Items.LINGERING_POTION)) say("Бросил зелье", false, now);
		}
		swung = e.swinging;
		held = hand.copy();
	}

	private static void say(String text, boolean weak, long now) {
		event = text;
		eventWeak = weak;
		eventUntil = now + 2000;
	}

	private static boolean healing(ItemStack s) {
		return s.is(Items.POTION) || s.is(Items.GOLDEN_APPLE) || s.is(Items.ENCHANTED_GOLDEN_APPLE);
	}

	private static String using(ItemStack s) {
		if (s.is(Items.POTION)) return "Пьёт зелье";
		if (healing(s)) return "Ест яблоко";
		if (s.is(Items.SHIELD)) return "Закрылся щитом";
		if (s.is(Items.BOW) || s.is(Items.CROSSBOW)) return "Натягивает лук";
		return "Использует предмет";
	}

	/**
	 * Ставит карточку рядом с противником на экране. Только от первого лица и только пока
	 * его видно: сквозь стены карточка за ним не ходит.
	 */
	private static boolean place(GuiGraphics g, Minecraft mc, LivingEntity e, int cw, int ch) {
		if (!mc.player.hasLineOfSight(e)) return false;
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 eye = mc.player.getEyePosition(pt);
		Vec3 at = e.getPosition(pt).add(0, e.getBbHeight() * 0.7, 0);
		double yaw = Math.toRadians(mc.player.getViewYRot(pt)), pitch = Math.toRadians(mc.player.getViewXRot(pt));
		double dx = at.x - eye.x, dy = at.y - eye.y, dz = at.z - eye.z;
		double fx = -Math.sin(yaw) * Math.cos(pitch), fy = -Math.sin(pitch), fz = Math.cos(yaw) * Math.cos(pitch);
		double ux = -Math.sin(yaw) * Math.sin(pitch), uy = Math.cos(pitch), uz = Math.cos(yaw) * Math.sin(pitch);
		double depth = dx * fx + dy * fy + dz * fz;
		if (depth < 0.5) return false;
		double right = -dx * Math.cos(yaw) - dz * Math.sin(yaw);
		double up = dx * ux + dy * uy + dz * uz;
		double focus = g.guiHeight() / 2.0 / Math.tan(Math.toRadians(mc.options.fov().get()) / 2);
		float size = Hud.scale("target");
		double sx = g.guiWidth() / 2.0 + right * focus / depth, sy = g.guiHeight() / 2.0 - up * focus / depth;
		// самого противника на экране нет — карточке не за что держаться
		if (sx < 0 || sx > g.guiWidth() || sy < -20 || sy > g.guiHeight() + 20) return false;
		double x = sx + Config.INSTANCE.thX - cw * size / 2;
		double y = sy + Config.INSTANCE.thY - ch * size / 2;
		x = Math.max(0, Math.min(x, g.guiWidth() - cw * size));
		y = Math.max(0, Math.min(y, g.guiHeight() - ch * size));
		g.pose().pushMatrix();
		g.pose().translate((float) x, (float) y);
		g.pose().scale(size);
		return true;
	}
}
