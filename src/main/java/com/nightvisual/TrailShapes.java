package com.nightvisual;

import java.util.ArrayList;
import java.util.List;

/**
 * Trails New: геометрия полупрозрачной копии игрока. Со временем копия рассыпается снизу вверх,
 * а от неё отлетают светящиеся шарики. Ничего из игры здесь нет.
 */
final class TrailShapes {
	/** Четырёхугольник: точки {x, y, z} относительно ног копии. */
	interface Sink {
		void quad(float[] a, float[] b, float[] c, float[] d, int argb);
	}

	/** Поза в момент, когда копия появилась. Углы в радианах, swing -1..1. */
	record Pose(float body, float head, float pitch, float swing, boolean crouch, int seed) {}

	record Colors(int head, int body, int edge, float alpha) {}

	/** Один пиксель модели игрока в блоках. */
	private static final float PX = 0.9375f / 16;
	private static final float RIM = 0.4f;
	/** Когда начинает рассыпаться (доля времени) и сколько ещё живут шарики (секунды). */
	static final float START = 0.45f, TAIL = 0.6f;

	private TrailShapes() {}

	/** age и life в секундах. */
	static void ghost(Sink out, Pose pose, Colors colors, float age, float life) {
		float gone = (age - life * START) / (life * (1 - START));
		// высота (в пикселях), ниже которой копии уже нет
		float front = gone <= 0 ? -100 : -4 + gone * 44;
		float alpha = colors.alpha() * Math.min(1, age / 0.12f) * Math.max(0, Math.min(1, (life - age) / (life * 0.15f)));
		if (alpha > 0.01f && age < life) body(out, pose, colors, alpha, front);
		orbs(out, pose, colors, age, life);
	}

	private static void body(Sink out, Pose pose, Colors colors, float alpha, float front) {
		float swing = pose.swing() * 0.7f;
		float lean = pose.crouch() ? 0.5f : 0;
		float drop = pose.crouch() ? 2.5f : 0;
		List<float[]> box = new ArrayList<>();
		// голова и «шапка» на ней
		for (int i = 0; i < 2; i++) {
			float grow = i * 0.5f;
			float[][] head = corners(-4 - grow, i == 0 ? 24 : 29, -4 - grow, 4 + grow, 32 + grow, 4 + grow);
			for (float[] p : head) {
				tilt(p, 24, -pose.pitch());
				turn(p, pose.head() - pose.body());
				p[1] -= drop * 1.6f;
				p[2] += lean * 8;
			}
			faces(out, pose, colors.head(), colors.edge(), head, alpha, front, i);
		}
		// туловище и руки
		for (int i = 0; i < 3; i++) {
			float[][] part = i == 0 ? corners(-4, 12, -2, 4, 24, 2)
					: i == 1 ? corners(-8, 12, -2, -4, 24, 2) : corners(4, 12, -2, 8, 24, 2);
			for (float[] p : part) {
				if (i > 0) tilt(p, 22, i == 1 ? -swing : swing);
				tilt(p, 12, -lean);
				p[1] -= drop;
			}
			faces(out, pose, colors.body(), colors.edge(), part, alpha, front, 2 + i);
		}
		// ноги
		for (int i = 0; i < 2; i++) {
			float[][] leg = i == 0 ? corners(-4, 0, -2, 0, 12, 2) : corners(0, 0, -2, 4, 12, 2);
			for (float[] p : leg) {
				tilt(p, 12, i == 0 ? swing : -swing);
				if (pose.crouch()) p[2] -= 2;
				p[1] = Math.max(0, p[1] - (pose.crouch() ? drop * p[1] / 12 : 0));
			}
			faces(out, pose, colors.body(), colors.edge(), leg, alpha, front, 5 + i);
		}
	}

	private static float[][] corners(float x1, float y1, float z1, float x2, float y2, float z2) {
		return new float[][]{{x1, y1, z1}, {x2, y1, z1}, {x2, y1, z2}, {x1, y1, z2},
				{x1, y2, z1}, {x2, y2, z1}, {x2, y2, z2}, {x1, y2, z2}};
	}

	/** Наклон вперёд-назад вокруг высоты pivot: при a больше нуля то, что ниже, идёт вперёд. */
	private static void tilt(float[] p, float pivot, float a) {
		float y = p[1] - pivot, z = p[2], cos = (float) Math.cos(a), sin = (float) Math.sin(a);
		p[1] = pivot + y * cos + z * sin;
		p[2] = z * cos - y * sin;
	}

	/** Поворот головы влево-вправо (в ту же сторону, что и угол yaw в игре). */
	private static void turn(float[] p, float a) {
		float x = p[0], z = p[2], cos = (float) Math.cos(a), sin = (float) Math.sin(a);
		p[0] = x * cos + z * sin;
		p[2] = z * cos - x * sin;
	}

	private static final int[][] FACES = {{0, 1, 2, 3}, {4, 5, 6, 7}, {0, 1, 5, 4}, {3, 2, 6, 7}, {0, 3, 7, 4}, {1, 2, 6, 5}};

	private static void faces(Sink out, Pose pose, int rgb, int edge, float[][] c, float alpha, float front, int part) {
		boolean breaking = front > -50;
		for (int f = 0; f < FACES.length; f++) {
			float[] a = c[FACES[f][0]], b = c[FACES[f][1]], d = c[FACES[f][3]], e = c[FACES[f][2]];
			float[] us = cuts(distance(a, b), breaking), vs = cuts(distance(a, d), breaking);
			// грани освещены по-разному, чтобы форма читалась
			float shade = f == 1 ? 1.25f : f == 0 ? 0.7f : f < 4 ? 1 : 0.85f;
			for (int i = 0; i + 1 < us.length; i++) {
				for (int j = 0; j + 1 < vs.length; j++) {
					float u = (us[i] + us[i + 1]) / 2, v = (vs[j] + vs[j + 1]) / 2;
					boolean rim = i == 0 || j == 0 || i == us.length - 2 || j == vs.length - 2;
					int color = rim ? rgb(alpha * 0.85f, edge) : rgb(alpha * 0.42f * shade, rgb);
					if (breaking) {
						float height = point(a, b, e, d, u, v)[1];
						float level = height + (random(pose.seed(), part * 1000 + f * 100 + i * 10 + j) - 0.5f) * 8;
						if (level < front) continue;
						// край, по которому копия сейчас распадается
						if (level < front + 2.5f) color = rgb(alpha * 0.95f, 0xE8FCFF);
					}
					out.quad(world(pose, point(a, b, e, d, us[i], vs[j])), world(pose, point(a, b, e, d, us[i + 1], vs[j])),
							world(pose, point(a, b, e, d, us[i + 1], vs[j + 1])), world(pose, point(a, b, e, d, us[i], vs[j + 1])), color);
				}
			}
		}
	}

	/** Границы клеток грани в долях 0..1: тонкая кромка по краям, а при распаде ещё и клетки по 2 пикселя. */
	private static float[] cuts(float length, boolean fine) {
		int inner = fine ? Math.max(1, Math.round(length / 2)) : 1;
		float rim = Math.min(0.3f, RIM / length);
		float[] cuts = new float[inner + 3];
		cuts[inner + 2] = 1;
		for (int i = 0; i <= inner; i++) cuts[i + 1] = rim + (1 - 2 * rim) * i / inner;
		return cuts;
	}

	private static float distance(float[] a, float[] b) {
		float x = a[0] - b[0], y = a[1] - b[1], z = a[2] - b[2];
		return Math.max(0.1f, (float) Math.sqrt(x * x + y * y + z * z));
	}

	private static float[] point(float[] a, float[] b, float[] e, float[] d, float u, float v) {
		float[] p = new float[3];
		for (int k = 0; k < 3; k++) {
			float top = a[k] + (b[k] - a[k]) * u, bottom = d[k] + (e[k] - d[k]) * u;
			p[k] = top + (bottom - top) * v;
		}
		return p;
	}

	/** Из пикселей модели (вправо, вверх, вперёд) в блоки мира с поворотом тела. */
	private static float[] world(Pose pose, float[] p) {
		float cos = (float) Math.cos(pose.body()), sin = (float) Math.sin(pose.body());
		return new float[]{(-cos * p[0] - sin * p[2]) * PX, p[1] * PX, (-sin * p[0] + cos * p[2]) * PX};
	}

	/** Шарики отрываются там, где прошёл край распада, и медленно оседают. */
	private static void orbs(Sink out, Pose pose, Colors colors, float age, float life) {
		for (int i = 0; i < 10; i++) {
			float height = 1 + random(pose.seed(), i) * 26;
			float born = life * (START + (1 - START) * (height + 4) / 44);
			float t = age - born;
			if (t < 0 || t >= TAIL) continue;
			float fade = colors.alpha() * (1 - t / TAIL);
			float[] at = world(pose, new float[]{
					(random(pose.seed(), i + 20) - 0.5f) * (14 + 10 * t),
					Math.max(0.5f, height - 16 * t * t - 3 * t),
					(random(pose.seed(), i + 40) - 0.5f) * (8 + 10 * t)});
			float size = (0.5f + random(pose.seed(), i + 60) * 0.6f) * PX * (1 - 0.4f * t / TAIL);
			orb(out, at, size * 2.2f, rgb(fade * 0.18f, colors.body()));
			orb(out, at, size, rgb(fade * 0.9f, colors.edge()));
		}
	}

	/** Три скрещённых кружка: выглядят шариком с любой стороны. */
	private static void orb(Sink out, float[] c, float r, int color) {
		float k = r * 0.7f;
		for (int plane = 0; plane < 3; plane++) {
			int u = plane == 0 ? 0 : plane == 1 ? 2 : 0, v = plane == 2 ? 2 : 1;
			float[][] ring = new float[8][];
			float[][] steps = {{r, 0}, {k, k}, {0, r}, {-k, k}, {-r, 0}, {-k, -k}, {0, -r}, {k, -k}};
			for (int i = 0; i < 8; i++) {
				ring[i] = c.clone();
				ring[i][u] += steps[i][0];
				ring[i][v] += steps[i][1];
			}
			for (int i = 0; i < 8; i += 2) out.quad(c, ring[i], ring[i + 1], ring[(i + 2) % 8], color);
		}
	}

	private static float random(int seed, int i) {
		int h = seed * 374761393 + i * 668265263;
		h = (h ^ (h >>> 13)) * 1274126177;
		return ((h ^ (h >>> 16)) & 0x7FFFFFFF) / (float) Integer.MAX_VALUE;
	}

	private static int rgb(float alpha, int rgb) {
		return (int) (255 * Math.max(0, Math.min(1, alpha))) << 24 | (rgb & 0xFFFFFF);
	}
}
