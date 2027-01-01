package com.nightvisual;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Общая основа сцен с настоящим скином: сетка из цветных граней, свет, дым и тело убитого.
 * Точки считаются относительно ног убитого. Ничего не знает о Minecraft.
 */
abstract class StageScene {
	static final double TAU = Math.PI * 2;
	private static final float PX = 0.9375f / 16;

	/** Сколько звуков уже запущено. */
	int cue;

	/** Отметки звуков в секундах и имена файлов — по порядку. */
	abstract float[] cues();

	abstract String[] sounds();

	abstract void body(RoboScene.Out out, float t, float opacity);

	abstract void draw(float t, int count, float glow);

	protected final float size, yaw0, seed;
	private final BodyRig.Kit kit;
	private final boolean cape;

	private RoboScene.Out out;
	protected float ox, oy, oz;
	private float alpha;

	protected StageScene(boolean slim, boolean cape, float yaw, float size, int seed) {
		this.cape = cape;
		this.yaw0 = yaw;
		this.size = size;
		this.seed = (seed & 0xFFFF) * 0.013f;
		kit = new BodyRig.Kit(slim, false, false, false, false, false, false);
	}

	/** x, y, z — ноги убитого относительно камеры. */
	final void lights(RoboScene.Out target, float t, float x, float y, float z, int count, float glow, float opacity) {
		if (t < 0 || t >= 4) return;
		out = target;
		ox = x;
		oy = y;
		oz = z;
		alpha = clamp(opacity);
		used = 0;
		draw(t, count, clamp(glow));
		out = null;
	}

	// ---------- тело ----------

	/** Настоящий скин со вторым слоем и плащ: перенос (x,y,z), масштаб, наклон вперёд вокруг середины. */
	protected void player(RoboScene.Out target, float t, float struggle, float yaw, float x, float y, float z,
			float scale, float lean, float opacity, int tint) {
		int a = (int) (255 * clamp(opacity));
		if (a <= 2) return;
		float middle = 1.0f * size;
		float cos = (float) Math.cos(lean), sin = (float) Math.sin(lean);
		float fx = -(float) Math.sin(yaw), fz = (float) Math.cos(yaw);
		List<BodyRig.Quad> quads = BodyRig.struggle(kit, t, struggle, yaw, size);
		for (BodyRig.Quad q : quads) {
			if (q.tex() != BodyRig.SKIN) continue;
			int color = a << 24 | shade(tint, q.shade());
			float[] p = q.p();
			for (int i : new int[]{0, 3, 2, 1}) {
				int k = i * 5;
				vertex(target, false, p[k], p[k + 1], p[k + 2], p[k + 3], p[k + 4], x, y, z, middle, scale, cos, sin, fx, fz, color);
			}
		}
		if (!cape) return;
		float gx = (float) Math.cos(yaw), gz = (float) Math.sin(yaw);
		float fly = 3 * struggle + (float) Math.sin(t * 9) * struggle;
		// плащ 10x16: снаружи и изнутри
		float[][] at = {{5, 24, 1, 1}, {-5, 24, 11, 1}, {-5, 8, 11, 17}, {5, 8, 1, 17},
				{-5, 24, 12, 1}, {5, 24, 22, 1}, {5, 8, 22, 17}, {-5, 8, 12, 17}};
		for (int i = 0; i < 8; i++) {
			float back = -2.5f - (24 - at[i][1]) * 0.11f - (i < 4 ? 0.25f : 0) - (at[i][1] < 24 ? fly : 0);
			float px = at[i][0] * PX * size, pz = back * PX * size;
			vertex(target, true, gx * px - gz * pz, at[i][1] * PX * size, gz * px + gx * pz, at[i][2] / 64, at[i][3] / 32,
					x, y, z, middle, scale, cos, sin, fx, fz, a << 24 | shade(tint, 0.86f));
		}
	}

	private void vertex(RoboScene.Out target, boolean isCape, float px, float py, float pz, float u, float v,
			float x, float y, float z, float middle, float scale, float cos, float sin, float fx, float fz, int color) {
		// наклон: точка поворачивается в плоскости «вперёд — вверх»
		float dy = py - middle, front = px * fx + pz * fz;
		float turned = front * cos + dy * sin, up = dy * cos - front * sin;
		px += fx * (turned - front);
		pz += fz * (turned - front);
		target.skin(isCape, x + px * scale, y + (middle + up) * scale, z + pz * scale, u, v, color, false);
	}

	// ---------- сетка из граней ----------

	/** Грань: четыре точки, свой цвет; glows — светится и не затеняется. */
	static final class Face {
		final float[] p = new float[12];
		int rgb;
		boolean glows;
		float bias, depth, opacity = 1;
		int color;
	}

	private final List<Face> pool = new ArrayList<>();
	private int used;
	private Face[] order = new Face[256];
	private int shown;

	protected final void begin() {
		shown = 0;
	}

	/** Положить грань в кадр: точки уже в координатах сцены, обход — против часовой снаружи. */
	protected final void face(float[] p, int rgb, boolean glows, float bias, float opacity) {
		float ax = p[6] - p[0], ay = p[7] - p[1], az = p[8] - p[2];
		float bx = p[9] - p[3], by = p[10] - p[4], bz = p[11] - p[5];
		float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
		float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
		if (len < 1.0e-9f) return;
		nx /= len;
		ny /= len;
		nz /= len;
		float mx = ox + (p[0] + p[3] + p[6] + p[9]) / 4, my = oy + (p[1] + p[4] + p[7] + p[10]) / 4,
				mz = oz + (p[2] + p[5] + p[8] + p[11]) / 4;
		float dist = (float) Math.sqrt(mx * mx + my * my + mz * mz);
		if (nx * mx + ny * my + nz * mz >= 0) return;
		if (used == pool.size()) pool.add(new Face());
		Face f = pool.get(used++);
		System.arraycopy(p, 0, f.p, 0, 12);
		if (!glows) {
			float light = 0.52f + 0.55f * Math.max(0, nx * 0.35f + ny * 0.8f + nz * 0.5f) + 0.12f * Math.abs(nx);
			rgb = shade(rgb, light);
		}
		f.color = argb(rgb, opacity);
		f.depth = dist - bias;
		if (shown == order.length) order = Arrays.copyOf(order, shown * 2);
		order[shown++] = f;
	}

	/** Нарисовать накопленные грани: дальние раньше ближних. */
	protected final void flush() {
		Arrays.sort(order, 0, shown, (a, b) -> Float.compare(b.depth, a.depth));
		for (int i = 0; i < shown; i++) {
			float[] p = order[i].p;
			int c = order[i].color;
			quad(p[0], p[1], p[2], c, p[3], p[4], p[5], c, p[6], p[7], p[8], c, p[9], p[10], p[11], c);
		}
		shown = 0;
		used = 0;
	}

	// ---------- свет и дым ----------

	protected final void quad(float x1, float y1, float z1, int c1, float x2, float y2, float z2, int c2,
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

	protected final int argb(int rgb, float a) {
		return (int) (255 * clamp(a * alpha)) << 24 | (rgb & 0xFFFFFF);
	}

	protected final void soft(float x, float y, float z, float r, int rgb, float a) {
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

	protected final void ribbon(float x1, float y1, float z1, float x2, float y2, float z2, float half, int rgb, float a) {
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

	protected final void ring(float x, float y, float z, float r, float half, int rgb, float a) {
		if (a * alpha < 0.01f) return;
		int c = argb(rgb, a);
		for (int i = 0; i < 40; i++) {
			double p = TAU * i / 40, q = TAU * (i + 1) / 40;
			float cp = (float) Math.cos(p), sp = (float) Math.sin(p), cq = (float) Math.cos(q), sq = (float) Math.sin(q);
			quad(x + cp * (r - half), y, z + sp * (r - half), rgb & 0xFFFFFF, x + cp * r, y, z + sp * r, c,
					x + cq * r, y, z + sq * r, c, x + cq * (r - half), y, z + sq * (r - half), rgb & 0xFFFFFF);
			quad(x + cp * r, y, z + sp * r, c, x + cp * (r + half * 0.4f), y, z + sp * (r + half * 0.4f), rgb & 0xFFFFFF,
					x + cq * (r + half * 0.4f), y, z + sq * (r + half * 0.4f), rgb & 0xFFFFFF, x + cq * r, y, z + sq * r, c);
		}
	}

	protected final void disc(float x, float y, float z, float r, int rgb, float a) {
		if (a * alpha < 0.01f) return;
		int middle = argb(rgb, a), edge = rgb & 0xFFFFFF;
		for (int i = 0; i < 32; i++) {
			double p = TAU * i / 32, q = TAU * (i + 1) / 32;
			quad(x, y, z, middle, x + (float) Math.cos(p) * r, y, z + (float) Math.sin(p) * r, edge,
					x + (float) Math.cos(q) * r, y, z + (float) Math.sin(q) * r, edge, x, y, z, middle);
		}
	}

	// ---------- числа ----------

	static int shade(int rgb, float k) {
		int r = Math.min(255, (int) ((rgb >> 16 & 255) * k)), g = Math.min(255, (int) ((rgb >> 8 & 255) * k));
		return r << 16 | g << 8 | Math.min(255, (int) ((rgb & 255) * k));
	}

	static int mix(int a, int b, float k) {
		k = clamp(k);
		int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * k);
		int g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * k);
		return r << 16 | g << 8 | (int) ((a & 255) + ((b & 255) - (a & 255)) * k);
	}

	static float clamp(float v) {
		return Math.max(0, Math.min(1, v));
	}

	static float smooth(float v) {
		v = clamp(v);
		return v * v * (3 - 2 * v);
	}

	protected final float rand(int i, int salt) {
		double v = Math.sin(i * 12.9898 + salt * 78.233 + seed) * 43758.5453;
		return (float) (v - Math.floor(v));
	}
}
