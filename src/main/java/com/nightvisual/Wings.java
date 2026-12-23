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

	public static void draw(VertexConsumer b, Matrix4f m, LocalPlayer player, float partial) {
		if (player.isInvisible() || player.isFallFlying() || player.isVisuallySwimming() || player.isSleeping()
				|| player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) return;

		double yaw = Math.toRadians(Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot));
		Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
		Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
		boolean sneak = player.isCrouching();
		Vec3 back = player.getPosition(partial).add(0, sneak ? 1.02 : 1.28, 0)
				.subtract(forward.scale(sneak ? 0.30 : 0.17));

		long now = System.currentTimeMillis();
		// в прыжке крылья машут быстрее
		double speed = player.onGround() ? 420.0 : 150.0;
		double angle = 0.55 + 0.28 * Math.sin(now / speed);
		float size = Config.INSTANCE.wingSize;

		for (int side = -1; side <= 1; side += 2) {
			Vec3 out = right.scale(side * Math.cos(angle)).subtract(forward.scale(Math.sin(angle)));
			Vec3 root = back.add(right.scale(side * 0.07));
			switch (Config.INSTANCE.wingStyle) {
				case 1 -> angel(b, m, root, out, size);
				case 2 -> neon(b, m, root, out, size);
				default -> demon(b, m, root, out, size);
			}
		}
	}

	private static void demon(VertexConsumer b, Matrix4f m, Vec3 root, Vec3 out, float size) {
		int skin = 0xD014101C;
		int edge = Config.INSTANCE.argb(255);
		fan(b, m, root, out, size, DEMON, skin);
		outline(b, m, root, out, size, DEMON, edge);
		// «кости» к концам перепонки
		for (int i : new int[]{3, 5, 7}) line(b, m, root, out, size, DEMON[2], DEMON[i], 0.012f, edge);
	}

	private static void neon(VertexConsumer b, Matrix4f m, Vec3 root, Vec3 out, float size) {
		fan(b, m, root, out, size, DEMON, Config.INSTANCE.argb(0x45));
		outline(b, m, root, out, size, DEMON, Config.INSTANCE.argb(255));
		float[][] inner = new float[DEMON.length][];
		for (int i = 0; i < DEMON.length; i++) inner[i] = new float[]{DEMON[i][0] * 0.65f, DEMON[i][1] * 0.65f};
		outline(b, m, root, out, size, inner, Config.INSTANCE.argb(0xA0));
	}

	/** Перья веером: сверху длиннее, снизу короче. */
	private static void angel(VertexConsumer b, Matrix4f m, Vec3 root, Vec3 out, float size) {
		for (int i = 0; i < 9; i++) {
			float t = i / 8f;
			float bx = 0.12f + 0.6f * (1 - t), by = 0.30f * (1 - t) + 0.02f;
			float length = 0.72f - 0.34f * t;
			double dir = Math.toRadians(8 - 105 * t);
			float tx = bx + (float) Math.cos(dir) * length, ty = by + (float) Math.sin(dir) * length;
			float nx = (float) -Math.sin(dir) * 0.07f, ny = (float) Math.cos(dir) * 0.07f;
			int color = i % 2 == 0 ? 0xF0FFFFFF : 0xF0DCDCEB;
			quad(b, m, root, out, size, new float[]{bx - nx, by - ny},
					new float[]{(bx + tx) / 2 - nx, (by + ty) / 2 - ny}, new float[]{tx, ty},
					new float[]{(bx + tx) / 2 + nx, (by + ty) / 2 + ny}, color);
		}
		float[] a = {0, 0.02f}, c = {0.40f, 0.46f}, d = {0.80f, 0.34f};
		line(b, m, root, out, size, a, c, 0.05f, 0xFFFFFFFF);
		line(b, m, root, out, size, c, d, 0.04f, 0xFFFFFFFF);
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
