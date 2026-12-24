package com.nightvisual;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Круги под прыжком: неон, двойная волна, надпись, снег. */
public final class JumpCircles {
	private static final int SEGMENTS = 64;
	private static final String TEXT = "NIGHT VISUAL * NIGHT VISUAL * ";

	public static long lifeMillis() {
		return (long) (Config.INSTANCE.circleTime * 1000);
	}

	public static void draw(VertexConsumer b, Matrix4f m, Vec3 center, long age) {
		float t = Math.max(0, Math.min(1, age / (float) lifeMillis()));
		// расширяется быстро в начале и мягко в конце
		float grow = 1 - (1 - t) * (1 - t) * (1 - t);
		float radius = 0.3f + grow * (Config.INSTANCE.circleRadius - 0.3f);
		// быстро появляется, в последней части гаснет
		float fade = Math.min(1, t * 10) * Math.min(1, (1 - t) / 0.45f);

		switch (Config.INSTANCE.circleStyle) {
			case 1 -> waves(b, m, center, radius, fade);
			case 2 -> text(b, m, center, radius, fade, age);
			case 3 -> snow(b, m, center, radius, fade, age);
			default -> neon(b, m, center, radius, fade);
		}
	}

	private static int color(float alpha) {
		return ((int) (255 * Math.max(0, Math.min(1, alpha))) << 24) | Themes.flow(0);
	}

	/** Тонкая яркая линия с мягким свечением по обе стороны. */
	private static void neon(VertexConsumer b, Matrix4f m, Vec3 c, float r, float fade) {
		int clear = color(0);
		ring(b, m, c, r - 0.28f, r - 0.02f, clear, color(0.45f * fade));
		ring(b, m, c, r - 0.02f, r + 0.02f, color(fade), color(fade));
		ring(b, m, c, r + 0.02f, r + 0.16f, color(0.45f * fade), clear);
	}

	/** Два кольца: второе идёт следом. */
	private static void waves(VertexConsumer b, Matrix4f m, Vec3 c, float r, float fade) {
		ring(b, m, c, r - 0.05f, r, color(fade), color(fade));
		float second = r * 0.65f;
		ring(b, m, c, second - 0.035f, second, color(0.6f * fade), color(0.6f * fade));
	}

	/** Вращающаяся надпись между двумя тонкими кольцами. */
	private static void text(VertexConsumer b, Matrix4f m, Vec3 c, float r, float fade, long age) {
		double cell = Math.PI * 2 / TEXT.length();
		float height = (float) (cell * r * 1.15);
		double turn = age / 3500.0 * Math.PI * 2;
		float width = 0.008f + r * 0.008f;
		int main = color(fade);

		for (int i = 0; i < TEXT.length(); i++) {
			double start = turn + i * cell + cell * 0.18;
			for (float[] s : glyph(TEXT.charAt(i))) {
				double a1 = start + s[0] / 4 * cell * 0.64, a2 = start + s[2] / 4 * cell * 0.64;
				float r1 = r + (s[1] / 6 - 0.5f) * height, r2 = r + (s[3] / 6 - 0.5f) * height;
				line(b, m, c, x(a1, r1), z(a1, r1), x(a2, r2), z(a2, r2), width, main);
			}
		}
		float outer = r + height * 0.75f, inner = r - height * 0.75f;
		ring(b, m, c, outer, outer + 0.025f, color(0.8f * fade), color(0.8f * fade));
		ring(b, m, c, inner - 0.025f, inner, color(0.8f * fade), color(0.8f * fade));
		ring(b, m, c, outer + 0.025f, outer + 0.18f, color(0.3f * fade), color(0));
	}

	/** Кольцо со снежинками. */
	private static void snow(VertexConsumer b, Matrix4f m, Vec3 c, float r, float fade, long age) {
		ring(b, m, c, r - 0.03f, r, color(0.7f * fade), color(0.7f * fade));
		ring(b, m, c, r - 0.3f, r - 0.03f, color(0), color(0.25f * fade));
		int white = ((int) (255 * fade) << 24) | 0xFFFFFF;
		float size = 0.05f + r * 0.09f;
		double turn = age / 2000.0;
		for (int i = 0; i < 8; i++) {
			double at = turn + Math.PI * 2 * i / 8;
			float cx = x(at, r), cz = z(at, r);
			for (int arm = 0; arm < 6; arm++) {
				double dir = turn * 2 + Math.PI * 2 * arm / 6;
				line(b, m, c, cx, cz, cx + x(dir, size), cz + z(dir, size), 0.01f, white);
				// веточки на луче
				float bx = cx + x(dir, size * 0.6f), bz = cz + z(dir, size * 0.6f);
				for (int side = -1; side <= 1; side += 2) {
					double branch = dir + side * Math.PI / 4;
					line(b, m, c, bx, bz, bx + x(branch, size * 0.35f), bz + z(branch, size * 0.35f), 0.007f, white);
				}
			}
		}
	}

	/** Буква из отрезков {x1, y1, x2, y2} в сетке 4 на 6. */
	private static float[][] glyph(char ch) {
		return switch (ch) {
			case 'N' -> new float[][]{{0, 0, 0, 6}, {0, 6, 4, 0}, {4, 0, 4, 6}};
			case 'I' -> new float[][]{{2, 0, 2, 6}, {1, 0, 3, 0}, {1, 6, 3, 6}};
			case 'G' -> new float[][]{{4, 6, 0, 6}, {0, 6, 0, 0}, {0, 0, 4, 0}, {4, 0, 4, 3}, {4, 3, 2, 3}};
			case 'H' -> new float[][]{{0, 0, 0, 6}, {4, 0, 4, 6}, {0, 3, 4, 3}};
			case 'T' -> new float[][]{{0, 6, 4, 6}, {2, 6, 2, 0}};
			case 'V' -> new float[][]{{0, 6, 2, 0}, {2, 0, 4, 6}};
			case 'S' -> new float[][]{{4, 6, 0, 6}, {0, 6, 0, 3}, {0, 3, 4, 3}, {4, 3, 4, 0}, {4, 0, 0, 0}};
			case 'U' -> new float[][]{{0, 6, 0, 0}, {0, 0, 4, 0}, {4, 0, 4, 6}};
			case 'A' -> new float[][]{{0, 0, 2, 6}, {2, 6, 4, 0}, {1, 3, 3, 3}};
			case 'L' -> new float[][]{{0, 6, 0, 0}, {0, 0, 4, 0}};
			case '*' -> new float[][]{{1, 3, 3, 3}, {2, 2, 2, 4}};
			default -> new float[0][];
		};
	}

	private static float x(double angle, float r) {
		return (float) (Math.cos(angle) * r);
	}

	private static float z(double angle, float r) {
		return (float) (Math.sin(angle) * r);
	}

	/** Плоская линия на земле; координаты относительно центра круга. */
	private static void line(VertexConsumer b, Matrix4f m, Vec3 c, float x1, float z1, float x2, float z2,
			float half, int color) {
		float dx = x2 - x1, dz = z2 - z1;
		float length = (float) Math.sqrt(dx * dx + dz * dz);
		if (length < 1.0e-4f) return;
		float ux = dx / length * half, uz = dz / length * half;
		float px = -uz, pz = ux;
		float y = (float) c.y + 0.004f;
		float ox = (float) c.x, oz = (float) c.z;
		float[][] v = {
				{ox + x1 - ux + px, oz + z1 - uz + pz}, {ox + x2 + ux + px, oz + z2 + uz + pz},
				{ox + x2 + ux - px, oz + z2 + uz - pz}, {ox + x1 - ux - px, oz + z1 - uz - pz}};
		for (int k = 0; k < 4; k++) b.addVertex(m, v[k][0], y, v[k][1]).setColor(color);
		for (int k = 3; k >= 0; k--) b.addVertex(m, v[k][0], y, v[k][1]).setColor(color);
	}

	private static void ring(VertexConsumer b, Matrix4f m, Vec3 c, float inner, float outer,
			int innerColor, int outerColor) {
		float y = (float) c.y;
		float ox = (float) c.x, oz = (float) c.z;
		for (int i = 0; i < SEGMENTS; i++) {
			double a1 = Math.PI * 2 * i / SEGMENTS, a2 = Math.PI * 2 * (i + 1) / SEGMENTS;
			float[][] v = {
					{ox + x(a1, inner), oz + z(a1, inner)}, {ox + x(a1, outer), oz + z(a1, outer)},
					{ox + x(a2, outer), oz + z(a2, outer)}, {ox + x(a2, inner), oz + z(a2, inner)}};
			int[] col = {innerColor, outerColor, outerColor, innerColor};
			for (int k = 0; k < 4; k++) b.addVertex(m, v[k][0], y, v[k][1]).setColor(col[k]);
			for (int k = 3; k >= 0; k--) b.addVertex(m, v[k][0], y, v[k][1]).setColor(col[k]);
		}
	}
}
