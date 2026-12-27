package com.nightvisual;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Jump Circle New: круг ложится на блоки. Рисунок задаётся на плоскости,
 * а потом «натягивается» на пути, найденные SurfaceWalker.
 */
public final class JumpCircleNew {
	private static final int DIRS = 72;
	private static final double TAU = Math.PI * 2;
	private static final String TEXT = "NIGHTMARE VISUALS * NIGHTMARE VISUALS * ";
	private static final float LIFT = 0.008f;

	/** Один круг: центр на поверхности и пути по всем направлениям (считаются один раз). */
	private record Ring(Vec3 center, float[][] paths, float radius, long start, long seed) {}

	private static final List<Ring> RINGS = new ArrayList<>();
	private static boolean wasOnGround = true;
	private static Vec3 lastPos = Vec3.ZERO;

	// то, что нужно на время рисования одного круга
	private static VertexConsumer buffer;
	private static Matrix4f matrix;
	private static Ring ring;
	private static float fade, glow, flow;
	private static int c1, c2, c3;

	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(JumpCircleNew::tick);
	}

	private static void tick(Minecraft mc) {
		LocalPlayer p = mc.player;
		if (p == null || mc.level == null || !Config.INSTANCE.jcNew) {
			RINGS.clear();
			if (p != null) {
				wasOnGround = p.onGround();
				lastPos = p.position();
			}
			return;
		}
		long now = System.currentTimeMillis();
		RINGS.removeIf(r -> now - r.start() > life());
		if (wasOnGround && !p.onGround() && p.getDeltaMovement().y > 0 && !p.getAbilities().flying) {
			spawn(mc.level, p, now);
		}
		wasOnGround = p.onGround();
		lastPos = p.position();
	}

	private static long life() {
		// ледяные рисунки держатся дольше, чтобы их успеть рассмотреть
		float base = Config.INSTANCE.jcnStyle >= 8 ? 2600 : 1600;
		return (long) (base / Math.max(0.3f, Config.INSTANCE.jcnSpeed));
	}

	private static SurfaceWalker.Solid world(ClientLevel level) {
		Map<BlockPos, List<AABB>> cache = new HashMap<>();
		return (x, y, z) -> {
			BlockPos pos = BlockPos.containing(x, y, z);
			List<AABB> boxes = cache.computeIfAbsent(pos,
					at -> level.getBlockState(at).getCollisionShape(level, at).toAabbs());
			// ровно на стыке блоков разность может округлиться до 1.0, и точка «проваливалась» бы
			double lx = Math.min(x - pos.getX(), 0.9999999), ly = Math.min(y - pos.getY(), 0.9999999),
					lz = Math.min(z - pos.getZ(), 0.9999999);
			for (AABB box : boxes) {
				if (box.contains(lx, ly, lz)) return true;
			}
			return false;
		};
	}

	private static void spawn(ClientLevel level, LocalPlayer p, long now) {
		SurfaceWalker.Solid world = world(level);
		// откуда оттолкнулись: центр или, на самом краю, один из углов игрока
		double y = Math.floor(lastPos.y * 16 + 0.01) / 16;
		double[][] spots = {{0, 0}, {0.29, 0}, {-0.29, 0}, {0, 0.29}, {0, -0.29}, {0.29, 0.29}, {-0.29, -0.29}, {0.29, -0.29}, {-0.29, 0.29}};
		for (double[] spot : spots) {
			double x = lastPos.x + spot[0], z = lastPos.z + spot[1];
			if (!world.at(x, y - 0.01, z) || world.at(x, y + 0.01, z)) continue;
			float radius = Config.INSTANCE.jcnSize;
			float[][] paths = new float[DIRS][];
			for (int i = 0; i < DIRS; i++) {
				paths[i] = SurfaceWalker.walk(world, x, y, z, TAU * i / DIRS, radius * 1.3 + 0.3);
				if (Config.INSTANCE.jcnFlatRing) paths[i] = floorOnly(paths[i]);
			}
			if (RINGS.size() >= 4) RINGS.remove(0);
			RINGS.add(new Ring(new Vec3(x, y, z), paths, radius, now, now * 31));
			return;
		}
	}

	/** Обрезает путь там, где он уходит с ровного пола: кольцо остаётся плоским. */
	private static float[] floorOnly(float[] path) {
		int n = 1;
		while (n < path.length / 6 && path[n * 6 + 4] > 0.5f && Math.abs(path[n * 6 + 1]) < 0.001f) n++;
		return java.util.Arrays.copyOf(path, n * 6);
	}

	/** base — матрица до сдвига на камеру: так точки не теряют точность далеко от нуля мира. */
	public static void draw(VertexConsumer target, Matrix4f base, Vec3 camera) {
		if (RINGS.isEmpty()) return;
		Config cfg = Config.INSTANCE;
		long now = System.currentTimeMillis();
		buffer = target;
		glow = cfg.jcnGlow;
		if (cfg.jcnThemeSync) {
			c1 = cfg.rgb();
			c2 = cfg.rgb2();
			c3 = cfg.rgb3();
		} else {
			c1 = Config.hex(cfg.jcnColor);
			c2 = Ui.mix(c1, 0xFFFFFF, 0.45f);
			c3 = Ui.mix(c1, 0x000000, 0.35f);
		}
		for (Ring r : RINGS) {
			float t = (now - r.start()) / (float) life();
			if (t >= 1) continue;
			ring = r;
			matrix = new Matrix4f(base).translate((float) (r.center().x - camera.x),
					(float) (r.center().y - camera.y), (float) (r.center().z - camera.z));
			fade = Math.min(1, t * 9) * Math.min(1, (1 - t) / 0.45f) * cfg.jcnAlpha;
			float time = (now - r.start()) / 1000f * cfg.jcnSpeed;
			flow = (now % 100000L) / 1000f * 0.25f * cfg.jcnSpeed;
			float grow = 1 - (1 - t) * (1 - t) * (1 - t);
			float radius = 0.25f + grow * (r.radius() - 0.25f);
			switch (cfg.jcnStyle) {
				case 1 -> waves(radius);
				case 2 -> text(radius, time);
				case 3 -> snow(radius, time);
				case 4 -> crystal(radius, time, grow);
				case 5 -> energy(radius, time);
				case 6 -> vortex(radius, time);
				case 7 -> rune(radius, time);
				case 8 -> IceShapes.frost(ICE, ice(), r.radius() * 0.65f, 1 - (float) Math.pow(1 - Math.min(1, t * 2.6f), 3),
						time * 0.25);
				case 9 -> IceShapes.rose(ICE, ice(), r.radius() * 0.72f, Math.min(1, t * 7), time * 0.3);
				default -> neon(radius);
			}
		}
		buffer = null;
		ring = null;
	}

	// ---------- варианты ----------

	private static void neon(float r) {
		band(r - 0.3f, r - 0.02f, 0, 0.45f);
		band(r - 0.02f, r + 0.025f, 1, 1);
		band(r + 0.025f, r + 0.18f, 0.45f, 0);
		halo(r, 0.45f);
	}

	private static void waves(float r) {
		band(r - 0.055f, r, 1, 1);
		halo(r - 0.03f, 0.28f);
		band(r * 0.65f - 0.035f, r * 0.65f, 0.65f, 0.65f);
		halo(r * 0.65f, 0.18f);
	}

	private static void text(float r, float time) {
		double cell = TAU / TEXT.length();
		float height = (float) (cell * r * 1.15);
		double turn = time / 3.5 * TAU;
		for (int i = 0; i < TEXT.length(); i++) {
			double start = turn + i * cell + cell * 0.18;
			for (float[] s : JumpCircles.glyph(TEXT.charAt(i))) {
				double a1 = start + s[0] / 4 * cell * 0.64, a2 = start + s[2] / 4 * cell * 0.64;
				polar(a1, r + (s[1] / 6 - 0.5f) * height, a2, r + (s[3] / 6 - 0.5f) * height,
						0.008f + r * 0.008f, color(1, a1));
			}
		}
		float outer = r + height * 0.75f, inner = r - height * 0.75f;
		band(outer, outer + 0.025f, 0.8f, 0.8f);
		band(inner - 0.025f, inner, 0.8f, 0.8f);
		halo(outer, 0.25f);
	}

	private static void snow(float r, float time) {
		band(r - 0.03f, r, 0.7f, 0.7f);
		band(r - 0.3f, r - 0.03f, 0, 0.25f);
		halo(r, 0.25f);
		float size = 0.05f + r * 0.09f;
		double turn = time / 2;
		for (int i = 0; i < 8; i++) {
			double at = turn + TAU * i / 8;
			float u = (float) Math.cos(at) * r, v = (float) Math.sin(at) * r;
			// снежинка белая с лёгким оттенком темы
			int white = argb(fade, Ui.mix(palette(at), 0xFFFFFF, 0.65f));
			for (int arm = 0; arm < 6; arm++) {
				double dir = turn * 2 + TAU * arm / 6;
				line(u, v, u + (float) Math.cos(dir) * size, v + (float) Math.sin(dir) * size, 0.01f, white);
			}
		}
	}

	/** Гранёное кольцо и кристаллы, вырастающие из поверхности. */
	private static void crystal(float r, float time, float grow) {
		int facets = 12;
		double turn = time * 0.5;
		for (int i = 0; i < facets; i++) {
			double a = turn + TAU * i / facets, b = turn + TAU * (i + 1) / facets, mid = (a + b) / 2;
			polar(a, r, b, r, 0.016f, color(1, a));
			polar(a, r, mid, r * 0.72f, 0.008f, color(0.75f, a));
			polar(mid, r * 0.72f, b, r, 0.008f, color(0.75f, b));
			float rise = (float) Math.sin(Math.min(1, grow * 1.3f) * Math.PI * 0.5f);
			float height = (i % 2 == 0 ? 0.34f : 0.2f) * rise * (0.85f + 0.15f * (float) Math.sin(time * 6 + i));
			shard(a, r, 0.055f, height, palette(a));
		}
		band(r - 0.22f, r, 0, 0.28f);
		halo(r, 0.35f);
	}

	/** Энергия: бьющие от центра разряды и две волны. */
	private static void energy(float r, float time) {
		band(r - 0.02f, r + 0.02f, 1, 1);
		halo(r, 0.55f);
		float pulse = (time * 1.6f) % 1;
		band(r * pulse - 0.02f, r * pulse + 0.02f, 0.7f * (1 - pulse), 0.7f * (1 - pulse));
		// разряды дёргаются 14 раз в секунду
		java.util.Random random = new java.util.Random(ring.seed() + (long) (time * 14));
		for (int bolt = 0; bolt < 7; bolt++) {
			double angle = TAU * bolt / 7 + random.nextDouble() * 0.5;
			double previous = angle;
			float from = r * 0.12f;
			for (int k = 1; k <= 6; k++) {
				float to = r * (0.12f + 0.88f * k / 6);
				double next = angle + (random.nextDouble() - 0.5) * 0.42;
				polar(previous, from, next, to, 0.028f, color(0.35f, next));
				polar(previous, from, next, to, 0.008f, argb(fade, Ui.mix(palette(next), 0xFFFFFF, 0.55f)));
				previous = next;
				from = to;
			}
		}
	}

	/** Воронка: закрученные рукава с искрами. */
	private static void vortex(float r, float time) {
		int arms = 4;
		double turn = time * 2.2;
		for (int arm = 0; arm < arms; arm++) {
			double base = turn + TAU * arm / arms;
			int parts = 16;
			for (int k = 0; k < parts; k++) {
				float p = k / (float) parts, q = (k + 1) / (float) parts;
				double a = base + p * 2.4, b = base + q * 2.4;
				polar(a, r * (0.1f + 0.9f * p), b, r * (0.1f + 0.9f * q), 0.008f + 0.035f * p, color(0.25f + 0.75f * p, a));
			}
			shard(base + 2.4, r, 0.04f, 0.14f, Ui.mix(palette(base), 0xFFFFFF, 0.4f));
		}
		band(r - 0.02f, r + 0.01f, 0.6f, 0.6f);
		band(0, r * 0.45f, 0.3f, 0);
		halo(r, 0.3f);
	}

	/** Магический круг: два треугольника, насечки и огоньки. */
	private static void rune(float r, float time) {
		double turn = time * 0.9;
		band(r - 0.015f, r + 0.015f, 1, 1);
		band(r * 0.84f - 0.01f, r * 0.84f + 0.01f, 0.8f, 0.8f);
		for (int i = 0; i < 6; i++) {
			double a = turn + TAU * i / 6, b = turn + TAU * (i + 2) / 6;
			polar(a, r * 0.84f, b, r * 0.84f, 0.012f, color(0.9f, a));
		}
		for (int i = 0; i < 24; i++) {
			double a = -turn * 0.6 + TAU * i / 24;
			polar(a, r * 0.88f, a + (i % 3 == 0 ? 0.08 : 0), r * 0.97f, 0.008f, color(1, a));
		}
		band(r * 0.3f - 0.01f, r * 0.3f + 0.01f, 0.8f, 0.8f);
		for (int i = 0; i < 6; i++) {
			double a = -turn * 1.7 + TAU * i / 6;
			shard(a, r * 0.57f, 0.03f, 0.08f, Ui.mix(palette(a), 0xFFFFFF, 0.35f));
		}
		halo(r, 0.4f);
	}

	// ---------- лёд ----------

	private static final IceShapes.Sink ICE = new IceShapes.Sink() {
		@Override
		public void line(float u1, float v1, float u2, float v2, float half, int color) {
			JumpCircleNew.line(u1, v1, u2, v2, half, color);
		}

		@Override
		public void quad(float[] a, float[] b, float[] c, float[] d, int ca, int cb, int cc, int cd) {
			JumpCircleNew.quad(up(a), up(b), up(c), up(d), ca, cb, cc, cd);
		}

		private float[] up(float[] p) {
			return new float[]{p[0], p[1], p[2], 0, 1, 0};
		}
	};

	/** Голубой лёд, как на образце, или цвета темы / свой цвет. */
	private static IceShapes.Look ice() {
		if (Config.INSTANCE.jcnIce) return new IceShapes.Look(0x2474DB, 0x8CCBFA, 0xF2FBFF, fade, glow);
		return new IceShapes.Look(c1 & 0xFFFFFF, Ui.mix(c2, 0xFFFFFF, 0.35f) & 0xFFFFFF,
				Ui.mix(c1, 0xFFFFFF, 0.85f) & 0xFFFFFF, fade, glow);
	}

	// ---------- цвета темы ----------

	/** Замкнутый переход по трём цветам темы, который медленно течёт по кругу. */
	private static int palette(double angle) {
		double t = angle / TAU + flow;
		t = (t - Math.floor(t)) * 3;
		float part = (float) (t - Math.floor(t));
		return switch ((int) t) {
			case 0 -> Ui.mix(c1, c2, part);
			case 1 -> Ui.mix(c2, c3, part);
			default -> Ui.mix(c3, c1, part);
		} & 0xFFFFFF;
	}

	private static int argb(float alpha, int rgb) {
		return (int) (255 * Math.max(0, Math.min(1, alpha))) << 24 | (rgb & 0xFFFFFF);
	}

	private static int color(float alpha, double angle) {
		return argb(alpha * fade, palette(angle));
	}

	// ---------- натягивание на поверхность ----------

	/** Точка на расстоянии s по пути номер dir: {x, y, z, nx, ny, nz}; null, если там нет поверхности. */
	private static float[] on(int dir, float s) {
		float[] path = ring.paths()[Math.floorMod(dir, DIRS)];
		float at = Math.max(0, s) / SurfaceWalker.STEP;
		int i = (int) at, last = path.length / 6 - 1;
		if (i > last) return null;
		int j = Math.min(i + 1, last);
		float t = at - i;
		float[] p = new float[6];
		for (int k = 0; k < 6; k++) p[k] = path[i * 6 + k] + (path[j * 6 + k] - path[i * 6 + k]) * t;
		return p;
	}

	/** То же для любого угла: между соседними путями, если они идут по одной поверхности. */
	private static float[] at(double angle, float s) {
		double d = angle / TAU * DIRS;
		int low = (int) Math.floor(d);
		float t = (float) (d - low);
		float[] a = on(low, s), b = on(low + 1, s);
		if (a == null || b == null || apart(a, b)) return t < 0.5f ? a : b;
		for (int k = 0; k < 6; k++) a[k] += (b[k] - a[k]) * t;
		return a;
	}

	private static boolean apart(float[] a, float[] b) {
		float x = a[0] - b[0], y = a[1] - b[1], z = a[2] - b[2];
		return x * x + y * y + z * z > 0.2f;
	}

	/** Кольцевая полоса от радиуса inner до outer. */
	private static void band(float inner, float outer, float innerAlpha, float outerAlpha) {
		inner = Math.max(0, inner);
		if (outer <= inner) return;
		// широкую полосу режем, чтобы она гнулась на углах блоков
		int rows = (int) Math.ceil((outer - inner) / 0.1f);
		for (int row = 0; row < rows; row++) {
			float s1 = inner + (outer - inner) * row / rows, s2 = inner + (outer - inner) * (row + 1) / rows;
			float a1 = innerAlpha + (outerAlpha - innerAlpha) * row / rows;
			float a2 = innerAlpha + (outerAlpha - innerAlpha) * (row + 1) / rows;
			for (int i = 0; i < DIRS; i++) {
				float[] a = on(i, s1), b = on(i, s2), c = on(i + 1, s2), d = on(i + 1, s1);
				if (a == null || b == null || c == null || d == null || apart(a, d) || apart(b, c)) continue;
				double g1 = TAU * i / DIRS, g2 = TAU * (i + 1) / DIRS;
				quad(a, b, c, d, color(a1, g1), color(a2, g1), color(a2, g2), color(a1, g2));
			}
		}
	}

	/** Мягкое свечение вокруг кольца, сила — из настроек. */
	private static void halo(float r, float strength) {
		if (glow <= 0.01f) return;
		float wide = 0.12f + 0.3f * glow;
		band(r - wide, r, 0, strength * glow);
		band(r, r + wide, strength * glow, 0);
	}

	private static void polar(double a1, float r1, double a2, float r2, float half, int color) {
		line((float) Math.cos(a1) * r1, (float) Math.sin(a1) * r1,
				(float) Math.cos(a2) * r2, (float) Math.sin(a2) * r2, half, color);
	}

	/** Линия на плоскости круга (u — восток, v — юг), разложенная по поверхности. */
	private static void line(float u1, float v1, float u2, float v2, float half, int color) {
		float length = (float) Math.hypot(u2 - u1, v2 - v1);
		if (length < 1.0e-4f) return;
		int parts = (int) Math.ceil(length / 0.12f);
		float[] previous = null;
		for (int i = 0; i <= parts; i++) {
			float u = u1 + (u2 - u1) * i / parts, v = v1 + (v2 - v1) * i / parts;
			float[] point = at(Math.atan2(v, u), (float) Math.hypot(u, v));
			if (previous != null && point != null && !apart(previous, point)) segment(previous, point, half, color);
			previous = point;
		}
	}

	private static void segment(float[] p, float[] q, float half, int color) {
		float dx = q[0] - p[0], dy = q[1] - p[1], dz = q[2] - p[2];
		// в сторону: поперёк линии и вдоль поверхности
		float sx = p[4] * dz - p[5] * dy, sy = p[5] * dx - p[3] * dz, sz = p[3] * dy - p[4] * dx;
		float length = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
		if (length < 1.0e-5f) return;
		sx *= half / length;
		sy *= half / length;
		sz *= half / length;
		float[] a = moved(p, sx, sy, sz), b = moved(q, sx, sy, sz), c = moved(q, -sx, -sy, -sz), d = moved(p, -sx, -sy, -sz);
		quad(a, b, c, d, color, color, color, color);
	}

	private static float[] moved(float[] p, float x, float y, float z) {
		return new float[]{p[0] + x, p[1] + y, p[2] + z, p[3], p[4], p[5]};
	}

	/** Кристалл: растёт из поверхности по её нормали. */
	private static void shard(double angle, float r, float width, float height, int rgb) {
		float[] p = at(angle, r);
		if (p == null || height <= 0.01f) return;
		float nx = p[3], ny = p[4], nz = p[5];
		// две оси вдоль поверхности
		float ax = Math.abs(ny) > 0.5f ? 1 : 0, ay = Math.abs(ny) > 0.5f ? 0 : 1;
		float bx = ny * 0 - nz * ay, by = nz * ax - nx * 0, bz = nx * ay - ny * ax;
		float mid = height * 0.4f;
		float[][] side = {
				moved(p, ax * width + nx * mid, ay * width + ny * mid, nz * mid),
				moved(p, bx * width + nx * mid, by * width + ny * mid, bz * width + nz * mid),
				moved(p, -ax * width + nx * mid, -ay * width + ny * mid, nz * mid),
				moved(p, -bx * width + nx * mid, -by * width + ny * mid, -bz * width + nz * mid)};
		float[] tip = moved(p, nx * height, ny * height, nz * height);
		for (int i = 0; i < 4; i++) {
			float[] one = side[i], two = side[(i + 1) % 4];
			int body = argb(fade * (i % 2 == 0 ? 0.75f : 0.5f), rgb);
			quad(p, one, tip, two, body, body, argb(fade, Ui.mix(rgb, 0xFFFFFF, 0.6f)), body);
		}
	}

	/** Четырёхугольник, видимый с обеих сторон и чуть приподнятый над блоком. */
	private static void quad(float[] a, float[] b, float[] c, float[] d, int ca, int cb, int cc, int cd) {
		vertex(a, ca);
		vertex(b, cb);
		vertex(c, cc);
		vertex(d, cd);
		vertex(d, cd);
		vertex(c, cc);
		vertex(b, cb);
		vertex(a, ca);
	}

	private static void vertex(float[] p, int color) {
		buffer.addVertex(matrix, p[0] + p[3] * LIFT, p[1] + p[4] * LIFT, p[2] + p[5] * LIFT).setColor(color);
	}
}
