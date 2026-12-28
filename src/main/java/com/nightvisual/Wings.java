package com.nightvisual;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Крылья за спиной (видны от 3 лица): демон, ангел, неон. */
public final class Wings {
	/** Контур крыла демона: {наружу, вверх} в блоках. */
	private static final float[][] DEMON = {
			{0.00f, 0.10f}, {0.35f, 0.48f}, {0.72f, 0.62f}, {1.15f, 0.38f}, {0.88f, 0.14f},
			{0.92f, -0.30f}, {0.62f, -0.10f}, {0.52f, -0.55f}, {0.30f, -0.22f}, {0.05f, -0.38f}};

	/** Крыло ангела: гладкий верх и перья уступами снизу. */
	private static final float[][] ANGEL = {
			{0.00f, 0.12f}, {0.22f, 0.42f}, {0.52f, 0.60f}, {0.88f, 0.64f}, {1.22f, 0.50f},
			{1.00f, 0.38f}, {1.12f, 0.24f}, {0.86f, 0.18f}, {0.96f, 0.00f}, {0.70f, 0.00f},
			{0.76f, -0.22f}, {0.52f, -0.14f}, {0.54f, -0.42f}, {0.32f, -0.24f}, {0.24f, -0.48f},
			{0.12f, -0.22f}, {0.02f, -0.20f}};

	/** Анимация своя у каждого игрока. */
	private static final class State {
		double phase, rate = 2.4;
		float crouch;
		long last = System.nanoTime();
	}

	private static final java.util.Map<net.minecraft.world.entity.Entity, State> STATES = new java.util.WeakHashMap<>();

	public static void draw(Sink b, Matrix4f m, net.minecraft.client.player.AbstractClientPlayer player, float partial) {
		if (Config.INSTANCE.wingStyle >= PackWings.FIRST) return;
		State s = STATES.computeIfAbsent(player, key -> new State());
		long now = System.nanoTime();
		float frame = Math.min(0.1f, (now - s.last) / 1.0e9f);
		s.last = now;
		if (player.isInvisible() || player.isFallFlying() || player.isVisuallySwimming() || player.isSleeping()
				|| player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) return;

		Config c = Config.INSTANCE;
		// фаза копится по кадрам, а скорость меняется плавно: так крылья не дёргаются
		double target = !player.onGround() ? 7.0 : player.isSprinting() ? 4.5 : 2.4;
		s.rate += (target - s.rate) * Math.min(1, frame * 3);
		s.phase = (s.phase + frame * s.rate * c.wingSpeed) % (Math.PI * 2);
		s.crouch += ((player.isCrouching() ? 1 : 0) - s.crouch) * Math.min(1, frame * 12);

		double yaw = Math.toRadians(Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot));
		Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
		Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
		Vec3 back = player.getPosition(partial).add(0, 1.28 - 0.26 * s.crouch, 0)
				.subtract(forward.scale(0.17 + 0.13 * s.crouch));

		shape(b, m, back, forward, right, 0.55 + 0.28 * c.wingFlap * Math.sin(s.phase));
	}

	/** Оба крыла у заданной точки спины: так же рисуется и окно в «Косметике». */
	static void shape(Sink b, Matrix4f m, Vec3 back, Vec3 forward, Vec3 right, double angle) {
		Config c = Config.INSTANCE;
		float size = c.wingSize;
		if (c.wingStyle >= PackWings.FIRST) return;
		int accent = c.wingOwnColor ? Config.hex(c.wingColor) : c.rgb();

		for (int side = -1; side <= 1; side += 2) {
			Vec3 out = right.scale(side * Math.cos(angle)).subtract(forward.scale(Math.sin(angle)));
			Vec3 root = back.add(right.scale(side * 0.07));
			switch (c.wingStyle) {
				case 1 -> angel(b, m, root, out, size);
				case 2 -> neon(b, m, root, out, size, accent);
				case 3 -> detailed(b, m, root, out, size, 0x0A090E, 0x24212D, 0x35313F, 0x58526A);
				case 4 -> detailed(b, m, root, out, size, shade(accent, 0.28f), shade(accent, 0.78f), shade(accent, 0.55f), white(accent, 0.45f));
				case 5 -> fan(b, m, root, out, size, DEMON, color(0x55, accent));
				default -> demon(b, m, root, out, size, accent);
			}
		}
	}

	/** Цвет с учётом ползунка «Плотность». */
	private static int color(int alpha, int rgb) {
		return ((int) (alpha * Config.INSTANCE.wingAlpha) << 24) | (rgb & 0xFFFFFF);
	}

	private static void demon(Sink b, Matrix4f m, Vec3 root, Vec3 out, float size, int accent) {
		int edge = color(255, accent);
		fan(b, m, root, out, size, DEMON, color(0xD0, 0x14101C));
		outline(b, m, root, out, size, DEMON, edge);
		// «кости» к концам перепонки
		for (int i : new int[]{3, 5, 7}) line(b, m, root, out, size, DEMON[2], DEMON[i], 0.012f, edge);
	}

	private static void neon(Sink b, Matrix4f m, Vec3 root, Vec3 out, float size, int accent) {
		fan(b, m, root, out, size, DEMON, color(0x45, accent));
		outline(b, m, root, out, size, DEMON, color(255, accent));
		float[][] inner = new float[DEMON.length][];
		for (int i = 0; i < DEMON.length; i++) inner[i] = new float[]{DEMON[i][0] * 0.65f, DEMON[i][1] * 0.65f};
		outline(b, m, root, out, size, inner, color(0xA0, accent));
	}

	/** Кончики пальцев крыла: {наружу, вверх}. */
	private static final float[][] TIPS = {{1.24f, 0.40f}, {1.02f, -0.24f}, {0.62f, -0.58f}, {0.08f, -0.38f}};
	private static final float[] WRIST = {0.70f, 0.60f}, ELBOW = {0.30f, 0.50f}, SHOULDER = {0.00f, 0.08f};

	/**
	 * Крыло с перепонкой, волнистым краем, складками, прожилками, костями и когтями.
	 * deep — тень, mid — край перепонки, bone — кости, shine — блики.
	 */
	private static void detailed(Sink b, Matrix4f m, Vec3 root, Vec3 out, float size,
			int deep, int mid, int bone, int shine) {
		// перепонка между пальцами: у запястья темнее, к краю светлее, соседние куски чуть разные
		for (int panel = 0; panel < 3; panel++) {
			float[] from = TIPS[panel], to = TIPS[panel + 1];
			int edge = color(255, panel % 2 == 0 ? mid : blend(mid, deep, 0.35f));
			float[] previous = from;
			for (int i = 1; i <= 10; i++) {
				float[] next = scallop(from, to, i / 10f);
				tri(b, m, root, out, size, 0, WRIST, color(255, deep), previous, edge, next, edge);
				// кайма по краю
				stroke(b, m, root, out, size, previous, next, 0.012f, 0.012f, color(255, shine), 0.006f);
				previous = next;
			}
			// прожилки-складки
			for (float t : new float[]{0.35f, 0.68f}) {
				stroke(b, m, root, out, size, WRIST, scallop(from, to, t), 0.012f, 0.002f, color(255, bone), 0.004f);
			}
		}
		// часть у спины
		tri(b, m, root, out, size, 0, WRIST, color(255, deep), TIPS[3], color(255, blend(mid, deep, 0.5f)), SHOULDER, color(255, deep));
		tri(b, m, root, out, size, 0, WRIST, color(255, deep), SHOULDER, color(255, deep), ELBOW, color(255, deep));
		// пальцы с сочленением и когтем на конце
		for (int i = 0; i < 3; i++) {
			float[] tip = TIPS[i];
			float[] joint = {(WRIST[0] + tip[0]) / 2 + 0.05f, (WRIST[1] + tip[1]) / 2 + 0.04f};
			bone(b, m, root, out, size, WRIST, joint, 0.030f, 0.020f, bone, shine);
			bone(b, m, root, out, size, joint, tip, 0.022f, 0.006f, bone, shine);
			float[] claw = {tip[0] + (tip[0] - joint[0]) * 0.12f, tip[1] + (tip[1] - joint[1]) * 0.12f - 0.05f};
			stroke(b, m, root, out, size, tip, claw, 0.012f, 0.001f, color(255, shine), 0.012f);
		}
		// плечо и предплечье
		bone(b, m, root, out, size, SHOULDER, ELBOW, 0.065f, 0.048f, bone, shine);
		bone(b, m, root, out, size, ELBOW, WRIST, 0.048f, 0.034f, bone, shine);
		// большой коготь на сгибе
		float[] bend = {0.78f, 0.74f}, point = {0.90f, 0.78f};
		stroke(b, m, root, out, size, WRIST, bend, 0.030f, 0.018f, color(255, bone), 0.012f);
		stroke(b, m, root, out, size, bend, point, 0.018f, 0.001f, color(255, shine), 0.012f);
	}

	/** Волнистый край: дуга от кончика к кончику, прогнутая к запястью. */
	private static float[] scallop(float[] from, float[] to, float t) {
		float cx = (from[0] + to[0]) / 2 * 0.76f + WRIST[0] * 0.24f, cy = (from[1] + to[1]) / 2 * 0.76f + WRIST[1] * 0.24f;
		float u = 1 - t;
		return new float[]{u * u * from[0] + 2 * u * t * cx + t * t * to[0], u * u * from[1] + 2 * u * t * cy + t * t * to[1]};
	}

	/** Кость с тонким бликом посередине. */
	private static void bone(Sink b, Matrix4f m, Vec3 root, Vec3 out, float size,
			float[] from, float[] to, float w1, float w2, int bone, int shine) {
		stroke(b, m, root, out, size, from, to, w1, w2, color(255, bone), 0.009f);
		stroke(b, m, root, out, size, from, to, w1 * 0.28f, w2 * 0.28f, color(255, shine), 0.012f);
	}

	/** Сужающаяся полоска; lift приподнимает её над перепонкой с обеих сторон, чтобы не мерцала. */
	private static void stroke(Sink b, Matrix4f m, Vec3 root, Vec3 out, float size,
			float[] from, float[] to, float w1, float w2, int color, float lift) {
		float dx = to[0] - from[0], dy = to[1] - from[1];
		float length = (float) Math.sqrt(dx * dx + dy * dy);
		if (length < 1.0e-4f) return;
		float nx = -dy / length, ny = dx / length;
		float[] p1 = {from[0] + nx * w1, from[1] + ny * w1}, p2 = {to[0] + nx * w2, to[1] + ny * w2};
		float[] p3 = {to[0] - nx * w2, to[1] - ny * w2}, p4 = {from[0] - nx * w1, from[1] - ny * w1};
		for (int side = -1; side <= 1; side += 2) {
			tri(b, m, root, out, size, side * lift, p1, color, p2, color, p3, color);
			tri(b, m, root, out, size, side * lift, p1, color, p3, color, p4, color);
		}
	}

	/** Треугольник с переходом цвета, виден с обеих сторон. */
	private static void tri(Sink b, Matrix4f m, Vec3 root, Vec3 out, float size, float lift,
			float[] p1, int c1, float[] p2, int c2, float[] p3, int c3) {
		float[][] p = {p1, p2, p3, p1};
		int[] c = {c1, c2, c3, c1};
		for (int k = 0; k < 4; k++) lifted(b, m, root, out, size, lift, p[k], c[k]);
		for (int k = 3; k >= 0; k--) lifted(b, m, root, out, size, lift, p[k], c[k]);
	}

	private static void lifted(Sink b, Matrix4f m, Vec3 root, Vec3 out, float size, float lift, float[] p, int color) {
		b.v(m, (float) (root.x + out.x * p[0] * size - out.z * lift), (float) (root.y + p[1] * size),
				(float) (root.z + out.z * p[0] * size + out.x * lift), color);
	}

	private static int blend(int a, int b, float t) {
		int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
		int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
		int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
		return (r << 16) | (g << 8) | bl;
	}

	private static int shade(int rgb, float k) {
		return blend(0, rgb, k);
	}

	private static int white(int rgb, float k) {
		return blend(rgb, 0xFFFFFF, k);
	}

	private static void angel(Sink b, Matrix4f m, Vec3 root, Vec3 out, float size) {
		fan(b, m, root, out, size, ANGEL, color(255, 0xF4F4FA));
		// границы между перьями
		float[] base = {0.30f, 0.20f};
		for (int i : new int[]{5, 7, 9, 11, 13}) {
			line(b, m, root, out, size, base, ANGEL[i], 0.010f, color(255, 0xC9C9DA));
		}
		for (int i = 0; i < 4; i++) line(b, m, root, out, size, ANGEL[i], ANGEL[i + 1], 0.030f, color(255, 0xFFFFFF));
	}

	private static void fan(Sink b, Matrix4f m, Vec3 root, Vec3 out, float size, float[][] shape, int color) {
		float[] centre = {0.34f, 0.06f};
		for (int i = 0; i < shape.length; i++) {
			float[] next = shape[(i + 1) % shape.length];
			quad(b, m, root, out, size, centre, shape[i], next, centre, color);
		}
	}

	private static void outline(Sink b, Matrix4f m, Vec3 root, Vec3 out, float size, float[][] shape, int color) {
		for (int i = 0; i < shape.length; i++) {
			line(b, m, root, out, size, shape[i], shape[(i + 1) % shape.length], 0.016f, color);
		}
	}

	/** Полоска в плоскости крыла. */
	private static void line(Sink b, Matrix4f m, Vec3 root, Vec3 out, float size,
			float[] from, float[] to, float half, int color) {
		float dx = to[0] - from[0], dy = to[1] - from[1];
		float length = (float) Math.sqrt(dx * dx + dy * dy);
		if (length < 1.0e-4f) return;
		float nx = -dy / length * half, ny = dx / length * half;
		quad(b, m, root, out, size, new float[]{from[0] + nx, from[1] + ny}, new float[]{to[0] + nx, to[1] + ny},
				new float[]{to[0] - nx, to[1] - ny}, new float[]{from[0] - nx, from[1] - ny}, color);
	}

	/** Четырёхугольник по точкам крыла, виден с обеих сторон. */
	private static void quad(Sink b, Matrix4f m, Vec3 root, Vec3 out, float size,
			float[] p1, float[] p2, float[] p3, float[] p4, int color) {
		float[][] points = {p1, p2, p3, p4};
		for (int k = 0; k < 4; k++) vertex(b, m, root, out, size, points[k], color);
		for (int k = 3; k >= 0; k--) vertex(b, m, root, out, size, points[k], color);
	}

	private static void vertex(Sink b, Matrix4f m, Vec3 root, Vec3 out, float size, float[] p, int color) {
		b.v(m, (float) (root.x + out.x * p[0] * size), (float) (root.y + p[1] * size),
				(float) (root.z + out.z * p[0] * size), color);
	}
}
