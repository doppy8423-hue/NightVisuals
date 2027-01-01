package com.nightvisual;

/**
 * Kill Effect «Toy Box»: рядом встаёт старая игрушечная коробка, из неё вылезает механическая рука,
 * хватает убитого и утаскивает внутрь. Крышка захлопывается.
 */
final class ToyScene extends StageScene {
	private static final float[] CUES = {0.03f, 0.5f, 1.0f, 2.05f, 3.0f, 3.5f};
	private static final String[] SOUNDS = {"toy_appear", "toy_open", "toy_arm", "toy_drag", "toy_slam", "toy_end"};

	/** Полуширина, высота и полуглубина коробки при размере 1. */
	private static final float W = 1.15f, H = 1.5f, D = 1.15f, AWAY = 2.7f;
	private static final int WOOD = 0x8A5530, DARK = 0x4A2A18, RED = 0x9E2B25, TEAL = 0x2E6E68, MUSTARD = 0xD6A13A,
			CREAM = 0xE8D9B5, IRON = 0x5C5F63, STEEL = 0x9AA0A6, BRASS = 0xB88A3E, BLACK = 0x140D0A;

	// свои оси коробки: right — вбок от убитого (от коробки к нему это минус), front — вперёд
	private final float rx, rz, fx, fz;
	// кадр: где стоит коробка и как она трясётся и сжимается
	private float bx, bz, grow, shake;
	private final float[] quad = new float[12];
	private final float[][] corner = new float[8][3];

	ToyScene(boolean slim, boolean cape, float yaw, float size, int seed) {
		super(slim, cape, yaw, size, seed);
		rx = (float) Math.cos(yaw);
		rz = (float) Math.sin(yaw);
		fx = -rz;
		fz = rx;
	}

	@Override
	float[] cues() {
		return CUES;
	}

	@Override
	String[] sounds() {
		return SOUNDS;
	}

	/** Угол крышки в радианах: открывается медленно, захлопывается резко, после удара чуть отскакивает. */
	private static float lid(float t) {
		float open = 1.95f * smooth((t - 0.5f) / 0.5f);
		if (t > 3.0f) {
			float k = clamp((t - 3.0f) / 0.16f);
			open *= 1 - k * k;
			if (t > 3.16f && t < 3.34f) open = 0.16f * (float) Math.sin((t - 3.16f) / 0.18f * Math.PI);
		}
		return open;
	}

	/** Где кисть: {вбок от ног убитого к коробке, высота}. */
	private float[] hand(float t) {
		float s = size;
		if (t < 1.25f) {
			// рывком из коробки
			float k = clamp((t - 1.0f) / 0.25f);
			k = 1 - (1 - k) * (1 - k) * (1 - k);
			return new float[]{AWAY * s, (0.3f + 3.4f * k) * s};
		}
		if (t < 2.0f) {
			// тянется к убитому: замирает над ним и бросается
			float k = smooth((t - 1.25f) / 0.75f);
			k = k * k;
			float sway = (float) Math.sin(t * 9) * 0.12f * (1 - k) * s;
			return new float[]{AWAY * s * (1 - k) + sway, (3.7f - 2.5f * k) * s + (float) Math.sin(k * Math.PI) * 0.4f * s};
		}
		// тащит: вверх, через край и вниз
		float k = clamp((t - 2.15f) / 0.8f);
		k = smooth(k);
		float side = AWAY * s * smooth(k * 1.25f);
		float y = (1.2f + 2.6f * (float) Math.sin(Math.min(1, k * 1.2f) * Math.PI * 0.62f)) * s;
		y += (0.15f * s - y) * smooth((k - 0.6f) / 0.4f);
		return new float[]{side, y};
	}

	@Override
	void body(RoboScene.Out out, float t, float opacity) {
		if (t >= 3.02f) return;
		if (t < 2.0f) {
			// замечает коробку и пугается
			float scared = smooth((t - 1.2f) / 0.5f);
			player(out, t, 0.5f * scared, yaw0, 0, 0, 0, 1, -0.15f * scared, opacity, 0xFFFFFF);
			return;
		}
		float[] h = hand(t);
		float grabbed = smooth((t - 2.0f) / 0.2f);
		float k = smooth((t - 2.15f) / 0.8f);
		float scale = 1 - 0.38f * smooth(k * 1.4f);
		float x = rx * h[0], z = rz * h[0];
		// рука держит за пояс: ноги ниже кисти
		float y = (h[1] - 1.15f * size * scale) * grabbed;
		y = Math.max(y, -0.9f * size * k);
		float jerk = (float) Math.sin(t * 27) * 0.07f * (1 - k) * size;
		player(out, t, 1, yaw0 + 0.7f * k, x + fx * jerk, y, z + fz * jerk, scale, 1.25f * smooth(k * 1.6f), opacity, 0xFFFFFF);
	}

	@Override
	void draw(float t, int count, float glow) {
		float in = clamp(t / 0.4f);
		// выскакивает с перелётом, в конце трясётся и схлопывается
		grow = in < 1 ? in * (1.7f - 0.7f * in) + 0.18f * (float) Math.sin(in * Math.PI) : 1;
		float out = smooth((t - 3.75f) / 0.25f);
		grow *= 1 - out;
		shake = t > 3.5f ? (float) Math.sin(t * 60) * 0.09f * size * (1 - out) : 0;
		bx = rx * AWAY * size;
		bz = rz * AWAY * size;
		float open = lid(t);
		float light = clamp(open / 1.2f);

		disc(bx, 0.02f, bz, 2.4f * size * grow, 0x000000, 0.55f * grow);
		if (light > 0) disc(bx, 0.04f, bz, 3.3f * size, 0xFF9A30, 0.22f * light * glow);
		if (grow > 0.02f) {
			interior(t, light);
			box(t);
			cover(open);
		}
		if (t >= 1.0f && t < 3.05f) arm(t);
		if (light > 0) glowOut(t, light, glow, count);
		// пыль при появлении, ударе крышки и исчезновении
		puff(t, 0.05f, 0.2f);
		puff(t, 3.16f, 1.6f);
		puff(t, 3.78f, 0.7f);
	}

	// ---------- коробка ----------

	/** Брусок в осях коробки: вбок, вверх, вперёд (всё при размере 1). */
	private void block(float u1, float v1, float w1, float u2, float v2, float w2, int rgb, float bias) {
		for (int i = 0; i < 8; i++) {
			float u = (i & 1) == 0 ? u1 : u2, v = (i & 2) == 0 ? v1 : v2, w = (i & 4) == 0 ? w1 : w2;
			place(u, v, w, corner[i]);
		}
		solid(corner, rgb, false, bias);
	}

	private void place(float u, float v, float w, float[] to) {
		float s = size * grow;
		to[0] = bx + (rx * u + fx * w) * s + rx * shake;
		to[1] = v * s;
		to[2] = bz + (rz * u + fz * w) * s + rz * shake;
	}

	private static final int[][] SIDES = {{0, 4, 6, 2}, {5, 1, 3, 7}, {1, 0, 2, 3}, {4, 5, 7, 6}, {2, 6, 7, 3}, {0, 1, 5, 4}};

	private void solid(float[][] c, int rgb, boolean glows, float bias) {
		for (int[] side : SIDES) {
			for (int k = 0; k < 4; k++) System.arraycopy(c[side[k]], 0, quad, k * 3, 3);
			face(quad, rgb, glows, bias, 1);
		}
	}

	/** Одна дощатая грань: плитки с волокном, щелями между досками и потёртой краской. */
	private void planks(int side, float depth, int base, boolean paint, boolean inward, float dim) {
		int cols = 10, rows = 10;
		float half = side < 2 ? D : W;
		for (int r = 0; r < rows; r++) {
			for (int c = 0; c < cols; c++) {
				float a1 = -half + 2 * half * c / cols, a2 = -half + 2 * half * (c + 1) / cols;
				float v1 = H * r / rows, v2 = H * (r + 1) / rows;
				int key = side * 211 + r * 17 + c;
				int color = shade(base, 0.86f + 0.28f * rand(key, 1) + 0.07f * (float) Math.sin(c * 1.9f + r / 2 * 4.1f));
				if (paint && r >= 2 && r < 8) {
					// крашеная середина в цирковую полоску, краска местами облезла
					color = shade((c / 2) % 2 == 0 ? RED : CREAM, 0.9f + 0.18f * rand(key, 2));
					if (side == 0 || side == 1) color = shade((c / 2) % 2 == 0 ? TEAL : CREAM, 0.9f + 0.18f * rand(key, 2));
					if (rand(key, 3) > 0.9f) color = shade(WOOD, 0.9f);
				}
				if (inward) color = shade(color, dim * (0.18f + 0.82f * (r + 0.5f) / rows));
				// щель между досками
				float seam = r % 2 == 0 ? 0.012f : 0;
				wall(side, depth, a1, v1 + seam, a2, v2, color, inward);
				if (seam > 0) wall(side, depth, a1, v1, a2, v1 + seam, shade(base, inward ? 0.15f : 0.4f), inward);
			}
		}
	}

	/** side: 0 — к убитому, 1 — от него, 2 — спереди, 3 — сзади. */
	private void wall(int side, float depth, float a1, float v1, float a2, float v2, int rgb, boolean inward) {
		float[][] p = new float[4][3];
		float[][] at = {{a1, v1}, {a2, v1}, {a2, v2}, {a1, v2}};
		for (int i = 0; i < 4; i++) {
			float a = at[i][0], v = at[i][1];
			if (side == 0) place(-depth, v, a, p[i]);
			else if (side == 1) place(depth, v, -a, p[i]);
			else if (side == 2) place(a, v, depth, p[i]);
			else place(-a, v, -depth, p[i]);
		}
		for (int i = 0; i < 4; i++) System.arraycopy(p[inward ? 3 - i : i], 0, quad, i * 3, 3);
		face(quad, rgb, false, 0, 1);
	}

	/** Внутренности: стенки темнеют в глубину, на дне тёплое свечение, в темноте — игрушки и глаза. */
	private void interior(float t, float light) {
		begin();
		for (int side = 0; side < 4; side++) planks(side, (side < 2 ? W : D) - 0.14f, WOOD, false, true, 0.75f + 0.25f * light);
		block(-W + 0.14f, 0.02f, -D + 0.14f, W - 0.14f, 0.08f, D - 0.14f, 0x241008, 0);
		// кубики и голова куклы на дне
		block(-0.85f, 0.08f, -0.85f, -0.45f, 0.48f, -0.45f, TEAL, 0.05f);
		block(0.40f, 0.08f, -0.75f, 0.80f, 0.42f, -0.35f, MUSTARD, 0.05f);
		block(-0.70f, 0.08f, 0.35f, -0.35f, 0.40f, 0.75f, RED, 0.05f);
		block(0.35f, 0.08f, 0.30f, 0.85f, 0.55f, 0.80f, CREAM, 0.05f);
		block(0.45f, 0.30f, 0.801f, 0.55f, 0.42f, 0.82f, BLACK, 0.1f);
		block(0.66f, 0.30f, 0.801f, 0.76f, 0.42f, 0.82f, BLACK, 0.1f);
		flush();
		if (light <= 0) return;
		float[] p = new float[3];
		place(0, 0.18f, 0, p);
		soft(p[0], p[1], p[2], 1.1f * size, 0xFF8A20, 0.55f * light);
		// три пары глаз, моргают вразнобой
		float[][] eyes = {{-0.55f, 0.75f, -0.9f}, {0.6f, 0.55f, 0.88f}, {0.9f, 0.95f, -0.2f}};
		for (int i = 0; i < 3; i++) {
			if (((t * 1.3f + i * 0.37f) % 1) > 0.9f) continue;
			for (int e = -1; e <= 1; e += 2) {
				place(eyes[i][0] + (i == 2 ? 0 : e * 0.09f), eyes[i][1], eyes[i][2] + (i == 2 ? e * 0.09f : 0), p);
				soft(p[0], p[1], p[2], 0.10f * size, 0xFFE24A, 0.7f * light);
				soft(p[0], p[1], p[2], 0.035f * size, 0xFFFFFF, light);
			}
		}
	}

	private void box(float t) {
		begin();
		planks(0, W, WOOD, true, false, 1);
		planks(1, W, WOOD, true, false, 1);
		planks(2, D, WOOD, true, false, 1);
		planks(3, D, WOOD, true, false, 1);
		// верхняя кромка стенок
		block(-W, H, D - 0.14f, W, H + 0.06f, D, DARK, 0.02f);
		block(-W, H, -D, W, H + 0.06f, -D + 0.14f, DARK, 0.02f);
		block(-W, H, -D + 0.14f, -W + 0.14f, H + 0.06f, D - 0.14f, DARK, 0.02f);
		block(W - 0.14f, H, -D + 0.14f, W, H + 0.06f, D - 0.14f, DARK, 0.02f);
		// железные уголки, пояса и заклёпки
		for (int i = -1; i <= 1; i += 2) {
			for (int j = -1; j <= 1; j += 2) {
				block(i * W - 0.09f, 0, j * D - 0.09f, i * W + 0.09f, H + 0.08f, j * D + 0.09f, IRON, 0.08f);
				for (int k = 0; k < 4; k++) {
					float v = 0.14f + k * 0.40f;
					block(i * W - 0.045f, v, j * D + j * 0.09f - 0.025f, i * W + 0.045f, v + 0.09f, j * D + j * 0.09f + 0.025f, BRASS, 0.12f);
					block(i * W + i * 0.09f - 0.025f, v, j * D - 0.045f, i * W + i * 0.09f + 0.025f, v + 0.09f, j * D + 0.045f, BRASS, 0.12f);
				}
			}
		}
		for (float v : new float[]{0.04f, 1.30f}) {
			block(-W, v, D, W, v + 0.13f, D + 0.035f, IRON, 0.07f);
			block(-W, v, -D - 0.035f, W, v + 0.13f, -D, IRON, 0.07f);
			block(-W - 0.035f, v, -D, -W, v + 0.13f, D, IRON, 0.07f);
			block(W, v, -D, W + 0.035f, v + 0.13f, D, IRON, 0.07f);
		}
		smile();
		// заводная ручка на дальнем боку: крутится, пока открывается крышка
		float turn = t * (t < 1 ? 9 : 3);
		float cv = 0.75f + 0.30f * (float) Math.sin(turn), cw = 0.30f * (float) Math.cos(turn);
		block(W, 0.70f, -0.06f, W + 0.28f, 0.80f, 0.06f, STEEL, 0.1f);
		for (int i = 1; i <= 4; i++) {
			float k = i / 4f;
			float v = 0.75f + (cv - 0.75f) * k, w = cw * k;
			block(W + 0.20f, v - 0.05f, w - 0.05f, W + 0.28f, v + 0.05f, w + 0.05f, STEEL, 0.12f);
		}
		block(W + 0.24f, cv - 0.09f, cw - 0.09f, W + 0.52f, cv + 0.09f, cw + 0.09f, RED, 0.14f);
		// ножки
		for (int i = -1; i <= 1; i += 2) {
			for (int j = -1; j <= 1; j += 2) {
				block(i * W - 0.17f, -0.02f, j * D - 0.17f, i * W + 0.17f, 0.12f, j * D + 0.17f, BRASS, 0.1f);
			}
		}
		flush();
	}

	/** Лицо на передней стенке: глаза-пуговицы и зашитая улыбка. */
	private void smile() {
		float f = D + 0.02f;
		for (int e = -1; e <= 1; e += 2) {
			float u = e * 0.45f;
			block(u - 0.20f, 0.80f, D, u + 0.20f, 1.16f, f, BLACK, 0.06f);
			block(u - 0.25f, 0.88f, D, u + 0.25f, 1.08f, f - 0.003f, BLACK, 0.06f);
			block(u - 0.13f, 0.87f, f, u + 0.13f, 1.09f, f + 0.012f, MUSTARD, 0.09f);
			for (int a = -1; a <= 1; a += 2) {
				for (int b = -1; b <= 1; b += 2) {
					block(u + a * 0.055f - 0.022f, 0.98f + b * 0.045f - 0.022f, f, u + a * 0.055f + 0.022f,
							0.98f + b * 0.045f + 0.022f, f + 0.02f, BLACK, 0.12f);
				}
			}
		}
		for (int i = -6; i <= 6; i++) {
			float u = i * 0.12f, v = 0.40f + i * i * 0.0068f;
			block(u - 0.065f, v, D, u + 0.065f, v + 0.055f, f + 0.004f, BLACK, 0.09f);
			if (i % 2 == 0) block(u - 0.018f, v - 0.07f, D, u + 0.018f, v + 0.13f, f + 0.008f, BLACK, 0.1f);
		}
	}

	/** Брусок крышки: координаты от петли (v вверх, w вперёд), повёрнутые на угол открытия. */
	private void onLid(float u1, float v1, float w1, float u2, float v2, float w2, int rgb, float bias, float cos, float sin) {
		for (int i = 0; i < 8; i++) {
			float u = (i & 1) == 0 ? u1 : u2, v = (i & 2) == 0 ? v1 : v2, w = (i & 4) == 0 ? w1 : w2;
			// петля на задней стенке: w = 0 у петли, w = 2D у переднего края
			place(u, H + 0.06f + v * cos + w * sin, -D + w * cos - v * sin, corner[i]);
		}
		solid(corner, rgb, false, bias);
	}

	private void cover(float open) {
		float cos = (float) Math.cos(open), sin = (float) Math.sin(open);
		begin();
		for (int i = 0; i < 7; i++) {
			float u1 = -W - 0.05f + i * (2 * W + 0.1f) / 7, u2 = u1 + (2 * W + 0.1f) / 7 - 0.012f;
			for (int j = 0; j < 4; j++) {
				float w1 = j * (2 * D + 0.05f) / 4, w2 = w1 + (2 * D + 0.05f) / 4;
				onLid(u1, 0, w1, u2, 0.20f, w2, shade(i % 2 == 0 ? RED : WOOD, 0.88f + 0.22f * rand(i * 7 + j, 4)), 0, cos, sin);
			}
		}
		for (float u : new float[]{-0.75f, 0.75f}) {
			onLid(u - 0.09f, -0.02f, -0.02f, u + 0.09f, 0.23f, 2 * D + 0.08f, IRON, 0.1f, cos, sin);
			// петли
			onLid(u - 0.20f, -0.06f, -0.12f, u + 0.20f, 0.10f, 0.04f, BRASS, 0.14f, cos, sin);
		}
		// замок спереди
		onLid(-0.18f, -0.28f, 2 * D + 0.05f, 0.18f, 0.08f, 2 * D + 0.12f, BRASS, 0.15f, cos, sin);
		onLid(-0.035f, -0.20f, 2 * D + 0.12f, 0.035f, -0.07f, 2 * D + 0.135f, BLACK, 0.2f, cos, sin);
		// зубы по краю крышки
		for (int i = 0; i < 9; i++) {
			float u = -W + 0.22f + i * 0.24f;
			onLid(u - 0.07f, -0.13f, 2 * D - 0.12f, u + 0.07f, 0, 2 * D - 0.02f, CREAM, 0.08f, cos, sin);
			onLid(u - 0.035f, -0.23f, 2 * D - 0.10f, u + 0.035f, -0.13f, 2 * D - 0.04f, CREAM, 0.08f, cos, sin);
		}
		// звезда на крышке
		float mid = D;
		onLid(-0.14f, 0.20f, mid - 0.45f, 0.14f, 0.235f, mid + 0.45f, MUSTARD, 0.16f, cos, sin);
		onLid(-0.45f, 0.20f, mid - 0.14f, 0.45f, 0.238f, mid + 0.14f, MUSTARD, 0.17f, cos, sin);
		onLid(-0.25f, 0.20f, mid - 0.25f, 0.25f, 0.242f, mid + 0.25f, MUSTARD, 0.18f, cos, sin);
		onLid(-0.10f, 0.20f, mid - 0.10f, 0.10f, 0.255f, mid + 0.10f, TEAL, 0.2f, cos, sin);
		flush();
	}

	// ---------- рука ----------

	/** Балка квадратного сечения между двумя точками. */
	private void beam(float[] a, float[] b, float half, int rgb, float bias) {
		float dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2];
		float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (len < 1.0e-4f) return;
		dx /= len;
		dy /= len;
		dz /= len;
		// две оси поперёк балки
		float ux = Math.abs(dy) > 0.9f ? 1 : -dz, uy = 0, uz = Math.abs(dy) > 0.9f ? 0 : dx;
		float ul = (float) Math.sqrt(ux * ux + uz * uz);
		ux /= ul;
		uz /= ul;
		float vx = uy * dz - uz * dy, vy = uz * dx - ux * dz, vz = ux * dy - uy * dx;
		for (int i = 0; i < 8; i++) {
			float[] base = (i & 4) == 0 ? a : b;
			float p = (i & 1) == 0 ? -half : half, q = (i & 2) == 0 ? -half : half;
			corner[i][0] = base[0] + ux * p + vx * q;
			corner[i][1] = base[1] + uy * p + vy * q;
			corner[i][2] = base[2] + uz * p + vz * q;
		}
		solid(corner, rgb, false, bias);
	}

	private void joint(float[] at, float r, int rgb) {
		beam(new float[]{at[0], at[1] - r, at[2]}, new float[]{at[0], at[1] + r, at[2]}, r, rgb, r);
		beam(new float[]{at[0] - r * 1.2f, at[1], at[2]}, new float[]{at[0] + r * 1.2f, at[1], at[2]}, r * 0.45f, BRASS, r * 1.5f);
		beam(new float[]{at[0], at[1], at[2] - r * 1.2f}, new float[]{at[0], at[1], at[2] + r * 1.2f}, r * 0.45f, BRASS, r * 1.5f);
	}

	/** Пять звеньев по дуге из коробки и клешня из трёх пальцев. */
	private void arm(float t) {
		float[] h = hand(t);
		float s = size;
		float[] base = {bx, 0.25f * s, bz};
		// кисть держит убитого сверху-спереди, чуть выше пояса
		float[] tip = {rx * h[0] + fx * 0.05f * s, h[1] + 0.22f * s, rz * h[0] + fz * 0.05f * s};
		float top = Math.max(base[1], tip[1]) + 2.1f * s * clamp((t - 1.0f) / 0.25f) * (1 - smooth((t - 2.7f) / 0.3f));
		float[] mid = {base[0] * 0.75f + tip[0] * 0.25f, top, base[2] * 0.75f + tip[2] * 0.25f};
		float[][] point = new float[6][3];
		for (int i = 0; i < 6; i++) {
			float k = i / 5f, n = 1 - k;
			for (int a = 0; a < 3; a++) point[i][a] = n * n * base[a] + 2 * n * k * mid[a] + k * k * tip[a];
		}
		begin();
		for (int i = 0; i < 5; i++) {
			float[] a = point[i], b = point[i + 1];
			float w = (0.16f - 0.014f * i) * s;
			beam(a, b, w, i % 2 == 0 ? IRON : STEEL, 0);
			// полосатая муфта и поршень рядом
			float[] m1 = between(a, b, 0.35f), m2 = between(a, b, 0.65f);
			beam(m1, m2, w * 1.35f, i % 2 == 0 ? RED : MUSTARD, 0.08f);
			float[] q1 = between(a, b, 0.08f), q2 = between(a, b, 0.92f);
			q1[1] += w * 1.7f;
			q2[1] += w * 1.7f;
			beam(q1, q2, w * 0.25f, CREAM, 0.12f);
			joint(b, w * 1.15f, DARK);
		}
		// пальцы смыкаются на убитом
		float close = smooth((t - 1.9f) / 0.18f);
		float spread = (0.75f - 0.33f * close) * s;
		float[] palm = point[5];
		for (int i = 0; i < 3; i++) {
			double a = TAU * i / 3 + 0.4;
			float cx = (float) Math.cos(a), cz = (float) Math.sin(a);
			float[] knee = {palm[0] + cx * spread, palm[1] - 0.28f * s, palm[2] + cz * spread};
			float[] end = {palm[0] + cx * spread * (0.9f - 0.45f * close), palm[1] - 0.80f * s,
					palm[2] + cz * spread * (0.9f - 0.45f * close)};
			beam(palm, knee, 0.085f * s, STEEL, 0.1f);
			beam(knee, end, 0.065f * s, IRON, 0.1f);
			joint(knee, 0.095f * s, DARK);
			beam(end, new float[]{end[0] - cx * 0.14f * s, end[1] - 0.17f * s, end[2] - cz * 0.14f * s}, 0.045f * s, RED, 0.14f);
		}
		joint(palm, 0.24f * s, RED);
		flush();
		soft(palm[0], palm[1], palm[2], 0.22f * s, 0xFFB030, 0.5f);
	}

	private static float[] between(float[] a, float[] b, float k) {
		return new float[]{a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k};
	}

	// ---------- свет и пыль ----------

	private void glowOut(float t, float light, float glow, int count) {
		float s = size;
		// столб тёплого света из коробки
		for (int i = 0; i < 18; i++) {
			double a = TAU * i / 18, b = TAU * (i + 1) / 18;
			float f = 0.6f + 0.4f * (float) Math.sin(i * 2.6f + t * 4);
			int low = argb(0xFFA53A, 0.16f * light * glow * f), high = 0xFFA53A;
			float ca = (float) Math.cos(a), sa = (float) Math.sin(a), cb = (float) Math.cos(b), sb = (float) Math.sin(b);
			quad(bx + ca * 0.9f * s, H * s, bz + sa * 0.9f * s, low, bx + cb * 0.9f * s, H * s, bz + sb * 0.9f * s, low,
					bx + cb * 1.8f * s, (H + 2.2f) * s, bz + sb * 1.8f * s, high, bx + ca * 1.8f * s, (H + 2.2f) * s,
					bz + sa * 1.8f * s, high);
		}
		for (int i = 0; i < count / 2; i++) {
			float life = (rand(i, 5) + t * (0.3f + 0.3f * rand(i, 6))) % 1;
			float u = (rand(i, 7) - 0.5f) * 1.7f, w = (rand(i, 8) - 0.5f) * 1.7f;
			soft(bx + u * s * (1 + life), (H + 2.4f * life) * s, bz + w * s * (1 + life), 0.04f * s,
					i % 3 == 0 ? 0xFFF0B0 : 0xFFB040, light * (1 - life));
		}
	}

	private void puff(float t, float start, float height) {
		float k = (t - start) / 0.4f;
		if (k < 0 || k >= 1) return;
		for (int i = 0; i < 14; i++) {
			double a = TAU * i / 14;
			float d = (1.1f + 1.4f * k) * size;
			soft(bx + (float) Math.cos(a) * d, (height * (start > 3.7f ? 1 : 0.5f) + 0.2f + 0.5f * k * rand(i, 9)) * size,
					bz + (float) Math.sin(a) * d, (0.35f + 0.45f * k) * size, 0x8A7A66, 0.6f * (1 - k));
		}
	}
}
