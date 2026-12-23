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
 * Подсветка текущей цели (в кого целишься или кого ударил): рамка, призраки, кольцо.
 * Рисуется с проверкой глубины: сквозь стены и на невидимых не видно.
 * Все точки считаются относительно камеры, чтобы линии не дрожали на больших координатах.
 */
public final class TargetEsp {
	private static LivingEntity shown;
	private static int mode;
	private static float appear;
	private static long last = System.nanoTime();

	private static VertexConsumer buffer;
	private static Matrix4f matrix;

	public static void draw(VertexConsumer out, Matrix4f m, Vec3 camera, float partial) {
		Config c = Config.INSTANCE;
		Minecraft mc = Minecraft.getInstance();
		long nano = System.nanoTime();
		float frame = Math.min(0.1f, (nano - last) / 1.0e9f);
		last = nano;
		long now = System.currentTimeMillis();
		if (c.espMode > 2) c.espMode = 1;

		LivingEntity wanted = c.targetEsp && valid(mc, Effects.target, now) ? Effects.target : null;
		// смена цели или режима: старый эффект плавно гаснет, потом появляется новый
		if (wanted != shown || mode != c.espMode) {
			appear -= frame * 6;
			if (appear <= 0 || shown == null) {
				appear = 0;
				shown = wanted;
				mode = c.espMode;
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
		Vec3 world = shown.getPosition(partial);
		Vec3 base = world.subtract(camera);
		float a = appear * appear * (3 - 2 * appear);
		double time = (now % 1_000_000) / 1000.0 * c.espSpeed;

		switch (mode) {
			case 1 -> ghosts(base, a, time);
			case 2 -> ring(base, a, time);
			default -> {
				if (c.espBox) box(base, a, time);
				else frame(base, a, time);
			}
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
		int rgb = c.espRainbow
				? java.awt.Color.HSBtoRGB((System.currentTimeMillis() % 4000L) / 4000f, 0.65f, 1f)
				: Config.hex(c.espColor);
		return ((int) (255 * Math.max(0, Math.min(1, alpha * c.espAlpha))) << 24) | (rgb & 0xFFFFFF);
	}

	private static float width() {
		return Config.INSTANCE.espWidth * 0.004f;
	}

	// ---------- режим 1: рамка ----------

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
		int low = Ui.mix(color(a), ((int) (255 * a * c.espAlpha) << 24) | 0xFF5A36, hurt);
		int high = Ui.mix(Ui.mix(color(a), ((int) (255 * a * c.espAlpha) << 24) | 0xF4ECFF, 0.55f),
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

	/** Объёмная рамка со скруглёнными углами. */
	private static void box(Vec3 base, float a, double time) {
		Config c = Config.INSTANCE;
		float half = (shown.getBbWidth() * 0.75f) * (1 + 0.35f * (1 - a));
		double h = shown.getBbHeight() + 0.1;
		List<float[]> shape = rounded(half, half, c.espRound * half);

		List<Vec3> bottom = new ArrayList<>(), top = new ArrayList<>(), scan = new ArrayList<>();
		double level = h * (0.5 - 0.5 * Math.cos(time * 2));
		for (float[] p : shape) {
			bottom.add(base.add(p[0], 0.02, p[1]));
			top.add(base.add(p[0], h, p[1]));
			scan.add(base.add(p[0], level, p[1]));
		}
		if (c.espFill) {
			for (int i = 0; i < shape.size(); i++) {
				int j = (i + 1) % shape.size();
				quad(bottom.get(i), bottom.get(j), top.get(j), top.get(i),
						color(0.20f * a), color(0.20f * a), color(0.02f * a), color(0.02f * a));
			}
		}
		loop(bottom, width(), color(a), c.espGlow);
		loop(top, width(), color(a), c.espGlow);
		loop(scan, width() * 0.6f, color(0.6f * a), c.espGlow);
		// стойки посередине каждого скругления
		int step = shape.size() / 4;
		for (int k = 0; k < 4; k++) {
			int i = k * step + step / 2;
			line(bottom.get(i), top.get(i), width(), color(a), c.espGlow);
		}
	}

	/** Контур прямоугольника со скруглёнными углами: 4 дуги по 7 точек. */
	private static List<float[]> rounded(float halfW, float halfH, float radius) {
		float r = Math.max(0.001f, Math.min(radius, Math.min(halfW, halfH)));
		float[][] centres = {{halfW - r, halfH - r}, {-halfW + r, halfH - r}, {-halfW + r, -halfH + r}, {halfW - r, -halfH + r}};
		List<float[]> points = new ArrayList<>();
		for (int k = 0; k < 4; k++) {
			for (int i = 0; i <= 6; i++) {
				double angle = Math.PI / 2 * (k + i / 6.0);
				points.add(new float[]{centres[k][0] + (float) Math.cos(angle) * r, centres[k][1] + (float) Math.sin(angle) * r});
			}
		}
		return points;
	}

	// ---------- режим 2: призраки ----------

	/** Две светящиеся линии кружат вокруг цели навстречу друг другу. */
	private static void ghosts(Vec3 base, float a, double time) {
		Config c = Config.INSTANCE;
		double h = shown.getBbHeight();
		double radius = shown.getBbWidth() * 0.95 * c.espSize * (1 + 0.8 * (1 - a));
		int length = Math.round(44 * c.espTrail);
		float thick = 0.6f + c.espWidth * 0.13f;
		for (int k = 0; k < 2; k++) {
			int direction = k == 0 ? 1 : -1;
			for (int i = length - 1; i >= 0; i--) {
				double moment = time * 3.2 - i * 0.07;
				double angle = direction * moment + k * Math.PI;
				double height = h * (0.5 + 0.34 * Math.sin(moment * 0.55 + k * Math.PI));
				Vec3 p = base.add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
				double distance = p.length();
				if (distance < 0.3) continue;
				Vec3 forward = p.scale(1 / distance);
				Vec3 right = new Vec3(-forward.z, 0, forward.x);
				right = right.lengthSqr() < 1.0e-6 ? new Vec3(1, 0, 0) : right.normalize();
				Vec3 up = right.cross(forward);

				float tail = 1 - i / (float) length;
				float near = (float) Math.min(1, distance / 2.5);
				float size = (0.018f + 0.055f * tail) * thick * near;
				if (c.espGlow > 0) dot(p, right, up, size * (1.4f + c.espGlow), color(0.28f * c.espGlow * a * tail));
				dot(p, right, up, size, color(0.85f * a * tail));
				// яркая голова линии
				if (i == 0) dot(p, right, up, size * 0.55f, ((int) (255 * a) << 24) | 0xFFFFFF);
			}
		}
	}

	// ---------- режим 3: кольцо ----------

	/** Кольцо плавно ходит вверх-вниз по телу и тянет за собой мягкий шлейф. */
	private static void ring(Vec3 base, float a, double time) {
		Config c = Config.INSTANCE;
		double h = shown.getBbHeight();
		double r = shown.getBbWidth() * 0.9 * c.espSize * (1 + 0.6 * (1 - a));
		double phase = time * 2.4;
		double level = h * (0.5 - 0.5 * Math.cos(phase));
		// шлейф всегда позади движения и без скачков исчезает в верхней и нижней точке
		double edge = Math.max(0, Math.min(h, level - Math.sin(phase) * h * 0.4));
		int parts = 56;
		for (int i = 0; i < parts; i++) {
			double p = Math.PI * 2 * i / parts, q = Math.PI * 2 * (i + 1) / parts;
			Vec3 p1 = base.add(Math.cos(p) * r, level, Math.sin(p) * r);
			Vec3 q1 = base.add(Math.cos(q) * r, level, Math.sin(q) * r);
			Vec3 p2 = new Vec3(p1.x, base.y + edge, p1.z), q2 = new Vec3(q1.x, base.y + edge, q1.z);
			quad(p1, q1, q2, p2, color(0.55f * a), color(0.55f * a), color(0), color(0));
			line(p1, q1, width() * 1.2f, color(a), c.espGlow);
		}
	}

	// ---------- примитивы ----------

	private static void loop(List<Vec3> points, float width, int color, float glow) {
		for (int i = 0; i < points.size(); i++) line(points.get(i), points.get((i + 1) % points.size()), width, color, glow);
	}

	/** Линия, развёрнутая к камере, с мягким свечением по краям. */
	private static void line(Vec3 a, Vec3 b, float width, int color, float glow) {
		Vec3 side = b.subtract(a).cross(a.add(b).scale(0.5));
		if (side.lengthSqr() < 1.0e-12) return;
		side = side.normalize();
		Vec3 core = side.scale(width);
		quad(a.add(core), b.add(core), b.subtract(core), a.subtract(core), color, color, color, color);
		if (glow <= 0) return;
		Vec3 wide = side.scale(width + 0.05f * glow);
		int soft = ((int) ((color >>> 24) * 0.45f * glow) << 24) | (color & 0xFFFFFF);
		int clear = color & 0xFFFFFF;
		quad(a.add(core), b.add(core), b.add(wide), a.add(wide), soft, soft, clear, clear);
		quad(a.subtract(core), b.subtract(core), b.subtract(wide), a.subtract(wide), soft, soft, clear, clear);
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
