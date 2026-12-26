package com.nightvisual;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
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
		boolean follow = c.thFollow && !idle && entity != mc.player && place(g, mc, entity);
		if (!follow) {
			Hud.begin(g, "target", W, H, (g.guiWidth() - Hud.scaled(W, "target")) / 2, g.guiHeight() / 2 + 40);
		}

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
		g.pose().popMatrix();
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
		if (!mc.options.getCameraType().isFirstPerson() || !mc.player.hasLineOfSight(e)) return false;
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
		double x = g.guiWidth() / 2.0 + right * focus / depth + Config.INSTANCE.thX - W * size / 2;
		double y = g.guiHeight() / 2.0 - up * focus / depth + Config.INSTANCE.thY - H * size / 2;
		x = Math.max(0, Math.min(x, g.guiWidth() - W * size));
		y = Math.max(0, Math.min(y, g.guiHeight() - H * size));
		g.pose().pushMatrix();
		g.pose().translate((float) x, (float) y);
		g.pose().scale(size);
		return true;
	}
}
