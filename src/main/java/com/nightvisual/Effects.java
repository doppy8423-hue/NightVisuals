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
			if (level.isClientSide() && Config.INSTANCE.hitParticles) {
				DustParticleOptions dust = new DustParticleOptions(Themes.blend((float) Math.random()), Config.INSTANCE.hitSize);
				own = true;
				for (int i = 0; i < (int) Config.INSTANCE.hitCount; i++) {
					level.addParticle(dust,
							entity.getX() + (Math.random() - 0.5) * 1.2,
							entity.getY() + Math.random() * entity.getBbHeight(),
							entity.getZ() + (Math.random() - 0.5) * 1.2,
							0, 0, 0);
				}
				own = false;
			}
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
			mc.level.addParticle(new DustParticleOptions(Themes.blend((float) Math.random()), 0.5f),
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
	private static float capeSwing;
	private static long capeTime;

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
	static void cape(com.mojang.blaze3d.vertex.VertexConsumer b, org.joml.Matrix4f m, LocalPlayer p, float partial) {
		if (p.isInvisible() || p.isFallFlying() || p.isVisuallySwimming() || p.isSleeping()
				|| p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(net.minecraft.world.item.Items.ELYTRA)) return;
		long now = System.nanoTime();
		float frame = Math.min(0.1f, (now - capeTime) / 1.0e9f);
		capeTime = now;
		double speed = Math.hypot(p.getDeltaMovement().x, p.getDeltaMovement().z);
		float target = (float) Math.min(1.1, 0.1 + speed * 4) + (p.isCrouching() ? 0.45f : 0);
		capeSwing += (target - capeSwing) * Math.min(1, frame * 6);
		double yaw = Math.toRadians(net.minecraft.util.Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot));
		Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
		Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
		double drop = p.isCrouching() ? 0.2 : 0;
		Vec3 top = p.getPosition(partial).add(0, 1.38 - drop, 0).subtract(forward.scale(0.16 + drop * 0.7));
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

	private static void strip(com.mojang.blaze3d.vertex.VertexConsumer b, org.joml.Matrix4f m, Vec3 from, Vec3 to,
			Vec3 right, double half, int color) {
		Vec3 r = right.scale(half);
		Vec3[] q = {from.add(r), to.add(r), to.subtract(r), from.subtract(r)};
		for (int i = 0; i < 4; i++) b.addVertex(m, (float) q[i].x, (float) q[i].y, (float) q[i].z).setColor(color);
		for (int i = 3; i >= 0; i--) b.addVertex(m, (float) q[i].x, (float) q[i].y, (float) q[i].z).setColor(color);
	}
}
