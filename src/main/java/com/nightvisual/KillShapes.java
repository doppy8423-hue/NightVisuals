package com.nightvisual;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;

/**
 * Рисунки Kill Effect. Частицы не хранятся объектами: место каждой вычисляется
 * из номера и времени, поэтому зависнуть им негде.
 */
final class KillShapes {
	/** Эффекты в меню. STYLES — их номера в сохранённых настройках, поэтому они не меняются. */
	static final String[] NAMES = {"Portal", "Lightning", "Energy Ring", "Ghost", "Black Hole", "Knees Fall", "Abyss"};
	static final int[] STYLES = {2, 3, 5, 8, 9, 10, 11};
	static final int GHOST = 8, BLACK_HOLE = 9, FALL = 10, ABYSS = 11;
	/** Виды призрака. */
	static final int TINTED = 0, WHITE = 1, COSMIC = 2;
	private static final double TAU = Math.PI * 2;

	/** Место эффекта в меню; у убранного эффекта из старых настроек — -1. */
	static int menuIndex(int style) {
		for (int i = 0; i < STYLES.length; i++) {
			if (STYLES[i] == style) return i;
		}
		return -1;
	}

	/** Настройки и цвета одного кадра. */
	record Look(int style, int ghost, float size, float speed, int count, float glow, float alpha, int c1, int c2, int c3) {}

	private static VertexConsumer out;
	private static Matrix4f m;
	private static Look look;
	private static float fade, flow;
	private static int seed;
	// место эффекта относительно камеры: нужно, чтобы поворачивать частицы к глазам
	private static float ox, oy, oz;
	private static float rx, rz, ux, uy, uz;

	/**
	 * @param life доля прожитого 0..1, seconds — возраст в секундах,
	 * @param facing куда смотрел игрок в момент убийства (для портала)
	 */
	static void draw(VertexConsumer target, Matrix4f matrix, Look settings, float x, float y, float z,
			float life, float seconds, float facing, int effectSeed) {
		if (life < 0 || life >= 1) return;
		out = target;
		m = matrix;
		look = settings;
		ox = x;
		oy = y;
		oz = z;
		seed = effectSeed;
		fade = Math.min(1, life / 0.08f) * Math.min(1, (1 - life) / 0.35f) * look.alpha();
		flow = seconds * 0.35f;
		float s = seconds * look.speed();
		switch (look.style()) {
			case 2 -> portal(s, life, facing);
			case 3 -> lightning(s, seconds);
			case 5 -> ring(s);
			case BLACK_HOLE -> blackHole(s, life, facing);
			case ABYSS -> {
				gx = (float) Math.cos(facing);
				gz = (float) Math.sin(facing);
				abyss(life);
			}
			default -> ghost(s, life, facing);
		}
		out = null;
		m = null;
	}

	// ---------- варианты ----------



	private static void portal(float s, float life, float facing) {
		float size = look.size();
		float open = Math.min(1, life / 0.2f) * Math.min(1, (1 - life) / 0.3f);
		open = open * open * (3 - 2 * open);
		float r = 1.05f * size * open;
		if (r < 0.02f) return;
		// плоскость портала стоит лицом к тому, кто убил
		float ax = (float) Math.cos(facing), az = (float) Math.sin(facing);
		float cy = 1.05f * size;
		int parts = 48;
		int dark = alpha(Ui.mix(look.c1(), 0x000000, 0.75f), 0.85f), rim = alpha(look.c2(), 0.3f);
		for (int i = 0; i < parts; i++) {
			double p = TAU * i / parts, q = TAU * (i + 1) / parts;
			float pc = (float) Math.cos(p) * r * 0.7f, qc = (float) Math.cos(q) * r * 0.7f;
			quad(0, cy, 0, dark, ax * pc, cy + (float) Math.sin(p) * r, az * pc, rim,
					ax * qc, cy + (float) Math.sin(q) * r, az * qc, rim, 0, cy, 0, dark);
		}
		for (int ring = 0; ring < 2; ring++) {
			float rr = r * (ring == 0 ? 1 : 1.13f);
			for (int i = 0; i < parts; i++) {
				double p = TAU * i / parts, q = TAU * (i + 1) / parts;
				float pc = (float) Math.cos(p) * rr * 0.7f, qc = (float) Math.cos(q) * rr * 0.7f;
				int color = palette((float) i / parts + ring * 0.5f);
				segment(ax * pc, cy + (float) Math.sin(p) * rr, az * pc, ax * qc, cy + (float) Math.sin(q) * rr, az * qc,
						(ring == 0 ? 0.035f : 0.012f) * size, color, 1, 1);
				if (ring == 0) dot(ax * pc, cy + (float) Math.sin(p) * rr, az * pc, 0.1f * size, color, 0.18f * look.glow());
			}
		}
		// закрученные рукава
		for (int arm = 0; arm < 4; arm++) {
			float px = 0, py = cy, pz = 0;
			for (int k = 1; k <= 14; k++) {
				float f = k / 14f;
				double a = TAU * arm / 4 + f * 3.4 - s * 3.5;
				float c = (float) Math.cos(a) * r * f * 0.66f;
				float nx = ax * c, ny = cy + (float) Math.sin(a) * r * f * 0.95f, nz = az * c;
				segment(px, py, pz, nx, ny, nz, 0.018f * size * f, palette(arm * 0.25f + f * 0.4f), 0.3f, 0.9f);
				px = nx;
				py = ny;
				pz = nz;
			}
		}
		// искры, которые затягивает внутрь
		for (int i = 0; i < look.count(); i++) {
			float f = 1 - (rand(i, 1) + s * 0.6f) % 1;
			double a = rand(i, 2) * TAU - s * 2.5 - (1 - f) * 3;
			float c = (float) Math.cos(a) * r * 1.5f * f * 0.7f;
			dot(ax * c, cy + (float) Math.sin(a) * r * 1.5f * f, az * c, 0.028f * size,
					i % 4 == 0 ? white(i) : palette(rand(i, 3)), 1 - f * 0.6f);
		}
	}

	private static void lightning(float s, float seconds) {
		float size = look.size();
		int bolts = Math.max(3, Math.min(9, look.count() / 8 + 2));
		// разряды меняют форму 16 раз в секунду
		int frame = (int) (seconds * 16 * look.speed());
		float strike = (float) Math.exp(-s * 3);
		bolt(0, 4.2f * size, 0, 0, 0.05f, 0, 0.05f * size * (0.4f + strike), 0.35f * size, frame, 100, palette(0));
		for (int i = 0; i < bolts; i++) {
			double a = rand(i + frame * 31, 1) * TAU;
			float r = size * (0.4f + 1.3f * (1 - (float) Math.exp(-s * 2.5f)) * (0.5f + rand(i, 2)));
			float high = size * (0.3f + 1.7f * rand(i + frame * 17, 3));
			bolt(0, 1, 0, (float) Math.cos(a) * r, high * 0.6f, (float) Math.sin(a) * r, 0.022f * size, 0.22f * size,
					frame, i, palette(rand(i, 4)));
		}
		dot(0, 1, 0, size * (0.35f + 0.8f * strike), palette(0.3f), 0.35f + 0.5f * strike);
		for (int i = 0; i < look.count(); i++) {
			double a = rand(i, 5) * TAU;
			float t = (rand(i, 6) + s * 1.1f) % 1;
			float r = size * (0.2f + 1.5f * t);
			dot((float) Math.cos(a) * r, 0.1f + rand(i, 7) * 1.6f, (float) Math.sin(a) * r, 0.022f * size, white(i), 1 - t);
		}
	}

	private static void bolt(float x1, float y1, float z1, float x2, float y2, float z2, float half, float jag,
			int frame, int id, int color) {
		float px = x1, py = y1, pz = z1;
		int parts = 10;
		for (int k = 1; k <= parts; k++) {
			float f = k / (float) parts;
			float shake = k == parts ? 0 : jag;
			int n = frame * 97 + id * 13 + k;
			float nx = x1 + (x2 - x1) * f + (rand(n, 8) - 0.5f) * shake * 2;
			float ny = y1 + (y2 - y1) * f + (rand(n, 9) - 0.5f) * shake;
			float nz = z1 + (z2 - z1) * f + (rand(n, 10) - 0.5f) * shake * 2;
			segment(px, py, pz, nx, ny, nz, half * 3, color, 0.3f * look.glow(), 0.3f * look.glow());
			segment(px, py, pz, nx, ny, nz, half, Ui.mix(color, 0xFFFFFF, 0.7f) & 0xFFFFFF, 1, 1);
			px = nx;
			py = ny;
			pz = nz;
		}
	}


	private static void ring(float s) {
		float size = look.size();
		for (int wave = 0; wave < 3; wave++) {
			float t = s * 0.9f - wave * 0.22f;
			if (t <= 0 || t >= 1.3f) continue;
			float grow = 1 - (float) Math.pow(1 - Math.min(1, t), 3);
			float r = size * (3.2f - wave * 0.6f) * grow;
			float power = Math.max(0, 1 - t / 1.3f);
			float y = 0.06f + wave * 0.02f + (wave == 2 ? 1 : 0);
			flat(y, r - 0.45f * size, r, 0, 0.55f * power, wave);
			flat(y, r, r + 0.05f * size, power, power, wave);
			flat(y, r + 0.05f * size, r + 0.3f * size * look.glow(), 0.5f * power * look.glow(), 0, wave);
		}
		// световой столб в центре
		float power = (float) Math.exp(-s * 2.2f);
		segment(0, 0, 0, 0, 3.5f * size, 0, 0.16f * size, palette(0.2f), power * 0.8f, 0);
		segment(0, 0, 0, 0, 2.8f * size, 0, 0.05f * size, white(0), power, 0);
		for (int i = 0; i < look.count(); i++) {
			double a = TAU * i / look.count() + rand(i, 1);
			float r = size * 3.2f * (1 - (float) Math.exp(-s * 2.2f)) * (0.75f + 0.3f * rand(i, 2));
			float y = 0.1f + rand(i, 3) * s * 1.1f;
			dot((float) Math.cos(a) * r, y, (float) Math.sin(a) * r, 0.035f * size, palette((float) i / look.count()), 1);
		}
	}

	private static void flat(float y, float inner, float outer, float innerAlpha, float outerAlpha, int wave) {
		inner = Math.max(0, inner);
		if (outer <= inner) return;
		int parts = 56;
		for (int i = 0; i < parts; i++) {
			double p = TAU * i / parts, q = TAU * (i + 1) / parts;
			int a = palette((float) i / parts + wave * 0.33f), b = palette((float) (i + 1) / parts + wave * 0.33f);
			float pc = (float) Math.cos(p), ps = (float) Math.sin(p), qc = (float) Math.cos(q), qs = (float) Math.sin(q);
			quad(pc * inner, y, ps * inner, alpha(a, innerAlpha), pc * outer, y, ps * outer, alpha(a, outerAlpha),
					qc * outer, y, qs * outer, alpha(b, outerAlpha), qc * inner, y, qs * inner, alpha(b, innerAlpha));
		}
	}



	// ---------- призрак ----------

	// оси фигуры: вбок и вперёд, и насколько она поднялась
	private static float gx, gz, lift, unit;

	/** Полупрозрачный силуэт игрока, который медленно улетает вверх. yaw — куда он смотрел, в радианах. */
	private static void ghost(float s, float life, float yaw) {
		float size = look.size();
		// пиксель скина: игрок ростом 1.8 блока — это 32 пикселя
		unit = 1.8f / 32 * size;
		gx = (float) Math.cos(yaw);
		gz = (float) Math.sin(yaw);
		float rise = life * life * (3 - 2 * life);
		lift = rise * 2.6f * look.speed() + life * 0.4f;
		float sway = (float) Math.sin(s * 2.6f) * 0.06f;
		// руки плавно расходятся в стороны
		float spread = 0.12f + 0.75f * Math.min(1, life * 1.8f);
		boolean white = look.ghost() == WHITE, cosmic = look.ghost() == COSMIC;
		// белый призрак от темы не зависит, у остальных части тела разных цветов
		int body = white ? 0xF2F5FF : palette(0), legs = white ? 0xF2F5FF : palette(0.33f),
				arms = white ? 0xF2F5FF : palette(0.66f);

		face(0, lift + 0.9f * size, 0);
		soft(0, lift + 0.95f * size, 0, 1.25f * size, alpha(body, 0.22f * look.glow()));
		figure(s, sway, spread);
		if (cosmic) {
			// туманности внутри силуэта
			for (int i = 0; i < 7; i++) {
				double a = rand(i, 20) * TAU + s * (i % 2 == 0 ? 0.8 : -0.6);
				float r = size * (0.08f + 0.3f * rand(i, 21));
				face(0, lift + 1.0f * size, 0);
				soft((float) Math.cos(a) * r, lift + (0.45f + 1.2f * rand(i, 22)) * size, (float) Math.sin(a) * r,
						size * (0.25f + 0.2f * rand(i, 23)), alpha(palette(rand(i, 24)), 0.2f));
			}
			// две орбиты с планетками
			for (int k = 0; k < 2; k++) {
				float radius = size * (0.62f + 0.16f * k), tilt = k == 0 ? 0.35f : -0.45f, high = lift + 1.0f * size;
				for (int i = 0; i < 32; i++) {
					double p = TAU * i / 32, q = TAU * (i + 1) / 32;
					segment((float) Math.cos(p) * radius, high + (float) Math.sin(p) * radius * tilt, (float) Math.sin(p) * radius,
							(float) Math.cos(q) * radius, high + (float) Math.sin(q) * radius * tilt, (float) Math.sin(q) * radius,
							0.006f * size, palette(k * 0.5f), 0.45f, 0.45f);
				}
				double at = s * (k == 0 ? 2.4 : -1.9) + k * 2;
				dot((float) Math.cos(at) * radius, high + (float) Math.sin(at) * radius * tilt, (float) Math.sin(at) * radius,
						0.045f * size, white(k), 1);
			}
		}
		// нимб над головой
		float top = lift + 35.5f * unit;
		for (int i = 0; i < 24; i++) {
			double p = TAU * i / 24, q = TAU * (i + 1) / 24;
			segment((float) Math.cos(p) * 5 * unit + gx * sway, top, (float) Math.sin(p) * 5 * unit + gz * sway,
					(float) Math.cos(q) * 5 * unit + gx * sway, top, (float) Math.sin(q) * 5 * unit + gz * sway,
					0.45f * unit, white ? 0xFFFFFF : white(i), 0.9f, 0.9f);
		}
		// немного искр, тянущихся следом
		for (int i = 0; i < look.count() / 3; i++) {
			float t = (rand(i, 1) + s * 0.5f) % 1;
			double a = rand(i, 2) * TAU + s;
			float r = size * (0.2f + 0.35f * rand(i, 3));
			dot((float) Math.cos(a) * r, lift + (1.2f - 1.7f * t) * size, (float) Math.sin(a) * r,
					0.014f * size, white ? 0xFFFFFF : white(i), (1 - t) * 0.8f);
		}
	}

	/** Сам силуэт игрока: голова, тело, руки, ноги и глаза. */
	private static void figure(float s, float sway, float spread) {
		boolean white = look.ghost() == WHITE, cosmic = look.ghost() == COSMIC;
		// белый призрак от темы не зависит, у остальных части тела разных цветов
		int body = white ? 0xF2F5FF : palette(0), legs = white ? 0xF2F5FF : palette(0.33f),
				arms = white ? 0xF2F5FF : palette(0.66f);

		// голова, тело
		box(-4, 4, 24, 32, 4, 0, 0, 0, sway, white ? 0xFFFFFF : palette(0.15f));
		box(-4, 4, 12, 24, 2, 0, 0, 0, sway, body);
		// руки вращаются вокруг плеч
		box(-8, -4, 12, 24, 2, -4, 22, -spread, sway, arms);
		box(4, 8, 12, 24, 2, 4, 22, spread, sway, arms);
		// ноги чуть болтаются
		float dangle = 0.08f + 0.05f * (float) Math.sin(s * 4);
		box(-4, -0.2f, 0, 12, 2, -2, 12, -dangle, sway, legs);
		box(0.2f, 4, 0, 12, 2, 2, 12, dangle, sway, legs);
		// глаза
		int eyes = white ? 0x6FB7FF : 0xFFFFFF;
		eye(-2.6f, -1, sway, eyes);
		eye(1, 2.6f, sway, eyes);
	}

	/** Точка фигуры в пикселях скина (x — вбок, y — вверх, z — вперёд) после поворота вокруг сустава. */
	private static float[] joint(float x, float y, float z, float px, float py, float angle, float sway) {
		float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
		float dx = x - px, dy = y - py;
		float side = (px + dx * cos - dy * sin) * unit + sway;
		float up = (py + dx * sin + dy * cos) * unit + lift;
		float front = z * unit;
		float[] p = {gx * side - gz * front, up, gz * side + gx * front};
		if (pull > 0) warp(p);
		return p;
	}

	// ---------- чёрная дыра ----------

	// насколько фигуру уже затянуло (0..1) и где дыра
	private static float pull, hx, hy, hz;

	/** Ближние к дыре точки уносит раньше: фигура вытягивается и закручивается. */
	private static void warp(float[] p) {
		float dx = p[0] - hx, dy = p[1] - hy, dz = p[2] - hz;
		float far = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) / (2.6f * look.size());
		float t = Math.max(0, Math.min(1, pull * 1.4f - Math.min(1, far) * 0.6f));
		t = t * t;
		// закрутка вокруг оси, направленной из дыры на фигуру и камеру
		float angle = t * 4.5f, cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
		float side = dx * gx + dz * gz, front = -dx * gz + dz * gx;
		float nside = side * cos - dy * sin, ny = side * sin + dy * cos;
		float left = 1 - t;
		p[0] = hx + (gx * nside - gz * front) * left;
		p[1] = hy + ny * left;
		p[2] = hz + (gz * nside + gx * front) * left;
	}

	private static void blackHole(float s, float life, float yaw) {
		float size = look.size();
		unit = 1.8f / 32 * size;
		gx = (float) Math.cos(yaw);
		gz = (float) Math.sin(yaw);
		lift = 0;
		// дыра появляется, растёт и в конце схлопывается
		fade = look.alpha() * Math.min(1, life / 0.06f) * Math.min(1, (1 - life) / 0.08f);
		float open = smooth(life / 0.18f) * (1 - smooth((life - 0.76f) / 0.1f));
		// за спиной, чуть выше и в стороне: так видно, как фигуру тянет
		hx = (gz * 1.1f + gx * 0.8f) * size;
		hz = (-gx * 1.1f + gz * 0.8f) * size;
		hy = 1.75f * size;
		float r = 0.55f * size * open * (1 + 0.04f * (float) Math.sin(s * 14));

		pull = Math.max(0, Math.min(1, (life - 0.14f) / 0.66f));
		if (pull < 1) {
			float whole = fade;
			fade *= 1 - smooth((pull - 0.85f) / 0.15f);
			figure(s, (float) Math.sin(s * 9) * 0.07f * pull, 0.12f + 1.6f * pull);
			fade = whole;
		}
		pull = 0;

		if (r > 0.01f) {
			face(hx, hy, hz);
			soft(hx, hy, hz, r * 2.6f, alpha(palette(0), 0.35f * look.glow()));
			disc(r, 0x030108);
			// кольца у самого края
			orbit(r * 1.04f, 1, 0.035f * size, 0, 1);
			orbit(r * 1.2f, 1, 0.012f * size, 0.33f, 0.7f);
			// сплюснутый диск вокруг
			orbit(r * 1.75f, 0.28f, 0.03f * size, 0.6f, 0.9f);
			orbit(r * 2.1f, 0.3f, 0.012f * size, 0.8f, 0.55f);
			// рукава, уходящие внутрь
			for (int arm = 0; arm < 5; arm++) {
				float[] last = null;
				for (int k = 0; k <= 12; k++) {
					float f = k / 12f;
					double a = TAU * arm / 5 + f * 3 + s * 5;
					float[] p = around(r * (2.3f - 1.3f * f), (float) a, 0.75f);
					if (last != null) segment(last[0], last[1], last[2], p[0], p[1], p[2], 0.014f * size * f,
							palette(arm * 0.2f + f * 0.3f), 0.1f, 0.8f * f);
					last = p;
				}
			}
		}
		// пыль, падающая по спирали
		for (int i = 0; i < look.count(); i++) {
			float f = (rand(i, 1) + s * 0.8f) % 1;
			float far = size * (0.5f + 1.9f * rand(i, 2)) * (1 - f);
			float[] p = around(far + r, (float) (rand(i, 3) * TAU + f * 5), 0.5f + 0.5f * rand(i, 4));
			dot(p[0], p[1], p[2], 0.022f * size, i % 3 == 0 ? white(i) : palette(rand(i, 5)), f * open);
		}
		// вспышка и волна, когда дыра схлопнулась
		float bang = (life - 0.82f) / 0.18f;
		if (bang > 0) {
			float grow = 1 - (1 - bang) * (1 - bang);
			face(hx, hy, hz);
			soft(hx, hy, hz, size * (0.3f + 1.4f * grow), alpha(white(0), (1 - bang) * 0.8f));
			orbit(size * 2.2f * grow, 1, 0.04f * size * (1 - bang), 0.2f, 1 - bang);
		}
	}

	private static float smooth(float t) {
		t = Math.max(0, Math.min(1, t));
		return t * t * (3 - 2 * t);
	}

	/** Точка вокруг дыры в плоскости, повёрнутой к камере; squash сплющивает по высоте. */
	private static float[] around(float radius, float angle, float squash) {
		face(hx, hy, hz);
		float a = (float) Math.cos(angle) * radius, b = (float) Math.sin(angle) * radius * squash;
		return new float[]{hx + rx * a + ux * b, hy + uy * b, hz + rz * a + uz * b};
	}

	private static void orbit(float radius, float squash, float half, float shift, float a) {
		float[] last = around(radius, 0, squash);
		for (int i = 1; i <= 40; i++) {
			float[] p = around(radius, (float) (TAU * i / 40), squash);
			segment(last[0], last[1], last[2], p[0], p[1], p[2], half, palette(shift + i / 40f), a, a);
			if (look.glow() > 0.01f) {
				segment(last[0], last[1], last[2], p[0], p[1], p[2], half * 3.5f, palette(shift + i / 40f),
						a * 0.22f * look.glow(), a * 0.22f * look.glow());
			}
			last = p;
		}
	}

	/** Чёрная середина: плотный круг; перед ним нужен face() для центра дыры. */
	private static void disc(float r, int rgb) {
		int color = alpha(rgb, 0.97f);
		for (int i = 0; i < 32; i++) {
			double p = TAU * i / 32, q = TAU * (i + 1) / 32;
			float pu = (float) Math.cos(p) * r, pv = (float) Math.sin(p) * r;
			float qu = (float) Math.cos(q) * r, qv = (float) Math.sin(q) * r;
			quad(hx, hy, hz, color, hx + rx * pu + ux * pv, hy + uy * pv, hz + rz * pu + uz * pv, color,
					hx + rx * qu + ux * qv, hy + uy * qv, hz + rz * qu + uz * qv, color, hx, hy, hz, color);
		}
	}

	private static void box(float x1, float x2, float y1, float y2, float deep, float px, float py, float angle,
			float sway, int color) {
		float[][] v = new float[8][];
		for (int i = 0; i < 8; i++) {
			v[i] = joint((i & 1) == 0 ? x1 : x2, (i & 2) == 0 ? y1 : y2, (i & 4) == 0 ? -deep : deep, px, py, angle, sway);
		}
		int[][] sides = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 4, 6, 2}, {1, 5, 7, 3}, {2, 3, 7, 6}, {0, 1, 5, 4}};
		// стороны разной яркости, чтобы был объём; ноги внизу растворяются
		float[] shade = {0.3f, 0.34f, 0.22f, 0.22f, 0.4f, 0.16f};
		for (int k = 0; k < 6; k++) {
			float[][] p = new float[4][];
			int[] c = new int[4];
			for (int j = 0; j < 4; j++) {
				int at = sides[k][j];
				p[j] = v[at];
				float thin = y1 == 0 && (at & 2) == 0 ? 0.15f : 1;
				// космический почти тёмный и плотный, чтобы на нём горели звёзды
				c[j] = look.ghost() == COSMIC
						? alpha(Ui.mix(color, 0x05021A, 0.85f - shade[k]) & 0xFFFFFF, (0.45f + shade[k]) * thin)
						: alpha(Ui.mix(color, 0xFFFFFF, shade[k]) & 0xFFFFFF, shade[k] * 1.25f * thin);
			}
			quad(p[0][0], p[0][1], p[0][2], c[0], p[1][0], p[1][1], p[1][2], c[1],
					p[2][0], p[2][1], p[2][2], c[2], p[3][0], p[3][1], p[3][2], c[3]);
		}
		if (look.ghost() == COSMIC) stars(x1, x2, y1, y2, deep, px, py, angle, sway);
		// мягкий светящийся контур
		if (look.glow() <= 0.01f) return;
		int[][] edges = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
		int light = Ui.mix(color, 0xFFFFFF, look.ghost() == COSMIC ? 0.15f : 0.5f) & 0xFFFFFF;
		for (int[] e : edges) {
			float[] a = v[e[0]], b = v[e[1]];
			float a1 = y1 == 0 && (e[0] & 2) == 0 ? 0 : 0.45f * look.glow();
			float a2 = y1 == 0 && (e[1] & 2) == 0 ? 0 : 0.45f * look.glow();
			segment(a[0], a[1], a[2], b[0], b[1], b[2], 0.22f * unit, light, a1, a2);
		}
	}

	/** Мерцающие звёзды внутри части тела. */
	private static void stars(float x1, float x2, float y1, float y2, float deep, float px, float py, float angle,
			float sway) {
		int part = (int) (x1 * 7 + y1 * 31) + 500;
		for (int i = 0; i < 9; i++) {
			int n = part * 16 + i;
			float x = x1 + (x2 - x1) * rand(n, 13), y = y1 + (y2 - y1) * rand(n, 14);
			float[] p = joint(x, y, deep * (rand(n, 18) * 2 - 1), px, py, angle, sway);
			float twinkle = 0.35f + 0.65f * (float) Math.abs(Math.sin(flow * 9 + rand(n, 15) * TAU));
			face(p[0], p[1], p[2]);
			soft(p[0], p[1], p[2], unit * (0.3f + 0.45f * rand(n, 16)), alpha(i % 3 == 0 ? palette(rand(n, 17)) : 0xFFFFFF, twinkle));
		}
	}

	private static void eye(float x1, float x2, float sway, int color) {
		float[] a = joint(x1, 27.5f, 4.15f, 0, 0, 0, sway), b = joint(x2, 27.5f, 4.15f, 0, 0, 0, sway);
		float[] c = joint(x2, 28.8f, 4.15f, 0, 0, 0, sway), d = joint(x1, 28.8f, 4.15f, 0, 0, 0, sway);
		int white = alpha(color, 0.95f);
		quad(a[0], a[1], a[2], white, b[0], b[1], b[2], white, c[0], c[1], c[2], white, d[0], d[1], d[2], white);
	}

	// ---------- бездна ----------

	/** Бездна: круг тьмы под ногами, тело рассыпается на кубики, щупальца утаскивают его вниз. */
	private static void abyss(float life) {
		float size = look.size(), t = life * 4.5f;
		fade = look.alpha() * Math.min(1, life / 0.03f) * Math.min(1, (1 - life) / 0.07f);
		float open = smooth(t / 0.4f) * (1 - smooth((t - 4.05f) / 0.45f));
		float radius = 1.7f * size * open;
		if (radius > 0.02f) abyssDisc(radius, t, size);
		// насколько щупальца утянули добычу вниз
		float drag = smooth((t - 2.3f) / 1.2f);
		abyssBody(t, drag, size);

		float grow = smooth((t - 0.7f) / 1.0f);
		if (grow <= 0.01f || open <= 0.01f) return;
		// после захвата щупальца ложатся на круг и гаснут
		float lie = smooth((t - 3.3f) / 0.6f), gone = 1 - smooth((t - 3.85f) / 0.35f);
		if (gone <= 0.01f) return;
		float grab = (1.3f - 1.22f * drag) * size;
		for (int arm = 0; arm < 8; arm++) {
			double a = TAU * arm / 8 + 0.25;
			float wave = (float) Math.sin(t * 5 + arm * 2.1f) * 0.08f * size;
			float sx = (float) Math.cos(a) * radius * 0.9f, sz = (float) Math.sin(a) * radius * 0.9f;
			float mx = (float) Math.cos(a + 0.15) * radius * 0.98f, mz = (float) Math.sin(a + 0.15) * radius * 0.98f;
			float my = ((2.25f - 1.5f * drag) * size + wave) * (1 - lie) + 0.04f;
			float ex = (float) Math.cos(a) * 0.36f * size, ez = (float) Math.sin(a) * 0.36f * size;
			float ey = grab * (1 - lie) + 0.04f;
			float[] last = {sx, 0.04f, sz};
			int parts = 22;
			for (int i = 1; i <= parts; i++) {
				float f = i / (float) parts * grow;
				float[] p;
				if (f <= 0.72f) {
					// дуга от края круга к телу
					float k = f / 0.72f, n = 1 - k;
					p = new float[]{n * n * sx + 2 * n * k * mx + k * k * ex, n * n * 0.04f + 2 * n * k * my + k * k * ey,
							n * n * sz + 2 * n * k * mz + k * k * ez};
				} else {
					// конец обвивает тело
					float k = (f - 0.72f) / 0.28f;
					double turn = a + k * 2.1;
					float r = (0.36f - 0.1f * k) * size;
					p = new float[]{(float) Math.cos(turn) * r, ey - 0.1f * size * k * (1 - lie), (float) Math.sin(turn) * r};
				}
				float thick = (0.085f - 0.068f * i / parts) * size;
				tentacle(last, p, thick, arm, i, gone);
				last = p;
			}
		}
		// светлые кольца там, где держат
		float hold = smooth((t - 1.6f) / 0.3f) * (1 - smooth((t - 3.2f) / 0.3f));
		if (hold > 0.01f) {
			for (int ring = 0; ring < 2; ring++) {
				float y = grab - ring * 0.14f * size, r = (0.4f - 0.03f * ring) * size;
				for (int i = 0; i < 28; i++) {
					double p = TAU * i / 28, q = TAU * (i + 1) / 28;
					segment((float) Math.cos(p) * r, y, (float) Math.sin(p) * r, (float) Math.cos(q) * r, y,
							(float) Math.sin(q) * r, 0.012f * size, white(ring), hold, hold);
				}
			}
		}
	}

	/** Кусок щупальца: тёмная середина и две светящиеся кромки. */
	private static void tentacle(float[] a, float[] b, float half, int arm, int i, float gone) {
		float dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2];
		float vx = ox + a[0], vy = oy + a[1], vz = oz + a[2];
		float sx = dy * vz - dz * vy, sy = dz * vx - dx * vz, sz = dx * vy - dy * vx;
		float length = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
		if (length < 1.0e-6f) return;
		sx *= half / length;
		sy *= half / length;
		sz *= half / length;
		segment(a[0], a[1], a[2], b[0], b[1], b[2], half, Ui.mix(look.c1(), 0x05020C, 0.86f) & 0xFFFFFF, 0.93f * gone, 0.93f * gone);
		int edge = Ui.mix(palette(arm * 0.125f), 0xFFFFFF, 0.35f) & 0xFFFFFF;
		for (int side = -1; side <= 1; side += 2) {
			segment(a[0] + sx * side, a[1] + sy * side, a[2] + sz * side, b[0] + sx * side, b[1] + sy * side,
					b[2] + sz * side, 0.009f * look.size(), edge, 0.95f * gone, 0.95f * gone);
			segment(a[0] + sx * side, a[1] + sy * side, a[2] + sz * side, b[0] + sx * side, b[1] + sy * side,
					b[2] + sz * side, 0.032f * look.size(), palette(arm * 0.125f), 0.22f * look.glow() * gone,
					0.22f * look.glow() * gone);
		}
		// насечки поперёк
		if (i % 3 == 0) segment(b[0] - sx, b[1] - sy, b[2] - sz, b[0] + sx, b[1] + sy, b[2] + sz, 0.006f * look.size(),
				edge, 0.55f * gone, 0.55f * gone);
	}

	private static void abyssDisc(float r, float t, float size) {
		int parts = 48;
		for (int i = 0; i < parts; i++) {
			double p = TAU * i / parts, q = TAU * (i + 1) / parts;
			float pc = (float) Math.cos(p), ps = (float) Math.sin(p), qc = (float) Math.cos(q), qs = (float) Math.sin(q);
			int a = palette((float) i / parts), b = palette((float) (i + 1) / parts);
			int black = alpha(0x020006, 0.96f);
			quad(0, 0.02f, 0, black, pc * r * 0.78f, 0.02f, ps * r * 0.78f, black, qc * r * 0.78f, 0.02f, qs * r * 0.78f, black,
					0, 0.02f, 0, black);
			// чернота переходит в свечение
			quad(pc * r * 0.78f, 0.02f, ps * r * 0.78f, black, pc * r, 0.02f, ps * r, alpha(a, 0.8f),
					qc * r, 0.02f, qs * r, alpha(b, 0.8f), qc * r * 0.78f, 0.02f, qs * r * 0.78f, black);
			float out = r * (1.2f + 0.25f * look.glow());
			quad(pc * r, 0.022f, ps * r, alpha(a, 0.8f), pc * out, 0.022f, ps * out, alpha(a, 0),
					qc * out, 0.022f, qs * out, alpha(b, 0), qc * r, 0.022f, qs * r, alpha(b, 0.8f));
		}
		// звёзды в глубине
		for (int i = 0; i < 20 + look.count(); i++) {
			double a = rand(i, 30) * TAU + t * (0.15 + 0.2 * rand(i, 31));
			float far = r * 0.88f * (float) Math.sqrt(rand(i, 32));
			float twinkle = 0.45f + 0.55f * (float) Math.abs(Math.sin(t * 3 + rand(i, 33) * TAU));
			dot((float) Math.cos(a) * far, 0.05f, (float) Math.sin(a) * far, (0.008f + 0.016f * rand(i, 34)) * size,
					white(i), twinkle * 0.8f);
		}
	}

	/** Силуэт игрока из квадратиков: сначала стоит, потом осыпается и уходит в круг. */
	private static void abyssBody(float t, float drag, float size) {
		float pixel = 1.8f / 32 * size;
		// голова, тело, две руки, две ноги: x1, x2, y1, y2, z1, z2 в пикселях скина
		float[][] parts = {{-4, 4, 24, 32, -4, 4}, {-4, 4, 12, 24, -2, 2}, {-8, -4, 12, 24, -2, 2}, {4, 8, 12, 24, -2, 2},
				{-4, 0, 0, 12, -2, 2}, {0, 4, 0, 12, -2, 2}};
		float appear = smooth(t / 0.3f);
		int n = 0;
		for (float[] part : parts) {
			for (float x = part[0] + 1; x < part[1]; x += 2) {
				for (float y = part[2] + 1; y < part[3]; y += 2) {
					for (float z = part[4] + 1; z < part[5]; z += 2) {
						n++;
						// каждый квадратик отрывается в своё время
						float gone = smooth((t - 2.2f - 1.0f * rand(n, 40)) / 0.5f);
						if (gone >= 1) continue;
						float px = x * pixel, py = y * pixel, pz = z * pixel;
						float cx = px * gx - pz * gz, cz = px * gz + pz * gx;
						float shake = 0.03f * size * smooth((t - 1.2f) / 1.5f);
						cx += (float) Math.sin(t * 9 + n) * shake;
						cz += (float) Math.cos(t * 8 + n * 1.7f) * shake;
						// часть уносится вверх, остальное тянет вниз
						boolean up = rand(n, 41) > 0.82f;
						float cy = py * (1 - 0.75f * drag) + (up ? gone * 1.3f * size : -gone * 0.8f * size);
						cy = Math.max(0.05f, cy);
						float half = pixel * (1.05f + 0.6f * rand(n, 42)) * (1 - 0.6f * gone);
						int color = Ui.mix(Ui.mix(look.c1(), 0x8FB4FF, 0.7f), 0xFFFFFF, 0.15f + 0.6f * rand(n, 43)) & 0xFFFFFF;
						square(cx, cy, cz, half, alpha(color, appear * (0.55f + 0.35f * rand(n, 44)) * (1 - gone)));
					}
				}
			}
		}
		if (drag < 0.9f) {
			float y = (1.0f - 0.7f * drag) * size;
			face(0, y, 0);
			soft(0, y, 0, 1.0f * size, alpha(0x9FB8FF, 0.22f * look.glow() * appear * (1 - drag)));
		}
	}

	/** Квадратик лицом к камере. */
	private static void square(float x, float y, float z, float half, int color) {
		face(x, y, z);
		float ax = rx * half, az = rz * half, bx = ux * half, by = uy * half, bz = uz * half;
		quad(x - ax - bx, y - by, z - az - bz, color, x + ax - bx, y - by, z + az - bz, color,
				x + ax + bx, y + by, z + az + bz, color, x - ax + bx, y + by, z - az + bz, color);
	}

	// ---------- цвета ----------

	/** Замкнутый переход по трём цветам, который медленно течёт со временем. */
	private static int palette(float at) {
		float t = at + flow;
		t = (t - (float) Math.floor(t)) * 3;
		float part = t - (float) Math.floor(t);
		return switch ((int) t) {
			case 0 -> Ui.mix(look.c1(), look.c2(), part);
			case 1 -> Ui.mix(look.c2(), look.c3(), part);
			default -> Ui.mix(look.c3(), look.c1(), part);
		} & 0xFFFFFF;
	}

	private static int white(int i) {
		return Ui.mix(palette(rand(i, 12)), 0xFFFFFF, 0.8f) & 0xFFFFFF;
	}

	private static int alpha(int rgb, float a) {
		return (int) (255 * Math.max(0, Math.min(1, a * fade))) << 24 | (rgb & 0xFFFFFF);
	}

	/** Число 0..1, всегда одно и то же для этого эффекта, номера и свойства. */
	private static float rand(int i, int salt) {
		int n = seed + i * 374761393 + salt * 668265263;
		n = (n ^ (n >>> 13)) * 1274126177;
		return ((n ^ (n >>> 16)) & 0xFFFFFF) / (float) 0x1000000;
	}

	// ---------- фигуры ----------

	/** Оси «вправо» и «вверх» для точки, чтобы плоская фигура смотрела на камеру. */
	private static void face(float x, float y, float z) {
		float vx = ox + x, vy = oy + y, vz = oz + z;
		float flat = (float) Math.sqrt(vx * vx + vz * vz);
		if (flat < 1.0e-4f) {
			rx = 1;
			rz = 0;
		} else {
			rx = -vz / flat;
			rz = vx / flat;
		}
		ux = -rz * vy;
		uy = rz * vx - rx * vz;
		uz = rx * vy;
		float length = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
		if (length < 1.0e-4f) {
			ux = 0;
			uy = 1;
			uz = 0;
		} else {
			ux /= length;
			uy /= length;
			uz /= length;
		}
	}

	/** Мягкий круг: плотный в середине, прозрачный по краю. */
	private static void soft(float x, float y, float z, float r, int color) {
		face(x, y, z);
		int edge = color & 0xFFFFFF;
		for (int i = 0; i < 10; i++) {
			double p = TAU * i / 10, q = TAU * (i + 1) / 10;
			float pu = (float) Math.cos(p) * r, pv = (float) Math.sin(p) * r;
			float qu = (float) Math.cos(q) * r, qv = (float) Math.sin(q) * r;
			quad(x, y, z, color, x + rx * pu + ux * pv, y + uy * pv, z + rz * pu + uz * pv, edge,
					x + rx * qu + ux * qv, y + uy * qv, z + rz * qu + uz * qv, edge, x, y, z, color);
		}
	}

	/** Светящаяся точка: яркое ядро и ореол по настройке свечения. */
	private static void dot(float x, float y, float z, float r, int color, float a) {
		if (a * fade < 0.01f) return;
		if (look.glow() > 0.01f) soft(x, y, z, r * (1.5f + 2 * look.glow()), alpha(color, 0.45f * a * look.glow()));
		soft(x, y, z, r * 1.3f, alpha(color, a));
	}


	/** Отрезок толщиной, повёрнутый к камере. */
	private static void segment(float x1, float y1, float z1, float x2, float y2, float z2, float half, int color,
			float a1, float a2) {
		float dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
		float vx = ox + x1, vy = oy + y1, vz = oz + z1;
		float sx = dy * vz - dz * vy, sy = dz * vx - dx * vz, sz = dx * vy - dy * vx;
		float length = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
		if (length < 1.0e-6f) return;
		sx *= half / length;
		sy *= half / length;
		sz *= half / length;
		int c1 = alpha(color, a1), c2 = alpha(color, a2);
		quad(x1 + sx, y1 + sy, z1 + sz, c1, x2 + sx, y2 + sy, z2 + sz, c2,
				x2 - sx, y2 - sy, z2 - sz, c2, x1 - sx, y1 - sy, z1 - sz, c1);
	}

	/** Четырёхугольник, видимый с обеих сторон. */
	private static void quad(float x1, float y1, float z1, int c1, float x2, float y2, float z2, int c2,
			float x3, float y3, float z3, int c3, float x4, float y4, float z4, int c4) {
		out.addVertex(m, x1, y1, z1).setColor(c1);
		out.addVertex(m, x2, y2, z2).setColor(c2);
		out.addVertex(m, x3, y3, z3).setColor(c3);
		out.addVertex(m, x4, y4, z4).setColor(c4);
		out.addVertex(m, x4, y4, z4).setColor(c4);
		out.addVertex(m, x3, y3, z3).setColor(c3);
		out.addVertex(m, x2, y2, z2).setColor(c2);
		out.addVertex(m, x1, y1, z1).setColor(c1);
	}
}
