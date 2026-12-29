package com.nightvisual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;

/**
 * Нож-бабочка. Анимация снята покадрово с ролика: для каждого кадра заданы точки на экране
 * кадра 576x323, по ним ставятся клинок, обе рукояти и рука. Чтобы поправить движение,
 * меняйте числа в KEYS.
 */
final class Balisong {
	/** t мс, ось xy, конец клинка xy, конец рукояти в кулаке xy, конец второй рукояти xy,
	 *  запястье xy, локоть xy, поворот ребром (градусы), рука поверх ножа (0/1). */
	private static final int[][] KEYS = {
		{0, 366, 239, 289, 204, 402, 276, 410, 267, 410, 230, 452, 314, 0, 1},
		{67, 371, 239, 300, 193, 404, 276, 412, 267, 400, 223, 480, 311, 0, 1},
		{134, 376, 208, 361, 126, 357, 299, 367, 299, 396, 216, 471, 299, 15, 1},
		{200, 406, 187, 496, 113, 344, 211, 486, 240, 384, 206, 435, 305, 15, 0},
		{267, 412, 194, 516, 218, 310, 176, 377, 154, 376, 203, 426, 296, 0, 0},
		{334, 382, 200, 384, 176, 308, 225, 286, 178, 391, 210, 451, 316, 0, 0},
		{400, 357, 210, 324, 184, 357, 290, 266, 253, 378, 212, 471, 302, 0, 0},
		{467, 360, 207, 282, 228, 483, 215, 384, 294, 390, 202, 480, 302, 0, 0},
		{534, 391, 191, 343, 257, 452, 155, 521, 189, 410, 200, 471, 305, 0, 0},
		{600, 415, 187, 488, 280, 359, 140, 418, 153, 400, 193, 448, 305, 0, 0},
		{667, 408, 197, 496, 244, 310, 154, 338, 146, 375, 203, 439, 303, 0, 0},
		{734, 381, 200, 387, 187, 302, 216, 282, 175, 390, 210, 454, 316, 0, 0},
		{800, 351, 212, 321, 186, 356, 298, 262, 260, 375, 212, 471, 302, 0, 0},
		{867, 357, 213, 284, 227, 468, 241, 352, 296, 384, 202, 474, 302, 0, 0},
		{934, 391, 193, 340, 264, 453, 155, 521, 185, 410, 200, 471, 305, 0, 0},
		{1000, 422, 193, 479, 277, 393, 154, 475, 161, 397, 200, 445, 305, 0, 0},
		{1067, 398, 203, 470, 162, 338, 180, 306, 226, 375, 210, 439, 303, 0, 0},
		{1134, 370, 210, 400, 148, 320, 246, 310, 319, 390, 216, 454, 316, 35, 0},
		{1200, 352, 241, 365, 159, 342, 305, 349, 305, 378, 247, 491, 311, 78, 0},
		{1267, 344, 260, 325, 177, 352, 302, 357, 298, 368, 263, 493, 321, 78, 0},
		{1334, 335, 254, 314, 169, 349, 305, 356, 302, 359, 261, 491, 312, 76, 0},
		{1400, 340, 249, 321, 163, 352, 305, 359, 302, 361, 257, 486, 312, 70, 0},
		{1467, 356, 226, 359, 136, 349, 303, 362, 302, 375, 236, 478, 316, 10, 0},
		{1534, 372, 212, 400, 127, 345, 303, 316, 290, 384, 223, 454, 316, 0, 0},
		{1600, 391, 202, 438, 122, 362, 302, 298, 253, 391, 228, 471, 318, 0, 0},
		{1667, 393, 200, 448, 123, 361, 298, 296, 239, 381, 221, 467, 318, 0, 0},
		{3334, 391, 198, 450, 119, 359, 302, 293, 236, 378, 216, 471, 318, 0, 0},
		{3400, 377, 206, 415, 119, 358, 299, 290, 255, 365, 225, 486, 318, 0, 0},
		{3467, 337, 236, 319, 152, 359, 303, 319, 300, 362, 248, 491, 319, 25, 0},
		{3534, 344, 229, 321, 152, 372, 303, 326, 300, 371, 242, 493, 319, 20, 0},
		{3600, 391, 209, 425, 102, 370, 296, 284, 223, 391, 223, 446, 314, 0, 0},
		{3667, 445, 215, 520, 134, 355, 282, 404, 96, 397, 215, 435, 314, 0, 0},
		{3734, 444, 219, 519, 119, 357, 281, 519, 179, 391, 216, 446, 318, 25, 0},
		{3800, 403, 222, 481, 280, 397, 262, 509, 248, 390, 228, 435, 318, 0, 0},
		{3867, 366, 226, 471, 277, 362, 264, 478, 282, 382, 229, 439, 319, 35, 0},
		{3934, 361, 255, 390, 216, 336, 203, 339, 255, 371, 239, 422, 319, 35, 0},
		{4217, 366, 239, 289, 204, 402, 276, 410, 267, 410, 230, 452, 314, 0, 1},
	};

	static final long LOOK_MS = KEYS[KEYS.length - 1][0];
	/** Доставание: хвост анимации с этого момента. */
	private static final long DRAW_FROM = 3400, DRAW_MS = 800;

	/** Расстояние до ножа, единиц на пиксель ролика и толщина/ширина модели. */
	private static final float DEPTH = 0.75f, TAN = 0.7002f, UNIT = TAN * DEPTH / 161.5f, WIDTH = 200 * UNIT;
	private static final float PIVOT_Y = 0.25f;
	/** Концы клинка и рукоятей в модели: куски 2, 3, 4. */
	private static final float[][] END = {{0.048f, 0.732f}, {0.053f, -0.240f}, {0.053f, -0.240f}};

	// каналы: 0,1 ось; 2..4 углы; 5..7 длины; 8,9 запястье; 10,11 локоть; 12 поворот
	private static final int N = 13;
	private static final float[][] VALUES = new float[KEYS.length][N], SLOPES = new float[KEYS.length][N];

	static {
		for (int i = 0; i < KEYS.length; i++) {
			int[] k = KEYS[i];
			float[] v = VALUES[i];
			v[0] = k[1];
			v[1] = k[2];
			for (int part = 0; part < 3; part++) {
				float dx = k[3 + part * 2] - k[1], dy = k[2] - k[4 + part * 2];
				float angle = (float) Math.toDegrees(Math.atan2(dy, dx));
				// крутим кратчайшим путём от прошлого кадра, без рывков через 360
				if (i > 0) angle = near(angle, VALUES[i - 1][2 + part]);
				v[2 + part] = angle;
				v[5 + part] = Math.max(30, (float) Math.hypot(dx, dy));
			}
			for (int j = 0; j < 4; j++) v[8 + j] = k[9 + j];
			v[12] = k[13];
		}
		// плавные касательные без перелётов
		for (int i = 1; i < KEYS.length - 1; i++) {
			float h0 = KEYS[i][0] - KEYS[i - 1][0], h1 = KEYS[i + 1][0] - KEYS[i][0];
			for (int c = 0; c < N; c++) {
				float a = (VALUES[i][c] - VALUES[i - 1][c]) / h0, b = (VALUES[i + 1][c] - VALUES[i][c]) / h1;
				SLOPES[i][c] = a * b <= 0 ? 0 : 2 * a * b / (a + b);
			}
		}
	}

	private static float near(float angle, float to) {
		return angle - 360 * Math.round((angle - to) / 360);
	}

	private static float[] sample(float t) {
		int i = 0;
		while (i < KEYS.length - 2 && t >= KEYS[i + 1][0]) i++;
		float h = KEYS[i + 1][0] - KEYS[i][0];
		float x = Math.max(0, Math.min(1, (t - KEYS[i][0]) / h)), x2 = x * x, x3 = x2 * x;
		float[] out = new float[N + 1];
		for (int c = 0; c < N; c++) {
			out[c] = VALUES[i][c] * (2 * x3 - 3 * x2 + 1) + SLOPES[i][c] * h * (x3 - 2 * x2 + x)
					+ VALUES[i + 1][c] * (3 * x2 - 2 * x3) + SLOPES[i + 1][c] * h * (x3 - x2);
		}
		out[N] = KEYS[x < 0.5f ? i : i + 1][14];
		return out;
	}

	private static float[] shown, from;
	private static long blendAt;
	private static boolean playing;

	/** Поза на этот миг. Если трюк прервали ударом, мягко возвращаемся в стойку. */
	private static float[] frame(long now, long drawn, long inspect) {
		long sinceDraw = now - drawn, sinceLook = now - inspect;
		float t = 0;
		boolean active = false;
		if (sinceDraw >= 0 && sinceDraw < DRAW_MS) {
			t = DRAW_FROM + (LOOK_MS - DRAW_FROM) * (sinceDraw / (float) DRAW_MS);
			from = null;
		} else if (sinceLook >= 0 && sinceLook < LOOK_MS) {
			t = sinceLook;
			active = true;
		}
		float[] f = sample(t);
		if (playing && !active && inspect == 0 && shown != null) {
			from = shown.clone();
			blendAt = now;
		}
		playing = active;
		if (from != null) {
			float x = (now - blendAt) / 140f;
			if (x >= 1 || active) {
				from = null;
			} else {
				for (int c = 0; c < N; c++) {
					float start = c >= 2 && c <= 4 ? near(from[c], f[c]) : from[c];
					f[c] = start + (f[c] - start) * x * x * (3 - 2 * x);
				}
			}
		}
		return shown = f;
	}

	/** Точка кадра ролика -> точка перед камерой на расстоянии depth. */
	private static float[] view(float px, float py, float depth, int side) {
		float unit = TAN * depth / 161.5f;
		return new float[]{side * (px - 288) * unit, (161.5f - py) * unit, -depth};
	}

	/** Удар, дыхание и подъём при доставании: поворот вокруг запястья; k — масштаб от камеры. */
	private static void strike(PoseStack pose, float[] grip, Weapons.Pose3 a, float drop, float k) {
		pose.translate(a.hx * k, (a.y + a.hy + drop) * k, a.hz * k);
		pose.translate(grip[0] * k, grip[1] * k, grip[2] * k);
		pose.mulPose(Axis.ZP.rotationDegrees(a.rz * 0.35f));
		pose.mulPose(Axis.XP.rotationDegrees(a.rx * 0.45f));
		pose.mulPose(Axis.YP.rotationDegrees(a.ry));
		pose.translate(-grip[0] * k, -grip[1] * k, -grip[2] * k);
	}

	static void draw(PoseStack pose, SubmitNodeCollector collector, net.minecraft.client.player.AbstractClientPlayer player,
			int side, int light, long now, long drawn, long inspect, float swing, Weapons.Pose3 a) {
		float[] f = frame(now, drawn, inspect);
		float rise = now - drawn < DRAW_MS ? 1 - Math.max(0, (now - drawn) / 350f) : 0;
		boolean front = f[N] > 0;
		float armDepth = front ? 0.66f : 1.0f;
		float[] wrist = view(f[8], f[9], armDepth, side), elbow = view(f[10], f[11], armDepth - 0.12f, side);

		float[] grip = view(f[8], f[9], DEPTH, side);
		float drop = -0.45f * rise * rise;

		if (!player.isInvisible()) {
			float half = 31 * TAN * armDepth / 161.5f;
			// рука лежит на другой глубине: тот же удар в её масштабе, чтобы кулак не отрывался от ножа
			pose.pushPose();
			strike(pose, grip, a, drop, armDepth / DEPTH);
			Weapons.arm(pose, collector, player, side, wrist[0], wrist[1], wrist[2],
					Weapons.unit(elbow[0] - wrist[0], elbow[1] - wrist[1], elbow[2] - wrist[2]), half, half * 0.9f, light);
			pose.popPose();
		}
		pose.pushPose();
		strike(pose, grip, a, drop, 1);

		float[][][] mesh = Weapons.meshes();
		int skin = Weapons.skin();
		float sweep = (now % 3000L) / 3000f * 2.4f - 0.8f;
		float[] pivot = view(f[0], f[1], DEPTH, side);
		float roll = (float) Math.toRadians(f[12]);
		float rollCos = (float) Math.cos(roll), rollSin = (float) Math.sin(roll);
		collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(Weapons.KNIVES), (p, buffer) -> {
			for (int part = 0; part < 3; part++) {
				// клинок, рукоять в кулаке, вторая рукоять; для левой руки модель отражается
				int cell = part == 0 ? 2 : part == 1 ? 4 : 3;
				float[] end = END[cell - 2];
				float length = (float) Math.hypot(end[0], end[1] - PIVOT_Y);
				float endX = end[0] * side;
				float ex = endX / length, ey = (end[1] - PIVOT_Y) / length;
				double angle = Math.toRadians(side > 0 ? f[2 + part] : 180 - f[2 + part]);
				float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
				float stretch = f[5 + part] * UNIT / length;
				float layer = part == 1 ? 0.004f : part == 2 ? -0.004f : 0;
				for (float[] q : mesh[cell]) {
					for (int face = 1; face >= -1; face -= 2) {
						for (int k = 0; k < 4; k++) {
							int o = (face * side > 0 ? k : 3 - k) * 8;
							float x = q[o] * side, y = q[o + 1] - PIVOT_Y, z = q[o + 2] * face;
							float along = x * ex + y * ey, across = -x * ey + y * ex;
							float b = across * rollCos + z * rollSin, depth = -across * rollSin + z * rollCos;
							float wx = pivot[0] + cos * along * stretch - sin * b * WIDTH;
							float wy = pivot[1] + sin * along * stretch + cos * b * WIDTH;
							float nz0 = q[o + 7] * face;
							float na = q[o + 5] * side * ex + q[o + 6] * ey, nc = -q[o + 5] * side * ey + q[o + 6] * ex;
							float nb = nc * rollCos + nz0 * rollSin, nz = -nc * rollSin + nz0 * rollCos;
							float nx = cos * na - sin * nb, ny = sin * na + cos * nb;
							float lit = 0.62f + 0.38f * Math.max(0, -0.4f * nx + 0.3f * ny + 0.87f * Math.abs(nz));
							float d = (q[o + 1] + q[o] * 0.8f - sweep) / 0.07f;
							float glint = d > -2.5f && d < 2.5f ? (float) Math.exp(-d * d) * 0.35f : 0;
							int grey = (int) (255 * Math.min(1, lit + glint));
							buffer.addVertex(p.pose(), wx, wy, -DEPTH + (depth + layer) * WIDTH)
									.setColor(0xFF000000 | grey << 16 | grey << 8 | grey)
									.setUv((cell + q[o + 3]) / 8f, (skin + q[o + 4]) / (float) Weapons.SKINS.length)
									.setOverlay(10 << 16).setLight(0xF000F0).setNormal(0, 1, 0);
						}
					}
				}
			}
		});

		if (swing > 0.08f && swing < 0.75f) {
			double angle = Math.toRadians(f[2]);
			float tx = side * (float) Math.cos(angle) * f[5] * UNIT, ty = (float) Math.sin(angle) * f[5] * UNIT;
			Weapons.trailPoint(pose, pivot[0] + tx, pivot[1] + ty, pivot[0] + tx * 0.45f, pivot[1] + ty * 0.45f, -DEPTH, now);
		}
		pose.popPose();
	}
}
