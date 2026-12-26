package com.nightvisual;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Target HUD «Карточка»: лицо, ник, пинг, что делает противник, полоска здоровья и подсказка.
 * Берётся только то, что и так видно в игре.
 */
final class TargetCard {
	private static final int W = 156, H = 46;
	private static final float RANGE = 5;

	private static LivingEntity last;
	private static ItemStack used = ItemStack.EMPTY, held = ItemStack.EMPTY;
	private static int usedTicks;
	private static boolean swung;
	private static String event = "";
	private static long eventUntil;
	private static boolean eventWeak;

	private TargetCard() {}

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
		boolean follow = other && c.thFollow && mc.options.getCameraType().isFirstPerson();
		if (follow) {
			// отвернулся или противник за стеной — не показываем вовсе
			if (!place(g, mc, entity)) return;
		} else {
			Hud.begin(g, "target", W, H, (g.guiWidth() - Hud.scaled(W, "target")) / 2, g.guiHeight() / 2 + 40);
		}

		paint(g, mc, entity, idle, status, tip, tipColor, shown, lag);
		g.pose().popMatrix();
	}

	/** Сама карточка в точке (0, 0). */
	private static void paint(GuiGraphics g, Minecraft mc, LivingEntity entity, boolean idle, String status,
			String tip, int tipColor, float shown, float lag) {
		Config c = Config.INSTANCE;
		float part = Math.max(0, Math.min(1, entity.getHealth() / entity.getMaxHealth()));
		Hud.panel(g, 0, 0, W, H);
		if (entity instanceof AbstractClientPlayer player) Hud.face(g, player, 6, 6, 28);
		else Ui.logo(g, 6, 6, 28);
		Ui.text(g, idle ? "Target" : entity.getName().getString(), 40, 8, Hud.TEXT);
		Ui.text(g, status, 40, 21, 0xFFB8B8C8);
		if (!idle) ping(g, mc, entity);

		// полоска здоровья: светлый след показывает, сколько только что сняли
		int color = part > 0.5f ? 0xFFC8F040 : part > 0.25f ? 0xFFFFA630 : 0xFFFF4D6D;
		int bar = W - 34;
		Ui.round(g, 6, H - 8, bar, 4, 2, 0x35FFFFFF);
		Ui.round(g, 6, H - 8, Math.round(bar * Math.max(0, Math.min(1, lag))), 4, 2, 0x80FFFFFF);
		Ui.round(g, 6, H - 8, Math.round(bar * Math.max(0, Math.min(1, shown))), 4, 2, color);
		String hp = String.valueOf((int) Math.ceil(entity.getHealth() + entity.getAbsorptionAmount()));
		Ui.text(g, hp, W - 6 - Ui.width(hp), H - 11, Hud.TEXT);

		if (tip != null && c.thTips) {
			int w = Ui.width(tip) + 22;
			Hud.panel(g, 4, H + 4, w, 14);
			Ui.round(g, 10, H + 9, 4, 4, 2, tipColor);
			Ui.text(g, tip, 18, H + 7, Hud.TEXT);
		}
	}

	/** Окно настройки: фейковый игрок, а карточку вокруг него таскаешь мышкой. */
	static final class Editor extends Screen {
		private boolean dragging;
		private double grabX, grabY;

		Editor() {
			super(Component.literal("Target HUD"));
		}

		/** Точка на фейковом игроке, от которой считается сдвиг (та же, что в игре). */
		private int anchorX() {
			return width / 2;
		}

		private int anchorY() {
			return height / 2 - 20;
		}

		private float left() {
			return anchorX() + Config.INSTANCE.thX - W * Hud.scale("target") / 2;
		}

		private float top() {
			return anchorY() + Config.INSTANCE.thY - H * Hud.scale("target") / 2;
		}

		@Override
		public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
			g.fill(0, 0, width, height, 0xB0000000);
		}

		@Override
		public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null) return;
			Ui.plain = !Config.INSTANCE.hudFont;
			try {
				// фигура из своего скина, вид спереди: 3 точки экрана на пиксель скина
				Identifier skin = mc.player.getSkin().body().texturePath();
				int x = anchorX() - 24, y = anchorY() - 29;
				limb(g, skin, x + 12, y, 8, 8, 8, 8);
				limb(g, skin, x + 12, y, 40, 8, 8, 8);
				limb(g, skin, x + 12, y + 24, 20, 20, 8, 12);
				limb(g, skin, x, y + 24, 44, 20, 4, 12);
				limb(g, skin, x + 36, y + 24, 36, 52, 4, 12);
				limb(g, skin, x + 12, y + 60, 4, 20, 4, 12);
				limb(g, skin, x + 24, y + 60, 20, 52, 4, 12);

				g.pose().pushMatrix();
				g.pose().translate(left(), top());
				g.pose().scale(Hud.scale("target"));
				paint(g, mc, mc.player, true, "Ищем противника", null, 0, 1, 1);
				g.pose().popMatrix();

				String hint = Lang.t("Тащи карточку мышкой  ·  ESC — назад", "Drag the card  ·  ESC to go back");
				int w = Ui.width(hint) + 20;
				Ui.round(g, (width - w) / 2, height - 34, w, 20, 8, 0xE60E0E14);
				Ui.text(g, hint, (width - w) / 2 + 10, height - 28, 0xFFFFFFFF);
			} finally {
				Ui.plain = false;
			}
		}

		private static void limb(GuiGraphics g, Identifier skin, int x, int y, int u, int v, int w, int h) {
			g.blit(RenderPipelines.GUI_TEXTURED, skin, x, y, u, v, w * 3, h * 3, w, h, 64, 64, -1);
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			float size = Hud.scale("target");
			dragging = event.x() >= left() && event.x() <= left() + W * size
					&& event.y() >= top() && event.y() <= top() + H * size;
			grabX = event.x() - Config.INSTANCE.thX;
			grabY = event.y() - Config.INSTANCE.thY;
			return dragging;
		}

		@Override
		public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
			if (!dragging) return false;
			Config.INSTANCE.thX = (float) Math.max(-220, Math.min(220, event.x() - grabX));
			Config.INSTANCE.thY = (float) Math.max(-150, Math.min(150, event.y() - grabY));
			return true;
		}

		@Override
		public boolean mouseReleased(MouseButtonEvent event) {
			dragging = false;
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

	private static void ping(GuiGraphics g, Minecraft mc, LivingEntity e) {
		PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(e.getUUID());
		if (info == null) return;
		int ms = info.getLatency();
		int color = ms < 80 ? 0xFF5CE68A : ms < 160 ? 0xFFFFC233 : 0xFFFF4D6D;
		String text = String.valueOf(ms);
		int x = W - 6 - Ui.width(text);
		Ui.text(g, text, x, 8, color);
		for (int i = 0; i < 4; i++) g.fill(x - 13 + i * 3, 14 - i * 2, x - 11 + i * 3, 16, color);
	}

	/**
	 * Ставит карточку рядом с противником на экране. Только от первого лица и только пока
	 * его видно: сквозь стены карточка за ним не ходит.
	 */
	private static boolean place(GuiGraphics g, Minecraft mc, LivingEntity e) {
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
		double x = sx + Config.INSTANCE.thX - W * size / 2;
		double y = sy + Config.INSTANCE.thY - H * size / 2;
		x = Math.max(0, Math.min(x, g.guiWidth() - W * size));
		y = Math.max(0, Math.min(y, g.guiHeight() - H * size));
		g.pose().pushMatrix();
		g.pose().translate((float) x, (float) y);
		g.pose().scale(size);
		return true;
	}
}
