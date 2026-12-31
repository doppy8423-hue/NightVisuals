package com.nightvisual;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Эффекты на текущей цели (в кого целишься или кого ударил), десять стилей.
 * Рисуется с проверкой глубины: сквозь стены и на невидимых не видно.
 * Все точки считаются относительно камеры, чтобы линии не дрожали на больших координатах.
 */
public final class TargetEsp {
	public static final int CIRCLE = 0, GHOST = 1, NEXOR = 2, HOLOGRAM = 3, LIGHTNING = 4, CHAINS = 5, SHARDS = 6, HALO = 7, SEAL = 8, SCAN = 9;

	/** Общие буферы точек ленты: новые массивы каждый кадр не создаются. */
	private static final int MAX = 96;
	private static final float[] PX = new float[MAX], PY = new float[MAX], PZ = new float[MAX];
	private static final float[] SX = new float[MAX], SY = new float[MAX], SZ = new float[MAX];
	private static final float[] HALF = new float[MAX], ALPHA = new float[MAX];
	private static final float[] SHARD = new float[18];

	private static LivingEntity shown;
	private static int mode;
	private static float appear;
	/** Место в переходе между двумя цветами темы для следующей детали. */
	private static float tone;
	private static long last = System.nanoTime();

	private static VertexConsumer buffer;
	private static Matrix4f matrix;

	/** Старые настройки (квадрат, призраки, кольцо) переносятся в новый список стилей. */
	public static int style() {
		Config c = Config.INSTANCE;
		if (c.espStyle < 0 || c.espStyle > SCAN) c.espStyle = c.espMode == 0 ? NEXOR : c.espMode == 2 ? CIRCLE : GHOST;
		return c.espStyle;
	}

	public static void draw(VertexConsumer out, Matrix4f m, Vec3 camera, float partial) {
		Config c = Config.INSTANCE;
		Minecraft mc = Minecraft.getInstance();
		long nano = System.nanoTime();
		float frame = Math.min(0.1f, (nano - last) / 1.0e9f);
		last = nano;
		if (!c.targetEsp && shown == null) return;
		long now = System.currentTimeMillis();
		int style = style();

		LivingEntity wanted = c.targetEsp && valid(mc, Effects.target, now) ? Effects.target : null;
		// смена цели или стиля: старый эффект плавно гаснет, потом появляется новый
		if (wanted != shown || mode != style) {
			appear -= frame * 6;
			if (appear <= 0 || shown == null) {
				appear = 0;
				shown = wanted;
				mode = style;
			}
		} else if (shown != null) {
			appear = Math.min(1, appear + frame * 4);
		}
		if (shown == null) return;
		if (shown.isRemoved() || shown.isInvisible() || shown.level() != mc.level) {
			shown = null;
			appear = 0;
			return;
		}

		buffer = out;
		matrix = m;
		Vec3 base = shown.getPosition(partial).subtract(camera);
		float a = appear * appear * (3 - 2 * appear);
		double time = (now % 1_000_000) / 1000.0 * c.espSpeed;
		float x = (float) base.x, y = (float) base.y, z = (float) base.z;
		float h = shown.getBbHeight(), w = shown.getBbWidth();

		tone = 0;
		switch (mode) {
			case CIRCLE -> circle(x, y, z, w, h, a, time);
			case GHOST -> ghosts(base, a, time);
			case HOLOGRAM -> hologram(x, y, z, w, h, a, time);
			case LIGHTNING -> lightning(x, y, z, w, h, a, now);
			case CHAINS -> chains(x, y, z, w, h, a, time);
			case SHARDS -> shards(x, y, z, w, h, a, time);
			case HALO -> halo(x, y, z, w, h, a, time);
			case SEAL -> seals(x, y, z, w, h, a, time);
			case SCAN -> scan(x, y, z, w, h, partial, a, time);
			default -> frame(base, a, time);
		}
		buffer = null;
	}

	private static boolean valid(Minecraft mc, LivingEntity e, long now) {
		return e != null && mc.player != null && e != mc.player && e.isAlive() && !e.isInvisible()
				&& e.getType() != EntityType.ARMOR_STAND && now - Effects.targetTime < 3000
				&& e.distanceToSqr(mc.player) < 48 * 48;
	}

	private static int color(float alpha) {
		Config c = Config.INSTANCE;
		int rgb = c.espThemeSync ? Themes.blend(tone) : c.espRainbow
				? java.awt.Color.HSBtoRGB((System.currentTimeMillis() % 4000L) / 4000f, 0.65f, 1f)
				: Config.hex(c.espColor);
		return ((int) (255 * Math.max(0, Math.min(1, alpha * c.espAlpha))) << 24) | (rgb & 0xFFFFFF);
	}

	/** Цвет, смешанный с белым: для ярких сердцевин и бликов. */
	private static int light(int color, float amount) {
		return Ui.mix(color, (color & 0xFF000000) | 0xFFFFFF, amount);
	}

	private static float width() {
		return Config.INSTANCE.espWidth * 0.004f;
	}

	// ---------- Circle ----------

	/** Кольцо плавно ходит вверх-вниз по телу и тянет за собой мягкий шлейф. */
	private static void circle(float x, float y, float z, float w, float h, float a, double time) {
		Config c = Config.INSTANCE;
		float r = w * 0.9f * c.espSize * (1 + 0.6f * (1 - a));
		double phase = time * 2.4;
		float level = (float) (h * (0.5 - 0.5 * Math.cos(phase)));
		float edge = (float) Math.max(0, Math.min(h, level - Math.sin(phase) * h * 0.4));
		int parts = 72;
		int top = color(0.55f * a), clear = color(0);
		for (int i = 0; i < parts; i++) {
			double p = Math.PI * 2 * i / parts, q = Math.PI * 2 * (i + 1) / parts;
			float x1 = x + (float) Math.cos(p) * r, z1 = z + (float) Math.sin(p) * r;
			float x2 = x + (float) Math.cos(q) * r, z2 = z + (float) Math.sin(q) * r;
			tone = Themes.side(p);
			top = color(0.55f * a);
			face(x1, y + level, z1, top, x2, y + level, z2, top, x2, y + edge, z2, clear, x1, y + edge, z1, clear);
			point(i, x1, y + level, z1, width() * 1.2f, 1);
		}
		tone = 0;
		int first = color(a);
		tone = 1;
		strip(parts, true, first, color(a), c.espGlow);
	}

	// ---------- Ghost ----------

	/** Три огонька-кометы летают вокруг цели по наклонным орбитам: яркая голова и короткий хвост. */
	private static void ghosts(Vec3 base, float a, double time) {
		Config c = Config.INSTANCE;
		double h = shown.getBbHeight();
		double radius = (shown.getBbWidth() * 0.65 + 0.4) * c.espSize * (1 + 0.8 * (1 - a));
		// при появлении хвосты вырастают, при исчезновении укорачиваются
		double arc = 1.25 * c.espTrail * (0.35 + 0.65 * a);
		int length = Math.max(8, (int) (arc / 0.035));
		float thick = 0.6f + c.espWidth * 0.133f;
		for (int k = 0; k < 3; k++) {
			double shift = k * Math.PI * 2 / 3;
			// от хвоста к голове, чтобы голова рисовалась поверх
			for (int i = length - 1; i >= 0; i--) {
				float tail = 1 - i / (float) length;
				double angle = time * 4.5 + shift - arc * i / length;
				double height = h * (0.55 + 0.55 * Math.sin(angle + shift));
				Vec3 p = base.add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
				double distance = p.length();
				if (distance < 0.3) continue;
				Vec3 forward = p.scale(1 / distance);
				Vec3 right = new Vec3(-forward.z, 0, forward.x);
				right = right.lengthSqr() < 1.0e-6 ? new Vec3(1, 0, 0) : right.normalize();
				Vec3 up = right.cross(forward);

				float near = (float) Math.min(1, distance / 2.5);
				float size = (0.025f + 0.095f * tail * tail) * thick * near;
				tone = k / 2f;
				int glow = c.espGhostTheme ? color(1) : ghostColor(0x9FC4FF);
				int core = c.espGhostTheme ? light(color(1), 0.75f) : ghostColor(0xF2FAFF);
				if (c.espGlow > 0) dot(p, right, up, size * (1.7f + c.espGlow), fade(glow, 0.2f * c.espGlow * a * tail));
				dot(p, right, up, size * 1.25f, fade(core, 0.75f * a * tail));
				if (i == 0) {
					dot(p, right, up, size, fade(core, a));
					dot(p, right, up, size * 0.7f, fade(core, a));
				}
			}
		}
	}

	private static int ghostColor(int rgb) {
		return ((int) (255 * Math.max(0, Math.min(1, Config.INSTANCE.espAlpha))) << 24) | rgb;
	}

	// ---------- Hologram ----------

	/** Пентаграмма под ногами; в режиме Dual ещё одна над головой, крутится навстречу. */
	private static void hologram(float x, float y, float z, float w, float h, float a, double time) {
		Config c = Config.INSTANCE;
		float r = w * 1.35f * c.espSize * (1 + 0.5f * (1 - a));
		tone = 0;
		pentagram(x, y + 0.04f, z, r, time * 0.9, a);
		tone = 1;
		if (c.espHoloDual) pentagram(x, y + h + 0.35f, z, r * 0.75f, -time * 0.9, a);
	}

	private static void pentagram(float x, float y, float z, float r, double turn, float a) {
		float glow = Config.INSTANCE.espGlow;
		int line = light(color(a), 0.25f);
		// лучи звезды: каждая вершина соединяется через одну
		for (int i = 0; i < 5; i++) {
			double p = turn + Math.PI * 2 * (i * 2 % 5) / 5, q = turn + Math.PI * 2 * ((i * 2 + 2) % 5) / 5;
			point(0, x + (float) Math.cos(p) * r, y, z + (float) Math.sin(p) * r, width() * 0.9f, 1);
			point(1, x + (float) Math.cos(q) * r, y, z + (float) Math.sin(q) * r, width() * 0.9f, 1);
			strip(2, false, line, glow);
		}
		circleLine(x, y, z, r, width() * 0.9f, a, glow);
		circleLine(x, y, z, r * 1.16f, width() * 0.6f, 0.8f * a, glow);
		// мягкий круг света внутри
		int centre = color(0.16f * a), rim = color(0.02f * a);
		for (int i = 0; i < 40; i++) {
			double p = Math.PI * 2 * i / 40, q = Math.PI * 2 * (i + 1) / 40;
			face(x, y, z, centre, x + (float) Math.cos(p) * r, y, z + (float) Math.sin(p) * r, rim,
					x + (float) Math.cos(q) * r, y, z + (float) Math.sin(q) * r, rim, x, y, z, centre);
		}
	}

	private static void circleLine(float x, float y, float z, float r, float half, float a, float glow) {
		int parts = 64;
		for (int i = 0; i < parts; i++) {
			double p = Math.PI * 2 * i / parts;
			point(i, x + (float) Math.cos(p) * r, y, z + (float) Math.sin(p) * r, half, 1);
		}
		float before = tone;
		tone = 0;
		int first = color(a);
		tone = 1;
		strip(parts, true, first, color(a), glow);
		tone = before;
	}

	// ---------- Double Seal ----------

	/** Две круглые печати, у ног и над головой, соединённые тонкими лучами. */
	private static void seals(float x, float y, float z, float w, float h, float a, double time) {
		Config c = Config.INSTANCE;
		float r = w * 1.4f * c.espSize * (1 + 0.5f * (1 - a));
		float low = y + 0.04f, high = y + h + 0.3f, wide = r * 1.15f;
		double turn = time * 0.8;
		tone = 0;
		seal(x, low, z, r, turn, a);
		tone = 1;
		seal(x, high, z, wide, -turn, a);
		int beam = light(color(0.55f * a), 0.3f);
		for (int i = 0; i < 8; i++) {
			// верх и низ крутятся навстречу, а лучи слегка качаются между ними
			double p = Math.PI * 2 * i / 8 + turn * 0.25, q = p + 0.25 * Math.sin(time * 1.3 + i);
			line(x + (float) Math.cos(p) * r, low, z + (float) Math.sin(p) * r,
					x + (float) Math.cos(q) * wide, high, z + (float) Math.sin(q) * wide, 0.4f, beam, c.espGlow * 0.3f);
		}
	}

	private static void seal(float x, float y, float z, float r, double turn, float a) {
		float glow = Config.INSTANCE.espGlow;
		int ink = light(color(a), 0.3f);
		circleLine(x, y, z, r, width() * 0.65f, a, glow * 0.5f);
		circleLine(x, y, z, r * 0.78f, width() * 0.45f, 0.9f * a, glow * 0.3f);
		circleLine(x, y, z, r * 0.5f, width() * 0.45f, 0.85f * a, glow * 0.3f);
		// два больших треугольника внутри
		for (int k = 0; k < 2; k++) {
			for (int i = 0; i < 3; i++) {
				double p = turn + Math.PI * 2 * i / 3 + Math.PI / 3 * k;
				point(i, x + (float) Math.cos(p) * r * 0.78f, y, z + (float) Math.sin(p) * r * 0.78f, width() * 0.4f, 1);
			}
			strip(3, true, ink, glow * 0.3f);
		}
		// стрелки между внешними кольцами смотрят по ходу вращения
		for (int i = 0; i < 6; i++) {
			double p = turn * 1.4 + Math.PI * 2 * i / 6, back = p - 0.13, tip = p + 0.13;
			point(0, x + (float) Math.cos(tip) * r * 0.89f, y, z + (float) Math.sin(tip) * r * 0.89f, width() * 0.45f, 1);
			point(1, x + (float) Math.cos(back) * r * 0.99f, y, z + (float) Math.sin(back) * r * 0.99f, width() * 0.45f, 1);
			point(2, x + (float) Math.cos(back) * r * 0.79f, y, z + (float) Math.sin(back) * r * 0.79f, width() * 0.45f, 1);
			strip(3, true, ink, glow * 0.3f);
		}
	}

	private static void line(float x1, float y1, float z1, float x2, float y2, float z2, float thick, int color, float glow) {
		point(0, x1, y1, z1, width() * thick, 1);
		point(1, x2, y2, z2, width() * thick, 1);
		strip(2, false, color, glow);
	}

	// ---------- Lightning ----------

	/** Разряды, проходящие сквозь тело; каждый вспыхивает, гаснет и появляется в новом месте. */
	private static void lightning(float x, float y, float z, float w, float h, float a, long now) {
		Config c = Config.INSTANCE;
		int bolts = Math.max(2, Math.min(6, Math.round(c.espBolts)));
		for (int k = 0; k < bolts; k++) {
			long length = Math.max(90, (long) (260 / c.espSpeed));
			long shifted = now + k * length / bolts;
			long epoch = shifted / length;
			float flash = (float) Math.sqrt(Math.max(0, Math.sin(Math.PI * (shifted % length) / (double) length)));
			int seed = (int) epoch * 31 + k * 977;
			tone = k % 2;

			float r = w * 0.75f * c.espSize;
			double from = random(seed) * Math.PI * 2, to = from + Math.PI * (0.6 + 0.8 * random(seed + 1));
			float y1 = h * random(seed + 2), y2 = Math.max(0.05f, Math.min(h, y1 + (random(seed + 3) - 0.5f) * h * 0.9f));
			float ax = (float) Math.cos(from) * r, az = (float) Math.sin(from) * r;
			float bx = (float) Math.cos(to) * r, bz = (float) Math.sin(to) * r;
			int parts = 10;
			for (int i = 0; i < parts; i++) {
				float t = i / (float) (parts - 1);
				float jag = (float) Math.sin(t * Math.PI) * 0.17f * c.espSize;
				point(i, x + ax + (bx - ax) * t + (random(seed + 10 + i) - 0.5f) * jag * 2,
						y + y1 + (y2 - y1) * t + (random(seed + 30 + i) - 0.5f) * jag * 2,
						z + az + (bz - az) * t + (random(seed + 50 + i) - 0.5f) * jag * 2,
						width() * (0.35f + 0.75f * (float) Math.sin(Math.PI * (0.1 + 0.8 * t))), 1);
			}
			strip(parts, false, color(a * flash), Math.max(0.3f, c.espGlow));
			for (int i = 0; i < parts; i++) HALF[i] *= 0.4f;
			strip(parts, false, light(color(a * flash), 0.85f), 0);
		}
	}

	/** Псевдослучайное число 0..1 по номеру: без объектов и одинаковое весь кадр. */
	private static float random(int n) {
		n = (n << 13) ^ n;
		return ((n * (n * n * 15731 + 789221) + 1376312589) & 0x7FFFFFFF) / (float) Integer.MAX_VALUE;
	}

	// ---------- Chains ----------

	/** Две наклонные цепи из отдельных звеньев, вращаются навстречу. */
	private static void chains(float x, float y, float z, float w, float h, float a, double time) {
		Config c = Config.INSTANCE;
		float r = w * 1.05f * c.espSize * (1 + 0.6f * (1 - a));
		float link = 0.2f * c.espLink;
		int links = Math.max(8, Math.min(34, Math.round((float) (Math.PI * 2 * r) / (link * 0.74f))));
		for (int k = 0; k < 2; k++) {
			double direction = k == 0 ? 1 : -1;
			tone = k;
			float height = y + h * (k == 0 ? 0.64f : 0.38f) + (float) Math.sin(time * 1.6 + k * 2) * h * 0.06f;
			double lean = 0.42 * direction, lead = time * 0.35 * direction;
			for (int i = 0; i < links; i++) {
				double angle = Math.PI * 2 * i / links + time * 0.8 * direction;
				float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
				float rise = (float) Math.sin(lean);
				float cx = x + cos * r, cz = z + sin * r;
				float cy = height + (float) Math.sin(angle - lead) * rise * r;
				// направление вдоль цепи
				float tx = -sin, ty = (float) Math.cos(angle - lead) * rise, tz = cos;
				float tl = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
				tx /= tl; ty /= tl; tz /= tl;
				// соседние звенья повёрнуты под прямым углом: цепь выглядит объёмной
				float ux = cos, uy = 0, uz = sin;
				if (i % 2 == 0) {
					ux = ty * sin - tz * 0;
					uy = tz * cos - tx * sin;
					uz = tx * 0 - ty * cos;
				}
				for (int j = 0; j < 10; j++) {
					double s = Math.PI * 2 * j / 10;
					float along = (float) Math.cos(s) * link * 0.52f, side = (float) Math.sin(s) * link * 0.3f;
					point(j, cx + tx * along + ux * side, cy + ty * along + uy * side, cz + tz * along + uz * side,
							width() * 0.75f, 1);
				}
				strip(10, true, i % 2 == 0 ? color(a) : light(color(a), 0.3f), c.espGlow * 0.6f);
			}
		}
	}

	// ---------- Shards ----------

	/** Кристаллы на трёх орбитах разной высоты, каждый со своим размером и наклоном. */
	private static void shards(float x, float y, float z, float w, float h, float a, double time) {
		Config c = Config.INSTANCE;
		int count = Math.max(4, Math.min(18, Math.round(c.espShards)));
		for (int i = 0; i < count; i++) {
			int orbit = i % 3;
			tone = orbit * 0.5f;
			int onOrbit = (count - orbit + 2) / 3;
			double angle = Math.PI * 2 * (i / 3) / onOrbit + orbit * 1.3 + time * (orbit == 1 ? -0.7 : 0.9 - orbit * 0.15);
			float r = w * (orbit == 0 ? 1.05f : orbit == 1 ? 1.45f : 1.2f) * c.espSize * (1 + 0.8f * (1 - a));
			float cx = x + (float) Math.cos(angle) * r, cz = z + (float) Math.sin(angle) * r;
			float cy = y + h * (0.2f + 0.37f * orbit) + (float) Math.sin(time * 1.7 + i * 1.9) * 0.08f;
			float size = (0.75f + 0.55f * random(i * 7 + 3)) * c.espSize * (0.4f + 0.6f * a);
			crystal(cx, cy, cz, size, (random(i * 13 + 5) - 0.5f) * 1.1f, (float) angle * 1.3f,
					(float) (time * 1.4) + i, a);
		}
	}

	private static void crystal(float cx, float cy, float cz, float size, float tilt, float heading, float spin, float a) {
		float long1 = 0.19f * size, long2 = 0.11f * size, wide = 0.055f * size;
		// ось кристалла наклонена на tilt
		float ax = (float) (Math.sin(tilt) * Math.cos(heading)), ay = (float) Math.cos(tilt),
				az = (float) (Math.sin(tilt) * Math.sin(heading));
		// два направления поперёк оси
		float bx = ay, by = -ax, bz = 0;
		float bl = (float) Math.sqrt(bx * bx + by * by);
		bx /= bl; by /= bl;
		float dx = ay * bz - az * by, dy = az * bx - ax * bz, dz = ax * by - ay * bx;
		float[] v = SHARD;
		v[0] = cx + ax * long1; v[1] = cy + ay * long1; v[2] = cz + az * long1;
		v[3] = cx - ax * long2; v[4] = cy - ay * long2; v[5] = cz - az * long2;
		for (int k = 0; k < 4; k++) {
			double s = spin + Math.PI / 2 * k;
			float cos = (float) Math.cos(s) * wide, sin = (float) Math.sin(s) * wide;
			v[6 + k * 3] = cx + bx * cos + dx * sin;
			v[7 + k * 3] = cy + by * cos + dy * sin;
			v[8 + k * 3] = cz + bz * cos + dz * sin;
		}
		float glow = Config.INSTANCE.espGlow;
		int edge = light(color(0.9f * a), 0.55f);
		for (int k = 0; k < 4; k++) {
			int p = 6 + k * 3, q = 6 + (k + 1) % 4 * 3;
			// у граней разная яркость: так виден объём
			float shine = (float) (0.5 + 0.5 * Math.cos(spin + Math.PI / 2 * (k + 0.5)));
			int upper = light(color(0.75f * a), 0.12f + 0.45f * shine);
			int lower = Ui.mix(color(0.7f * a), color(0.7f * a) & 0xFF000000, 0.45f - 0.3f * shine);
			face(v[0], v[1], v[2], light(upper, 0.3f), v[p], v[p + 1], v[p + 2], upper,
					v[q], v[q + 1], v[q + 2], upper, v[0], v[1], v[2], light(upper, 0.3f));
			face(v[3], v[4], v[5], lower, v[p], v[p + 1], v[p + 2], lower,
					v[q], v[q + 1], v[q + 2], lower, v[3], v[4], v[5], lower);
			edge(v, 0, p, edge, glow);
			edge(v, p, q, edge, 0);
			edge(v, p, 3, edge, 0);
		}
	}

	private static void edge(float[] v, int from, int to, int color, float glow) {
		point(0, v[from], v[from + 1], v[from + 2], width() * 0.3f, 1);
		point(1, v[to], v[to + 1], v[to + 2], width() * 0.3f, 1);
		strip(2, false, color, glow * 0.5f);
	}

	// ---------- Halo ----------

	/** Пульсирующее кольцо над головой с бегущим по кругу бликом. */
	private static void halo(float x, float y, float z, float w, float h, float a, double time) {
		Config c = Config.INSTANCE;
		float pulse = (float) Math.sin(time * 3);
		float r = w * 0.72f * c.espSize * (1 + 0.05f * pulse) * (1 + 0.8f * (1 - a));
		float level = y + h + c.espHaloHeight + (float) Math.sin(time * 1.4) * 0.025f;
		int parts = 72;
		for (int i = 0; i < parts; i++) {
			double p = Math.PI * 2 * i / parts;
			float shine = (float) Math.pow(0.5 + 0.5 * Math.cos(p - time * 2.4), 4);
			point(i, x + (float) Math.cos(p) * r, level, z + (float) Math.sin(p) * r,
					width() * (1.1f + 1.1f * shine), 0.55f + 0.45f * shine);
		}
		tone = 0;
		int first = light(color(a), 0.2f);
		tone = 1;
		strip(parts, true, first, light(color(a), 0.2f), Math.max(0.2f, c.espGlow) * (1.2f + 0.3f * pulse));
		circleLine(x, level, z, r * 0.78f, width() * 0.35f, 0.5f * a, c.espGlow * 0.5f);
	}

	// ---------- Scan ----------

	/** Высоты внутри полосы: мягкие края и яркая линия посередине. */
	private static final float[] SCAN_AT = {-1, -0.55f, -0.12f, 0, 0.12f, 0.55f, 1};
	private static final float[] SCAN_ALPHA = {0, 0.55f, 0.75f, 0.95f, 0.75f, 0.55f, 0};
	/** Цвета с ролика: сиреневый, голубой, белый. */
	private static final int[] SCAN_COLORS = {0xA9A6FF, 0x9FC8FF, 0xE8ECFF};

	/** Бело-голубой блик ложится прямо на модель и ходит от головы до ног и обратно. */
	private static void scan(float x, float y, float z, float w, float h, float partial, float a, double time) {
		Config c = Config.INSTANCE;
		float yaw = shown.yBodyRotO + wrap(shown.yBodyRot - shown.yBodyRotO) * partial;
		double turn = Math.toRadians(yaw);
		float cos = (float) Math.cos(turn), sin = (float) Math.sin(turn);
		EntityType<?> type = shown.getType();
		boolean baby = shown.isBaby();
		boolean human = !baby && (type == EntityType.PLAYER || type == EntityType.ZOMBIE || type == EntityType.HUSK
				|| type == EntityType.DROWNED || type == EntityType.SKELETON || type == EntityType.STRAY
				|| type == EntityType.ZOMBIFIED_PIGLIN || type == EntityType.PIGLIN);
		boolean cow = !baby && (type == EntityType.COW || type == EntityType.MOOSHROOM);
		float top = human ? (shown.isCrouching() ? h * 1.1f : h * 1.04f) : h;
		float half = top * 0.3f * c.espSize;
		float level = (float) (-half * 0.6f + (top + half * 1.2f) * (0.5 + 0.5 * Math.cos(time * Math.PI / 1.4)));

		// шаги: ноги и руки качаются так же, как у самой модели
		float walk = shown.walkAnimation.position(partial), speed = Math.min(1, shown.walkAnimation.speed(partial));
		float swing = (float) Math.cos(walk * 0.6662f) * 1.4f * speed;
		if (human) {
			// пиксель модели; z вперёд
			float px = top / 32;
			Limb body = new Limb(x, y, z, cos, sin, px, level, half, a, time);
			body.box(-4, 4, 24, 32, -4, 4, 0, 0, 0);
			body.box(-4, 4, 12, 24, -2, 2, 0, 0, 0);
			boolean undead = type == EntityType.ZOMBIE || type == EntityType.HUSK || type == EntityType.DROWNED;
			// зомби держат руки перед собой
			float arms = undead ? 1.5708f : swing * 0.5f;
			float thin = type == EntityType.SKELETON || type == EntityType.STRAY ? 2 : 4;
			body.box(-4 - thin, -4, 12, 24, -2, 2, 22, 0, arms);
			body.box(4, 4 + thin, 12, 24, -2, 2, 22, 0, undead ? arms : -arms);
			body.box(-4, 0, 0, 12, -2, 2, 12, 0, swing);
			body.box(0, 4, 0, 12, -2, 2, 12, 0, -swing);
		} else if (cow) {
			Limb body = new Limb(x, y, z, cos, sin, 1 / 16f, level, half, a, time);
			body.box(-6, 6, 12, 22, -10, 8, 0, 0, 0);
			body.box(-4, 4, 16, 24, 8, 14, 0, 0, 0);
			for (int i = 0; i < 4; i++) {
				float left = i % 2 == 0 ? -6 : 2, front = i < 2 ? 4 : -9;
				body.box(left, left + 4, 0, 12, front, front + 4, 12, front + 2, (i == 0 || i == 3 ? swing : -swing));
			}
		} else {
			float side = w * 0.5f;
			new Limb(x, y, z, cos, sin, 1, level, half, a, time).box(-side, side, 0, h, -side, side, 0, 0, 0);
		}
		tone = 0;
	}

	private static float wrap(float degrees) {
		return degrees - 360 * Math.round(degrees / 360);
	}

	/** Где стоит цель и где сейчас полоса: на этом рисуются коробки частей тела. */
	private record Limb(float x, float y, float z, float cos, float sin, float unit, float level, float half,
			float a, double time) {
		/** Коробка в единицах unit; pivotY, pivotZ и angle — сустав, вокруг которого часть качается. */
		void box(float x1, float x2, float y1, float y2, float z1, float z2, float pivotY, float pivotZ, float angle) {
			// чуть больше самой модели, чтобы блик не спорил с ней за глубину
			float grow = unit >= 0.5f ? 0.006f : unit < 0.0625f ? 0.55f : 0.12f;
			float[][] v = new float[8][];
			for (int i = 0; i < 8; i++) {
				float lx = (i & 1) == 0 ? x1 - grow : x2 + grow;
				float ly = (i & 2) == 0 ? y1 - grow : y2 + grow;
				float lz = (i & 4) == 0 ? z1 - grow : z2 + grow;
				float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
				float dy = ly - pivotY, dz = lz - pivotZ;
				float ny = pivotY + dy * c + dz * s, nz = pivotZ - dy * s + dz * c;
				v[i] = new float[]{x + (lx * cos - nz * sin) * unit, ny * unit, z + (lx * sin + nz * cos) * unit};
			}
			// четыре боковые стороны, верх и низ
			int[][] faces = {{0, 1, 3, 2}, {1, 5, 7, 3}, {5, 4, 6, 7}, {4, 0, 2, 6}, {2, 3, 7, 6}, {0, 4, 5, 1}};
			for (int f = 0; f < 6; f++) slice(v[faces[f][0]], v[faces[f][1]], v[faces[f][2]], v[faces[f][3]], f / 6.0);
		}

		/** Грань режется на мелкие клетки, и у каждой вершины цвет по её высоте относительно полосы. */
		private void slice(float[] a0, float[] b0, float[] c0, float[] d0, double around) {
			int rows = 10;
			float[] low = null, high = null;
			for (int r = 0; r < rows; r++) {
				float s = r / (float) rows, e = (r + 1) / (float) rows;
				float[] p1 = between(a0, d0, s), p2 = between(b0, c0, s), p3 = between(b0, c0, e), p4 = between(a0, d0, e);
				if (Math.abs(p1[1] - level) > half && Math.abs(p2[1] - level) > half && Math.abs(p3[1] - level) > half
						&& Math.abs(p4[1] - level) > half && (p1[1] - level) * (p3[1] - level) > 0) continue;
				face(p1[0], y + p1[1], p1[2], at(p1[1], around), p2[0], y + p2[1], p2[2], at(p2[1], around + 0.16),
						p3[0], y + p3[1], p3[2], at(p3[1], around + 0.16), p4[0], y + p4[1], p4[2], at(p4[1], around));
			}
		}

		private int at(float height, double around) {
			return scanColor(around, Math.max(-1, Math.min(1, (height - level) / half)), a, time);
		}
	}

	private static float[] between(float[] a, float[] b, float t) {
		return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
	}

	/** Цвет точки полосы: around — место по кругу, t — высота внутри полосы от -1 до 1. */
	private static int scanColor(double around, float t, float a, double time) {
		Config c = Config.INSTANCE;
		int i = 0;
		while (i < SCAN_AT.length - 2 && t > SCAN_AT[i + 1]) i++;
		float k = Math.max(0, Math.min(1, (t - SCAN_AT[i]) / (SCAN_AT[i + 1] - SCAN_AT[i])));
		float alpha = (SCAN_ALPHA[i] + (SCAN_ALPHA[i + 1] - SCAN_ALPHA[i]) * k) * a;
		int color;
		if (c.espThemeSync) {
			double shift = around + t * 0.3 + time * 0.25;
			double at = (shift - Math.floor(shift)) * SCAN_COLORS.length;
			int first = (int) at % SCAN_COLORS.length;
			color = Ui.mix(argb(SCAN_COLORS[first], alpha), argb(SCAN_COLORS[(first + 1) % SCAN_COLORS.length], alpha),
					(float) (at - Math.floor(at)));
		} else {
			color = color(alpha);
		}
		// белая яркая линия посередине
		return light(color, Math.max(0, 1 - Math.abs(t) / 0.22f) * 0.85f);
	}

	/** Постоянный цвет с учётом общей прозрачности эффекта. */
	private static int argb(int rgb, float alpha) {
		return (int) (255 * Math.max(0, Math.min(1, alpha * Config.INSTANCE.espAlpha))) << 24 | rgb;
	}

	// ---------- примитивы ----------

	private static void point(int i, float x, float y, float z, float half, float alpha) {
		PX[i] = x; PY[i] = y; PZ[i] = z; HALF[i] = half; ALPHA[i] = alpha;
	}

	private static int fade(int color, float alpha) {
		return ((int) ((color >>> 24) * alpha) << 24) | (color & 0xFFFFFF);
	}

	/** Сплошная лента по точкам, повёрнутая к камере: соседние отрезки делят края, поэтому без швов. */
	private static void strip(int n, boolean closed, int color, float glow) {
		strip(n, closed, color, color, glow);
	}

	/** То же с переходом в другой цвет (по замкнутому кругу — туда и обратно). */
	private static void strip(int n, boolean closed, int color, int other, float glow) {
		for (int i = 0; i < n; i++) {
			int before = closed ? (i + n - 1) % n : Math.max(0, i - 1);
			int after = closed ? (i + 1) % n : Math.min(n - 1, i + 1);
			float tx = PX[after] - PX[before], ty = PY[after] - PY[before], tz = PZ[after] - PZ[before];
			float x = ty * PZ[i] - tz * PY[i], y = tz * PX[i] - tx * PZ[i], z = tx * PY[i] - ty * PX[i];
			float length = (float) Math.sqrt(x * x + y * y + z * z);
			if (length < 1.0e-6f) length = 1;
			SX[i] = x / length; SY[i] = y / length; SZ[i] = z / length;
		}
		int segments = closed ? n : n - 1;
		for (int i = 0; i < segments; i++) {
			int j = (i + 1) % n;
			int ci = fade(along(color, other, i, n, closed), ALPHA[i]);
			int cj = fade(along(color, other, j, n, closed), ALPHA[j]);
			side(i, j, -HALF[i], -HALF[j], HALF[i], HALF[j], ci, cj, ci, cj);
			if (glow <= 0) continue;
			int si = fade(ci, 0.45f * glow), sj = fade(cj, 0.45f * glow);
			float wide = 0.05f * glow;
			side(i, j, HALF[i], HALF[j], HALF[i] + wide, HALF[j] + wide, si, sj, fade(ci, 0), fade(cj, 0));
			side(i, j, -HALF[i], -HALF[j], -HALF[i] - wide, -HALF[j] - wide, si, sj, fade(ci, 0), fade(cj, 0));
		}
	}

	private static int along(int color, int other, int i, int n, boolean closed) {
		if (color == other) return color;
		float t = closed ? Themes.side(Math.PI * 2 * i / n) : i / (float) Math.max(1, n - 1);
		return Ui.mix(color, other, t);
	}

	private static void side(int i, int j, float a1, float a2, float b1, float b2, int ci, int cj, int di, int dj) {
		face(PX[i] + SX[i] * a1, PY[i] + SY[i] * a1, PZ[i] + SZ[i] * a1, ci,
				PX[j] + SX[j] * a2, PY[j] + SY[j] * a2, PZ[j] + SZ[j] * a2, cj,
				PX[j] + SX[j] * b2, PY[j] + SY[j] * b2, PZ[j] + SZ[j] * b2, dj,
				PX[i] + SX[i] * b1, PY[i] + SY[i] * b1, PZ[i] + SZ[i] * b1, di);
	}

	/** Четырёхугольник из чисел, виден с обеих сторон. */
	private static void face(float x1, float y1, float z1, int c1, float x2, float y2, float z2, int c2,
			float x3, float y3, float z3, int c3, float x4, float y4, float z4, int c4) {
		buffer.addVertex(matrix, x1, y1, z1).setColor(c1);
		buffer.addVertex(matrix, x2, y2, z2).setColor(c2);
		buffer.addVertex(matrix, x3, y3, z3).setColor(c3);
		buffer.addVertex(matrix, x4, y4, z4).setColor(c4);
		buffer.addVertex(matrix, x4, y4, z4).setColor(c4);
		buffer.addVertex(matrix, x3, y3, z3).setColor(c3);
		buffer.addVertex(matrix, x2, y2, z2).setColor(c2);
		buffer.addVertex(matrix, x1, y1, z1).setColor(c1);
	}

	// ---------- Nexor ----------

	/** Четыре мягких светящихся уголка вокруг тела и огоньки, всегда повёрнуты к тебе. */
	private static void frame(Vec3 base, float a, double time) {
		Config c = Config.INSTANCE;
		double h = shown.getBbHeight();
		Vec3 middle = base.add(0, h * 0.54, 0);
		double distance = middle.length();
		if (distance < 0.8) return;
		Vec3 forward = middle.scale(1 / distance);
		Vec3 right = new Vec3(-forward.z, 0, forward.x);
		right = right.lengthSqr() < 1.0e-6 ? new Vec3(1, 0, 0) : right.normalize();
		Vec3 up = right.cross(forward);
		// чуть ближе к камере, чтобы тело не закрывало уголки
		Vec3 centre = middle.subtract(forward.scale(Math.min(0.45, shown.getBbWidth() * 0.7)));

		// при включении уголки «слетаются», потом слегка дышат
		double wanted = shown.getBbWidth() * 0.68 * c.espSize;
		// вблизи рамка уменьшается вместе с расстоянием и не закрывает пол-экрана
		float near = (float) Math.min(1, distance * 0.11 * c.espSize / wanted);
		float half = (float) (wanted * near * (1 + 0.7 * (1 - a) + 0.05 * Math.sin(time * 3)));
		// крутится то в одну, то в другую сторону
		double turn = c.espRotate ? Math.sin(time * 1.1) * Math.PI : 0;
		Vec3 x = right.scale(Math.cos(turn)).add(up.scale(Math.sin(turn)));
		Vec3 y = up.scale(Math.cos(turn)).subtract(right.scale(Math.sin(turn)));

		// при уроне краснеет и гаснет обратно плавно
		float hurt = c.espHurt ? Math.min(1, shown.hurtTime / 10f) : 0;
		tone = 1;
		int second = color(a);
		tone = 0;
		int low = Ui.mix(color(a), ((int) (255 * a * c.espAlpha) << 24) | 0xFF5A36, hurt);
		int high = Ui.mix(Ui.mix(second, ((int) (255 * a * c.espAlpha) << 24) | 0xF4ECFF, 0.15f),
				((int) (255 * a * c.espAlpha) << 24) | 0xFF4F9A, hurt);

		float arm = half * 0.62f;
		float radius = arm * 0.75f * c.espRound;
		for (int sx = -1; sx <= 1; sx += 2) {
			for (int sy = -1; sy <= 1; sy += 2) {
				List<float[]> path = bracket(sx, sy, half, arm, radius);
				ribbon(centre, x, y, path, width() * 2.0f * near, sy > 0 ? high : low, c.espGlow * near);
			}
		}
		orbit(base, right, up, a * (0.4f + 0.6f * near), time, high, low);
	}

	/** Уголок: от конца одной стороны через скругление к концу другой. */
	private static List<float[]> bracket(int sx, int sy, float half, float arm, float radius) {
		float r = Math.max(0.01f, Math.min(radius, arm));
		List<float[]> path = new ArrayList<>();
		path.add(new float[]{sx * (half - arm), sy * half});
		for (int i = 0; i <= 8; i++) {
			double angle = Math.PI / 2 * (1 - i / 8.0);
			path.add(new float[]{sx * (half - r + (float) Math.cos(angle) * r), sy * (half - r + (float) Math.sin(angle) * r)});
		}
		path.add(new float[]{sx * half, sy * (half - arm)});
		return path;
	}

	/** Сплошная лента по точкам плоскости: без швов, с круглыми концами и свечением. */
	private static void ribbon(Vec3 centre, Vec3 x, Vec3 y, List<float[]> path, float half, int color, float glow) {
		List<Vec3> points = new ArrayList<>(), sides = new ArrayList<>();
		for (float[] p : path) points.add(centre.add(x.scale(p[0])).add(y.scale(p[1])));
		for (int i = 0; i < path.size(); i++) {
			float[] before = path.get(Math.max(0, i - 1)), after = path.get(Math.min(path.size() - 1, i + 1));
			float dx = after[0] - before[0], dy = after[1] - before[1];
			float length = (float) Math.sqrt(dx * dx + dy * dy);
			sides.add(x.scale(-dy / length).add(y.scale(dx / length)));
		}
		int soft = ((int) ((color >>> 24) * 0.55f * glow) << 24) | (color & 0xFFFFFF);
		int clear = color & 0xFFFFFF;
		float wide = half + 0.09f * glow;
		for (int i = 0; i + 1 < points.size(); i++) {
			Vec3 p = points.get(i), q = points.get(i + 1), sp = sides.get(i), sq = sides.get(i + 1);
			Vec3 p1 = p.add(sp.scale(half)), q1 = q.add(sq.scale(half));
			Vec3 p2 = p.subtract(sp.scale(half)), q2 = q.subtract(sq.scale(half));
			quad(p1, q1, q2, p2, color, color, color, color);
			if (glow <= 0) continue;
			quad(p1, q1, q.add(sq.scale(wide)), p.add(sp.scale(wide)), soft, soft, clear, clear);
			quad(p2, q2, q.subtract(sq.scale(wide)), p.subtract(sp.scale(wide)), soft, soft, clear, clear);
		}
		int last = points.size() - 1;
		cap(points.get(0), sides.get(0), points.get(0).subtract(points.get(1)), half, wide, color, soft, glow);
		cap(points.get(last), sides.get(last), points.get(last).subtract(points.get(last - 1)), half, wide, color, soft, glow);
	}

	/** Полукруглый конец ленты. */
	private static void cap(Vec3 end, Vec3 side, Vec3 outward, float half, float wide, int color, int soft, float glow) {
		Vec3 out = outward.normalize();
		int clear = color & 0xFFFFFF;
		for (int i = 0; i < 6; i++) {
			double p = Math.PI * i / 6, q = Math.PI * (i + 1) / 6;
			Vec3 first = side.scale(Math.cos(p)).add(out.scale(Math.sin(p)));
			Vec3 second = side.scale(Math.cos(q)).add(out.scale(Math.sin(q)));
			quad(end, end.add(first.scale(half)), end.add(second.scale(half)), end, color, color, color, color);
			if (glow > 0) {
				quad(end.add(first.scale(half)), end.add(second.scale(half)),
						end.add(second.scale(wide)), end.add(first.scale(wide)), soft, soft, clear, clear);
			}
		}
	}

	/** Мягкие огоньки, медленно кружащие вокруг цели. */
	private static void orbit(Vec3 base, Vec3 right, Vec3 up, float a, double time, int high, int low) {
		int count = Math.round(Config.INSTANCE.espParticles);
		double h = shown.getBbHeight();
		for (int i = 0; i < count; i++) {
			double life = (time * (0.11 + (i % 5) * 0.02) + i * 0.618) % 1;
			double angle = i * 2.399 + time * (i % 2 == 0 ? 0.5 : -0.4);
			double radius = shown.getBbWidth() * (0.9 + 0.9 * ((i * 0.381) % 1));
			Vec3 p = base.add(Math.cos(angle) * radius, life * h * 1.15, Math.sin(angle) * radius);
			float fade = (float) Math.sin(life * Math.PI);
			float size = 0.035f + 0.035f * (float) ((i * 0.737) % 1);
			int tone = i % 2 == 0 ? high : low;
			dot(p, right, up, size, ((int) ((tone >>> 24) * fade) << 24) | (tone & 0xFFFFFF));
		}
	}

	/** Круглая точка с мягкими краями. */
	private static void dot(Vec3 p, Vec3 right, Vec3 up, float size, int color) {
		int clear = color & 0xFFFFFF;
		for (int k = 0; k < 8; k++) {
			double s = Math.PI * 2 * k / 8, e = Math.PI * 2 * (k + 1) / 8;
			Vec3 p1 = p.add(right.scale(Math.cos(s) * size)).add(up.scale(Math.sin(s) * size));
			Vec3 p2 = p.add(right.scale(Math.cos(e) * size)).add(up.scale(Math.sin(e) * size));
			quad(p, p1, p2, p, color, clear, clear, color);
		}
	}

	/** Четырёхугольник, видимый с обеих сторон. */
	private static void quad(Vec3 p1, Vec3 p2, Vec3 p3, Vec3 p4, int c1, int c2, int c3, int c4) {
		Vec3[] p = {p1, p2, p3, p4};
		int[] c = {c1, c2, c3, c4};
		for (int k = 0; k < 4; k++) vertex(p[k], c[k]);
		for (int k = 3; k >= 0; k--) vertex(p[k], c[k]);
	}

	private static void vertex(Vec3 p, int color) {
		buffer.addVertex(matrix, (float) p.x, (float) p.y, (float) p.z).setColor(color);
	}
}
