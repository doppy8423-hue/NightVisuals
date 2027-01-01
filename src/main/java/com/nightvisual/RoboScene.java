package com.nightvisual;

import java.util.ArrayList;
import java.util.List;

/**
 * Kill Effect «Robo Laser»: дрон сжигает убитого красным лазером и взрывается.
 * Всё создаётся один раз при убийстве, в кадре новых объектов нет.
 * Ничего не знает о Minecraft. Точки считаются относительно ног убитого.
 */
final class RoboScene {
	/** Куда писать вершины. */
	interface Out {
		void color(float x, float y, float z, int argb);

		/** cape — картинка плаща вместо скина; glowing — светится сам, без учёта освещения мира. */
		void skin(boolean cape, float x, float y, float z, float u, float v, int argb, boolean glowing);
	}

	static final float LENGTH = 4;
	/** Когда включать звуки (секунды): заряд лазера и взрыв. */
	static final float LASER_SOUND = 0.45f, BOOM_SOUND = 3.45f;
	boolean laserPlayed, boomPlayed;
	private static final float FIRE = 0.8f, OFF = 2.7f, OVERLOAD = 3.0f, BREAK = 3.45f;
	private static final double TAU = Math.PI * 2;
	private static final float PX = 0.9375f / 16;

	/** Кусочек скина размером в один пиксель: p — четыре раза x, y, z, u, v. */
	private static final class Cell {
		final float[] p = new float[20];
		float shade, burn, x, y, z, nx, ny, nz;
		boolean cape, base;
	}

	/** Грань робота в его собственных координатах (радиус корпуса 1, глаз смотрит по +Z). */
	private static final class Face {
		final float[] p = new float[12];
		int rgb;
		boolean glows;
		/** Середина части, к которой относится грань: от неё смотрит наружу нормаль. */
		float cx, cy, cz, bias;
		// посчитано в этом кадре
		final float[] w = new float[12];
		float depth;
		int color;
	}

	private final float size, seed;
	private final Cell[] cells;
	private final Face[] faces;
	private final Face[] order;
	/** Где дрон висит и куда попадает луч. */
	private final float homeX, homeY, homeZ, hitX, hitY, hitZ, startX, startZ;

	// на время одного кадра
	private Out out;
	private float ox, oy, oz, alpha, glow;

	/**
	 * @param body куда смотрел убитый, view — куда смотрел убийца (радианы)
	 * @param side с какой стороны появляется дрон (-1 или 1)
	 */
	RoboScene(boolean slim, boolean cape, float body, float view, float side, float size, int seed) {
		this.size = size;
		this.seed = (seed & 0xFFFF) * 0.013f;
		float fx = -(float) Math.sin(view), fz = (float) Math.cos(view);
		// сбоку от головы и чуть дальше убитого: так убийце виден глаз
		homeX = (-fz * side * 1.25f + fx * 0.65f) * size;
		homeZ = (fx * side * 1.25f + fz * 0.65f) * size;
		homeY = 2.15f * size;
		startX = -fx;
		startZ = -fz;
		float length = (float) Math.hypot(homeX, homeZ);
		hitX = homeX / length * 0.13f * size;
		hitY = 1.12f * size;
		hitZ = homeZ / length * 0.13f * size;
		cells = cells(slim, cape, body);
		faces = robot();
		order = new Face[faces.length];
	}

	// ---------- тело ----------

	private Cell[] cells(boolean slim, boolean cape, float body) {
		List<Cell> list = new ArrayList<>(4096);
		BodyRig.Kit kit = new BodyRig.Kit(slim, false, false, false, false, false, false);
		List<BodyRig.Quad> quads = BodyRig.build(kit, 0, body, size, 1);
		for (int q = 0; q < quads.size(); q++) {
			// по шесть граней на коробку; у тела и рук коробки идут «кожа, одежда», у ног — парами
			int part = q / 6;
			boolean base = part < 8 ? part % 2 == 0 : (part - 8) / 2 % 2 == 0;
			split(list, quads.get(q).p(), 64, 64, quads.get(q).shade(), false, base);
		}
		if (cape) cape(list, body);
		float far = 0.01f;
		for (Cell c : list) far = Math.max(far, distance(c));
		for (Cell c : list) {
			// от точки попадания во все стороны, с рваным краем; слои одежды горят вместе с кожей
			float noise = hash(Math.round(c.x / size * 9), Math.round(c.y / size * 9), Math.round(c.z / size * 9));
			c.burn = 1.0f + 1.6f * Math.min(1, 0.78f * distance(c) / far + 0.22f * noise);
		}
		return list.toArray(new Cell[0]);
	}

	private float distance(Cell c) {
		float dx = c.x - hitX, dy = c.y - hitY, dz = c.z - hitZ;
		return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	/** Плащ: тонкая пластина 10x16 за спиной, картинка 64x32. */
	private void cape(List<Cell> list, float body) {
		float gx = (float) Math.cos(body), gz = (float) Math.sin(body);
		for (int side = 0; side < 2; side++) {
			// наружная сторона картинки — с 1 по 11, внутренняя — с 12 по 22
			float u1 = side == 0 ? 1 : 12, u2 = u1 + 10;
			float left = side == 0 ? 5 : -5, right = -left;
			float[] p = new float[20];
			float[][] at = {{left, 24, u1, 1}, {right, 24, u2, 1}, {right, 8, u2, 17}, {left, 8, u1, 17}};
			for (int i = 0; i < 4; i++) {
				// низ чуть отходит назад, чтобы не проходить сквозь ноги
				float z = -2.5f - (24 - at[i][1]) * 0.11f - (side == 0 ? 0.25f : 0);
				float x = at[i][0] * PX * size, zz = z * PX * size;
				p[i * 5] = gx * x - gz * zz;
				p[i * 5 + 1] = at[i][1] * PX * size;
				p[i * 5 + 2] = gz * x + gx * zz;
				p[i * 5 + 3] = at[i][2] / 64;
				p[i * 5 + 4] = at[i][3] / 32;
			}
			split(list, p, 64, 32, 0.85f, true, true);
		}
	}

	private void split(List<Cell> list, float[] p, int wide, int high, float shade, boolean cape, boolean base) {
		int nu = Math.max(1, Math.round(Math.abs(p[8] - p[3]) * wide));
		int nv = Math.max(1, Math.round(Math.abs(p[14] - p[9]) * high));
		// нормаль грани наружу (нужна кромке горения и пеплу)
		float ax = p[5] - p[0], ay = p[6] - p[1], az = p[7] - p[2];
		float bx = p[15] - p[0], by = p[16] - p[1], bz = p[17] - p[2];
		float nx = by * az - bz * ay, ny = bz * ax - bx * az, nz = bx * ay - by * ax;
		float n = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
		if (n < 1.0e-9f) n = 1;
		for (int i = 0; i < nu; i++) {
			for (int j = 0; j < nv; j++) {
				Cell c = new Cell();
				corner(c.p, 0, p, (float) i / nu, (float) j / nv);
				corner(c.p, 5, p, (float) (i + 1) / nu, (float) j / nv);
				corner(c.p, 10, p, (float) (i + 1) / nu, (float) (j + 1) / nv);
				corner(c.p, 15, p, (float) i / nu, (float) (j + 1) / nv);
				for (int k = 0; k < 20; k += 5) {
					c.x += c.p[k] / 4;
					c.y += c.p[k + 1] / 4;
					c.z += c.p[k + 2] / 4;
				}
				c.nx = nx / n;
				c.ny = ny / n;
				c.nz = nz / n;
				c.shade = shade;
				c.cape = cape;
				c.base = base;
				list.add(c);
			}
		}
	}

	private static void corner(float[] to, int at, float[] p, float s, float t) {
		for (int k = 0; k < 5; k++) {
			float top = p[k] + (p[5 + k] - p[k]) * s;
			float bottom = p[15 + k] + (p[10 + k] - p[15 + k]) * s;
			to[at + k] = top + (bottom - top) * t;
		}
	}

	// ---------- модель робота ----------

	private static Face[] robot() {
		List<Face> list = new ArrayList<>(1500);
		// корпус мелкой сеткой: на ней нарисованы панели, швы, заклёпки, решётки и царапины
		int rows = 24, around = 48;
		for (int r = 0; r < rows; r++) {
			float low = (float) (Math.PI * r / rows - Math.PI / 2), high = (float) (Math.PI * (r + 1) / rows - Math.PI / 2);
			for (int i = 0; i < around; i++) {
				double a = TAU * i / around, b = TAU * (i + 1) / around;
				boolean groove = r == 11 || r == 12;
				float rad = groove ? 0.94f : 1;
				Face f = face(list, 0, 0, 0, ball(a, low, rad), ball(b, low, rad), ball(b, high, rad), ball(a, high, rad));
				paint(f, r, i);
			}
		}
		// глаз: оправа с болтами, кольца диафрагмы, красная линза и раскалённый зрачок
		disc(list, 0.70f, 0.62f, 0.76f, 0.96f, 0x4A4E5A, false, 0.10f);
		disc(list, 0.62f, 0.52f, 0.96f, 1.02f, 0x9AA0AE, false, 0.15f);
		disc(list, 0.52f, 0.42f, 1.02f, 1.00f, 0x14151B, false, 0.20f);
		disc(list, 0.42f, 0.36f, 1.00f, 1.06f, 0x5C1014, false, 0.22f);
		disc(list, 0.36f, 0.25f, 1.06f, 1.11f, 0xE01B22, true, 0.25f);
		disc(list, 0.25f, 0.20f, 1.11f, 1.10f, 0x7A0A10, true, 0.28f);
		disc(list, 0.20f, 0.09f, 1.10f, 1.15f, 0xFF4136, true, 0.30f);
		disc(list, 0.09f, 0, 1.15f, 1.17f, 0xFFE9DC, true, 0.35f);
		for (int i = 0; i < 8; i++) {
			double a = TAU * (i + 0.5) / 8;
			box(list, (float) Math.cos(a) * 0.62f, (float) Math.sin(a) * 0.62f, 0.93f, 0.035f, 0.035f, 0.035f, 0xC9CED8, false);
		}
		// боковые двигатели: корпус, рёбра охлаждения, огонёк и крылышки
		for (int s = -1; s <= 1; s += 2) {
			box(list, s * 1.12f, 0, -0.05f, 0.15f, 0.28f, 0.38f, 0x565B6B, false);
			for (int k = -1; k <= 1; k++) box(list, s * 1.29f, k * 0.15f, -0.08f, 0.025f, 0.04f, 0.28f, 0x8B91A1, false);
			box(list, s * 1.20f, 0, 0.35f, 0.07f, 0.09f, 0.03f, 0xFF3028, true);
			box(list, s * 1.14f, 0, -0.47f, 0.10f, 0.17f, 0.05f, 0x17181E, false);
			box(list, s * 1.40f, 0.27f, -0.28f, 0.17f, 0.025f, 0.18f, 0x2A2D37, false);
			box(list, s * 1.56f, 0.30f, -0.30f, 0.02f, 0.05f, 0.19f, 0xB3161C, false);
			box(list, s * 1.34f, -0.24f, -0.20f, 0.11f, 0.02f, 0.12f, 0x2A2D37, false);
		}
		// две антенны, задний блок и сопло снизу
		box(list, 0.30f, 1.18f, -0.20f, 0.025f, 0.28f, 0.025f, 0x9AA0AE, false);
		box(list, 0.30f, 1.49f, -0.20f, 0.06f, 0.06f, 0.06f, 0xFF3B30, true);
		box(list, -0.34f, 1.08f, -0.25f, 0.02f, 0.17f, 0.02f, 0x737886, false);
		box(list, 0, 0.25f, -0.98f, 0.34f, 0.26f, 0.08f, 0x474B59, false);
		for (int k = 0; k < 3; k++) box(list, 0, 0.12f + k * 0.13f, -1.07f, 0.25f, 0.025f, 0.015f, 0xFF5A36, true);
		box(list, 0, -1.07f, 0, 0.28f, 0.11f, 0.28f, 0x565B6B, false);
		box(list, 0, -1.20f, 0, 0.20f, 0.03f, 0.20f, 0x17181E, false);
		box(list, 0, -1.24f, 0, 0.13f, 0.02f, 0.13f, 0xFF6A2A, true);
		return list.toArray(new Face[0]);
	}

	/** Цвет клетки корпуса: r — ряд снизу вверх (0..23), i — по кругу (0 — перед, 48 на круг). */
	private static void paint(Face f, int r, int i) {
		int side = Math.min(i, 47 - i);
		float grain = hash(r, i, 7);
		// панели разных оттенков
		int panel = (int) (hash(r < 11 ? (r + 2) / 6 : (r + 5) / 6 + 3, i / 8, 3) * 3);
		int rgb = panel == 0 ? 0x2B2E38 : panel == 1 ? 0x373B47 : 0x454A58;
		boolean seam = i % 8 == 0 || r == 5 || r == 18;
		if (seam) rgb = 0x101116;
		// заклёпки по углам панелей
		else if ((i % 8 == 1 || i % 8 == 7) && (r == 6 || r == 17 || r == 4 || r == 19)) rgb = 0xB4BAC8;
		// красные боевые полосы сверху
		if (!seam && (r == 16 || r == 15) && side > 3 && side < 15) rgb = (i + r) % 4 < 2 ? 0xB3161C : 0x17181E;
		// решётки охлаждения по бокам сзади
		if (!seam && r >= 6 && r <= 9 && side >= 17 && side <= 22) rgb = r % 2 == 0 ? 0x0B0C10 : 0x6A7080;
		// щель по экватору светится, с перемычками
		if (r == 11 || r == 12) {
			boolean bar = i % 6 == 0;
			rgb = bar ? 0x16171D : r == 11 ? 0xFF2A22 : 0x8E0C12;
			f.glows = !bar;
		}
		// тонкие светящиеся дорожки
		if ((r == 8 && side > 8 && side < 14) || (side == 13 && r > 8 && r < 11)) {
			rgb = 0xFF3B30;
			f.glows = true;
		}
		if (!f.glows) rgb = shade(rgb, grain > 0.96f ? 1.6f : 0.9f + 0.2f * grain);
		f.rgb = rgb;
	}

	private static float[] ball(double around, float up, float r) {
		return new float[]{(float) (Math.sin(around) * Math.cos(up)) * r, (float) Math.sin(up) * r,
				(float) (Math.cos(around) * Math.cos(up)) * r};
	}

	private static Face face(List<Face> list, float cx, float cy, float cz, float[] a, float[] b, float[] c, float[] d) {
		Face f = new Face();
		System.arraycopy(a, 0, f.p, 0, 3);
		System.arraycopy(b, 0, f.p, 3, 3);
		System.arraycopy(c, 0, f.p, 6, 3);
		System.arraycopy(d, 0, f.p, 9, 3);
		f.cx = cx;
		f.cy = cy;
		f.cz = cz;
		list.add(f);
		return f;
	}

	/** Кольцо вокруг оси взгляда: от радиуса outer на глубине z1 до inner на глубине z2. */
	private static void disc(List<Face> list, float outer, float inner, float z1, float z2, int rgb, boolean glows, float bias) {
		for (int i = 0; i < 14; i++) {
			float a = (float) (TAU * i / 14), b = (float) (TAU * (i + 1) / 14);
			Face f = face(list, 0, 0, 0,
					new float[]{(float) Math.cos(a) * outer, (float) Math.sin(a) * outer, z1},
					new float[]{(float) Math.cos(b) * outer, (float) Math.sin(b) * outer, z1},
					new float[]{(float) Math.cos(b) * inner, (float) Math.sin(b) * inner, z2},
					new float[]{(float) Math.cos(a) * inner, (float) Math.sin(a) * inner, z2});
			f.rgb = rgb;
			f.glows = glows;
			f.bias = bias;
		}
	}

	private static void box(List<Face> list, float x, float y, float z, float w, float h, float d, int rgb, boolean glows) {
		float[][] v = new float[8][];
		for (int i = 0; i < 8; i++) {
			v[i] = new float[]{x + ((i & 1) == 0 ? -w : w), y + ((i & 2) == 0 ? -h : h), z + ((i & 4) == 0 ? -d : d)};
		}
		int[][] sides = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 2, 6, 4}, {1, 5, 7, 3}, {2, 3, 7, 6}, {0, 4, 5, 1}};
		for (int[] s : sides) {
			Face f = face(list, x, y, z, v[s[0]], v[s[1]], v[s[2]], v[s[3]]);
			f.rgb = rgb;
			f.glows = glows;
		}
	}

	// ---------- кадр ----------

	/** Настоящее тело убитого: прогоревших кусочков уже нет. */
	void body(Out target, float t, float opacity) {
		if (t < 0 || t >= LENGTH) return;
		int full = (int) (255 * clamp(opacity));
		for (Cell c : cells) {
			if (t >= c.burn) continue;
			float heat = heat(c, t);
			// обугливается: сначала краснеет, потом чернеет
			float r = c.shade * (1 - 0.55f * heat * heat), g = c.shade * (1 - 0.85f * heat), b = c.shade * (1 - 0.92f * heat);
			int color = full << 24 | (int) (255 * r) << 16 | (int) (255 * g) << 8 | (int) (255 * b);
			float[] p = c.p;
			// тот же обход, что у падающего тела
			vertex(target, c, p, 0, color, heat);
			vertex(target, c, p, 15, color, heat);
			vertex(target, c, p, 10, color, heat);
			vertex(target, c, p, 5, color, heat);
		}
	}

	/** Чем ближе момент сгорания, тем горячее; у точки попадания греется сразу. */
	private float heat(Cell c, float t) {
		float heat = smooth((t - (c.burn - 0.4f)) / 0.4f);
		if (t > FIRE) heat = Math.max(heat, smooth((t - FIRE) / 0.2f) * clamp(1 - distance(c) / (0.35f * size)));
		return heat;
	}

	private static void vertex(Out target, Cell c, float[] p, int i, int color, float heat) {
		target.skin(c.cape, p[i], p[i + 1], p[i + 2], p[i + 3], p[i + 4], color, heat > 0.2f);
	}

	/**
	 * Робот, луч и частицы. Рисуется после тела.
	 * @param x, y, z — ноги убитого относительно камеры
	 */
	void lights(Out target, float t, float x, float y, float z, int count, float glowPower, float opacity) {
		if (t < 0 || t >= LENGTH) return;
		out = target;
		ox = x;
		oy = y;
		oz = z;
		alpha = clamp(opacity);
		glow = clamp(glowPower);

		// где дрон: появляется снизу, парит, перед взрывом его трясёт
		float appear = smooth(t / 0.4f);
		float overload = smooth((Math.min(t, BREAK) - OVERLOAD) / (BREAK - OVERLOAD));
		float shake = overload * overload * 0.07f * size;
		float rx = homeX + (float) Math.sin(t * 83) * shake, rz = homeZ + (float) Math.cos(t * 71) * shake;
		float ry = homeY + (float) Math.sin(t * 3.1f) * 0.05f * size - (1 - appear) * 0.35f * size
				+ (float) Math.sin(t * 97) * shake;
		// глаз: сначала смотрит на убийцу, потом поворачивается на цель
		float turn = smooth((t - 0.35f) / 0.35f);
		float dx = hitX - rx, dy = hitY - ry, dz = hitZ - rz;
		float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		float fx = startX + (dx / len - startX) * turn, fy = dy / len * turn, fz = startZ + (dz / len - startZ) * turn;
		len = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
		if (len < 1.0e-4f) {
			fx = 0;
			fz = 1;
			len = 1;
		}
		fx /= len;
		fy /= len;
		fz /= len;
		// перед самым взрывом на миг сжимается
		float scale = 0.43f * size * appear * (1 - 0.3f * smooth((t - BREAK + 0.1f) / 0.1f));
		float eyeX = rx + fx * scale * 1.17f, eyeY = ry + fy * scale * 1.17f, eyeZ = rz + fz * scale * 1.17f;
		float charge = smooth((t - 0.45f) / 0.35f) * (1 - smooth((t - OFF) / 0.15f));

		embers(t);
		if (t < BREAK) {
			float shine = overload * (0.75f + 0.25f * (float) Math.sin(t * t * 11));
			if (shine > 0) soft(rx, ry, rz, scale * (1.5f + overload), 0xFF4A18, 0.55f * shine);
			robot(rx, ry, rz, fx, fy, fz, scale, shine);
			if (overload > 0) arcs(t, rx, ry, rz, scale, overload);
		} else {
			shatter(t, rx, ry, rz, fx, fy, fz, count);
		}
		if (charge > 0) {
			// энергия стекается в глаз и разгорается
			soft(eyeX, eyeY, eyeZ, (0.08f + 0.13f * charge) * size, 0xFF2A1E, 0.55f * charge);
			soft(eyeX, eyeY, eyeZ, 0.06f * size * charge, 0xFFE6D8, charge);
			if (t < FIRE) {
				for (int i = 0; i < 18; i++) {
					float k = 1 - (rand(i, 1) + t * 3) % 1;
					float r = 0.55f * size * k;
					double a = rand(i, 2) * TAU, b = (rand(i, 3) - 0.5f) * Math.PI;
					soft(eyeX + (float) (Math.cos(a) * Math.cos(b)) * r, eyeY + (float) Math.sin(b) * r,
							eyeZ + (float) (Math.sin(a) * Math.cos(b)) * r, 0.022f * size, 0xFF6A50, charge * (1 - k));
				}
			}
		}
		if (t >= FIRE && t < OFF + 0.12f) laser(t, eyeX, eyeY, eyeZ, count);
		out = null;
	}

	private void laser(float t, float ex, float ey, float ez, int count) {
		float reach = smooth((t - FIRE) / 0.1f);
		float power = 1 - smooth((t - OFF) / 0.12f);
		float pulse = 1 + 0.15f * (float) Math.sin(t * 37);
		float dx = hitX - ex, dy = hitY - ey, dz = hitZ - ez;
		float x = ex + dx * reach, y = ey + dy * reach, z = ez + dz * reach;
		ribbon(ex, ey, ez, x, y, z, 0.11f * size * pulse * power, 0xFF0A0A, 0.32f * power);
		ribbon(ex, ey, ez, x, y, z, 0.055f * size * pulse * power, 0xFF2A1E, 0.75f * power);
		ribbon(ex, ey, ez, x, y, z, 0.020f * size * power, 0xFFE4D6, power);
		// сгустки бегут от глаза к цели, покачиваясь вокруг луча
		for (int i = 0; i < 14; i++) {
			float k = (i / 14f + t * 2.2f) % 1 * reach;
			double a = t * 11 + i * 2.4;
			float r = 0.085f * size;
			soft(ex + dx * k + (float) Math.cos(a) * r, ey + dy * k + (float) Math.sin(a) * r,
					ez + dz * k + (float) Math.sin(a + 1.6) * r, 0.022f * size, 0xFF7A5A, 0.8f * power);
		}
		if (reach < 1) return;
		soft(hitX, hitY, hitZ, (0.22f + 0.05f * (float) Math.sin(t * 23)) * size, 0xFF4A10, (0.25f + 0.4f * glow) * power);
		soft(hitX, hitY, hitZ, 0.07f * size * pulse, 0xFFF0C8, power);
		// искры летят обратно к дрону и осыпаются
		float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		for (int i = 0; i < count; i++) {
			float age = (rand(i, 4) + t * (1.6f + rand(i, 5))) % 1;
			double a = rand(i, 6) * TAU, b = (rand(i, 7) - 0.3f) * 2;
			float speed = (0.35f + 0.75f * rand(i, 8)) * size;
			float vx = (float) Math.cos(a) * speed - dx / length * speed * 0.7f;
			float vy = (float) b * speed - dy / length * speed * 0.7f;
			float vz = (float) Math.sin(a) * speed - dz / length * speed * 0.7f;
			float s = age * 0.55f, early = Math.max(0, s - 0.06f);
			ribbon(hitX + vx * early, hitY + vy * early - 2.5f * early * early * size, hitZ + vz * early,
					hitX + vx * s, hitY + vy * s - 2.5f * s * s * size, hitZ + vz * s,
					0.010f * size, i % 3 == 0 ? 0xFFE08A : 0xFF6A1A, (1 - age) * power);
		}
	}

	/** Горение: тлеющие края, языки пламени, дым и угольки. */
	private void embers(float t) {
		for (int i = 0; i < cells.length; i++) {
			Cell c = cells[i];
			if (!c.base) continue;
			float left = c.burn - t;
			float heat = left > 0 ? heat(c, t) : 0;
			if (heat > 0.25f) {
				// тлеющий квадратик чуть выше скина: мерцает, у самой кромки жёлтый
				float flicker = 0.75f + 0.25f * (float) Math.sin(t * 31 + i * 1.7f);
				int color = left < 0.07f ? argb(0xFFE7A0, 0.95f)
						: argb(mix(0x9A1200, 0xFF7A10, (heat - 0.25f) / 0.75f), 0.8f * heat * flicker);
				float[] p = c.p;
				float ex = c.nx * 0.022f * size, ey = c.ny * 0.022f * size, ez = c.nz * 0.022f * size;
				quad(p[0] + ex, p[1] + ey, p[2] + ez, color, p[5] + ex, p[6] + ey, p[7] + ez, color,
						p[10] + ex, p[11] + ey, p[12] + ez, color, p[15] + ex, p[16] + ey, p[17] + ez, color);
			}
			float x = c.x + c.nx * 0.05f * size, y = c.y, z = c.z + c.nz * 0.05f * size;
			if (i % 7 == 0 && left < 0.45f && left > -0.3f) {
				// пламя разгорается перед прогаром и затухает после
				float power = left > 0 ? smooth((0.45f - left) / 0.3f) : 1 + left / 0.3f;
				float wave = (float) Math.sin(t * 17 + i);
				float high = (0.16f + 0.2f * rand(i, 20)) * size * power * (1 + 0.3f * wave);
				float lean = (float) Math.sin(t * 9 + i * 2.1f) * 0.05f * size;
				flame(x, y - 0.03f * size, z, 0.075f * size * (0.5f + 0.5f * power), high, lean, 0xE8240A, 0.75f * power);
				flame(x, y - 0.02f * size, z, 0.045f * size * power, high * 0.65f, lean * 0.6f, 0xFF8A12, 0.9f * power);
				flame(x, y - 0.01f * size, z, 0.022f * size * power, high * 0.35f, lean * 0.3f, 0xFFE58A, power);
			}
			if (left <= 0 && left > -0.8f && i % 9 == 0) {
				float age = -left, k = 1 - age / 0.8f;
				// уголёк летит вверх, следом расплывается дым
				soft(c.x + (c.nx * 0.35f + (rand(i, 9) - 0.5f) * 0.4f) * age * size,
						c.y + (0.35f + 0.9f * rand(i, 10)) * age * size,
						c.z + (c.nz * 0.35f + (rand(i, 11) - 0.5f) * 0.4f) * age * size,
						0.022f * size * (0.5f + 0.5f * k), i % 2 == 0 ? 0xFF7A1A : 0xFFD36A, k);
				if (i % 27 == 0) {
					soft(c.x + (float) Math.sin(age * 5 + i) * 0.08f * size, c.y + (0.2f + age * 0.9f) * size, c.z,
							(0.08f + 0.22f * age) * size, 0x1C1A1A, 0.4f * k * smooth(age / 0.15f));
				}
			}
		}
	}

	/** Язык пламени: широкий снизу, острый и прозрачный сверху, лицом к камере. */
	private void flame(float x, float y, float z, float half, float high, float lean, int rgb, float a) {
		if (a * alpha < 0.02f || half <= 0) return;
		float vx = ox + x, vz = oz + z;
		float flat = (float) Math.sqrt(vx * vx + vz * vz);
		float ax = flat < 1.0e-4f ? 1 : -vz / flat, az = flat < 1.0e-4f ? 0 : vx / flat;
		int base = argb(rgb, a), tip = rgb & 0xFFFFFF;
		quad(x, y - half * 0.7f, z, base, x + ax * half, y + high * 0.2f, z + az * half, base,
				x + ax * lean, y + high, z + az * lean, tip, x - ax * half, y + high * 0.2f, z - az * half, base);
	}

	/** Перегрузка: по корпусу бьют разряды. */
	private void arcs(float t, float x, float y, float z, float scale, float power) {
		int frame = (int) (t * 24);
		for (int i = 0; i < 7; i++) {
			int key = i + frame * 13;
			double a = rand(key, 21) * TAU, b = (rand(key, 22) - 0.5f) * Math.PI;
			float dx = (float) (Math.cos(a) * Math.cos(b)), dy = (float) Math.sin(b), dz = (float) (Math.sin(a) * Math.cos(b));
			float px = x + dx * scale, py = y + dy * scale, pz = z + dz * scale;
			for (int k = 1; k <= 3; k++) {
				float r = scale * (1 + k * 0.35f * power);
				float nx = x + dx * r + (rand(key, 22 + k) - 0.5f) * scale * 0.6f;
				float ny = y + dy * r + (rand(key, 26 + k) - 0.5f) * scale * 0.6f;
				float nz = z + dz * r + (rand(key, 30 + k) - 0.5f) * scale * 0.6f;
				ribbon(px, py, pz, nx, ny, nz, 0.03f * size, 0xFF3A18, 0.5f * power);
				ribbon(px, py, pz, nx, ny, nz, 0.009f * size, 0xFFF0C0, power);
				px = nx;
				py = ny;
				pz = nz;
			}
		}
	}

	private void robot(float x, float y, float z, float fx, float fy, float fz, float scale, float shine) {
		if (scale < 0.01f) return;
		int n = transform(x, y, z, fx, fy, fz, scale, shine);
		// дальние грани раньше ближних: вставками, граней мало и порядок почти не меняется
		for (int i = 1; i < n; i++) {
			Face f = order[i];
			int j = i - 1;
			while (j >= 0 && order[j].depth < f.depth) {
				order[j + 1] = order[j];
				j--;
			}
			order[j + 1] = f;
		}
		for (int i = 0; i < n; i++) {
			Face f = order[i];
			float[] w = f.w;
			quad(w[0], w[1], w[2], f.color, w[3], w[4], w[5], f.color, w[6], w[7], w[8], f.color, w[9], w[10], w[11], f.color);
		}
		soft(x + fx * scale * 1.2f, y + fy * scale * 1.2f, z + fz * scale * 1.2f, scale * 0.65f, 0xFF2A22, 0.4f * glow);
	}

	/** Поворачивает грани по взгляду и отбирает те, что видны камере. */
	private int transform(float x, float y, float z, float fx, float fy, float fz, float scale, float shine) {
		// оси робота: вправо и вверх
		float flat = (float) Math.sqrt(fx * fx + fz * fz);
		float ax = flat < 1.0e-4f ? 1 : fz / flat, az = flat < 1.0e-4f ? 0 : -fx / flat;
		float ux = fy * az, uy = fz * ax - fx * az, uz = -fy * ax;
		int n = 0;
		for (Face f : faces) {
			float[] w = f.w;
			float mx = 0, my = 0, mz = 0;
			for (int i = 0; i < 12; i += 3) {
				float a = f.p[i] * scale, b = f.p[i + 1] * scale, c = f.p[i + 2] * scale;
				w[i] = x + ax * a + ux * b + fx * c;
				w[i + 1] = y + uy * b + fy * c;
				w[i + 2] = z + az * a + uz * b + fz * c;
				mx += w[i] / 4;
				my += w[i + 1] / 4;
				mz += w[i + 2] / 4;
			}
			// нормаль по диагоналям, наружу от середины своей части
			float px = w[6] - w[0], py = w[7] - w[1], pz = w[8] - w[2];
			float qx = w[9] - w[3], qy = w[10] - w[4], qz = w[11] - w[5];
			float nx = py * qz - pz * qy, ny = pz * qx - px * qz, nz = px * qy - py * qx;
			float ccx = x + (ax * f.cx + ux * f.cy + fx * f.cz) * scale;
			float ccy = y + (uy * f.cy + fy * f.cz) * scale;
			float ccz = z + (az * f.cx + uz * f.cy + fz * f.cz) * scale;
			float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
			if (len < 1.0e-9f) continue;
			if (nx * (mx - ccx) + ny * (my - ccy) + nz * (mz - ccz) < 0) len = -len;
			nx /= len;
			ny /= len;
			nz /= len;
			float vx = ox + mx, vy = oy + my, vz = oz + mz;
			float far = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
			float facing = far < 1.0e-4f ? 1 : -(nx * vx + ny * vy + nz * vz) / far;
			if (facing <= 0) continue;
			int rgb = f.rgb;
			if (!f.glows) {
				float light = 0.55f + 0.55f * Math.max(0, nx * 0.35f + ny * 0.85f + nz * 0.4f);
				rgb = shade(rgb, light);
				// фиолетовый отсвет по краям отделяет тёмный корпус от фона
				float rim = (1 - facing) * (1 - facing);
				rgb = mix(rgb, 0xB8434F, rim * 0.4f);
			}
			// перегрузка: корпус раскаляется и мигает
			if (shine > 0) rgb = mix(rgb, f.glows ? 0xFFF2D0 : 0xFF6A20, shine * (f.glows ? 1 : 0.65f));
			f.color = argb(rgb, 1);
			f.depth = far - f.bias * scale;
			order[n++] = f;
		}
		return n;
	}

	/** Взрыв: вспышка, ударные кольца, огненный шар, обломки с огненными хвостами и дым. */
	private void shatter(float t, float x, float y, float z, float fx, float fy, float fz, int count) {
		float age = t - BREAK, k = clamp(age / (LENGTH - BREAK)), fade = 1 - k * k * k;
		float out1 = 1 - (1 - k) * (1 - k);
		float scale = 0.43f * size;
		float flat = (float) Math.sqrt(fx * fx + fz * fz);
		float ax = flat < 1.0e-4f ? 1 : fz / flat, az = flat < 1.0e-4f ? 0 : -fx / flat;
		float ux = fy * az, uy = fz * ax - fx * az, uz = -fy * ax;
		// дым и огненный шар позади обломков
		for (int i = 0; i < 14; i++) {
			float dx = rand(i, 40) - 0.5f, dy = rand(i, 41) - 0.4f, dz = rand(i, 42) - 0.5f;
			float r = (0.5f + 1.2f * out1) * size;
			soft(x + dx * r, y + dy * r + age * 0.5f * size, z + dz * r, (0.18f + 0.3f * out1) * size, 0x1E1718, 0.45f * (1 - k));
			soft(x + dx * r * 0.6f, y + dy * r * 0.6f, z + dz * r * 0.6f, (0.15f + 0.25f * out1) * size,
					mix(0xFFC040, 0xB01000, k * 1.6f), 0.8f * (1 - smooth(k * 1.6f)));
		}
		// каждая четвёртая клетка корпуса и все детали становятся обломками
		for (int i = 0; i < faces.length; i += i < 1152 ? 4 : 2) {
			Face f = faces[i];
			float mx = (f.p[0] + f.p[3] + f.p[6] + f.p[9]) / 4, my = (f.p[1] + f.p[4] + f.p[7] + f.p[10]) / 4;
			float mz = (f.p[2] + f.p[5] + f.p[8] + f.p[11]) / 4;
			float speed = (4 + 7 * rand(i, 13)) * age * (1 - 0.4f * k);
			float sx = mx * (1 + speed) + (rand(i, 14) - 0.5f) * age * 4;
			float sy = my * (1 + speed) + (rand(i, 15) - 0.3f) * age * 4 - age * age * 7;
			float sz = mz * (1 + speed) + (rand(i, 16) - 0.5f) * age * 4;
			float grow = (i < 1152 ? 1.9f : 1.1f) * (1 - 0.6f * k);
			// кувыркается на лету
			double spin = age * (8 + 20 * rand(i, 23));
			float cos = (float) Math.cos(spin), sin = (float) Math.sin(spin);
			float[] w = f.w;
			for (int j = 0; j < 12; j += 3) {
				float lx = (f.p[j] - mx) * grow, ly = (f.p[j + 1] - my) * grow, lz = (f.p[j + 2] - mz) * grow;
				float a = (sx + lx * cos - ly * sin) * scale, b = (sy + lx * sin + ly * cos) * scale, c = (sz + lz) * scale;
				w[j] = x + ax * a + ux * b + fx * c;
				w[j + 1] = y + uy * b + fy * c;
				w[j + 2] = z + az * a + uz * b + fz * c;
			}
			int color = argb(mix(f.glows ? 0xFFD080 : 0xFF7A20, f.rgb, smooth(k * 1.8f)), fade);
			quad(w[0], w[1], w[2], color, w[3], w[4], w[5], color, w[6], w[7], w[8], color, w[9], w[10], w[11], color);
			if (i % 24 == 0) {
				float cx = (w[0] + w[6]) / 2, cy = (w[1] + w[7]) / 2, cz = (w[2] + w[8]) / 2;
				ribbon(cx, cy, cz, cx + (x - cx) * 0.35f, cy + (y - cy) * 0.35f, cz + (z - cz) * 0.35f,
						0.022f * size * (1 - k), 0xFF8A20, 0.85f * fade);
			}
		}
		// две ударные волны: плоская и наклонная
		shock(x, y, z, size * (0.2f + 2.6f * out1), 0, 0xFF5A20, 0.9f * (1 - k));
		shock(x, y, z, size * (0.15f + 1.7f * out1), 1.15f, 0xFFD08A, 0.8f * (1 - smooth(k * 1.4f)));
		soft(x, y, z, size * (0.5f + 1.8f * out1), 0xFFF4D8, 1 - smooth(age / 0.16f));
		for (int i = 0; i < count * 3; i++) {
			double a = rand(i, 17) * TAU, b = (rand(i, 18) - 0.5f) * Math.PI;
			float r = (0.5f + 2.2f * rand(i, 19)) * size * out1;
			soft(x + (float) (Math.cos(a) * Math.cos(b)) * r, y + (float) Math.sin(b) * r - age * age * 2 * size,
					z + (float) (Math.sin(a) * Math.cos(b)) * r, 0.028f * size * (1 - 0.5f * k),
					i % 3 == 0 ? 0xFFF0B0 : i % 3 == 1 ? 0xFF8A1A : 0xFF2A14, fade);
		}
	}

	/** Кольцо ударной волны; tilt — наклон к земле (радианы). */
	private void shock(float x, float y, float z, float r, float tilt, int rgb, float a) {
		if (a < 0.01f) return;
		float c = (float) Math.cos(tilt), s = (float) Math.sin(tilt);
		int parts = 32;
		for (int i = 0; i < parts; i++) {
			double p = TAU * i / parts, q = TAU * (i + 1) / parts;
			float px = (float) Math.cos(p) * r, pz = (float) Math.sin(p) * r;
			float qx = (float) Math.cos(q) * r, qz = (float) Math.sin(q) * r;
			ribbon(x + px, y + pz * s, z + pz * c, x + qx, y + qz * s, z + qz * c, 0.05f * size * a, rgb, a);
		}
	}

	// ---------- фигуры и числа ----------

	/** Полоса от точки к точке, повёрнутая к камере. */
	private void ribbon(float x1, float y1, float z1, float x2, float y2, float z2, float half, int rgb, float a) {
		if (a < 0.01f || half <= 0) return;
		float dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
		float vx = ox + x1, vy = oy + y1, vz = oz + z1;
		float sx = dy * vz - dz * vy, sy = dz * vx - dx * vz, sz = dx * vy - dy * vx;
		float length = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
		if (length < 1.0e-6f) return;
		sx *= half / length;
		sy *= half / length;
		sz *= half / length;
		// узкие слои чуть ближе к камере: белая сердцевина всегда поверх свечения
		float far = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
		float lift = far < 1.0e-4f ? 0 : Math.max(0, 0.12f * size - half) * 0.3f / far;
		float px = -vx * lift, py = -vy * lift, pz = -vz * lift;
		x1 += px;
		x2 += px;
		y1 += py;
		y2 += py;
		z1 += pz;
		z2 += pz;
		int c = argb(rgb, a);
		quad(x1 + sx, y1 + sy, z1 + sz, c, x2 + sx, y2 + sy, z2 + sz, c, x2 - sx, y2 - sy, z2 - sz, c, x1 - sx, y1 - sy, z1 - sz, c);
	}

	/** Мягкий круг лицом к камере: плотный в середине, прозрачный по краю. */
	private void soft(float x, float y, float z, float r, int rgb, float a) {
		if (a * alpha < 0.01f || r <= 0) return;
		float vx = ox + x, vy = oy + y, vz = oz + z;
		float flat = (float) Math.sqrt(vx * vx + vz * vz);
		float ax = flat < 1.0e-4f ? 1 : -vz / flat, az = flat < 1.0e-4f ? 0 : vx / flat;
		float ux = -az * vy, uy = az * vx - ax * vz, uz = ax * vy;
		float len = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
		if (len < 1.0e-4f) {
			ux = 0;
			uy = 1;
			uz = 0;
		} else {
			ux /= len;
			uy /= len;
			uz /= len;
		}
		int sides = r > 0.08f ? 12 : 6;
		int middle = argb(rgb, a), edge = rgb & 0xFFFFFF;
		float pu = r, pv = 0;
		for (int i = 1; i <= sides; i++) {
			double q = TAU * i / sides;
			float qu = (float) Math.cos(q) * r, qv = (float) Math.sin(q) * r;
			quad(x, y, z, middle, x + ax * pu + ux * pv, y + uy * pv, z + az * pu + uz * pv, edge,
					x + ax * qu + ux * qv, y + uy * qv, z + az * qu + uz * qv, edge, x, y, z, middle);
			pu = qu;
			pv = qv;
		}
	}

	/** Четырёхугольник, видимый с обеих сторон. */
	private void quad(float x1, float y1, float z1, int c1, float x2, float y2, float z2, int c2,
			float x3, float y3, float z3, int c3, float x4, float y4, float z4, int c4) {
		out.color(x1, y1, z1, c1);
		out.color(x2, y2, z2, c2);
		out.color(x3, y3, z3, c3);
		out.color(x4, y4, z4, c4);
		out.color(x4, y4, z4, c4);
		out.color(x3, y3, z3, c3);
		out.color(x2, y2, z2, c2);
		out.color(x1, y1, z1, c1);
	}

	private int argb(int rgb, float a) {
		return (int) (255 * clamp(a * alpha)) << 24 | (rgb & 0xFFFFFF);
	}

	private static int shade(int rgb, float k) {
		int r = Math.min(255, (int) ((rgb >> 16 & 255) * k)), g = Math.min(255, (int) ((rgb >> 8 & 255) * k));
		return r << 16 | g << 8 | Math.min(255, (int) ((rgb & 255) * k));
	}

	private static int mix(int a, int b, float k) {
		k = clamp(k);
		int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * k);
		int g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * k);
		return r << 16 | g << 8 | (int) ((a & 255) + ((b & 255) - (a & 255)) * k);
	}

	private static float clamp(float v) {
		return Math.max(0, Math.min(1, v));
	}

	private static float smooth(float v) {
		v = clamp(v);
		return v * v * (3 - 2 * v);
	}

	private static float hash(int x, int y, int z) {
		int n = x * 374761393 + y * 668265263 + z * 1274126177;
		n = (n ^ (n >>> 13)) * 1103515245;
		return ((n ^ (n >>> 16)) & 0xFFFF) / 65535f;
	}

	/** Число 0..1, всегда одно и то же для этого эффекта, номера и свойства. */
	private float rand(int i, int salt) {
		double v = Math.sin(i * 12.9898 + salt * 78.233 + seed) * 43758.5453;
		return (float) (v - Math.floor(v));
	}
}
