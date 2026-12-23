package com.nightvisual;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.player.LocalPlayer;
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

	private static double phase;
	private static double rate = 2.4;
	private static float crouch;
	private static long last = System.nanoTime();

	public static void draw(VertexConsumer b, Matrix4f m, LocalPlayer player, float partial) {
		long now = System.nanoTime();
		float frame = Math.min(0.1f, (now - last) / 1.0e9f);
		last = now;
		if (player.isInvisible() || player.isFallFlying() || player.isVisuallySwimming() || player.isSleeping()
				|| player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) return;

		Config c = Config.INSTANCE;
		// фаза копится по кадрам, а скорость меняется плавно: так крылья не дёргаются
		double target = !player.onGround() ? 7.0 : player.isSprinting() ? 4.5 : 2.4;
		rate += (target - rate) * Math.min(1, frame * 3);
		phase = (phase + frame * rate * c.wingSpeed) % (Math.PI * 2);
		crouch += ((player.isCrouching() ? 1 : 0) - crouch) * Math.min(1, frame * 12);

		double yaw = Math.toRadians(Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot));
		Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
		Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
		Vec3 back = player.getPosition(partial).add(0, 1.28 - 0.26 * crouch, 0)
				.subtract(forward.scale(0.17 + 0.13 * crouch));

		double angle = 0.55 + 0.28 * c.wingFlap * Math.sin(phase);
		float size = c.wingSize;
		int accent = c.wingOwnColor ? Config.hex(c.wingColor) : c.rgb();

		for (int side = -1; side <= 1; side += 2) {
			Vec3 out = right.scale(side * Math.cos(angle)).subtract(forward.scale(Math.sin(angle)));
			Vec3 root = back.add(right.scale(side * 0.07));
			switch (c.wingStyle) {
				case 1 -> angel(b, m, root, out, size);
				case 2 -> neon(b, m, root, out, size, accent);
				case 3 -> fan(b, m, root, out, size, DEMON, color(255, 0x0B0A0F));
				case 4 -> fan(b, m, root, out, size, DEMON, color(255, accent));
				case 5 -> fan(b, m, root, out, size, DEMON, color(0x55, accent));
				default -> demon(b, m, root, out, size, accent);
			}
		}
	}

	/** Цвет с учётом ползунка «Плотность». */
	private static int color(int alpha, int rgb) {
		return ((int) (alpha * Config.INSTANCE.wingAlpha) << 24) | (rgb & 0xFFFFFF);
	}

	private static void demon(VertexConsumer b, Matrix4f m, Vec3 root, Vec3 out, float size, int accent) {
		int edge = color(255, accent);
		fan(b, m, root, out, size, DEMON, color(0xD0, 0x14101C));
		outline(b, m, root, out, size, DEMON, edge);
		// «кости» к концам перепонки
		for (int i : new int[]{3, 5, 7}) line(b, m, root, out, size, DEMON[2], DEMON[i], 0.012f, edge);
	}

	private static void neon(VertexConsumer b, Matrix4f m, Vec3 root, Vec3 out, float size, int accent) {
		fan(b, m, root, out, size, DEMON, color(0x45, accent));
		outline(b, m, root, out, size, DEMON, color(255, accent));
		float[][] inner = new float[DEMON.length][];
		for (int i = 0; i < DEMON.length; i++) inner[i] = new float[]{DEMON[i][0] * 0.65f, DEMON[i][1] * 0.65f};
		outline(b, m, root, out, size, inner, color(0xA0, accent));
	}

	private static void angel(VertexConsumer b, Matrix4f m, Vec3 root, Vec3 out, float size) {
		fan(b, m, root, out, size, ANGEL, color(255, 0xF4F4FA));
		// границы между перьями
		float[] base = {0.30f, 0.20f};
		for (int i : new int[]{5, 7, 9, 11, 13}) {
			line(b, m, root, out, size, base, ANGEL[i], 0.010f, color(255, 0xC9C9DA));
		}
		for (int i = 0; i < 4; i++) line(b, m, root, out, size, ANGEL[i], ANGEL[i + 1], 0.030f, color(255, 0xFFFFFF));
	}

	private static void fan(VertexConsumer b, Matrix4f m, Vec3 root, Vec3 out, float size, float[][] shape, int color) {
		float[] centre = {0.34f, 0.06f};
		for (int i = 0; i < shape.length; i++) {
			float[] next = shape[(i + 1) % shape.length];
			quad(b, m, root, out, size, centre, shape[i], next, centre, color);
		}
	}

	private static void outline(VertexConsumer b, Matrix4f m, Vec3 root, Vec3 out, float size, float[][] shape, int color) {
		for (int i = 0; i < shape.length; i++) {
			line(b, m, root, out, size, shape[i], shape[(i + 1) % shape.length], 0.016f, color);
		}
	}

	/** Полоска в плоскости крыла. */
	private static void line(VertexConsumer b, Matrix4f m, Vec3 root, Vec3 out, float size,
			float[] from, float[] to, float half, int color) {
		float dx = to[0] - from[0], dy = to[1] - from[1];
		float length = (float) Math.sqrt(dx * dx + dy * dy);
		if (length < 1.0e-4f) return;
		float nx = -dy / length * half, ny = dx / length * half;
		quad(b, m, root, out, size, new float[]{from[0] + nx, from[1] + ny}, new float[]{to[0] + nx, to[1] + ny},
				new float[]{to[0] - nx, to[1] - ny}, new float[]{from[0] - nx, from[1] - ny}, color);
	}

	/** Четырёхугольник по точкам крыла, виден с обеих сторон. */
	private static void quad(VertexConsumer b, Matrix4f m, Vec3 root, Vec3 out, float size,
			float[] p1, float[] p2, float[] p3, float[] p4, int color) {
		float[][] points = {p1, p2, p3, p4};
		for (int k = 0; k < 4; k++) vertex(b, m, root, out, size, points[k], color);
		for (int k = 3; k >= 0; k--) vertex(b, m, root, out, size, points[k], color);
	}

	private static void vertex(VertexConsumer b, Matrix4f m, Vec3 root, Vec3 out, float size, float[] p, int color) {
		b.addVertex(m, (float) (root.x + out.x * p[0] * size), (float) (root.y + p[1] * size),
				(float) (root.z + out.z * p[0] * size)).setColor(color);
	}
}
