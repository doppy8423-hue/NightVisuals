package com.nightvisual;

/**
 * Ледяные варианты Jump Circle New: Frost (снежинка на блоках) и Ice Rose (объёмный цветок).
 * Только геометрия: рисует тот, кто передан в Sink.
 */
final class IceShapes {
	/** line — линия, лежащая на поверхности; quad — точки {x, y, z} от центра прыжка. */
	interface Sink {
		void line(float u1, float v1, float u2, float v2, float half, int argb);

		void quad(float[] a, float[] b, float[] c, float[] d, int ca, int cb, int cc, int cd);
	}

	/** Цвета: deep — у основания, light — середина, white — блики. */
	record Look(int deep, int light, int white, float fade, float glow) {}

	private static final double TAU = Math.PI * 2;

	private IceShapes() {}

	// ---------- Frost ----------

	/** Веточки: где на луче (доля) и какой длины. */
	private static final float[][] BRANCHES = {
			{0.2f, 0.13f}, {0.34f, 0.2f}, {0.48f, 0.27f}, {0.62f, 0.25f}, {0.76f, 0.17f}, {0.88f, 0.09f}};

	/** radius — размер целиком, grow 0..1 — насколько выросла, turn — поворот. */
	static void frost(Sink out, Look look, float radius, float grow, double turn) {
		float reach = radius * grow;
		if (reach < 0.02f) return;
		float thick = radius * 0.014f;
		for (int arm = 0; arm < 6; arm++) {
			double dir = turn + TAU * arm / 6;
			stroke(out, look, 0, 0, dir, reach, thick * 1.5f);
			for (float[] branch : BRANCHES) {
				float at = branch[0] * radius;
				if (at >= reach) continue;
				float length = Math.min(branch[1] * radius, (reach - at) * 1.4f);
				float u = (float) Math.cos(dir) * at, v = (float) Math.sin(dir) * at;
				for (int side = -1; side <= 1; side += 2) {
					double to = dir + side * Math.PI / 3.4;
					stroke(out, look, u, v, to, length, thick * 0.85f);
					// маленький отросток на длинной веточке
					if (branch[1] > 0.16f) {
						float mu = u + (float) Math.cos(to) * length * 0.55f, mv = v + (float) Math.sin(to) * length * 0.55f;
						stroke(out, look, mu, mv, dir, length * 0.34f, thick * 0.5f);
					}
				}
			}
			// огонёк на конце луча
			spot(out, look, (float) Math.cos(dir) * reach, (float) Math.sin(dir) * reach, radius * 0.038f);
		}
		// шестиугольник в середине
		for (int i = 0; i < 6; i++) {
			double a = turn + TAU * i / 6, b = turn + TAU * (i + 1) / 6;
			float r = reach * 0.16f;
			out.line((float) Math.cos(a) * r, (float) Math.sin(a) * r, (float) Math.cos(b) * r, (float) Math.sin(b) * r,
					thick * 0.7f, argb(look.fade(), look.light()));
		}
		spot(out, look, 0, 0, radius * 0.06f);
	}

	/** Луч: широкое мягкое свечение, цветной край и белая сердцевина. */
	private static void stroke(Sink out, Look look, float u, float v, double dir, float length, float half) {
		float u2 = u + (float) Math.cos(dir) * length, v2 = v + (float) Math.sin(dir) * length;
		if (look.glow() > 0.01f) out.line(u, v, u2, v2, half * 4.5f, argb(look.fade() * look.glow() * 0.22f, look.deep()));
		out.line(u, v, u2, v2, half * 1.8f, argb(look.fade() * 0.6f, look.light()));
		out.line(u, v, u2, v2, half * 0.75f, argb(look.fade(), look.white()));
	}

	private static void spot(Sink out, Look look, float u, float v, float size) {
		out.line(u - size, v, u + size, v, size * 0.45f, argb(look.fade(), look.white()));
		out.line(u, v - size, u, v + size, size * 0.45f, argb(look.fade(), look.white()));
	}

	// ---------- Ice Rose ----------

	/** Слой: лепестков, длина, ширина, наклон у основания, загиб к кончику, сдвиг по кругу. */
	private static final float[][] LAYERS = {
			{8, 1.0f, 0.23f, 0.12f, 0.30f, 0f},
			{7, 0.76f, 0.20f, 0.52f, 0.34f, 0.4f},
			{5, 0.55f, 0.16f, 0.95f, 0.30f, 0.15f},
			{3, 0.38f, 0.10f, 1.30f, 0.15f, 0.7f}};

	private static final int ALONG = 10;

	/** open 0..1 — распускается из бутона. */
	static void rose(Sink out, Look look, float radius, float open, double turn) {
		float size = radius * (0.35f + 0.65f * smooth(open * 1.6f));
		for (int layer = 0; layer < LAYERS.length; layer++) {
			float[] l = LAYERS[layer];
			// внешние лепестки раскрываются первыми
			float bloom = smooth(open * 1.5f - layer * 0.16f);
			float base = 1.48f + (l[3] - 1.48f) * bloom;
			for (int i = 0; i < (int) l[0]; i++) {
				double angle = turn + l[5] + TAU * i / l[0];
				petal(out, look, angle, size * l[1], size * l[2], base, l[4] * bloom, 0.015f + layer * 0.022f);
			}
		}
		// холодное пятно света под цветком
		if (look.glow() > 0.01f) {
			int mid = argb(look.fade() * look.glow() * 0.28f, look.light()), edge = argb(0, look.deep());
			for (int i = 0; i < 24; i++) {
				double a = TAU * i / 24, b = TAU * (i + 1) / 24;
				float r = size * 1.25f;
				float[] c = {0, 0.01f, 0};
				out.quad(c, new float[]{(float) Math.cos(a) * r, 0.01f, (float) Math.sin(a) * r},
						new float[]{(float) Math.cos(b) * r, 0.01f, (float) Math.sin(b) * r}, c, mid, edge, edge, mid);
			}
		}
	}

	/** Лепесток: острый, чуть вогнутый, полупрозрачный, со светлой кромкой и жилкой. */
	private static void petal(Sink out, Look look, double angle, float length, float width,
			float base, float curl, float lift) {
		float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
		// поперёк лепестка: кромки по краям и жилка посередине
		float[] across = {-1, -0.91f, -0.05f, 0.05f, 0.91f, 1};
		float[][] previous = null;
		int[] previousColor = null;
		float reach = 0, height = lift;
		for (int step = 0; step <= ALONG; step++) {
			float s = step / (float) ALONG;
			if (step > 0) {
				float pitch = base + curl * (s - 0.5f / ALONG) * 2;
				reach += (float) Math.cos(pitch) * length / ALONG;
				height += (float) Math.sin(pitch) * length / ALONG;
			}
			float wide = width * (float) Math.sin(Math.PI * Math.min(1, 0.08f + 0.92f * (float) Math.pow(s, 0.85)));
			if (step == ALONG) wide = 0;
			int body = mix(look.deep(), look.light(), Math.max(0, Math.min(1, s * 1.15f - 0.1f)));
			float[][] row = new float[across.length][];
			int[] color = new int[across.length];
			for (int k = 0; k < across.length; k++) {
				float u = across[k];
				float side = u * wide;
				row[k] = new float[]{cos * reach - sin * side, height + u * u * wide * 0.45f, sin * reach + cos * side};
				boolean rim = Math.abs(u) > 0.8f, vein = Math.abs(u) < 0.1f;
				color[k] = rim ? argb(look.fade() * 0.9f, mix(look.light(), look.white(), 0.6f))
						: vein ? argb(look.fade() * 0.75f, mix(body, look.white(), 0.45f))
						: argb(look.fade() * (0.74f - 0.2f * s), body);
			}
			if (previous != null) {
				for (int k = 0; k + 1 < across.length; k++) {
					// полосы: кромка, тело, жилка, тело, кромка — у каждой свой цвет
					int from = k == 1 ? 2 : k == 3 ? 3 : k, to = k == 1 ? 2 : k == 3 ? 3 : k + 1;
					out.quad(previous[k], row[k], row[k + 1], previous[k + 1],
							previousColor[from], color[from], color[to], previousColor[to]);
				}
			}
			previous = row;
			previousColor = color;
		}
	}

	// ---------- мелочи ----------

	private static float smooth(float t) {
		t = Math.max(0, Math.min(1, t));
		return t * t * (3 - 2 * t);
	}

	private static int argb(float alpha, int rgb) {
		return (int) (255 * Math.max(0, Math.min(1, alpha))) << 24 | (rgb & 0xFFFFFF);
	}

	private static int mix(int a, int b, float t) {
		int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
		int g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
		int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
		return r << 16 | g << 8 | bl;
	}
}
