package com.nightvisual;

/** Kill Effect «Meteor Shower»: раскалённая глыба падает на убитого, удар, кратер, трещины и дым. */
final class MeteorScene extends StageScene {
	private static final float[] CUES = {0.05f, 1.5f};
	private static final String[] SOUNDS = {"meteor_fall", "meteor_impact"};
	private static final float FALL = 0.5f, HIT = 1.5f, START = 10.5f, SIDE = 4.5f;
	private static final int STACKS = 18, SLICES = 28;

	/** Неровный камень: точки шара радиуса 1 с буграми и вмятинами, и жар в каждой грани. */
	private final float[][][] rock = new float[STACKS + 1][SLICES][3];
	private final float[][] heat = new float[STACKS][SLICES];
	private final float[] quad = new float[12];
	private final float sideX, sideZ;

	MeteorScene(boolean slim, boolean cape, float yaw, float size, int seed) {
		super(slim, cape, yaw, size, seed);
		// метеорит прилетает сбоку и чуть сзади
		sideX = (float) Math.cos(yaw);
		sideZ = (float) Math.sin(yaw);
		for (int i = 0; i <= STACKS; i++) {
			double lat = Math.PI * i / STACKS - Math.PI / 2;
			for (int j = 0; j < SLICES; j++) {
				double lon = TAU * j / SLICES;
				float x = (float) (Math.cos(lat) * Math.cos(lon)), y = (float) Math.sin(lat),
						z = (float) (Math.cos(lat) * Math.sin(lon));
				float r = 1 + 0.22f * noise(x * 1.9f, y * 1.9f, z * 1.9f) + 0.10f * noise(x * 4.3f, y * 4.3f, z * 4.3f)
						+ (i == 0 || i == STACKS ? 0 : (rand(i * 31 + j, 2) - 0.5f) * 0.12f);
				rock[i][j][0] = x * r;
				rock[i][j][1] = y * r;
				rock[i][j][2] = z * r;
			}
		}
		for (int i = 0; i < STACKS; i++) {
			for (int j = 0; j < SLICES; j++) {
				float[] p = rock[i][j];
				// жилы лавы там, где шум близок к нулю
				float v = Math.abs(noise(p[0] * 2.7f + 4, p[1] * 2.7f, p[2] * 2.7f));
				heat[i][j] = clamp(1 - v * 7.5f);
			}
		}
	}

	private float noise(float x, float y, float z) {
		return (float) (Math.sin(x * 1.7 + Math.sin(y * 2.3 + seed) * 1.4) * Math.sin(y * 1.9 + Math.sin(z * 1.6) * 1.7)
				* Math.sin(z * 2.1 + Math.sin(x * 1.5 + seed) * 1.2) * 1.6);
	}

	@Override
	float[] cues() {
		return CUES;
	}

	@Override
	String[] sounds() {
		return SOUNDS;
	}

	/** Стоит, прикрывается руками, а в момент удара исчезает во вспышке. */
	@Override
	void body(RoboScene.Out out, float t, float opacity) {
		if (t >= HIT + 0.06f) return;
		float scared = smooth((t - 0.6f) / 0.5f);
		int tint = mix(0xFFFFFF, 0xFFAA66, smooth((t - 1.05f) / 0.4f));
		player(out, t, 0.85f * scared, yaw0, 0, 0, 0, 1, -0.22f * scared, opacity, tint);
	}

	@Override
	void draw(float t, int count, float glow) {
		if (t < HIT) falling(t, count, glow);
		else impact(t, count, glow);
		shower(t);
	}

	private void falling(float t, int count, float glow) {
		float appear = smooth(t / FALL);
		float k = clamp((t - FALL) / (HIT - FALL));
		k = k * k * (0.4f + 0.6f * k);
		float r = 1.5f * size * (0.25f + 0.75f * appear);
		float y = START + (0.9f * size - START) * k, off = SIDE * (1 - k);
		float x = sideX * off, z = sideZ * off;
		// след: языки пламени и дым позади камня
		float speed = smooth((t - FALL) / 0.35f);
		float dx = sideX * SIDE, dy = START - 0.9f * size, dz = sideZ * SIDE;
		float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		dx /= len;
		dy /= len;
		dz /= len;
		float tail = (1.5f + 8.5f * speed) * size * appear;
		for (int i = 0; i < 16; i++) {
			float f = (i + 1) / 16f;
			float wob = (float) Math.sin(t * 19 + i * 1.7f) * 0.18f * f * size;
			float px = x + dx * tail * f + wob, py = y + dy * tail * f, pz = z + dz * tail * f - wob;
			if (f > 0.45f) soft(px, py, pz, r * (0.5f + f * 0.8f), 0x2B211E, 0.35f * (1.1f - f) * speed);
			soft(px, py, pz, r * (1.35f - f), 0xD9260B, 0.55f * (1 - f) * appear);
			soft(px, py, pz, r * (0.85f - 0.7f * f), 0xFF8A12, 0.75f * (1 - f) * appear);
		}
		for (int i = 0; i < 12; i++) {
			float a = (float) (TAU * i / 12);
			float sx = (float) Math.cos(a) * r * 0.8f, sz = (float) Math.sin(a) * r * 0.8f;
			float l = tail * (0.5f + 0.5f * rand(i, 3)) * (0.85f + 0.15f * (float) Math.sin(t * 25 + i));
			ribbon(x + sx, y, z + sz, x + sx * 0.3f + dx * l, y + dy * l, z + sz * 0.3f + dz * l,
					0.09f * size, i % 3 == 0 ? 0xFFD23A : 0xFF6A10, 0.55f * appear);
		}
		soft(x, y, z, r * 2.3f, 0xFF4A0A, 0.35f * appear * glow);
		rock(x, y, z, r, t * 3.1f, t * 1.7f, 1, 1);
		// жар спереди: камень горит о воздух
		soft(x - dx * r * 0.8f, y - dy * r * 0.8f, z - dz * r * 0.8f, r * 0.75f, 0xFFE27A, 0.55f * speed);
		for (int i = 0; i < count; i++) {
			float life = (rand(i, 4) + t * 2.2f) % 1;
			float spread = r * (0.4f + life);
			soft(x + dx * tail * life + (rand(i, 5) - 0.5f) * spread, y + dy * tail * life + (rand(i, 6) - 0.5f) * spread,
					z + dz * tail * life + (rand(i, 7) - 0.5f) * spread, 0.07f * size, i % 2 == 0 ? 0xFFC531 : 0xFF6A10,
					(1 - life) * speed);
		}
		// тень и отсвет там, куда он летит
		disc(0, 0.03f, 0, 2.5f * size * (1.3f - 0.3f * k), 0xFF3A00, 0.35f * k);
		ring(0, 0.05f, 0, (3.2f - 1.6f * k) * size, 0.25f * size, 0xFF7A18, 0.5f * appear);
	}

	private void impact(float t, int count, float glow) {
		float since = t - HIT;
		float gone = 1 - smooth((t - 3.0f) / 0.95f);
		// копоть и раскалённое пятно кратера
		disc(0, 0.02f, 0, 4.2f * size, 0x120A07, 0.85f * gone);
		disc(0, 0.03f, 0, 2.2f * size, 0xFF4A00, 0.7f * (1 - smooth((since - 0.3f) / 1.8f)) * gone);
		cracks(since, gone);
		// остаток метеорита в кратере
		rock(0, 0.25f * size - 0.5f * size * smooth((t - 3.1f) / 0.8f), 0, 1.05f * size, 0.5f, 0.3f,
				1 - 0.75f * smooth(since / 2), gone);
		// вывороченные камни по краю
		float pop = smooth(since / 0.15f);
		for (int i = 0; i < 14; i++) {
			double a = TAU * (i + rand(i, 8) * 0.6) / 14;
			float d = (1.9f + 0.4f * rand(i, 9)) * size;
			rock((float) Math.cos(a) * d, 0.12f * size * pop, (float) Math.sin(a) * d,
					(0.22f + 0.22f * rand(i, 10)) * size * pop, i * 1.3f, i * 0.7f, 0.35f * (1 - smooth(since)), gone);
		}
		// летящие обломки
		for (int i = 0; i < 18; i++) {
			double a = TAU * rand(i, 11);
			float v = 2.5f + 4.5f * rand(i, 12), up = 4 + 6 * rand(i, 13);
			float y = up * since - 7.5f * since * since;
			float stop = Math.min(since, up / 7.5f);
			if (y < 0) y = 0.08f;
			float x = (float) Math.cos(a) * v * stop * size, z = (float) Math.sin(a) * v * stop * size;
			float turn = stop * (5 + 6 * rand(i, 14));
			if (since < 1.1f) {
				soft(x, y, z, 0.3f * size, 0xFF6A10, 0.5f * (1 - since / 1.1f));
			}
			rock(x, y, z, (0.09f + 0.16f * rand(i, 15)) * size, turn, turn * 0.6f, 1 - smooth(since / 1.4f), gone);
		}
		// огненный шар
		float burn = 1 - smooth((since - 0.15f) / 0.85f);
		if (burn > 0) {
			float grow = 1 - (1 - clamp(since / 0.5f)) * (1 - clamp(since / 0.5f));
			for (int i = 0; i < 26; i++) {
				double a = TAU * rand(i, 16);
				float h = rand(i, 17);
				float d = (float) Math.sqrt(1 - h * h * 0.7f) * 2.9f * grow * size * (0.4f + 0.6f * rand(i, 18));
				float x = (float) Math.cos(a) * d, z = (float) Math.sin(a) * d, y = (0.4f + h * 3.4f * grow) * size;
				float rr = (0.6f + 0.8f * rand(i, 19)) * size * (0.5f + grow);
				soft(x, y, z, rr, 0xD62408, 0.6f * burn);
				soft(x, y, z, rr * 0.6f, 0xFF8312, 0.7f * burn * burn);
				if (i % 3 == 0) soft(x, y, z, rr * 0.32f, 0xFFE04A, 0.9f * burn * burn);
			}
		}
		// вспышка
		float flash = 1 - clamp(since / 0.22f);
		if (flash > 0) {
			soft(0, 1.2f * size, 0, 8 * size, 0xFFF2C0, 0.95f * flash);
			soft(0, 1.2f * size, 0, 3 * size, 0xFFFFFF, flash);
		}
		wave(since, glow);
		// дым столбом
		float smoke = smooth((since - 0.15f) / 0.5f) * gone;
		for (int i = 0; i < 20; i++) {
			float life = (rand(i, 20) + since * (0.25f + 0.2f * rand(i, 21))) % 1;
			double a = TAU * rand(i, 22);
			float d = (0.4f + 2.0f * rand(i, 23) + life) * size;
			soft((float) Math.cos(a) * d, (0.2f + 4.5f * life) * size, (float) Math.sin(a) * d,
					(0.5f + 1.1f * life) * size, i % 4 == 0 ? 0x4A3B35 : 0x221D1C, 0.5f * smoke * (1 - life));
		}
		for (int i = 0; i < count; i++) {
			float v = 2 + 6 * rand(i, 24), up = 2 + 7 * rand(i, 25);
			double a = TAU * rand(i, 26);
			float s = since * (0.7f + 0.3f * rand(i, 27));
			float x = (float) Math.cos(a) * v * s * size, z = (float) Math.sin(a) * v * s * size;
			float y = Math.max(0.05f, up * s - 4 * s * s);
			float fade = (1 - smooth((since - 0.5f - rand(i, 28)) / 0.9f)) * gone;
			ribbon(x, y, z, x * 0.93f, y - (up - 8 * s) * 0.05f, z * 0.93f, 0.02f * size, 0xFFB028, fade);
			soft(x, y, z, 0.06f * size, 0xFFE27A, fade);
		}
		// угли ещё тлеют
		for (int i = 0; i < 16; i++) {
			float life = (rand(i, 29) + since * 0.6f) % 1;
			soft((rand(i, 30) - 0.5f) * 4 * size, life * 2.2f * size, (rand(i, 31) - 0.5f) * 4 * size, 0.05f * size,
					0xFF7A18, (1 - life) * smooth(since / 0.6f) * gone);
		}
	}

	/** Ударная волна: кольца по земле и расходящийся купол. */
	private void wave(float since, float glow) {
		float k = clamp(since / 0.65f);
		if (k >= 1) return;
		float out = 1 - (1 - k) * (1 - k);
		float r = (0.5f + 8 * out) * size, a = (1 - k) * (0.6f + 0.4f * glow);
		ring(0, 0.12f, 0, r, 1.1f * size * (1 - k * 0.5f), 0xFFC04A, a);
		ring(0, 0.16f, 0, r * 0.78f, 0.5f * size, 0xFF5A0A, 0.8f * a);
		for (int row = 0; row < 5; row++) {
			float l1 = row * 0.28f, l2 = (row + 1) * 0.28f;
			float r1 = (float) Math.cos(l1) * r * 0.75f, r2 = (float) Math.cos(l2) * r * 0.75f;
			float y1 = (float) Math.sin(l1) * r * 0.45f, y2 = (float) Math.sin(l2) * r * 0.45f;
			int c1 = argb(0xFF9A2A, 0.22f * a * (1 - row * 0.18f)), c2 = argb(0xFF9A2A, 0.22f * a * (1 - (row + 1) * 0.18f));
			for (int i = 0; i < 32; i++) {
				double p = TAU * i / 32, q = TAU * (i + 1) / 32;
				float cp = (float) Math.cos(p), sp = (float) Math.sin(p), cq = (float) Math.cos(q), sq = (float) Math.sin(q);
				quad(cp * r1, y1, sp * r1, c1, cq * r1, y1, sq * r1, c1, cq * r2, y2, sq * r2, c2, cp * r2, y2, sp * r2, c2);
			}
		}
	}

	/** Ломаные раскалённые трещины от центра, с ответвлениями. */
	private void cracks(float since, float gone) {
		float grow = smooth(since / 0.45f);
		float hot = 1 - smooth((since - 0.6f) / 1.5f);
		int color = mix(0x8A1500, 0xFF9A18, hot);
		for (int i = 0; i < 9; i++) {
			double a = TAU * (i + rand(i, 32) * 0.5) / 9;
			float x = (float) Math.cos(a) * size, z = (float) Math.sin(a) * size;
			float full = (3.2f + 2.2f * rand(i, 33)) * grow;
			for (int s = 1; s <= 6; s++) {
				float part = clamp(full * 6 / 5.4f - (s - 1));
				if (part <= 0) break;
				double b = a + (rand(i * 7 + s, 34) - 0.5f) * 1.2;
				float nx = x + (float) Math.cos(b) * 0.7f * size * part, nz = z + (float) Math.sin(b) * 0.7f * size * part;
				float w = (0.13f - 0.017f * s) * size;
				ribbon(x, 0.05f, z, nx, 0.05f, nz, w * 2.6f, 0xFF4A00, 0.3f * hot * gone);
				ribbon(x, 0.06f, z, nx, 0.06f, nz, w, color, gone);
				if (s % 2 == 0) {
					double c = b + (s % 4 == 0 ? 1.0 : -1.0);
					ribbon(x, 0.055f, z, x + (float) Math.cos(c) * 0.6f * size * part, 0.055f,
							z + (float) Math.sin(c) * 0.6f * size * part, w * 0.6f, color, 0.85f * gone);
				}
				x = nx;
				z = nz;
			}
		}
	}

	/** Сам «дождь»: несколько мелких метеоров вокруг, главный — большой. */
	private void shower(float t) {
		for (int i = 0; i < 6; i++) {
			float start = 0.35f + i * 0.27f + rand(i, 35) * 0.15f;
			float k = (t - start) / 0.75f;
			if (k < 0 || k > 1.45f) continue;
			double a = TAU * rand(i, 36);
			float d = (4 + 3 * rand(i, 37)) * size;
			float gx = (float) Math.cos(a) * d, gz = (float) Math.sin(a) * d;
			if (k < 1) {
				float x = gx + sideX * 5 * (1 - k), y = 13 * (1 - k) + 0.15f, z = gz + sideZ * 5 * (1 - k);
				ribbon(x, y, z, x + sideX * 0.9f, y + 2.3f, z + sideZ * 0.9f, 0.13f * size, 0xFF5A0A, 0.6f);
				ribbon(x, y, z, x + sideX * 0.45f, y + 1.2f, z + sideZ * 0.45f, 0.06f * size, 0xFFD23A, 0.9f);
				soft(x, y, z, 0.6f * size, 0xFF6A10, 0.6f);
				rock(x, y, z, 0.24f * size, t * 6, t * 4, 1, 1);
			} else {
				float p = (k - 1) / 0.45f;
				soft(gx, 0.3f, gz, (0.5f + 1.3f * p) * size, 0xFF7A18, 0.8f * (1 - p));
				ring(gx, 0.07f, gz, 1.8f * p * size, 0.2f * size, 0xFFB028, 1 - p);
			}
		}
	}

	/** Камень: тёмная корка, в жилах лава. */
	private void rock(float cx, float cy, float cz, float r, float spin, float roll, float hot, float opacity) {
		if (r <= 0.01f || opacity <= 0.02f) return;
		// мелким камням хватает редкой сетки
		int si = r > 0.7f * size ? 1 : 2, sj = r > 0.7f * size ? 1 : 2;
		float cs = (float) Math.cos(spin), ss = (float) Math.sin(spin), cr = (float) Math.cos(roll), sr = (float) Math.sin(roll);
		begin();
		for (int i = 0; i < STACKS; i += si) {
			for (int j = 0; j < SLICES; j += sj) {
				int i2 = Math.min(STACKS, i + si), j2 = (j + sj) % SLICES;
				float[][] v = {rock[i][j], rock[i2][j], rock[i2][j2], rock[i][j2]};
				for (int k = 0; k < 4; k++) {
					float x = v[k][0] * r, y = v[k][1] * r, z = v[k][2] * r;
					float x2 = x * cs - z * ss, z2 = x * ss + z * cs;
					quad[k * 3] = cx + x2 * cr - y * sr;
					quad[k * 3 + 1] = cy + x2 * sr + y * cr;
					quad[k * 3 + 2] = cz + z2;
				}
				float lava = heat[i][j] * hot;
				int stone = mix(0x33231E, 0x584339, 0.5f + 0.35f * noise(rock[i][j][0] * 3, rock[i][j][1] * 3, rock[i][j][2] * 3) + 0.15f * rand(i * SLICES + j, 38));
				if (lava > 0.25f) {
					int c = lava > 0.75f ? mix(0xFF9A12, 0xFFE862, (lava - 0.75f) * 4) : mix(0x7A1204, 0xFF7A0A, (lava - 0.25f) * 2);
					face(quad, c, true, 0, opacity);
				} else {
					face(quad, mix(stone, 0x8A2A0C, heat[i][j] * 0.6f * hot), false, 0, opacity);
				}
			}
		}
		flush();
	}
}
