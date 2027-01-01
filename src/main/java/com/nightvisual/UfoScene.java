package com.nightvisual;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Kill Effect «UFO Abduction»: тарелка прилетает, включает луч, затягивает убитого и улетает.
 * Всё только рисуется у себя: настоящих игроков эффект не трогает. Ничего не знает о Minecraft.
 * Точки считаются относительно ног убитого.
 */
final class UfoScene {
	static final float LENGTH = 4;
	/** Отметки звуков: прилёт, луч, притяжение, исчезновение, улёт. */
	static final float[] CUES = {0.05f, 0.5f, 1.0f, 3.2f, 3.45f};
	/** Сколько звуков уже запущено. */
	int cue;
	/** 0 фиолетовый, 1 зелёный, 2 голубой, 3 красный. */
	int beamColor;

	private static final float HEIGHT = 10, LIFT = 1.0f, GONE = 3.2f, LEAVE = 3.45f;
	private static final double TAU = Math.PI * 2;
	private static final float PX = 0.9375f / 16;
	private static final int AROUND = 48;

	/** Профиль корпуса сверху вниз: радиус и высота от обода (при размере 1 диаметр около 6 блоков). */
	private static final float[][] PROFILE = {
			{0, 0.57f}, {1.24f, 0.56f}, {1.36f, 0.62f}, {1.46f, 0.50f}, {2.20f, 0.32f}, {2.82f, 0.13f},
			{3.08f, 0.09f}, {3.08f, -0.13f}, {2.82f, -0.19f}, {2.10f, -0.37f}, {1.35f, -0.55f}, {1.15f, -0.50f},
			{0.95f, -0.50f}, {0.82f, -0.66f}, {0.58f, -0.72f}, {0.44f, -0.66f}, {0, -0.82f}};
	private static final int STEEL = 0x8B939E, CHROME = 0xE6EBEF, GRAPHITE = 0x3B3F45, BRONZE = 0xA9794A;
	private static final int[] BANDS = {
			0x24272C, BRONZE, CHROME, STEEL, 0xBFC5CC, CHROME, BRONZE, GRAPHITE,
			0x5A6068, 0x4A4F56, STEEL, BRONZE, 0x24272C, 0xB47CFF, GRAPHITE, 0xE4CCFF};

	private static final class Face {
		final float[] p = new float[12], w = new float[12];
		float nx, ny, nz, depth, bias, opacity = 1;
		int rgb, color;
		/** glows — светится; alien — не крутится с кораблём, а смотрит на игрока. */
		boolean glows, alien;
	}

	private final Face[] faces;
	private final Face[] order;
	private final BodyRig.Kit kit;
	private final boolean cape;
	private final float size, body, seed;
	private final float[] capeCorners = new float[40];

	// на время одного кадра
	private RoboScene.Out out;
	private float ox, oy, oz, alpha;

	UfoScene(boolean slim, boolean cape, float body, float size, int seed) {
		this.size = size;
		this.body = body;
		this.cape = cape;
		this.seed = (seed & 0xFFFF) * 0.013f;
		kit = new BodyRig.Kit(slim, false, false, false, false, false, false);
		faces = hull();
		order = new Face[faces.length];
	}

	// ---------- тело ----------

	/** Настоящий скин и плащ: стоит, потом поднимается, крутится, дёргается и втягивается в корабль. */
	void body(RoboScene.Out target, float t, float opacity) {
		if (t < 0 || t >= GONE) return;
		float u = clamp((t - LIFT) / (GONE - LIFT));
		float rise = 0.35f * u + 0.65f * u * u * u;
		// рывки: то проседает назад, то снова тянет вверх
		float jerk = (float) Math.sin(u * TAU * 4) * 0.16f * (float) Math.sin(u * Math.PI) * size;
		float y = rise * (HEIGHT - 1.4f) + jerk;
		float in = smooth((u - 0.8f) / 0.2f);
		float scale = 1 - 0.85f * in;
		float middle = 1.0f * size;
		// в конце сжимается к ядру
		float coreY = HEIGHT - 0.75f * size;
		float cy = y + middle + (coreY - y - middle) * in;
		float yaw = body + smooth(u) * 3.4f;
		float lean = (float) Math.sin(t * 2.3f) * 0.28f * smooth(u * 4);
		float cos = (float) Math.cos(lean), sin = (float) Math.sin(lean);
		int a = (int) (255 * clamp(opacity) * (1 - smooth((u - 0.92f) / 0.08f)));
		if (a <= 2) return;
		boolean lit = t > 0.75f;
		List<BodyRig.Quad> quads = BodyRig.struggle(kit, t, 0.45f * smooth((t - LIFT) / 0.3f), yaw, size);
		for (BodyRig.Quad q : quads) {
			if (q.tex() != BodyRig.SKIN) continue;
			int s = (int) (255 * q.shade());
			int color = a << 24 | s << 16 | s << 8 | s;
			float[] p = q.p();
			for (int i : new int[]{0, 3, 2, 1}) {
				int k = i * 5;
				vertex(target, false, p[k], p[k + 1], p[k + 2], p[k + 3], p[k + 4], middle, cy, scale, cos, sin, color, lit);
			}
		}
		if (!cape) return;
		cape(yaw, t);
		int color = a << 24 | 0xDDDDDD;
		for (int i = 0; i < 40; i += 5) {
			float[] c = capeCorners;
			vertex(target, true, c[i], c[i + 1], c[i + 2], c[i + 3], c[i + 4], middle, cy, scale, cos, sin, color, lit);
		}
	}

	private void vertex(RoboScene.Out target, boolean isCape, float x, float y, float z, float u, float v,
			float middle, float cy, float scale, float cos, float sin, int color, boolean lit) {
		float dy = (y - middle) * scale, dz = z * scale;
		target.skin(isCape, x * scale, cy + dy * cos - dz * sin, dy * sin + dz * cos, u, v, color, lit);
	}

	/** Плащ 10x16 за спиной (обе стороны), низ развевается при подъёме. */
	private void cape(float yaw, float t) {
		float gx = (float) Math.cos(yaw), gz = (float) Math.sin(yaw);
		float fly = smooth((t - LIFT) / 0.5f) * (3.5f + (float) Math.sin(t * 11) * 1.5f);
		float[][] at = {{5, 24, 1, 1}, {-5, 24, 11, 1}, {-5, 8, 11, 17}, {5, 8, 1, 17},
				{-5, 24, 12, 1}, {5, 24, 22, 1}, {5, 8, 22, 17}, {-5, 8, 12, 17}};
		for (int i = 0; i < 8; i++) {
			float z = -2.5f - (24 - at[i][1]) * 0.11f - (i < 4 ? 0.25f : 0) - (at[i][1] < 24 ? fly : 0);
			float x = at[i][0] * PX * size, zz = z * PX * size;
			capeCorners[i * 5] = gx * x - gz * zz;
			capeCorners[i * 5 + 1] = at[i][1] * PX * size;
			capeCorners[i * 5 + 2] = gz * x + gx * zz;
			capeCorners[i * 5 + 3] = at[i][2] / 64;
			capeCorners[i * 5 + 4] = at[i][3] / 32;
		}
	}

	// ---------- корабль, луч, частицы ----------

	/** x, y, z — ноги убитого относительно камеры. */
	void lights(RoboScene.Out target, float t, float x, float y, float z, int count, float glow, float opacity) {
		if (t < 0 || t >= LENGTH) return;
		out = target;
		ox = x;
		oy = y;
		oz = z;
		alpha = clamp(opacity);
		glow = clamp(glow);

		float appear = smooth(t / 0.5f);
		float away = clamp((t - LEAVE) / (LENGTH - LEAVE));
		float fade = appear * (1 - smooth((away - 0.75f) / 0.25f));
		float shipY = HEIGHT + (1 - appear) * (1 - appear) * 5 + (float) Math.sin(t * 3) * 0.08f * (1 - away)
				+ away * away * away * 45;
		float grow = size * (0.15f + 0.85f * appear) * (1 - 0.35f * away);
		float power = smooth((t - 0.5f) / 0.25f) * (1 - smooth((t - 3.38f) / 0.17f));
		float beam = smooth((t - 0.5f) / 0.15f) * (1 - smooth((t - GONE) / 0.3f));

		if (beam > 0) ground(t, beam, glow);
		if (beam > 0) beam(t, shipY - 0.7f * size, beam, glow);
		ship(t, shipY, grow, fade, power);
		lamps(t, shipY, grow, fade, power, glow);
		if (beam > 0) motes(t, shipY - 0.7f * size, beam, count);
		// вспышки: прибытие и «проглотил»
		float in = 1 - clamp(Math.abs(t - 0.22f) / 0.22f);
		if (in > 0) soft(0, shipY, 0, 4.5f * size * in, 0xC9A0FF, 0.5f * in * glow);
		float gulp = 1 - clamp(Math.abs(t - GONE) / 0.18f);
		if (gulp > 0) {
			soft(0, shipY - 0.75f * size, 0, 2.2f * size * gulp, 0xF4E8FF, 0.9f * gulp);
			ring(0, shipY - 0.8f * size, 0, (0.5f + 2.5f * clamp((t - GONE + 0.18f) / 0.36f)) * size, 0.06f * size, 0xD8B0FF, gulp);
		}
		if (away > 0) {
			for (int i = 0; i < count; i++) {
				float lag = rand(i, 1) * 0.25f;
				float k = clamp(away - lag);
				if (k <= 0) continue;
				double a = rand(i, 2) * TAU;
				float r = rand(i, 3) * 2.2f * size;
				soft((float) Math.cos(a) * r, HEIGHT + k * k * k * 45 - 1 - rand(i, 4) * 2, (float) Math.sin(a) * r,
						0.09f * size, i % 2 == 0 ? 0xB978FF : 0xFFFFFF, fade * (1 - k));
			}
		}
		out = null;
	}

	private static Face[] hull() {
		List<Face> list = new ArrayList<>(1700);
		// корпус: панели, швы, окна по ободу, прорези в днище
		for (int r = 0; r < PROFILE.length - 1; r++) {
			for (int i = 0; i < AROUND; i++) {
				int rgb = BANDS[r];
				boolean glows = r == 13 || r == 15;
				if (!glows && r >= 2) {
					if (i % 8 == 0) rgb = shade(rgb, 0.62f);
					else if ((i / 8 + r) % 2 == 0) rgb = shade(rgb, 0.90f);
				}
				if (r == 6) {
					// ряд окон: тёплый свет в тёмных рамах
					boolean window = i % 4 == 1 || i % 4 == 2;
					rgb = window ? 0xFFE58C : GRAPHITE;
					glows = window;
				}
				if ((r == 9 && i % 8 == 4) || (r == 10 && i % 4 == 2)) {
					rgb = 0xA95CFF;
					glows = true;
				}
				Face f = patch(list, PROFILE[r], PROFILE[r + 1], i, AROUND, 0, 0, 0, 1, 1);
				f.rgb = rgb;
				f.glows = glows;
			}
		}
		// заклёпки-иллюминаторы на верхней палубе
		for (int k = 0; k < 12; k++) {
			double a = TAU * (k + 0.5) / 12;
			float x = (float) Math.cos(a) * 2.18f, z = (float) Math.sin(a) * 2.18f;
			bump(list, x, 0.29f, z, 0.23f, 0.08f, 10, BRONZE, false, 0.30f);
			bump(list, x, 0.33f, z, 0.15f, 0.11f, 10, k % 2 == 0 ? 0xB47CFF : 0xF2F6FF, true, 0.38f);
		}
		// три шара под днищем, как на классических снимках
		for (int k = 0; k < 3; k++) {
			double a = TAU * k / 3 + 0.5;
			float x = (float) Math.cos(a) * 1.85f, z = (float) Math.sin(a) * 1.85f;
			bump(list, x, -0.36f, z, 0.56f, -0.14f, 14, BRONZE, false, 0.35f);
			bump(list, x, -0.45f, z, 0.43f, -0.46f, 14, STEEL, false, 0.45f);
			bump(list, x, -0.86f, z, 0.14f, -0.12f, 10, 0xD7B0FF, true, 0.60f);
		}
		// зубцы вокруг излучателя
		for (int k = 0; k < 10; k++) {
			double a = TAU * k / 10;
			bump(list, (float) Math.cos(a) * 1.05f, -0.52f, (float) Math.sin(a) * 1.05f, 0.11f, -0.24f, 6,
					CHROME, false, 0.35f);
		}
		// пришелец в кабине
		alien(list, 0, 0.57f, 0, 0.30f, 0.34f, 0x6E7688, 0.05f);
		alien(list, 0, 0.84f, 0, 0.17f, 0.16f, 0x8FD06A, 0.10f);
		ball(list, 0, 1.17f, 0, 0.36f, 0.30f, 0x9BE074, 0.15f);
		ball(list, -0.15f, 1.18f, 0.29f, 0.12f, 0.09f, 0x07090C, 0.35f);
		ball(list, 0.15f, 1.18f, 0.29f, 0.12f, 0.09f, 0x07090C, 0.35f);
		ball(list, -0.18f, 1.22f, 0.40f, 0.027f, 0.027f, 0xFFFFFF, 0.45f);
		ball(list, 0.12f, 1.22f, 0.40f, 0.027f, 0.027f, 0xFFFFFF, 0.45f);
		// стеклянный купол с переплётом
		int around = 24, rows = 6;
		for (int r = 0; r < rows; r++) {
			double a = Math.PI / 2 * (1 - (double) r / rows), b = Math.PI / 2 * (1 - (double) (r + 1) / rows);
			float[] high = {(float) Math.cos(a) * 1.22f, 0.60f + (float) Math.sin(a) * 1.08f};
			float[] low = {(float) Math.cos(b) * 1.22f, 0.60f + (float) Math.sin(b) * 1.08f};
			for (int i = 0; i < around; i++) {
				Face f = patch(list, high, low, i, around, 0, 0, 0, 1, 1);
				// блик слева сверху
				boolean shine = (i == 3 || i == 4) && r >= 2 && r <= 3;
				f.rgb = shine ? 0xDDE6EE : 0x131B24;
				f.opacity = shine ? 0.45f : r == rows - 1 ? 0.70f : 0.42f;
				f.bias = 0.25f;
			}
		}
		// антенна с огоньком
		float[][] mast = {{0.035f, 2.12f}, {0.06f, 1.66f}};
		for (int i = 0; i < 6; i++) patch(list, mast[0], mast[1], i, 6, 0, 0, 0, 1, 1).rgb = CHROME;
		bump(list, 0, 2.14f, 0, 0.12f, 0.12f, 8, 0xFF5040, true, 0.2f);
		bump(list, 0, 2.14f, 0, 0.12f, -0.12f, 8, 0xFF5040, true, 0.2f);
		return list.toArray(new Face[0]);
	}

	/** Кусок поверхности вращения вокруг (cx, cy, cz); high и low — {радиус, высота} сверху и снизу. */
	private static Face patch(List<Face> list, float[] high, float[] low, int i, int around,
			float cx, float cy, float cz, float wide, float tall) {
		Face f = new Face();
		double a = TAU * i / around, b = TAU * (i + 1) / around, mid = (a + b) / 2;
		double[][] v = {{a, high[0], high[1]}, {b, high[0], high[1]}, {b, low[0], low[1]}, {a, low[0], low[1]}};
		for (int k = 0; k < 4; k++) {
			f.p[k * 3] = cx + (float) (Math.cos(v[k][0]) * v[k][1]) * wide;
			f.p[k * 3 + 1] = cy + (float) v[k][2] * tall;
			f.p[k * 3 + 2] = cz + (float) (Math.sin(v[k][0]) * v[k][1]) * wide;
		}
		float out = (high[1] - low[1]) * tall, up = (low[0] - high[0]) * wide;
		float len = (float) Math.max(1.0e-6, Math.hypot(out, up));
		f.nx = (float) Math.cos(mid) * out / len;
		f.ny = up / len;
		f.nz = (float) Math.sin(mid) * out / len;
		list.add(f);
		return f;
	}

	/** Половина шара: tall больше нуля — выпуклость вверх, меньше — вниз. */
	private static void bump(List<Face> list, float x, float y, float z, float r, float tall, int around,
			int rgb, boolean glows, float bias) {
		int rows = 4;
		for (int row = 0; row < rows; row++) {
			double a = Math.PI / 2 * row / rows, b = Math.PI / 2 * (row + 1) / rows;
			float[] one = {(float) Math.sin(a) * r, (float) Math.cos(a) * tall};
			float[] two = {(float) Math.sin(b) * r, (float) Math.cos(b) * tall};
			for (int i = 0; i < around; i++) {
				// сверху вниз: у нижней половины порядок обратный
				Face f = patch(list, tall > 0 ? one : two, tall > 0 ? two : one, i, around, x, y, z, 1, 1);
				f.rgb = rgb;
				f.glows = glows;
				f.bias = bias;
			}
		}
	}

	/** Целый шар (голова и глаза пришельца). */
	private static void ball(List<Face> list, float x, float y, float z, float r, float tall, int rgb, float bias) {
		int from = list.size();
		bump(list, x, y, z, r, tall, 10, rgb, false, bias);
		bump(list, x, y, z, r, -tall, 10, rgb, false, bias);
		for (Face f : list.subList(from, list.size())) f.alien = true;
	}

	/** Туловище и шея пришельца. */
	private static void alien(List<Face> list, float x, float y, float z, float r, float high, int rgb, float bias) {
		float[] top = {r * 0.55f, high}, bottom = {r, 0};
		for (int i = 0; i < 10; i++) {
			Face f = patch(list, top, bottom, i, 10, x, y, z, 1, 1);
			f.rgb = rgb;
			f.bias = bias;
			f.alien = true;
		}
	}

	private void ship(float t, float y, float scale, float fade, float power) {
		if (fade < 0.02f) return;
		float spin = t * 0.7f;
		float cos = (float) Math.cos(spin), sin = (float) Math.sin(spin);
		// пришелец повёрнут лицом к камере
		float far = (float) Math.max(1.0e-4, Math.hypot(ox, oz));
		float lookCos = -oz / far, lookSin = ox / far;
		int n = 0;
		for (Face f : faces) {
			float c1 = f.alien ? lookCos : cos, s1 = f.alien ? lookSin : sin;
			float mx = 0, my = 0, mz = 0;
			for (int i = 0; i < 12; i += 3) {
				float a = f.p[i] * scale, c = f.p[i + 2] * scale;
				f.w[i] = a * c1 - c * s1;
				f.w[i + 1] = y + f.p[i + 1] * scale;
				f.w[i + 2] = a * s1 + c * c1;
				mx += f.w[i] / 4;
				my += f.w[i + 1] / 4;
				mz += f.w[i + 2] / 4;
			}
			float nx = f.nx * c1 - f.nz * s1, nz = f.nx * s1 + f.nz * c1;
			float vx = ox + mx, vy = oy + my, vz = oz + mz;
			float dist = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
			float facing = -(nx * vx + f.ny * vy + nz * vz) / Math.max(1.0e-4f, dist);
			if (facing <= 0) continue;
			int rgb = f.rgb;
			if (f.glows) {
				rgb = mix(0x2A2438, rgb, 0.25f + 0.75f * power);
			} else {
				float light = 0.62f + 0.45f * Math.max(0, nx * 0.4f + f.ny * 0.8f + nz * 0.45f);
				// металл: широкие отражения, которые остаются на месте, пока корабль крутится
				if (!f.alien) light *= 1 + 0.16f * (float) Math.sin(Math.atan2(nz, nx) * 3 + f.ny * 4);
				rgb = shade(rgb, light);
				// фиолетовый отсвет луча на днище
				if (f.ny < 0) rgb = mix(rgb, tint(0x8A4CFF), -f.ny * 0.05f * power);
			}
			// стекло плотнее по краям
			float a = f.opacity < 1 ? f.opacity + (1 - facing) * 0.3f : 1;
			// металл не перекрашиваем, только то, что светится
			f.color = (int) (255 * clamp(fade * a * alpha)) << 24 | (f.glows ? tint(rgb) : rgb);
			f.depth = dist - f.bias * scale;
			order[n++] = f;
		}
		// дальние грани раньше ближних
		Arrays.sort(order, 0, n, (a, b) -> Float.compare(b.depth, a.depth));
		for (int i = 0; i < n; i++) {
			float[] w = order[i].w;
			int c = order[i].color;
			quad(w[0], w[1], w[2], c, w[3], w[4], w[5], c, w[6], w[7], w[8], c, w[9], w[10], w[11], c);
		}
	}

	/** Огни по ободу бегают по кругу, под днищем — кольцо и ядро. */
	private void lamps(float t, float y, float scale, float fade, float power, float glow) {
		if (power <= 0 || fade < 0.02f) return;
		for (int i = 0; i < 12; i++) {
			double a = TAU * i / 12 + t * 0.7f;
			float blink = 0.55f + 0.45f * (float) Math.sin(t * 9 - i * 1.05f);
			float x = (float) Math.cos(a) * 2.62f * scale, z = (float) Math.sin(a) * 2.62f * scale;
			int rgb = i % 2 == 0 ? 0xB36BFF : 0xFFFFFF;
			soft(x, y - 0.30f * scale, z, 0.24f * scale, rgb, 0.40f * blink * power * fade * glow);
			soft(x, y - 0.28f * scale, z, 0.09f * scale, rgb, blink * power * fade);
		}
		ring(0, y - 0.70f * scale, 0, 0.72f * scale, 0.05f * scale, 0xC9A0FF, power * fade);
		float pulse = 1 + 0.12f * (float) Math.sin(t * 14);
		soft(0, y - 0.86f * scale, 0, 0.85f * scale * pulse, 0x8E3CFF, 0.35f * power * fade * glow);
		soft(0, y - 0.86f * scale, 0, 0.34f * scale * pulse, 0xFFFFFF, 0.8f * power * fade);
	}

	/** Радиус луча на доле k пути сверху вниз. */
	private float width(float k) {
		return (0.68f + 1.22f * k) * size;
	}

	/**
	 * Объёмный луч: три вложенных конуса со струями, яркие края, спирали энергии и кольца.
	 * Выстреливает из корабля вниз, а выключаясь, отрывается от земли.
	 */
	private void beam(float t, float top, float power, float glow) {
		float reach = smooth((t - 0.5f) / 0.35f), lift = smooth((t - GONE) / 0.3f);
		float end = reach * (1 - lift);
		if (end < 0.02f) return;
		float strength = power * (0.65f + 0.5f * glow) * (1 + 0.07f * (float) Math.sin(t * 31));
		int around = 36, steps = 14;
		float[] wide = {1, 0.64f, 0.26f};
		int[] colors = {0x7B2CFF, 0xB77BFF, 0xF6EEFF};
		float[] dense = {0.12f, 0.08f, 0.15f};
		for (int layer = 0; layer < 3; layer++) {
			for (int s = 0; s < steps; s++) {
				float k1 = end * s / steps, k2 = end * (s + 1) / steps;
				float y1 = top * (1 - k1), y2 = top * (1 - k2);
				float r1 = width(k1) * wide[layer], r2 = width(k2) * wide[layer];
				for (int i = 0; i < around; i++) {
					double a = TAU * i / around, b = TAU * (i + 1) / around;
					float ca = (float) Math.cos(a), sa = (float) Math.sin(a), cb = (float) Math.cos(b), sb = (float) Math.sin(b);
					quad(ca * r1, y1, sa * r1, shaft(colors[layer], dense[layer] * strength, a, k1, t, layer),
							cb * r1, y1, sb * r1, shaft(colors[layer], dense[layer] * strength, b, k1, t, layer),
							cb * r2, y2, sb * r2, shaft(colors[layer], dense[layer] * strength, b, k2, t, layer),
							ca * r2, y2, sa * r2, shaft(colors[layer], dense[layer] * strength, a, k2, t, layer));
				}
			}
		}
		// края конуса, как их видит камера: по ним читается объём
		float far = (float) Math.max(1.0e-4, Math.hypot(ox, oz));
		float ex = -oz / far, ez = ox / far;
		for (int side = -1; side <= 1; side += 2) {
			float x1 = ex * side * width(0), z1 = ez * side * width(0);
			float x2 = ex * side * width(end), z2 = ez * side * width(end);
			ribbon(x1, top, z1, x2, top * (1 - end), z2, 0.11f * size, 0x8E3CFF, 0.22f * strength);
			ribbon(x1, top, z1, x2, top * (1 - end), z2, 0.025f * size, 0xE2C8FF, 0.65f * strength);
		}
		// три спирали энергии закручиваются вверх
		int parts = 44;
		for (int arm = 0; arm < 3; arm++) {
			float px = 0, py = 0, pz = 0;
			for (int i = 0; i <= parts; i++) {
				float k = end * i / parts;
				double a = TAU * arm / 3 + k * 11 + t * 4.5;
				float r = width(k) * 0.80f;
				float x = (float) Math.cos(a) * r, y = top * (1 - k), z = (float) Math.sin(a) * r;
				if (i > 0) {
					float run = 0.35f + 0.65f * (float) Math.pow(0.5 + 0.5 * Math.sin(k * 18 + t * 10 + arm * 2), 2);
					ribbon(px, py, pz, x, y, z, 0.085f * size, 0x9440FF, 0.28f * run * power);
					ribbon(px, py, pz, x, y, z, 0.022f * size, 0xF1E2FF, 0.9f * run * power);
				}
				px = x;
				py = y;
				pz = z;
			}
		}
		// кольца: широкое свечение и тонкая яркая кромка
		for (int i = 0; i < 6; i++) {
			float k = 1 - (i / 6f + t * 0.7f) % 1;
			if (k > end) continue;
			float a = power * (float) Math.sin(k * Math.PI);
			ring(0, top * (1 - k), 0, width(k), 0.14f * size, 0x8A38FF, 0.20f * a);
			ring(0, top * (1 - k), 0, width(k), 0.025f * size, 0xE6D0FF, 0.75f * a);
		}
		// вспышка у излучателя и на конце луча, пока он летит вниз
		soft(0, top, 0, 1.1f * size, 0xA45CFF, 0.40f * power);
		soft(0, top - 0.05f, 0, 0.45f * size, 0xFFFFFF, 0.70f * power);
		if (reach < 1) soft(0, top * (1 - end), 0, width(end), 0xE8D4FF, 0.8f * power);
	}

	/** Цвет точки конуса: вертикальные струи вращаются, волны яркости бегут вверх. */
	private int shaft(int rgb, float a, double angle, float k, float t, int layer) {
		float streak = 0.5f + 0.5f * (float) Math.sin(angle * (6 + layer) + t * (layer == 1 ? -3.5f : 2.5f));
		float wave = 0.5f + 0.5f * (float) Math.sin(k * 24 + t * 11 + layer * 2);
		// к земле мягко тает
		return argb(rgb, a * (0.45f + 0.75f * streak * streak) * (0.72f + 0.4f * wave * wave) * (1 - 0.55f * k * k));
	}

	/** Где луч бьёт в землю: пятно, вихрь, ударная волна и пыль. */
	private void ground(float t, float power, float glow) {
		float hit = t - 0.85f;
		if (hit < 0) return;
		float a = power * smooth(hit / 0.15f);
		disc(0.02f, 3.4f * size, 0x6E28D8, 0.34f * a * (0.5f + 0.5f * glow));
		disc(0.03f, 1.9f * size, 0xA667FF, 0.35f * a);
		disc(0.04f, 0.9f * size, 0xF3E8FF, 0.55f * a);
		ring(0, 0.05f, 0, (1.9f + 0.07f * (float) Math.sin(t * 13)) * size, 0.06f * size, 0xD2AAFF, 0.9f * a);
		ring(0, 0.05f, 0, 2.35f * size, 0.02f * size, 0xB97CFF, 0.5f * a);
		// вихрь из пяти рукавов
		for (int arm = 0; arm < 5; arm++) {
			float px = 0, pz = 0;
			for (int i = 0; i <= 10; i++) {
				float k = i / 10f;
				double q = TAU * arm / 5 + t * 3 + k * 2.4;
				float r = (2.5f - 2.2f * k) * size;
				float x = (float) Math.cos(q) * r, z = (float) Math.sin(q) * r;
				if (i > 0) ribbon(px, 0.07f, pz, x, 0.07f, z, 0.05f * size * (0.3f + k), 0xC495FF, 0.55f * k * a);
				px = x;
				pz = z;
			}
		}
		// удар при касании и повторные волны
		float first = clamp(hit / 0.45f);
		ring(0, 0.08f, 0, (0.6f + 4.0f * first) * size, 0.18f * size * (1 - first), 0xEAD8FF, (1 - first) * power);
		float again = (t * 1.3f) % 1;
		ring(0, 0.06f, 0, (1.9f + 1.4f * again) * size, 0.04f * size, 0xA45CFF, 0.5f * (1 - again) * a);
	}

	/** Искры и пылинки, которые луч тянет вверх. */
	private void motes(float t, float top, float power, int count) {
		float reach = smooth((t - 0.75f) / 0.25f);
		for (int i = 0; i < count; i++) {
			float rise = (rand(i, 5) + t * (0.35f + 0.5f * rand(i, 6))) % 1;
			double a = rand(i, 7) * TAU + t * 2 + rise * 5;
			float r = width(1 - rise) * (0.15f + 0.8f * (float) Math.sqrt(rand(i, 8)));
			float x = (float) Math.cos(a) * r, z = (float) Math.sin(a) * r, y = top * rise;
			float bright = power * reach * (float) Math.sin(rise * Math.PI);
			int rgb = i % 3 == 0 ? 0xFFFFFF : 0xC591FF;
			// штрих: чем выше, тем быстрее
			float tail = (0.15f + 0.6f * rise) * size;
			ribbon(x, y - tail, z, x, y, z, 0.016f * size, rgb, 0.7f * bright);
			soft(x, y, z, (0.03f + 0.05f * rand(i, 9)) * size, rgb, bright);
		}
	}

	// ---------- фигуры и числа ----------

	private void disc(float y, float r, int rgb, float a) {
		int middle = argb(rgb, a), edge = tint(rgb);
		for (int i = 0; i < 32; i++) {
			double p = TAU * i / 32, q = TAU * (i + 1) / 32;
			quad(0, y, 0, middle, (float) Math.cos(p) * r, y, (float) Math.sin(p) * r, edge,
					(float) Math.cos(q) * r, y, (float) Math.sin(q) * r, edge, 0, y, 0, middle);
		}
	}

	private void ring(float x, float y, float z, float r, float half, int rgb, float a) {
		if (a * alpha < 0.01f) return;
		int c = argb(rgb, a);
		for (int i = 0; i < 32; i++) {
			double p = TAU * i / 32, q = TAU * (i + 1) / 32;
			float cp = (float) Math.cos(p), sp = (float) Math.sin(p), cq = (float) Math.cos(q), sq = (float) Math.sin(q);
			quad(x + cp * (r - half), y, z + sp * (r - half), c, x + cp * (r + half), y, z + sp * (r + half), c,
					x + cq * (r + half), y, z + sq * (r + half), c, x + cq * (r - half), y, z + sq * (r - half), c);
		}
	}

	/** Полоса от точки к точке, повёрнутая к камере. */
	private void ribbon(float x1, float y1, float z1, float x2, float y2, float z2, float half, int rgb, float a) {
		if (a * alpha < 0.01f) return;
		float dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
		float vx = ox + x1, vy = oy + y1, vz = oz + z1;
		float sx = dy * vz - dz * vy, sy = dz * vx - dx * vz, sz = dx * vy - dy * vx;
		float len = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
		if (len < 1.0e-6f) return;
		sx *= half / len;
		sy *= half / len;
		sz *= half / len;
		int c = argb(rgb, a);
		quad(x1 + sx, y1 + sy, z1 + sz, c, x2 + sx, y2 + sy, z2 + sz, c, x2 - sx, y2 - sy, z2 - sz, c,
				x1 - sx, y1 - sy, z1 - sz, c);
	}

	/** Мягкий круг лицом к камере. */
	private void soft(float x, float y, float z, float r, int rgb, float a) {
		if (a * alpha < 0.01f || r <= 0) return;
		float vx = ox + x, vy = oy + y, vz = oz + z;
		float flat = (float) Math.sqrt(vx * vx + vz * vz);
		float ax = flat < 1.0e-4f ? 1 : -vz / flat, az = flat < 1.0e-4f ? 0 : vx / flat;
		float ux = -az * vy, uy = az * vx - ax * vz, uz = ax * vy;
		float len = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
		if (len < 1.0e-4f) return;
		ux /= len;
		uy /= len;
		uz /= len;
		int sides = r > 0.15f ? 12 : 6;
		int middle = argb(rgb, a), edge = tint(rgb);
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
		return (int) (255 * clamp(a * alpha)) << 24 | tint(rgb);
	}

	/** Перекрашивает всё фиолетовое (луч, огни, отсвет) в выбранный цвет; металл не трогает. */
	private int tint(int rgb) {
		int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
		if (beamColor == 0 || r <= g || b <= g + 8) return rgb & 0xFFFFFF;
		return switch (beamColor) {
			case 1 -> (g + (r - g) / 8) << 16 | b << 8 | (g + (b - g) * 2 / 5);
			case 2 -> g << 16 | (g + (b - g) * 2 / 3) << 8 | b;
			default -> b << 16 | g << 8 | (g + (r - g) / 4);
		};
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

	private float rand(int i, int salt) {
		double v = Math.sin(i * 12.9898 + salt * 78.233 + seed) * 43758.5453;
		return (float) (v - Math.floor(v));
	}
}
