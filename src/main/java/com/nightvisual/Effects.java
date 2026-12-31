package com.nightvisual;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public final class Effects {
	/** Круг после прыжка: центр и время появления. */
	public record Circle(Vec3 pos, long start) {}

	public static final List<Circle> CIRCLES = new ArrayList<>();

	/** Точка трейла. */
	public record Point(Vec3 pos, long time) {}

	public static final java.util.ArrayDeque<Point> TRAIL = new java.util.ArrayDeque<>();

	/** true, пока частицы создаёт сам мод (их не трогает «Убрать частицы»). */
	public static boolean own;
	public static LivingEntity target;
	public static long targetTime;

	private static boolean wasOnGround = true;
	private static Vec3 lastPos = Vec3.ZERO;

	public static void register() {
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide() && entity instanceof LivingEntity living && !living.isInvisible()) {
				target = living;
				targetTime = System.currentTimeMillis();
			}
			if (level.isClientSide() && player == Minecraft.getInstance().player) HitSparks.spawn(entity);
			return InteractionResult.PASS; // сам удар не меняем
		});

		ClientTickEvents.END_CLIENT_TICK.register(Effects::tick);
	}

	/** Gamma: незаметное ночное зрение только на твоём клиенте. */
	private static void applyGamma(Minecraft mc) {
		Config c = Config.INSTANCE;
		// вернуть яркость, которую меняла версия 1.3
		if (c.gammaApplied) {
			mc.options.gamma().set(c.previousGamma);
			c.gammaApplied = false;
			c.save();
		}
		MobEffectInstance current = mc.player.getEffect(MobEffects.NIGHT_VISION);
		boolean ours = current != null && !current.showIcon() && !current.isVisible();
		if (c.gamma) {
			if (current == null || (ours && current.getDuration() < 600)) {
				mc.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 1200, 0, false, false, false));
			}
		} else if (ours) {
			mc.player.removeEffect(MobEffects.NIGHT_VISION);
		}
	}

	private static void tick(Minecraft mc) {
		LocalPlayer p = mc.player;
		if (p == null || mc.level == null) {
			CIRCLES.clear();
			TRAIL.clear();
			return;
		}
		// запасной способ заметить удар: взмах рукой по цели под прицелом
		if (p.swinging && p.swingTime == 0 && mc.crosshairPickEntity != null) HitSparks.spawn(mc.crosshairPickEntity);
		long now = System.currentTimeMillis();
		CIRCLES.removeIf(c -> now - c.start() > JumpCircles.lifeMillis());

		if (Config.INSTANCE.jumpCircle && wasOnGround && !p.onGround() && p.getDeltaMovement().y > 0) {
			CIRCLES.add(new Circle(new Vec3(p.getX(), Math.floor(lastPos.y * 16) / 16 + 0.02, p.getZ()), now));
		}

		long life = (long) (Config.INSTANCE.trailTime * 1000);
		while (!TRAIL.isEmpty() && now - TRAIL.peekFirst().time() > life) TRAIL.pollFirst();
		if (!Config.INSTANCE.trail) {
			TRAIL.clear();
		} else if (p.position().distanceToSqr(lastPos) > 0.0004) {
			// после телепорта не тянем полосу через всю карту
			if (p.position().distanceToSqr(lastPos) > 64) TRAIL.clear();
			TRAIL.addLast(new Point(p.position(), now));
		}

		applyGamma(mc);

		// без Target HUD цель по прицелу выбираем здесь
		if (Config.INSTANCE.targetEsp && !Config.INSTANCE.targetHud
				&& mc.crosshairPickEntity instanceof LivingEntity looked && !looked.isInvisible()) {
			target = looked;
			targetTime = now;
		}

		if (Config.INSTANCE.fireflies) {
			own = true;
			mc.level.addParticle(new DustParticleOptions(Themes.blend((float) Math.random()), 0.5f), true, true,
					p.getX() + (Math.random() - 0.5) * 16, p.getY() + Math.random() * 5,
					p.getZ() + (Math.random() - 0.5) * 16, 0, 0, 0);
			own = false;
		}

		wasOnGround = p.onGround();
		lastPos = p.position();
	}
}

/** Звуки удара и убийства, красные края при низком HP и кулдауны на HUD. */
final class Extras {
	static final String[] SOUNDS = {"Дзынь", "Колокольчик", "Стрела", "Наковальня", "Стекло", "Уровень", "Гром"};
	static final String[] SOUNDS_EN = {"Ding", "Chime", "Arrow", "Anvil", "Glass", "Level up", "Thunder"};

	private static LivingEntity hit;
	private static long hitTime;

	static void register() {
		Weapons.register();
		Shulkers.register();
		AttackEntityCallback.EVENT.register((player, level, hand, entity, result) -> {
			Minecraft mc = Minecraft.getInstance();
			if (level.isClientSide() && player == mc.player && entity instanceof LivingEntity living && living.isAlive()) {
				hit = living;
				hitTime = System.currentTimeMillis();
				Config c = Config.INSTANCE;
				if (c.hitSound) play(c.hitSoundType, c.hitVolume);
			}
			return InteractionResult.PASS;
		});
		// убийство: тот, кого ударил, умер в ближайшие 4 секунды
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (hit == null) return;
			if (mc.player == null || System.currentTimeMillis() - hitTime > 4000) {
				hit = null;
			} else if (hit.isDeadOrDying()) {
				if (Config.INSTANCE.killSound) play(Config.INSTANCE.killSoundType, Config.INSTANCE.killVolume);
				hit = null;
			}
		});
	}

	static void play(int type, float volume) {
		net.minecraft.sounds.SoundEvent sound = switch (type) {
			case 1 -> net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME;
			case 2 -> net.minecraft.sounds.SoundEvents.ARROW_HIT_PLAYER;
			case 3 -> net.minecraft.sounds.SoundEvents.ANVIL_LAND;
			case 4 -> net.minecraft.sounds.SoundEvents.GLASS_BREAK;
			case 5 -> net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP;
			case 6 -> net.minecraft.sounds.SoundEvents.LIGHTNING_BOLT_THUNDER;
			default -> net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP;
		};
		Minecraft.getInstance().getSoundManager()
				.play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(sound, 1f, volume));
	}

	/** Мягкие красные края экрана, чуть пульсируют. */
	static void lowHealth(net.minecraft.client.gui.GuiGraphics g, Minecraft mc) {
		Config c = Config.INSTANCE;
		if (!c.lowHp || !mc.player.isAlive() || mc.player.isCreative() || mc.player.isSpectator()) return;
		if (mc.player.getHealth() + mc.player.getAbsorptionAmount() > c.lowHpAt) return;
		float pulse = 0.8f + 0.2f * (float) Math.sin(System.currentTimeMillis() / 220.0);
		int w = g.guiWidth(), h = g.guiHeight(), size = Math.min(w, h) / 5, steps = 16;
		for (int i = 0; i < steps; i++) {
			float k = 1 - i / (float) steps;
			int color = (int) (150 * k * k * pulse) << 24 | 0xE01030;
			int a = i * size / steps, b = (i + 1) * size / steps;
			g.fill(a, a, w - a, b, color);
			g.fill(a, h - b, w - a, h - a, color);
			g.fill(a, b, b, h - b, color);
			g.fill(w - b, b, w - a, h - b, color);
		}
	}

	/** Что сейчас перезаряжается: значок и сколько процентов осталось. */
	static void cooldowns(net.minecraft.client.gui.GuiGraphics g, Minecraft mc) {
		if (!Config.INSTANCE.cooldownHud) return;
		net.minecraft.world.item.Item[] items = {net.minecraft.world.item.Items.ENDER_PEARL,
				net.minecraft.world.item.Items.CHORUS_FRUIT, net.minecraft.world.item.Items.GOLDEN_APPLE,
				net.minecraft.world.item.Items.ENCHANTED_GOLDEN_APPLE, net.minecraft.world.item.Items.SHIELD,
				net.minecraft.world.item.Items.WIND_CHARGE};
		List<net.minecraft.world.item.ItemStack> shown = new ArrayList<>();
		List<Float> left = new ArrayList<>();
		for (net.minecraft.world.item.Item item : items) {
			net.minecraft.world.item.ItemStack stack = new net.minecraft.world.item.ItemStack(item);
			float part = mc.player.getCooldowns().getCooldownPercent(stack, 0);
			if (part > 0) {
				shown.add(stack);
				left.add(part);
			}
		}
		// пустой элемент виден только пока двигаешь HUD
		if (shown.isEmpty()) {
			if (!Hud.editing && !(mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen)) return;
			shown.add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ENDER_PEARL));
			left.add(0.6f);
		}
		int w = shown.size() * 28 + 4;
		Hud.begin(g, "cooldowns", w, 32, (g.guiWidth() - Hud.scaled(w, "cooldowns")) / 2, g.guiHeight() - 90);
		Hud.panel(g, 0, 0, w, 32);
		for (int i = 0; i < shown.size(); i++) {
			int x = 2 + i * 28;
			g.renderItem(shown.get(i), x + 6, 3);
			String text = Math.round(left.get(i) * 100) + "%";
			Ui.text(g, text, x + 14 - Ui.width(text) / 2, 20, Hud.TEXT);
			Ui.round(g, x + 4, 29, Math.max(1, Math.round(20 * left.get(i))), 2, 1, 0xFF000000 | Themes.flow(0));
		}
		Hud.end(g);
	}
}

/** Бинды на функции, уведомления, счётчик предметов, прочность брони, CPS, Hit Marker и плащ. */
final class Tools {
	private record Note(String text, boolean on, long start) {}

	private static final List<Note> NOTES = new ArrayList<>();
	private static final java.util.Set<String> DOWN = new java.util.HashSet<>();
	private static final java.util.ArrayDeque<Long> LEFT = new java.util.ArrayDeque<>(), RIGHT = new java.util.ArrayDeque<>();
	private static boolean leftDown, rightDown;
	private static long marker;
	/** {наклон, время} для каждого игрока. */
	private static final java.util.Map<net.minecraft.world.entity.Entity, double[]> CAPES = new java.util.WeakHashMap<>();

	static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(Tools::binds);
		AttackEntityCallback.EVENT.register((player, level, hand, entity, result) -> {
			if (level.isClientSide() && player == Minecraft.getInstance().player && entity instanceof LivingEntity) {
				marker = System.currentTimeMillis();
			}
			return InteractionResult.PASS;
		});
	}

	private static void binds(Minecraft mc) {
		long window = org.lwjgl.glfw.GLFW.glfwGetCurrentContext();
		for (java.util.Map.Entry<String, Integer> bind : new ArrayList<>(Config.INSTANCE.binds.entrySet())) {
			boolean down = org.lwjgl.glfw.GLFW.glfwGetKey(window, bind.getValue()) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
			if (!down) DOWN.remove(bind.getKey());
			// только в самой игре: в чате и меню клавиши пишут текст
			else if (DOWN.add(bind.getKey()) && mc.screen == null && mc.player != null) new ClickGui().toggleByName(bind.getKey());
		}
	}

	/** Не переключать сразу после назначения: клавиша ещё зажата. */
	static void held(String name) {
		DOWN.add(name);
	}

	static void note(String text, boolean on) {
		if (NOTES.size() >= 4) NOTES.remove(0);
		NOTES.add(new Note(text, on, System.currentTimeMillis()));
	}

	static void hud(net.minecraft.client.gui.GuiGraphics g, Minecraft mc) {
		Config c = Config.INSTANCE;
		long now = System.currentTimeMillis();
		boolean editing = Hud.editing || mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen;
		notes(g, c, now, editing);
		if (c.itemCounter) counter(g, mc);
		if (c.armorWarn) armorWarn(g, mc, editing);
		if (c.cps) cps(g, mc, now);
		if (c.hitMarker && now - marker < 250) {
			int x = g.guiWidth() / 2, y = g.guiHeight() / 2;
			int color = (int) (255 * (1 - (now - marker) / 250f)) << 24 | 0xFFFFFF;
			for (int i = 3; i < 7; i++) {
				g.fill(x - i - 1, y - i - 1, x - i, y - i, color);
				g.fill(x + i, y - i - 1, x + i + 1, y - i, color);
				g.fill(x - i - 1, y + i, x - i, y + i + 1, color);
				g.fill(x + i, y + i, x + i + 1, y + i + 1, color);
			}
		}
	}

	private static void notes(net.minecraft.client.gui.GuiGraphics g, Config c, long now, boolean editing) {
		NOTES.removeIf(n -> now - n.start() > 2200);
		List<Note> list = new ArrayList<>(NOTES);
		if (list.isEmpty()) {
			if (!c.notifications || !editing) return;
			list.add(new Note("Уведомление", true, now - 500));
		}
		int w = 90;
		for (Note n : list) w = Math.max(w, Ui.width(n.text()) + 24);
		int h = list.size() * 18;
		Hud.begin(g, "notify", w, h, g.guiWidth() - Hud.scaled(w, "notify") - 4, g.guiHeight() - Hud.scaled(h, "notify") - 40);
		for (int i = 0; i < list.size(); i++) {
			Note n = list.get(i);
			// выезжает справа и так же уезжает
			long age = now - n.start();
			float shift = Math.max(0, Math.max(1 - age / 180f, (age - 1950) / 250f));
			int x = Math.round(shift * shift * (w + 10)), y = i * 18;
			Hud.panel(g, x, y, w, 16);
			Ui.round(g, x + 6, y + 6, 4, 4, 2, n.on() ? 0xFF5CE68A : 0xFFFF4D6D);
			Ui.text(g, n.text(), x + 15, y + 4, Hud.TEXT);
		}
		Hud.end(g);
	}

	private static void counter(net.minecraft.client.gui.GuiGraphics g, Minecraft mc) {
		net.minecraft.world.item.Item[] items = {net.minecraft.world.item.Items.TOTEM_OF_UNDYING,
				net.minecraft.world.item.Items.GOLDEN_APPLE, net.minecraft.world.item.Items.ENCHANTED_GOLDEN_APPLE};
		int w = items.length * 26 + 4;
		Hud.begin(g, "counter", w, 30, (g.guiWidth() - Hud.scaled(w, "counter")) / 2 - 150, g.guiHeight() - 60);
		Hud.panel(g, 0, 0, w, 30);
		for (int i = 0; i < items.length; i++) {
			int count = 0;
			for (int slot = 0; slot < mc.player.getInventory().getContainerSize(); slot++) {
				net.minecraft.world.item.ItemStack stack = mc.player.getInventory().getItem(slot);
				if (stack.is(items[i])) count += stack.getCount();
			}
			int x = 2 + i * 26;
			g.renderItem(new net.minecraft.world.item.ItemStack(items[i]), x + 5, 2);
			String text = String.valueOf(count);
			Ui.text(g, text, x + 13 - Ui.width(text) / 2, 19, count == 0 ? 0xFFFF4D6D : Hud.TEXT);
		}
		Hud.end(g);
	}

	private static void armorWarn(net.minecraft.client.gui.GuiGraphics g, Minecraft mc, boolean editing) {
		List<net.minecraft.world.item.ItemStack> low = new ArrayList<>();
		for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[]{
				net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
				net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
			net.minecraft.world.item.ItemStack stack = mc.player.getItemBySlot(slot);
			if (stack.isDamageableItem()
					&& (stack.getMaxDamage() - stack.getDamageValue()) * 100f / stack.getMaxDamage() <= Config.INSTANCE.armorWarnAt) {
				low.add(stack);
			}
		}
		if (low.isEmpty() && !editing) return;
		int w = Math.max(100, low.size() * 18 + 70);
		Hud.begin(g, "armorwarn", w, 22, (g.guiWidth() - Hud.scaled(w, "armorwarn")) / 2, g.guiHeight() / 2 - 60);
		Hud.panel(g, 0, 0, w, 22);
		Ui.text(g, "Броня!", 8, 7, 0xFFFF4D6D);
		for (int i = 0; i < low.size(); i++) g.renderItem(low.get(i), 50 + i * 18, 3);
		Hud.end(g);
	}

	private static void cps(net.minecraft.client.gui.GuiGraphics g, Minecraft mc, long now) {
		long window = org.lwjgl.glfw.GLFW.glfwGetCurrentContext();
		boolean left = org.lwjgl.glfw.GLFW.glfwGetMouseButton(window, 0) == 1;
		boolean right = org.lwjgl.glfw.GLFW.glfwGetMouseButton(window, 1) == 1;
		if (mc.screen == null) {
			if (left && !leftDown) LEFT.add(now);
			if (right && !rightDown) RIGHT.add(now);
		}
		leftDown = left;
		rightDown = right;
		while (!LEFT.isEmpty() && now - LEFT.peek() > 1000) LEFT.poll();
		while (!RIGHT.isEmpty() && now - RIGHT.peek() > 1000) RIGHT.poll();
		String text = LEFT.size() + " | " + RIGHT.size() + " CPS";
		Hud.begin(g, "cps", 64, 16, 6, g.guiHeight() / 2);
		Hud.panel(g, 0, 0, 64, 16);
		Ui.text(g, text, 32 - Ui.width(text) / 2, 4, Hud.TEXT);
		Hud.end(g);
	}

	/** Плащ из полосок: на бегу отлетает назад. Матрица уже сдвинута на камеру. */
	static void cape(Sink b, org.joml.Matrix4f m, net.minecraft.client.player.AbstractClientPlayer p, float partial) {
		if (p.isInvisible() || p.isFallFlying() || p.isVisuallySwimming() || p.isSleeping()
				|| p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(net.minecraft.world.item.Items.ELYTRA)) return;
		long now = System.nanoTime();
		double[] state = CAPES.computeIfAbsent(p, key -> new double[]{0, now});
		float frame = (float) Math.min(0.1, (now - state[1]) / 1.0e9);
		state[1] = now;
		double speed = Math.hypot(p.getX() - p.xo, p.getZ() - p.zo);
		float target = (float) Math.min(1.1, 0.1 + speed * 4) + (p.isCrouching() ? 0.45f : 0);
		state[0] += (target - state[0]) * Math.min(1, frame * 6);
		double yaw = Math.toRadians(net.minecraft.util.Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot));
		Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
		Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
		double drop = p.isCrouching() ? 0.2 : 0;
		Vec3 top = p.getPosition(partial).add(0, 1.38 - drop, 0).subtract(forward.scale(0.16 + drop * 0.7));
		capeShape(b, m, top, forward, right, (float) state[0], now);
	}

	static void capeShape(Sink b, org.joml.Matrix4f m, Vec3 top, Vec3 forward, Vec3 right, float capeSwing, long now) {
		Config c = Config.INSTANCE;
		int parts = 10;
		Vec3 previous = top;
		for (int i = 1; i <= parts; i++) {
			// нижние полоски отклоняются сильнее и чуть колышутся
			double angle = capeSwing * (0.6 + 0.4 * i / parts)
					+ Math.sin(now / 2.0e8 - i * 0.6) * 0.05 * capeSwing * i / parts;
			Vec3 next = previous.add(0, -Math.cos(angle) * 0.095, 0).subtract(forward.scale(Math.sin(angle) * 0.095));
			int color = 0xE6000000 | Ui.mix(c.rgb(), c.rgb2(), i / (float) parts) & 0xFFFFFF;
			strip(b, m, previous, next, right, 0.29, color);
			// светлые края
			strip(b, m, previous.add(right.scale(0.29)), next.add(right.scale(0.29)), right, 0.012, 0xFFFFFFFF);
			strip(b, m, previous.subtract(right.scale(0.29)), next.subtract(right.scale(0.29)), right, 0.012, 0xFFFFFFFF);
			previous = next;
		}
	}

	private static void strip(Sink b, org.joml.Matrix4f m, Vec3 from, Vec3 to,
			Vec3 right, double half, int color) {
		Vec3 r = right.scale(half);
		Vec3[] q = {from.add(r), to.add(r), to.subtract(r), from.subtract(r)};
		for (int i = 0; i < 4; i++) b.v(m, (float) q[i].x, (float) q[i].y, (float) q[i].z, color);
		for (int i = 3; i >= 0; i--) b.v(m, (float) q[i].x, (float) q[i].y, (float) q[i].z, color);
	}
}

/**
 * Сколько «съедает» каждая функция. Живой график считает время процессора на саму функцию.
 * Точный замер по очереди отключает функции и сравнивает время кадра, поэтому видит и видеокарту.
 */
final class Perf {
	private static final String[] NAMES = {"Шейдерное небо", "Target ESP", "Jump Circle New", "Jump Circle Old",
			"Kill Effect", "Ghost", "Trails", "Плащ", "Крылья", "Хитбоксы", "Нимб", "Шляпа", "Обводка блока",
			"Свой шрифт HUD", "Ватермарка", "Координаты", "Эффекты зелий", "Броня", "Клавиши", "Target HUD",
			"Низкое HP", "Кулдауны", "Мелочи HUD", "Список функций",
			"Инвентарь",
			"Hit Particles"};
	private static final int COUNT = NAMES.length, SECONDS = 60;
	private static final int[] COLORS = {0xFFFF6B8B, 0xFF7CF5A0, 0xFFB98CFF, 0xFFFFD36B, 0xFF6BD8FF};

	private static final long[] spent = new long[COUNT];
	/** Когда функция последний раз работала; выключенные показывают 0. */
	private static final long[] seen = new long[COUNT];
	private static final float[][] history = new float[COUNT][SECONDS];
	private static final float[] cost = new float[COUNT];
	private static final float[] exact = new float[COUNT];
	private static final float[] frames = new float[4000];
	private static int frameCount, frameNext, samples;
	private static long lastFrame, secondStart;
	private static int secondFrames;
	private static long secondTime;
	private static float fps, frameMs, low;

	// точный замер
	private static final List<Integer> queue = new ArrayList<>();
	private static int step = -1;
	private static long stepStart, testTime;
	private static int testFrames;
	private static float baseMs;
	private static boolean tested;

	private static int index(String name) {
		for (int i = 0; i < COUNT; i++) {
			if (NAMES[i].equals(name)) return i;
		}
		return -1;
	}

	static boolean off(String name) {
		return step > 0 && step <= queue.size() && queue.get(step - 1) == index(name);
	}

	static void note(String name, boolean enabled) {
		if (enabled) seen[index(name)] = System.currentTimeMillis();
	}

	static void run(String name, boolean enabled, Runnable draw) {
		note(name, enabled);
		if (off(name)) return;
		long start = System.nanoTime();
		draw.run();
		if (enabled) spent[index(name)] += System.nanoTime() - start;
	}

	private static boolean active(int i) {
		return System.currentTimeMillis() - seen[i] < 1500;
	}

	/** Вызывается раз за кадр. */
	static void frame() {
		long now = System.nanoTime();
		long passed = now - lastFrame;
		lastFrame = now;
		if (passed <= 0 || passed > 1_000_000_000L) {
			secondStart = now;
			secondFrames = 0;
			secondTime = 0;
			java.util.Arrays.fill(spent, 0);
			stop();
			return;
		}
		frames[frameNext] = passed / 1.0e6f;
		frameNext = (frameNext + 1) % frames.length;
		frameCount = Math.min(frameCount + 1, frames.length);
		secondFrames++;
		secondTime += passed;
		if (step >= 0) test(now, passed);
		if (now - secondStart >= 1_000_000_000L) second(now);
	}

	private static void second(long now) {
		frameMs = secondTime / 1.0e6f / secondFrames;
		fps = 1000 / frameMs;
		for (int i = 0; i < COUNT; i++) {
			float ms = spent[i] / 1.0e6f / secondFrames;
			cost[i] = active(i) ? Math.max(0, 1000 / Math.max(0.1f, frameMs - ms) - fps) : 0;
			System.arraycopy(history[i], 1, history[i], 0, SECONDS - 1);
			history[i][SECONDS - 1] = cost[i];
			spent[i] = 0;
		}
		samples = Math.min(SECONDS, samples + 1);
		float[] sorted = java.util.Arrays.copyOf(frames, frameCount);
		java.util.Arrays.sort(sorted);
		int worst = Math.max(1, frameCount / 100);
		float sum = 0;
		for (int i = 0; i < worst; i++) sum += sorted[frameCount - 1 - i];
		low = 1000 / (sum / worst);
		secondStart = now;
		secondFrames = 0;
		secondTime = 0;
	}

	static void startTest() {
		queue.clear();
		for (int i = 0; i < COUNT; i++) {
			if (active(i)) queue.add(i);
		}
		if (queue.isEmpty()) return;
		java.util.Arrays.fill(exact, 0);
		tested = false;
		step = 0;
		stepStart = System.nanoTime();
		testTime = 0;
		testFrames = 0;
	}

	private static void stop() {
		step = -1;
	}

	/** Шаг 0 — всё включено, дальше по одной функции выключено. */
	private static void test(long now, long passed) {
		long age = now - stepStart;
		// первые полсекунды не считаем: кадры ещё «успокаиваются»
		if (age > 500_000_000L) {
			testTime += passed;
			testFrames++;
		}
		if (age < 3_000_000_000L || testFrames == 0) return;
		float ms = testTime / 1.0e6f / testFrames;
		if (step == 0) baseMs = ms;
		else exact[queue.get(step - 1)] = Math.max(0, 1000 / ms - 1000 / baseMs);
		step++;
		stepStart = now;
		testTime = 0;
		testFrames = 0;
		if (step > queue.size()) {
			step = -1;
			tested = true;
			Tools.note("Точный замер готов", true);
		}
	}

	/** Окно настроек: интерфейс, производительность и язык. Открывается кликом по своей голове. */
	static final class Panel extends net.minecraft.client.gui.screens.Screen {
		private static final int W = 468, H = 260;
		private static final String[] THEMES = {"purple_night", "neon_dusk", "frozen_night", "nightmare", "forest_spirit", "molten"};

		private record Zone(int x, int y, int w, int h, java.util.function.DoubleConsumer run) {}

		private final List<Zone> zones = new ArrayList<>();
		private final boolean back;

		/** back: закрытие возвращает в ClickGUI. */
		Panel(boolean back) {
			super(net.minecraft.network.chat.Component.literal("Settings"));
			this.back = back;
		}

		private float size() {
			return Math.min(1, Math.min((width - 8f) / W, (height - 8f) / H));
		}

		@Override
		public boolean isPauseScreen() {
			return false;
		}

		@Override
		public void renderBackground(net.minecraft.client.gui.GuiGraphics g, int mouseX, int mouseY, float delta) {
			g.fill(0, 0, width, height, 0x88000000);
		}

		@Override
		public void onClose() {
			Config.INSTANCE.save();
			if (back) minecraft.setScreen(ClickGui.open());
			else super.onClose();
		}

		@Override
		public void render(net.minecraft.client.gui.GuiGraphics g, int mouseX, int mouseY, float delta) {
			float s = size();
			g.pose().pushMatrix();
			g.pose().translate((width - W * s) / 2, (height - H * s) / 2);
			g.pose().scale(s);
			Ui.plain = !Config.INSTANCE.hudFont;
			try {
				zones.clear();
				Ui.round(g, 0, 0, W, H, 10, 0xF60C0A12);
				String title = "NightMare Settings";
				Ui.text(g, title, (W - Ui.width(title)) / 2, 9, 0xFFFFFFFF);
				Ui.text(g, "×", W - 18, 9, 0xFFFFFFFF);
				zones.add(new Zone(W - 26, 0, 26, 24, p -> onClose()));
				g.fill(150, 28, 151, H - 10, 0x1CFFFFFF);
				g.fill(362, 28, 363, H - 10, 0x1CFFFFFF);
				look(g);
				graph(g);
				system(g);
			} finally {
				Ui.plain = false;
				g.pose().popMatrix();
			}
		}

		private void look(net.minecraft.client.gui.GuiGraphics g) {
			Config c = Config.INSTANCE;
			int accent = c.argb(0xFF);
			Ui.text(g, Lang.t("Интерфейс", "Interface"), 12, 30, 0xFFA7A2B8);
			Ui.text(g, Lang.t("Прозрачность меню", "Menu opacity"), 12, 46, 0xFFE6E2F2);
			String percent = Math.round(c.menuAlpha * 100) + "%";
			Ui.text(g, percent, 140 - Ui.width(percent), 46, 0xFFB9B4C8);
			Ui.round(g, 12, 59, 128, 4, 2, 0xFF2A2636);
			int fill = Math.round(128 * Math.max(0, Math.min(1, (c.menuAlpha - 0.3f) / 0.7f)));
			Ui.round(g, 12, 59, fill, 4, 2, accent);
			Ui.dot(g, 8 + fill, 57, 8, 0xFFFFFFFF);
			zones.add(new Zone(12, 54, 128, 14, p -> c.menuAlpha = 0.3f + 0.7f * (float) Math.max(0, Math.min(1, (p - 12) / 128))));

			check(g, 74, Lang.t("Своё главное меню", "Custom main menu"), c.customMenu, p -> c.customMenu = !c.customMenu);
			check(g, 91, Lang.t("Заставка при входе", "Join intro"), c.intro, p -> c.intro = !c.intro);
			check(g, 108, Lang.t("Свой шрифт HUD", "Custom HUD font"), c.hudFont, p -> c.hudFont = !c.hudFont);
			check(g, 125, Lang.t("Меню в две колонки", "Two-column menu"), c.guiStyle != 0, p -> c.guiStyle = c.guiStyle == 0 ? 1 : 0);

			Ui.text(g, Lang.t("Тема", "Theme"), 12, 146, 0xFFE6E2F2);
			for (int i = 0; i < THEMES.length; i++) {
				Themes.Theme theme = null;
				for (Themes.Theme t : Themes.LIST) {
					if (t.id().equals(THEMES[i])) theme = t;
				}
				if (theme == null) continue;
				int x = 12 + (i % 2) * 66, y = 159 + (i / 2) * 30;
				boolean chosen = c.theme.equals(theme.id()) && !c.rainbow;
				Ui.round(g, x, y, 62, 26, 6, chosen ? 0xFF2C2440 : 0xFF17141F);
				Ui.gradient(g, x + 5, y + 4, 52, 6, 3, 0xFF000000 | theme.a(), 0xFF000000 | theme.b());
				Ui.small(g, Lang.t(theme.ru(), theme.en()).split(" ")[0], x + 5, y + 15, chosen ? 0xFFFFFFFF : 0xFFB9B4C8);
				String id = theme.id();
				zones.add(new Zone(x, y, 62, 26, p -> {
					c.theme = id;
					c.rainbow = false;
				}));
			}
		}

		private void check(net.minecraft.client.gui.GuiGraphics g, int y, String name, boolean on, java.util.function.DoubleConsumer flip) {
			Ui.text(g, name, 12, y, on ? 0xFFFFFFFF : 0xFFBDB9CC);
			Ui.round(g, 130, y - 1, 10, 10, 3, on ? Config.INSTANCE.argb(0xFF) : 0xFF2A2636);
			zones.add(new Zone(12, y - 4, 128, 16, flip));
		}

		private void graph(net.minecraft.client.gui.GuiGraphics g) {
			Ui.text(g, Lang.t("Производительность", "Performance"), 160, 30, 0xFFA7A2B8);
			String head = Math.round(fps) + " FPS · 1% " + Math.round(low) + " · "
					+ String.format(java.util.Locale.ROOT, "%.1f ms", frameMs);
			Ui.text(g, head, 354 - Ui.width(head), 41, 0xFFE6E2F2);

			// чем дороже функция, тем выше в списке
			List<Integer> order = new ArrayList<>();
			for (int i = 0; i < COUNT; i++) order.add(i);
			order.sort((a, b) -> {
				int byActive = Boolean.compare(active(b), active(a));
				return byActive != 0 ? byActive : Float.compare(value(b), value(a));
			});
			int gx = 162, gy = 54, gw = 190, gh = 70;
			float top = 2;
			for (int k = 0; k < COLORS.length; k++) {
				for (float v : history[order.get(k)]) top = Math.max(top, v);
			}
			for (int i = 0; i <= 4; i++) {
				g.fill(gx, gy + gh * i / 4, gx + gw, gy + gh * i / 4 + 1, 0x1CFFFFFF);
				String label = (60 - 15 * i) + Lang.t("с", "s");
				Ui.small(g, label, gx + gw * i / 4 - Ui.smallWidth(label) / 2, gy + gh + 4, 0xFFA7A2B8);
			}
			Ui.small(g, Math.round(top) + " FPS", gx + 2, gy + 2, 0xFFA7A2B8);
			for (int k = COLORS.length - 1; k >= 0; k--) {
				int i = order.get(k);
				if (!active(i)) continue;
				float px = 0, py = 0;
				for (int t = SECONDS - samples; t < SECONDS; t++) {
					float x = gx + gw * t / (SECONDS - 1f);
					float y = gy + gh - gh * history[i][t] / top;
					if (t > SECONDS - samples) line(g, px, py, x, y, COLORS[k]);
					px = x;
					py = y;
				}
			}
			for (int n = 0; n < 8; n++) {
				int i = order.get(n);
				int y = 142 + n * 11;
				boolean on = active(i);
				Ui.dot(g, 162, y + 2, 4, on && n < COLORS.length ? COLORS[n] : 0xFF4A4658);
				Ui.text(g, NAMES[i], 171, y, on ? 0xFFE6E2F2 : 0xFF5E5A6C);
				String value = !on ? "0" : step >= 0 ? "…" : "~" + String.format(java.util.Locale.ROOT, "%.1f", value(i)) + " FPS";
				Ui.text(g, value, 352 - Ui.width(value), y, on ? 0xFFB9B4C8 : 0xFF5E5A6C);
			}
			Ui.round(g, 162, H - 26, 84, 16, 6, Config.INSTANCE.argb(0xD0));
			Ui.text(g, Lang.t("Точный замер", "Exact test"), 170, H - 22, 0xFFFFFFFF);
			zones.add(new Zone(162, H - 26, 84, 16, p -> {
				if (step < 0) startTest();
			}));
			String hint = step >= 0 ? step + "/" + queue.size() : tested ? Lang.t("точные цифры", "exact") : Lang.t("только CPU", "CPU only");
			Ui.small(g, hint, 252, H - 21, 0xFFBDB9CC);
		}

		private void system(net.minecraft.client.gui.GuiGraphics g) {
			Config c = Config.INSTANCE;
			Ui.text(g, Lang.t("Система", "System"), 372, 30, 0xFFA7A2B8);
			Ui.text(g, Lang.t("Язык", "Language"), 372, 46, 0xFFE6E2F2);
			button(g, 372, 59, "English", c.english, p -> c.english = true);
			button(g, 372, 79, "Русский", !c.english, p -> c.english = false);
			Ui.text(g, "FPS", 372, 108, 0xFFE6E2F2);
			button(g, 372, 121, Lang.t("Буст", "Boost"), c.sizes.containsKey("boost.render"), p -> Boost.apply());
			button(g, 372, 141, Lang.t("Вернуть", "Restore"), false, p -> Boost.restore());
		}

		private void button(net.minecraft.client.gui.GuiGraphics g, int x, int y, String name, boolean on, java.util.function.DoubleConsumer run) {
			Ui.round(g, x, y, 84, 16, 7, on ? Config.INSTANCE.argb(0x90) : 0xFF1B1824);
			Ui.text(g, name, x + (84 - Ui.width(name)) / 2, y + 4, on ? 0xFFFFFFFF : 0xFFB9B4C8);
			zones.add(new Zone(x, y, 84, 16, run));
		}

		private static float value(int i) {
			if (!active(i)) return 0;
			return tested ? exact[i] : cost[i];
		}

		private static void line(net.minecraft.client.gui.GuiGraphics g, float x1, float y1, float x2, float y2, int color) {
			g.pose().pushMatrix();
			g.pose().translate(x1, y1);
			g.pose().rotate((float) Math.atan2(y2 - y1, x2 - x1));
			g.fill(0, 0, (int) Math.ceil(Math.hypot(x2 - x1, y2 - y1)), 1, color);
			g.pose().popMatrix();
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			float s = size();
			double x = (event.x() - (width - W * s) / 2) / s, y = (event.y() - (height - H * s) / 2) / s;
			for (Zone z : zones) {
				if (x >= z.x && x < z.x + z.w && y >= z.y && y < z.y + z.h) {
					z.run.accept(x);
					break;
				}
			}
			return true;
		}
	}
}

/** Куда уходят вершины косметики: в мир или в окно меню. */
interface Sink {
	void v(org.joml.Matrix4f m, float x, float y, float z, int color);
}

/** Персонаж в «Косметике»: скин на кубиках плюс включённые крылья, плащ, шляпа и нимб. */
final class Preview {
	/** Один пиксель модели игрока в блоках. */
	private static final float PX = 0.9375f / 16;
	static float yaw = 2.6f;

	private interface Paint {
		void draw(net.minecraft.client.gui.GuiGraphics g);
	}

	private record Item(float depth, Paint paint) {}

	private static final List<Item> items = new ArrayList<>();
	private static float cx, cy, size, cos, sin;
	private static final float TILT = 0.2f, TC = (float) Math.cos(TILT), TS = (float) Math.sin(TILT);

	private static float[] project(float x, float y, float z) {
		float rx = x * cos + z * sin, rz = -x * sin + z * cos;
		return new float[]{cx + rx * size, cy + (-y * TC + rz * TS) * size, y * TS + rz * TC};
	}

	static void draw(net.minecraft.client.gui.GuiGraphics g, net.minecraft.client.player.AbstractClientPlayer player,
			float centre, float feet, float blockSize) {
		draw(g, player.getSkin().body().texturePath(),
				String.valueOf(player.getSkin().model()).equalsIgnoreCase("slim"), yaw, centre, feet, blockSize);
	}

	/** То же без игрока в мире (главное меню): нужна только текстура скина. */
	static void draw(net.minecraft.client.gui.GuiGraphics g, net.minecraft.resources.Identifier skin, boolean slim,
			float turn, float centre, float feet, float blockSize) {
		Config c = Config.INSTANCE;
		items.clear();
		cx = centre;
		cy = feet;
		size = blockSize;
		cos = (float) Math.cos(turn);
		sin = (float) Math.sin(turn);
		int arm = slim ? 3 : 4;
		box(skin, -4, 24, -4, 8, 8, 8, 0, 0, 0);
		box(skin, -4, 24, -4, 8, 8, 8, 32, 0, 0.5f);
		box(skin, -4, 12, -2, 8, 12, 4, 16, 16, 0);
		box(skin, -4 - arm, 12, -2, arm, 12, 4, 40, 16, 0);
		box(skin, 4, 12, -2, arm, 12, 4, 32, 48, 0);
		box(skin, -4, 0, -2, 4, 12, 4, 0, 16, 0);
		box(skin, 0, 0, -2, 4, 12, 4, 16, 48, 0);
		// второй слой скина: куртка, рукава, штанины
		box(skin, -4, 12, -2, 8, 12, 4, 16, 32, 0.25f);
		box(skin, -4 - arm, 12, -2, arm, 12, 4, 40, 32, 0.25f);
		box(skin, 4, 12, -2, arm, 12, 4, 48, 48, 0.25f);
		box(skin, -4, 0, -2, 4, 12, 4, 0, 32, 0.25f);
		box(skin, 0, 0, -2, 4, 12, 4, 0, 48, 0.25f);

		List<float[]> corners = new ArrayList<>();
		List<Integer> colors = new ArrayList<>();
		java.util.Set<String> seen = new java.util.HashSet<>();
		// каждые четыре вершины — одна грань; обратную сторону той же грани пропускаем
		Sink sink = (m, x, y, z, color) -> {
			corners.add(project(x, y, z));
			colors.add(color);
			if (corners.size() < 4) return;
			String[] key = new String[4];
			for (int i = 0; i < 4; i++) key[i] = Math.round(corners.get(i)[0] * 8) + ":" + Math.round(corners.get(i)[1] * 8);
			java.util.Arrays.sort(key);
			if (seen.add(String.join(",", key) + colors.get(0))) {
				float[][] q = corners.toArray(new float[0][]);
				int a = 0, r = 0, gr = 0, b = 0;
				float depth = 0;
				for (int i = 0; i < 4; i++) {
					int v = colors.get(i);
					a += v >>> 24;
					r += v >> 16 & 255;
					gr += v >> 8 & 255;
					b += v & 255;
					depth += q[i][2] / 4;
				}
				int average = a / 4 << 24 | r / 4 << 16 | gr / 4 << 8 | b / 4;
				items.add(new Item(depth, gui -> polygon(gui, q, average)));
			}
			corners.clear();
			colors.clear();
		};
		org.joml.Matrix4f none = new org.joml.Matrix4f();
		Vec3 forward = new Vec3(0, 0, 1), right = new Vec3(-1, 0, 0);
		long now = System.nanoTime();
		if (c.cape) Tools.capeShape(sink, none, new Vec3(0, 1.38, -0.15), forward, right, 0.18f, now);
		if (c.wings) {
			double flap = Math.sin(now / 1.0e9 * 2.4 * c.wingSpeed);
			Wings.shape(sink, none, new Vec3(0, 1.28, -0.19), forward, right, 0.55 + 0.28 * c.wingFlap * flap);
		}
		if (c.wings && c.wingStyle >= PackWings.FIRST) packWings(c);
		if (c.halo) WorldVisuals.halves(sink, none, new Vec3(0, 2.3, 0), 0.24f, 0f, 0.34f, 0f, 230, 230);
		if (c.chinaHat) {
			WorldVisuals.halves(sink, none, new Vec3(0, 1.89, 0), 0f, c.hatHeight, c.hatRadius, 0f, 200, 110);
		}

		// сначала дальнее, потом ближнее
		items.sort((a, b) -> Float.compare(a.depth, b.depth));
		for (Item item : items) item.paint.draw(g);
	}

	/** Крылья из пака: у них своя текстура, поэтому рисуются картинками, а не заливкой. */
	private static void packWings(Config c) {
		net.minecraft.resources.Identifier[] sheet = new net.minecraft.resources.Identifier[1];
		int[] size = new int[2];
		int color = (int) (255 * c.wingAlpha) << 24 | 0xFFFFFF;
		org.joml.Matrix4f root = new org.joml.Matrix4f().rotateY((float) Math.PI).scale(PX);
		PackWings.shape(c, root, (texture, wh) -> {
			sheet[0] = texture;
			size[0] = (int) wh[0];
			size[1] = (int) wh[1];
		}, (quad, paired) -> {
			float[] o = project(quad[0][0], quad[0][1], quad[0][2]);
			float[] r = project(quad[1][0], quad[1][1], quad[1][2]);
			float[] d = project(quad[3][0], quad[3][1], quad[3][2]);
			float u = quad[0][3], v = quad[0][4];
			int du = Math.round(quad[1][3] - u), dv = Math.round(quad[3][4] - v);
			float area = (r[0] - o[0]) * (d[1] - o[1]) - (r[1] - o[1]) * (d[0] - o[0]);
			if (du == 0 || dv == 0 || Math.abs(area) < 0.5f) return;
			float depth = (r[2] + d[2]) / 2;
			if (area < 0) {
				// обратная сторона кубика не видна; у одиночной плоскости разворачиваем её зеркально
				if (paired) return;
				float[] far = {r[0] + d[0] - o[0], r[1] + d[1] - o[1]};
				d = far;
				float[] swap = o;
				o = r;
				r = swap;
				u += du;
				du = -du;
			}
			float ox = o[0], oy = o[1], ax = (r[0] - o[0]) / 16, ay = (r[1] - o[1]) / 16,
					bx = (d[0] - o[0]) / 16, by = (d[1] - o[1]) / 16, tu = u, tv = v;
			int su = du, sv = dv;
			items.add(new Item(depth, g -> {
				g.pose().pushMatrix();
				g.pose().mul(new org.joml.Matrix3x2f(ax, ay, bx, by, ox, oy));
				g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, sheet[0], 0, 0, tu, tv,
						16, 16, su, sv, size[0], size[1], color);
				g.pose().popMatrix();
			}));
		});
	}

	/** Кубик скина: размеры и место в пикселях модели, u и v — угол развёртки в текстуре. */
	private static void box(net.minecraft.resources.Identifier skin, int x, int y, int z, int w, int h, int d,
			int u, int v, float grow) {
		float x1 = (x - grow) * PX, x2 = (x + w + grow) * PX, y1 = (y - grow) * PX, y2 = (y + h + grow) * PX;
		float z1 = (z - grow) * PX, z2 = (z + d + grow) * PX;
		face(skin, u + d, v + d, w, h, project(x1, y2, z2), project(x2, y2, z2), project(x1, y1, z2));
		face(skin, u + d * 2 + w, v + d, w, h, project(x2, y2, z1), project(x1, y2, z1), project(x2, y1, z1));
		face(skin, u, v + d, d, h, project(x1, y2, z1), project(x1, y2, z2), project(x1, y1, z1));
		face(skin, u + d + w, v + d, d, h, project(x2, y2, z2), project(x2, y2, z1), project(x2, y1, z2));
		face(skin, u + d, v, w, d, project(x1, y2, z1), project(x2, y2, z1), project(x1, y2, z2));
	}

	/** Грань — параллелограмм: левый верхний, правый верхний и левый нижний углы. */
	private static void face(net.minecraft.resources.Identifier skin, int u, int v, int w, int h,
			float[] o, float[] r, float[] d) {
		float rx = r[0] - o[0], ry = r[1] - o[1], dx = d[0] - o[0], dy = d[1] - o[1];
		// отвернувшиеся грани не видны
		if (rx * dy - ry * dx <= 0) return;
		items.add(new Item((r[2] + d[2]) / 2, g -> {
			g.pose().pushMatrix();
			g.pose().mul(new org.joml.Matrix3x2f(rx / w, ry / w, dx / h, dy / h, o[0], o[1]));
			g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, skin, 0, 0, u, v, w, h, w, h, 64, 64, -1);
			g.pose().popMatrix();
		}));
	}

	/** Треугольник лежит в icons.png сразу после значков. */
	private static final net.minecraft.resources.Identifier SHAPES = NightVisual.id("textures/icons.png");

	/**
	 * Четырёхугольник двумя треугольниками. Раньше он заливался строчками: это тысячи
	 * элементов меню за кадр, и на слабом компьютере FPS падал до нескольких кадров.
	 */
	static void polygon(net.minecraft.client.gui.GuiGraphics g, float[][] q, int color) {
		triangle(g, q[0], q[1], q[2], color);
		triangle(g, q[0], q[2], q[3], color);
	}

	private static void triangle(net.minecraft.client.gui.GuiGraphics g, float[] a, float[] b, float[] c, int color) {
		float area = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
		if (Math.abs(area) < 0.5f) return;
		// вершины всегда по одному обходу, иначе треугольник отсекается как обратная сторона
		if (area < 0) {
			float[] swap = b;
			b = c;
			c = swap;
		}
		g.pose().pushMatrix();
		g.pose().mul(new org.joml.Matrix3x2f((b[0] - a[0]) / 64, (b[1] - a[1]) / 64,
				(c[0] - a[0]) / 64, (c[1] - a[1]) / 64, a[0], a[1]));
		g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, SHAPES, 0, 0, 640, 0, 64, 64, 64, 64, 1280, 384, color);
		g.pose().popMatrix();
	}
}

/** Shulker Preview: что лежит в шалкере — сеткой у подсказки и большим окном по клавише. */
final class Shulkers {
	/** Шалкер под мышкой в этом кадре. */
	private static net.minecraft.world.item.ItemStack hovered;
	/** Шалкер в открытом большом окне (null — окно закрыто). */
	private static net.minecraft.world.item.ItemStack window;
	private static boolean keyDown, inHand;
	private static long opened;

	static void register() {
		net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
			if (!Config.INSTANCE.shulkerPreview
					|| !(Minecraft.getInstance().screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)) return;
			// под большим окном обычные подсказки только мешают
			if (window != null) {
				lines.clear();
				return;
			}
			if (color(stack) == 0) return;
			hovered = stack;
			// вместо списка первых предметов — своя сетка, в подсказке остаётся название
			while (lines.size() > 1) lines.remove(lines.size() - 1);
		});
		net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!(screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)) return;
			window = null;
			net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.beforeRender(screen).register((s, g, mouseX, mouseY, delta) -> hovered = null);
			net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterRender(screen).register((s, g, mouseX, mouseY, delta) ->
					screenDraw(g, mouseX, mouseY));
			// пока окно открыто, клик закрывает его и не трогает слоты под ним
			net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
				if (window == null) return true;
				window = null;
				return false;
			});
			net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.remove(screen).register(s -> {
				window = null;
				hovered = null;
			});
		});
		ClientTickEvents.END_CLIENT_TICK.register(Shulkers::tick);
	}

	/** Цвет коробки; 0 — это не шалкер. */
	private static int color(net.minecraft.world.item.ItemStack stack) {
		if (!(stack.getItem() instanceof net.minecraft.world.item.BlockItem item)
				|| !(item.getBlock() instanceof net.minecraft.world.level.block.ShulkerBoxBlock box)) return 0;
		net.minecraft.world.item.DyeColor dye = box.getColor();
		// некрашеный шалкер фиолетовый
		return 0xFF000000 | (dye == null ? 0x9B6BD6 : dye.getTextureDiffuseColor() & 0xFFFFFF);
	}

	private static boolean pressed() {
		int[] keys = {86, 82, 71, 89};
		return org.lwjgl.glfw.GLFW.glfwGetKey(org.lwjgl.glfw.GLFW.glfwGetCurrentContext(),
				keys[Math.floorMod(Config.INSTANCE.shulkerKey, keys.length)]) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
	}

	private static String keyName() {
		return new String[]{"V", "R", "G", "Y"}[Math.floorMod(Config.INSTANCE.shulkerKey, 4)];
	}

	private static void screenDraw(net.minecraft.client.gui.GuiGraphics g, int mouseX, int mouseY) {
		if (!Config.INSTANCE.shulkerPreview) return;
		boolean key = pressed();
		if (key && !keyDown) {
			if (window != null) window = null;
			else if (hovered != null) {
				window = hovered.copy();
				opened = System.currentTimeMillis();
			}
		}
		keyDown = key;
		if (window != null) {
			g.nextStratum();
			big(g, window, g.guiWidth(), g.guiHeight() / 2);
		} else if (hovered != null) {
			// сразу под названием; у края экрана — так же переезжаем, как сама подсказка
			int w = 172, h = 84;
			int x = mouseX + 9, y = mouseY + 3;
			if (x + w > g.guiWidth()) x = Math.max(2, mouseX - 15 - w);
			if (y + h > g.guiHeight()) y = Math.max(2, mouseY - 18 - h);
			g.nextStratum();
			small(g, hovered, x, y, w, h);
		}
	}

	private static java.util.List<net.minecraft.world.item.ItemStack> items(net.minecraft.world.item.ItemStack stack) {
		net.minecraft.core.NonNullList<net.minecraft.world.item.ItemStack> list =
				net.minecraft.core.NonNullList.withSize(27, net.minecraft.world.item.ItemStack.EMPTY);
		net.minecraft.world.item.component.ItemContainerContents contents =
				stack.get(net.minecraft.core.component.DataComponents.CONTAINER);
		if (contents != null) contents.copyInto(list);
		return list;
	}

	private static void grid(net.minecraft.client.gui.GuiGraphics g, java.util.List<net.minecraft.world.item.ItemStack> list,
			int x, int y) {
		net.minecraft.client.gui.Font font = Minecraft.getInstance().font;
		for (int i = 0; i < 27; i++) {
			int cx = x + i % 9 * 18, cy = y + i / 9 * 18;
			Ui.round(g, cx, cy, 17, 17, 4, 0x22FFFFFF);
			net.minecraft.world.item.ItemStack item = list.get(i);
			if (item.isEmpty()) continue;
			g.renderItem(item, cx, cy);
			g.renderItemDecorations(font, item, cx, cy);
		}
	}

	private static String summary(java.util.List<net.minecraft.world.item.ItemStack> list) {
		int used = 0, total = 0;
		for (net.minecraft.world.item.ItemStack item : list) {
			if (item.isEmpty()) continue;
			used++;
			total += item.getCount();
		}
		return used + "/27  ·  " + total + Lang.t(" шт.", " items");
	}

	private static void bar(net.minecraft.client.gui.GuiGraphics g, java.util.List<net.minecraft.world.item.ItemStack> list,
			int x, int y, int w, int color) {
		int used = 0;
		for (net.minecraft.world.item.ItemStack item : list) if (!item.isEmpty()) used++;
		Ui.round(g, x, y, w, 2, 1, 0x33FFFFFF);
		if (used > 0) Ui.round(g, x, y, Math.max(2, w * used / 27), 2, 1, color);
	}

	/** Маленькая сетка у подсказки. */
	private static void small(net.minecraft.client.gui.GuiGraphics g, net.minecraft.world.item.ItemStack stack,
			int x, int y, int w, int h) {
		int color = color(stack);
		java.util.List<net.minecraft.world.item.ItemStack> list = items(stack);
		Ui.round(g, x - 1, y - 1, w + 2, h + 2, 7, color & 0x00FFFFFF | 0x99000000);
		Ui.round(g, x, y, w, h, 6, Ui.mix(0xFF100E18, color, 0.08f));
		grid(g, list, x + 5, y + 5);
		bar(g, list, x + 6, y + 62, w - 12, color);
		Ui.small(g, summary(list), x + 6, y + 70, 0xFFB4B4C6);
		String open = "[" + keyName() + "] " + Lang.t("открыть", "open");
		Ui.small(g, open, x + w - 6 - Ui.smallWidth(open), y + 70, 0xFF9C9CB2);
	}

	/** Большое окно в цвет коробки, по центру экрана. */
	private static void big(net.minecraft.client.gui.GuiGraphics g, net.minecraft.world.item.ItemStack stack,
			int screenWidth, int middleY) {
		int color = color(stack), w = 180, h = 96;
		java.util.List<net.minecraft.world.item.ItemStack> list = items(stack);
		float show = Math.min(1, (System.currentTimeMillis() - opened) / 160f);
		float zoom = Math.min(1.5f, (screenWidth - 16) / (float) w) * (0.85f + 0.15f * show * (2 - show));
		g.pose().pushMatrix();
		g.pose().translate(screenWidth / 2f, middleY);
		g.pose().scale(zoom);
		g.pose().translate(-w / 2f, -h / 2f);
		// свечение вокруг окна
		for (int i = 5; i >= 1; i--) {
			Ui.round(g, -i * 2, -i * 2, w + i * 4, h + i * 4, 10 + i * 2, color & 0x00FFFFFF | 0x14000000);
		}
		Ui.round(g, -1, -1, w + 2, h + 2, 10, color & 0x00FFFFFF | 0xAA000000);
		Ui.round(g, 0, 0, w, h, 9, Ui.mix(0xFF101015, color, 0.18f));
		Ui.round(g, 9, 7, 20, 20, 5, color & 0x00FFFFFF | 0x55000000);
		g.renderItem(stack, 11, 9);
		Ui.title(g, stack.getHoverName().getString(), 34, 8, 0xFFF2F2F7);
		Ui.small(g, summary(list), 34, 19, 0xFFB4B4C6);
		grid(g, list, 9, 32);
		bar(g, list, 9, 89, w - 18, color);
		g.pose().popMatrix();
	}

	/** Шалкер в основной или второй руке, иначе null. */
	private static net.minecraft.world.item.ItemStack held(Minecraft mc) {
		if (color(mc.player.getMainHandItem()) != 0) return mc.player.getMainHandItem();
		// с мечом в основной руке та же клавиша — осмотр ножа
		if (Weapons.sword(mc.player.getMainHandItem())) return null;
		return color(mc.player.getOffhandItem()) != 0 ? mc.player.getOffhandItem() : null;
	}

	private static void tick(Minecraft mc) {
		if (mc.screen != null) {
			inHand = false;
			return;
		}
		if (mc.player == null || !Config.INSTANCE.shulkerPreview) {
			inHand = false;
			return;
		}
		boolean key = pressed();
		if (key && !keyDown && held(mc) != null) {
			inHand = !inHand;
			opened = System.currentTimeMillis();
		}
		keyDown = key;
		if (held(mc) == null) inHand = false;
	}

	/** Окно для шалкера в руке, прямо в игре. */
	static void hud(net.minecraft.client.gui.GuiGraphics g, Minecraft mc) {
		if (!inHand || mc.screen != null || mc.player == null) return;
		net.minecraft.world.item.ItemStack stack = held(mc);
		// чуть выше середины, чтобы прицел и бой под ним оставались видны
		if (stack != null) big(g, stack, g.guiWidth(), g.guiHeight() / 3);
	}
}
