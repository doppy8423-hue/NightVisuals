package com.nightvisual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/** Свои позы и удары мечом и инструментами от первого лица. Меняется только картинка. */
public final class SwingAnimations {
	private static long start;
	private static float previous;

	/** Свой таймер удара, чтобы длительность настраивалась и удар не обрывался. */
	private static float progress(float vanilla) {
		long now = System.currentTimeMillis();
		float length = Math.max(0.1f, Config.INSTANCE.swingTime) * 1000;
		boolean clicked = vanilla > 0 && (previous == 0 || vanilla < previous);
		if (clicked && now - start > length * 0.7f) start = now;
		previous = vanilla;
		float p = (now - start) / length;
		return p >= 1 ? 0 : p;
	}

	/**
	 * Smooth: предмет лежит в руке как обычно и при ударе только мягко наклоняется
	 * вперёд и возвращается, без проседания и без ухода в центр экрана.
	 */
	private static void smooth(PoseStack pose, float p, float k, int side) {
		float t = (float) Math.sin(Math.PI * Math.pow(p, 0.75));
		float f = t * t * (3 - 2 * t) * k;
		float size = Config.INSTANCE.swingSize;
		// вращаем вокруг точки, где ванильная игра держит предмет
		pose.translate(side * 0.56f, -0.52f, -0.72f - 0.06f * f);
		pose.mulPose(Axis.YP.rotationDegrees(side * (45 - 20 * f)));
		pose.mulPose(Axis.ZP.rotationDegrees(side * -20 * f));
		pose.mulPose(Axis.XP.rotationDegrees(-70 * f));
		pose.mulPose(Axis.YP.rotationDegrees(side * -45));
		pose.scale(size, size, size);
		pose.translate(-side * 0.56f, 0.52f, 0.72f);
	}

	/**
	 * Ставит предмет в позу выбранного стиля. side: 1 правая рука, -1 левая.
	 * Вызывается до ванильных преобразований и отменяет их, чтобы задать позу целиком.
	 */
	public static void apply(PoseStack pose, float vanilla, int side) {
		Config c = Config.INSTANCE;
		float p = progress(vanilla);
		float k = c.swingPower;
		if (c.swingStyle == 6) {
			smooth(pose, p, k, side);
			return;
		}
		float s = (float) Math.sin(Math.sqrt(p) * Math.PI) * k;
		float w = (float) Math.sin(p * Math.PI) * k;
		// место рукояти, поворот, наклон от себя и угол клинка на экране
		float x, y, z, yaw, pitch, angle;
		switch (c.swingStyle) {
			case 1 -> { // свайп
				x = 0.46f - 0.32f * s; y = -0.36f + 0.06f * s; z = -0.74f;
				yaw = -20 - 20 * s; pitch = -10 - 65 * s; angle = 80 + 75 * s;
			}
			case 2 -> { // удар сверху
				x = 0.46f - 0.14f * s; y = -0.34f - 0.02f * s; z = -0.74f - 0.08f * s;
				yaw = -30; pitch = 10 - 80 * s; angle = 70 + 30 * s;
			}
			case 3 -> { // широкий взмах
				x = 0.46f - 0.30f * w; y = -0.38f + 0.08f * w; z = -0.72f - 0.10f * w;
				yaw = -30 + 15 * w; pitch = -10 - 35 * w; angle = 85 + 85 * w;
			}
			case 4 -> { // укол
				x = 0.42f - 0.14f * w; y = -0.30f; z = -0.68f - 0.35f * w;
				yaw = -15; pitch = -52 - 20 * w; angle = 102;
			}
			case 5 -> { // вращение
				x = 0.42f - 0.06f * w; y = -0.28f; z = -0.78f;
				yaw = -25; pitch = -12; angle = 85 + 360 * p * p * (3 - 2 * p);
			}
			default -> { // как в 1.7
				x = 0.42f - 0.12f * s; y = -0.36f - 0.02f * s; z = -0.72f - 0.05f * s;
				yaw = -35 + 10 * s; pitch = -15 - 70 * s; angle = 108 + 12 * s;
			}
		}
		// у левой руки всё зеркально; в текстуре клинок идёт под углом 45 градусов
		float roll = side > 0 ? angle - 45 : 135 - angle;
		float grip = 3.5f / 16f - 0.5f;
		float scale = 0.54f * c.swingSize / 0.68f;

		pose.translate(side * x, y, z);
		pose.mulPose(Axis.YP.rotationDegrees(side * yaw));
		pose.mulPose(Axis.XP.rotationDegrees(pitch));
		pose.mulPose(Axis.ZP.rotationDegrees(roll));
		pose.scale(scale, scale, scale);
		pose.translate(-grip * 0.68f, -grip * 0.68f, 0);
		// отменяем ванильный поворот модели меча и положение руки
		pose.mulPose(Axis.ZP.rotationDegrees(-25));
		pose.mulPose(Axis.YP.rotationDegrees(90));
		pose.translate(-side * 1.13f / 16f, -3.2f / 16f, -1.13f / 16f);
		pose.translate(-side * 0.56f, 0.52f, 0.72f);
	}

	/** Свой меч или нож вместо ванильного меча. true — ванильный предмет не рисовать. */
	public static boolean weapon(PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector collector,
			net.minecraft.client.player.AbstractClientPlayer player, net.minecraft.world.InteractionHand hand,
			net.minecraft.world.item.ItemStack stack, float swing, float equip, int light) {
		Weapons.Model m = Weapons.byId(Config.INSTANCE.weapon);
		if (m == null || hand != net.minecraft.world.InteractionHand.MAIN_HAND || player.isScoping() || !Weapons.sword(stack)) return false;
		int side = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1;
		if (m.knife) Weapons.knifeHand(pose, collector, player, m, side, swing, equip, light);
		else Weapons.hand(pose, collector, m, side, swing, equip);
		return true;
	}

	/** У ножа свои анимации, общая анимация меча ему не нужна. */
	public static boolean knife() {
		Weapons.Model m = Weapons.byId(Config.INSTANCE.weapon);
		return m != null && m.knife;
	}
}

/** Свои мечи и ножи: модели из кода, рисуются и в меню, и в руке. Только внешний вид. */
final class Weapons {
	/** Грань: четыре точки, нормаль наружу, цвет и подвижная часть (рукояти бабочки). */
	record Face(float[][] p, float[] n, int color, int group) {}

	static final class Model {
		final String id, name;
		final boolean knife;
		/** Высота звука: чем меньше нож, тем звонче. */
		final float pitch;
		final java.util.List<Face> faces = new java.util.ArrayList<>();
		float ox;
		int[] cells, groups;
		private float midX, midY, spanX, spanY;

		Model(String id, String name, boolean knife, float pitch) {
			this.id = id;
			this.name = name;
			this.knife = knife;
			this.pitch = pitch;
		}

		/** Размер на экране в наклоне 45°, чтобы вписать в карточку. */
		private Model measure() {
			float x1 = 9, x2 = -9, y1 = 9, y2 = -9;
			for (Face f : faces) {
				for (float[] p : f.p) {
					float x = (p[0] + p[1]) * 0.7071f, y = (p[1] - p[0]) * 0.7071f;
					x1 = Math.min(x1, x);
					x2 = Math.max(x2, x);
					y1 = Math.min(y1, y);
					y2 = Math.max(y2, y);
				}
			}
			midX = (x1 + x2) / 2;
			midY = (y1 + y2) / 2;
			spanX = x2 - x1;
			spanY = y2 - y1;
			return this;
		}
	}

	static final java.util.List<Model> ALL = new java.util.ArrayList<>();
	/** Ось рукоятей ножа-бабочки. */
	private static final float PIVOT_X = 0.024f, PIVOT_Y = 0.095f;

	static {
		Model m;
		// ---------- мечи ----------
		m = sword("classic", "Classic Sword", 0x3B2A1E, 0xD9A93A);
		ribbon(m, 0, 0.022f, 0.15f, 0xC9CFDC, 0xF4F6FF, -0.055f, .17f, .055f, .17f, -0.048f, .76f, .048f, .76f, 0, .94f, 0, .94f);
		ribbon(m, 0, 0.026f, 1, 0x8A8F9E, 0x8A8F9E, -.14f, .175f, -.14f, .135f, 0, .19f, 0, .12f, .14f, .175f, .14f, .135f);
		ribbon(m, 0, 0.024f, 1, 0x9098AA, 0x9098AA, -.008f, .19f, .008f, .19f, -.008f, .70f, .008f, .70f);

		m = sword("amethyst", "Amethyst Sword", 0x2A1745, 0xB978FF);
		ribbon(m, 0, 0.026f, 0.15f, 0x6E2FD6, 0xE0B8FF, -.05f, .17f, .05f, .17f, -.078f, .40f, .078f, .40f,
				-.042f, .64f, .042f, .64f, -.068f, .76f, .068f, .76f, 0, .97f, 0, .97f);
		ribbon(m, 0, 0.026f, 1, 0x4B2390, 0x4B2390, -.17f, .25f, -.16f, .21f, -.08f, .18f, -.07f, .125f, 0, .19f, 0, .12f,
				.08f, .18f, .07f, .125f, .17f, .25f, .16f, .21f);
		gem(m, 0, .155f, .045f, .038f, 0xF0D0FF);
		gem(m, -.165f, .255f, .028f, .022f, 0xD39CFF);
		gem(m, .165f, .255f, .028f, .022f, 0xD39CFF);

		m = sword("crystal", "Crystal Sword", 0x17323C, 0x9CF6FF);
		ribbon(m, 0, 0.032f, 0.1f, 0x3FC9DC, 0xEFFFFF, -.04f, .17f, .04f, .17f, -.09f, .36f, .05f, .30f,
				-.048f, .43f, .095f, .52f, -.075f, .67f, .045f, .62f, -.028f, .74f, .072f, .81f, 0, 1.0f, 0, 1.0f);
		ribbon(m, 0, 0.03f, 0.3f, 0x2F9FB4, 0x2F9FB4, -.13f, .17f, -.13f, .165f, -.05f, .20f, -.05f, .12f,
				.05f, .20f, .05f, .12f, .13f, .17f, .13f, .165f);
		gem(m, 0, .16f, .04f, .04f, 0xFFFFFF);

		m = sword("galaxy", "Galaxy Sword", 0x140B30, 0xFF7AE0);
		ribbon(m, 0, 0.022f, 0.3f, 0x140A3A, 0x6B24C8, -.072f, .17f, .072f, .17f, -.055f, .46f, .055f, .46f,
				-.078f, .73f, .078f, .73f, 0, .98f, 0, .98f);
		ribbon(m, 0, 0.011f, 1, 0x7A4DFF, 0xFF7AE0, -.084f, .17f, -.072f, .17f, -.067f, .46f, -.055f, .46f,
				-.090f, .73f, -.078f, .73f, 0, .995f, 0, .98f);
		ribbon(m, 0, 0.011f, 1, 0x7A4DFF, 0xFF7AE0, .072f, .17f, .084f, .17f, .055f, .46f, .067f, .46f,
				.078f, .73f, .090f, .73f, 0, .98f, 0, .995f);
		for (float[] s : new float[][]{{-.02f, .25f, .011f}, {.025f, .34f, .007f}, {-.008f, .50f, .009f},
				{.028f, .62f, .006f}, {-.030f, .70f, .012f}, {.012f, .80f, .008f}}) {
			star(m, s[0], s[1], .025f, s[2], 0xFFFFFF);
		}
		ribbon(m, 0, 0.026f, 1, 0x35196E, 0x35196E, -.16f, .20f, -.16f, .19f, -.07f, .19f, -.07f, .13f,
				.07f, .19f, .07f, .13f, .16f, .20f, .16f, .19f);
		gem(m, 0, .16f, .042f, .036f, 0xFF9BEA);

		m = sword("frozen", "Frozen Sword", 0x1C3556, 0xBFE8FF);
		ribbon(m, 0, 0.026f, 0.15f, 0x58AEF0, 0xF4FDFF, -.052f, .17f, .052f, .17f, -.052f, .72f, .052f, .72f, 0, .97f, 0, .97f);
		ribbon(m, 0, 0.016f, 0.2f, 0x9AD8FF, 0xFFFFFF, -.04f, .28f, -.04f, .40f, -.125f, .44f, -.125f, .44f);
		ribbon(m, 0, 0.016f, 0.2f, 0x9AD8FF, 0xFFFFFF, .04f, .60f, .04f, .48f, .115f, .66f, .115f, .66f);
		ribbon(m, 0, 0.028f, 1, 0x3F7FC0, 0x3F7FC0, -.15f, .175f, -.15f, .15f, -.05f, .195f, -.05f, .12f,
				.05f, .195f, .05f, .12f, .15f, .175f, .15f, .15f);
		ribbon(m, 0, 0.014f, 0.2f, 0xD8F4FF, 0xFFFFFF, -.14f, .155f, -.10f, .155f, -.135f, .05f, -.135f, .05f);
		ribbon(m, 0, 0.014f, 0.2f, 0xD8F4FF, 0xFFFFFF, .10f, .155f, .14f, .155f, .135f, .05f, .135f, .05f);

		m = sword("inferno", "Inferno Sword", 0x2A0A06, 0xFF8A14);
		ribbon(m, 0, 0.024f, 0.15f, 0xA50F00, 0xFFD02A, -.06f, .17f, .06f, .17f, -.085f, .30f, .035f, .32f,
				-.035f, .44f, .085f, .46f, -.085f, .58f, .03f, .60f, -.025f, .72f, .075f, .74f, -.055f, .82f, .02f, .84f, .015f, 1.0f, .015f, 1.0f);
		ribbon(m, 0, 0.028f, 0.4f, 0x5A1408, 0x5A1408, -.18f, .26f, -.18f, .255f, -.09f, .19f, -.08f, .14f,
				0, .20f, 0, .11f, .09f, .19f, .08f, .14f, .18f, .26f, .18f, .255f);
		gem(m, 0, .155f, .04f, .038f, 0xFFE25A);

		// ---------- ножи: нарисованные текстуры из icons.png ----------
		knife("m9", "M9 Bayonet", 1.0f, 0, -0.150f, -0.241f, 0.091f, 0.690f, new int[]{0}, new int[]{0});
		knife("karambit", "Karambit", 1.15f, 0.10f, -0.072f, -0.260f, 0.294f, 0.496f, new int[]{1}, new int[]{0});
		knife("butterfly", "Butterfly Knife", 1.25f, 0, -0.059f, -0.260f, 0.059f, 0.609f, new int[]{2, 3, 4}, new int[]{0, 1, 2});
		knife("talon", "Talon Knife", 1.08f, 0.09f, -0.066f, -0.235f, 0.224f, 0.515f, new int[]{5}, new int[]{0});
		knife("kunai", "Kunai", 1.3f, 0, -0.100f, -0.251f, 0.100f, 0.581f, new int[]{6}, new int[]{0});
		knife("stiletto", "Stiletto", 1.4f, 0, -0.119f, -0.232f, 0.119f, 0.718f, new int[]{7}, new int[]{0});

		for (Model model : ALL) model.measure();
	}

	private static Model sword(String id, String name, int grip, int metal) {
		Model m = new Model(id, name, false, 0.9f);
		ALL.add(m);
		ribbon(m, 0, 0.026f, 1, grip, grip, -.028f, -.15f, .028f, -.15f, -.028f, .13f, .028f, .13f);
		for (int i = 0; i < 4; i++) {
			float y = -.12f + i * .062f;
			ribbon(m, 0, 0.030f, 1, metal, metal, -.030f, y, .030f, y + .012f, -.030f, y + .014f, .030f, y + .026f);
		}
		ribbon(m, 0, 0.032f, 1, metal, metal, -.012f, -.23f, .012f, -.23f, -.048f, -.185f, .048f, -.185f, -.028f, -.145f, .028f, -.145f);
		return m;
	}

	/** ox — где середина картинки по x; cells и groups — куски картинки и какие из них поворачиваются. */
	private static void knife(String id, String name, float pitch, float ox, float x1, float y1, float x2, float y2,
			int[] cells, int[] groups) {
		Model m = new Model(id, name, true, pitch);
		m.ox = ox;
		m.cells = cells;
		m.groups = groups;
		// для вписывания в карточку хватает углов картинки без пустых полей
		m.faces.add(new Face(new float[][]{{x1, y1, 0}, {x2, y1, 0}, {x2, y2, 0}, {x1, y2, 0}}, new float[]{0, 0, 1}, 0, 0));
		ALL.add(m);
	}

	/** Камень: ромб с выпуклой серединой. */
	private static void gem(Model m, float x, float y, float half, float t, int color) {
		ribbon(m, 0, t + 0.004f, 0.1f, color, color, x, y - half * 1.2f, x, y - half * 1.2f,
				x - half, y, x + half, y, x, y + half * 1.2f, x, y + half * 1.2f);
	}

	/** Звёздочка на обеих сторонах клинка. */
	private static void star(Model m, float x, float y, float z, float r, int color) {
		for (int side = -1; side <= 1; side += 2) {
			float[][] p = {{x, y - r, z * side}, {x + r, y, z * side}, {x, y + r, z * side}, {x - r, y, z * side}};
			face(m, p, x, y, 0, 0xFF000000 | color, 0);
		}
	}

	/**
	 * Тело по сечениям: каждые четыре числа — левая и правая точка (x, y).
	 * t — половина толщины посередине, edge — доля толщины на краях (1 — брусок, меньше — лезвие).
	 */
	private static void ribbon(Model m, int group, float t, float edge, int from, int to, float... d) {
		int n = d.length / 4;
		float e = t * edge;
		for (int i = 0; i < n - 1; i++) {
			int a = i * 4, b = a + 4;
			int color = 0xFF000000 | mix(from, to, (i + 0.5f) / (n - 1));
			float[] la = {d[a], d[a + 1]}, ra = {d[a + 2], d[a + 3]}, lb = {d[b], d[b + 1]}, rb = {d[b + 2], d[b + 3]};
			float[] ca = {(la[0] + ra[0]) / 2, (la[1] + ra[1]) / 2}, cb = {(lb[0] + rb[0]) / 2, (lb[1] + rb[1]) / 2};
			float x = (ca[0] + cb[0]) / 2, y = (ca[1] + cb[1]) / 2;
			for (int side = -1; side <= 1; side += 2) {
				if (edge < 1) {
					face(m, new float[][]{at(la, e * side), at(ca, t * side), at(cb, t * side), at(lb, e * side)}, x, y, 0, color, group);
					face(m, new float[][]{at(ca, t * side), at(ra, e * side), at(rb, e * side), at(cb, t * side)}, x, y, 0, color, group);
				} else {
					face(m, new float[][]{at(la, t * side), at(ra, t * side), at(rb, t * side), at(lb, t * side)}, x, y, 0, color, group);
				}
			}
			face(m, new float[][]{at(la, e), at(la, -e), at(lb, -e), at(lb, e)}, x, y, 0, color, group);
			face(m, new float[][]{at(ra, e), at(ra, -e), at(rb, -e), at(rb, e)}, x, y, 0, color, group);
			if (i == 0) face(m, new float[][]{at(la, e), at(ra, e), at(ra, -e), at(la, -e)}, x, y, 0, color, group);
			if (i == n - 2) face(m, new float[][]{at(lb, e), at(rb, e), at(rb, -e), at(lb, -e)}, x, y, 0, color, group);
		}
	}

	private static float[] at(float[] p, float z) {
		return new float[]{p[0], p[1], z};
	}

	/** Нормаль по Ньютону (не ломается на острие) и обход так, чтобы грань смотрела наружу. */
	private static void face(Model m, float[][] p, float x, float y, float z, int color, int group) {
		float nx = 0, ny = 0, nz = 0, mx = 0, my = 0, mz = 0;
		for (int i = 0; i < 4; i++) {
			float[] a = p[i], b = p[(i + 1) % 4];
			nx += (a[1] - b[1]) * (a[2] + b[2]);
			ny += (a[2] - b[2]) * (a[0] + b[0]);
			nz += (a[0] - b[0]) * (a[1] + b[1]);
			mx += a[0] / 4;
			my += a[1] / 4;
			mz += a[2] / 4;
		}
		float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
		if (length < 1e-9f) return;
		nx /= length;
		ny /= length;
		nz /= length;
		if (nx * (mx - x) + ny * (my - y) + nz * (mz - z) < 0) {
			nx = -nx;
			ny = -ny;
			nz = -nz;
			p = new float[][]{p[3], p[2], p[1], p[0]};
		}
		m.faces.add(new Face(p, new float[]{nx, ny, nz}, color, group));
	}

	private static int mix(int a, int b, float k) {
		int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * k);
		int g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * k);
		int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * k);
		return r << 16 | g << 8 | bl;
	}

	static Model byId(String id) {
		for (Model m : ALL) if (m.id.equals(id)) return m;
		return null;
	}

	/** Поворот рукоятей бабочки: точка и нормаль вокруг своей оси. */
	private static float[] turn(float[] p, int group, float degrees, boolean normal) {
		if (group == 0 || degrees == 0) return p;
		float side = group == 1 ? -1 : 1;
		double a = Math.toRadians(degrees * side);
		float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
		float ox = normal ? 0 : side * PIVOT_X, oy = normal ? 0 : PIVOT_Y;
		float x = p[0] - ox, y = p[1] - oy;
		return new float[]{ox + x * cos - y * sin, oy + x * sin + y * cos, p[2]};
	}

	private static int shade(int color, float nx, float ny, float nz) {
		float light = 0.55f + 0.45f * Math.max(0, -0.35f * nx + 0.45f * ny + 0.82f * nz);
		return color & 0xFF000000 | mix(0, color, Math.min(1, light));
	}

	// ---------- меню ----------

	private record Shown(float depth, float[][] q, int color) {}

	/** Модель в меню: вписана в прямоугольник w на h, yaw — поворот вокруг своей оси. */
	static void gui(net.minecraft.client.gui.GuiGraphics g, Model m, float cx, float cy, float w, float h, float yaw, float folded) {
		float scale = Math.min(w / m.spanX, h / m.spanY);
		if (m.knife) {
			picture(g, m, cx, cy, scale, yaw, folded);
			return;
		}
		float cos = (float) Math.cos(yaw), sin = (float) Math.sin(yaw);
		java.util.List<Shown> list = new java.util.ArrayList<>();
		// ось вращения — длинная ось клинка, она идёт по диагонали через середину рамки
		for (Face f : m.faces) {
			float[] n = turn(f.n, f.group, folded, true);
			float nx = n[0] * cos + n[2] * sin, nz = -n[0] * sin + n[2] * cos;
			if (nz <= 0.02f) continue;
			float[][] q = new float[4][];
			float depth = 0;
			for (int i = 0; i < 4; i++) {
				float[] p = turn(f.p[i], f.group, folded, false);
				float x = p[0] * cos + p[2] * sin, z = -p[0] * sin + p[2] * cos;
				float sx = (x + p[1]) * 0.7071f - m.midX, sy = (p[1] - x) * 0.7071f - m.midY;
				q[i] = new float[]{cx + sx * scale, cy - sy * scale};
				depth += z / 4;
			}
			list.add(new Shown(depth, q, shade(f.color, nx, n[1], nz)));
		}
		list.sort((a, b) -> Float.compare(a.depth, b.depth));
		for (Shown s : list) Preview.polygon(g, s.q, s.color);
	}

	private static final net.minecraft.resources.Identifier ART = NightVisual.id("textures/icons.png");

	/** Нож в меню — готовая картинка: один-два элемента вместо сотен треугольников. */
	private static void picture(net.minecraft.client.gui.GuiGraphics g, Model m, float cx, float cy, float scale,
			float yaw, float folded) {
		// поворот мышкой: нож сужается и разворачивается вокруг своей оси
		float turn = (float) Math.cos(yaw - 0.45f);
		float narrow = Math.max(0.16f, Math.abs(turn));
		g.pose().pushMatrix();
		g.pose().translate(cx - m.midX * scale, cy + m.midY * scale);
		g.pose().rotate((float) Math.PI / 4);
		g.pose().scale(scale / 320);
		g.pose().translate(m.ox * 320, 0);
		// толщина: тёмные копии под основной картинкой
		float side = (float) Math.sin(yaw - 0.45f) * 9;
		for (int layer = Math.abs(side) > 1 ? 3 : 0; layer >= 0; layer--) {
			g.pose().pushMatrix();
			g.pose().translate(side * layer / 3, 0);
			g.pose().scale(narrow, 1);
			for (int i = 0; i < m.cells.length; i++) {
				g.pose().pushMatrix();
				if (m.groups[i] != 0 && folded != 0) {
					float way = m.groups[i] == 1 ? -1 : 1;
					g.pose().translate(way * PIVOT_X * 320, -PIVOT_Y * 320);
					g.pose().rotate((float) -Math.toRadians(folded * way));
					g.pose().translate(-way * PIVOT_X * 320, PIVOT_Y * 320);
				}
				g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, ART, -80, -237,
						m.cells[i] * 160, 64, 160, 320, 160, 320, 1280, 384, layer == 0 ? -1 : 0xFF45405A);
				g.pose().popMatrix();
			}
			g.pose().popMatrix();
		}
		g.pose().popMatrix();
	}

	// ---------- в руке ----------

	private static long drawn, stowed, inspect, slashAt;
	private static boolean held, attackDown, keyDown;
	private static int slot = -1;

	static boolean sword(net.minecraft.world.item.ItemStack stack) {
		return stack.getItem().getDescriptionId().endsWith("_sword");
	}

	/** Насколько сложен нож-бабочка: 0 открыт, 180 закрыт. */
	private static float folded(long now) {
		if (stowed != 0) return 180 * Math.min(1, (now - stowed) / 180f);
		float t = (now - drawn) / 650f;
		if (t >= 0 && t < 1) return (float) (180 * (1 - t) * (1 - t) + 70 * Math.sin(t * Math.PI * 3) * (1 - t));
		float s = (now - inspect) / 2000f;
		if (s >= 0 && s < 1) return (float) Math.abs(Math.sin(s * Math.PI * 4)) * 175 * (float) Math.min(1, (1 - s) * 2.5);
		return 0;
	}

	private static final float SIZE = 0.66f, LIFT = 0.20f;

	/** Ножи: своя поза лицом к камере, рука со скином и трюки. */
	static void knifeHand(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector collector,
			net.minecraft.client.player.AbstractClientPlayer player, Model m, int side, float swing, float equip, int light) {
		long now = System.currentTimeMillis();
		float root = (float) Math.sqrt(swing), cut = (float) Math.sin(root * Math.PI);
		pose.pushPose();
		// удар: рука идёт наискось к середине экрана
		pose.translate(side * -0.26f * cut, 0.10f * (float) Math.sin(root * Math.PI * 2) - equip * 0.7f,
				-0.16f * (float) Math.sin(swing * Math.PI));
		float gripX = side * 0.40f, gripY = -0.30f, gripZ = -0.78f;
		if (!player.isInvisible()) arm(pose, collector, player, side, gripX, gripY, gripZ, light);

		pose.translate(gripX, gripY, gripZ);
		pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(side * -18));
		pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(side * (30 + 75 * cut)));
		pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-22 * cut));

		float draw = (now - drawn) / 650f, look = (now - inspect) / 2000f;
		boolean drawing = draw >= 0 && draw < 1, looking = look >= 0 && look < 1;
		float fold = 0;
		if (m.id.equals("butterfly")) {
			fold = folded(now);
			// перехват ножа-бабочки: весь нож переворачивается вместе с рукоятями
			if (looking && look > 0.25f && look < 0.75f) {
				float k = (look - 0.25f) * 2;
				pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(side * -360 * k * k * (3 - 2 * k)));
			}
		} else if (drawing || looking) {
			float k = drawing ? draw : Math.min(1, look / 0.6f);
			float smooth = 1 - (1 - k) * (1 - k) * (1 - k);
			boolean ring = m.id.equals("karambit") || m.id.equals("kunai");
			if (ring || m.id.equals("talon")) {
				// прокрутка на пальце: вокруг кольца или конца рукояти
				float px = m.id.equals("karambit") ? 0.05f : 0, py = m.id.equals("talon") ? -0.12f : -0.18f;
				pose.translate(side * px * SIZE, (py + LIFT) * SIZE, 0);
				pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(side * -(drawing ? 360 : 720) * smooth));
				pose.translate(side * -px * SIZE, -(py + LIFT) * SIZE, 0);
			} else {
				pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(side * -360 * smooth));
			}
		}
		// вторая часть осмотра: нож поворачивается другой стороной
		if (looking && look > 0.6f && !m.id.equals("butterfly")) {
			float show = (float) Math.sin((look - 0.6f) / 0.4f * Math.PI);
			pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(side * 75 * show));
		}
		pose.scale(SIZE, SIZE, SIZE);
		// держим за рукоять: нож приподнят, чтобы она выглядывала из кулака
		pose.translate(0, LIFT, 0);
		// пока бабочка крутится, ось рукоятей опускается в кулак
		pose.translate(0, -0.27f * Math.min(1, Math.abs(fold) / 100), 0);
		float folded = fold;
		collector.submitCustomGeometry(pose, net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucent(ART), (p, buffer) -> {
			// толщина из нескольких слоёв: крайние яркие, внутренние темнее
			for (int layer = -3; layer <= 3; layer++) {
				float z = layer * 0.0045f;
				int color = Math.abs(layer) == 3 ? 0xFFFFFFFF : 0xFF6A6480;
				for (int i = 0; i < m.cells.length; i++) {
					int group = m.groups[i];
					float x1 = m.ox - 0.25f, x2 = m.ox + 0.25f;
					float u1 = m.cells[i] * 160 / 1280f, u2 = (m.cells[i] + 1) * 160 / 1280f;
					float[][] quad = {{x1, -0.26f, z}, {x2, -0.26f, z}, {x2, 0.74f, z}, {x1, 0.74f, z}};
					float[][] uv = {{u1, 1}, {u2, 1}, {u2, 64 / 384f}, {u1, 64 / 384f}};
					// левой руке картинку не отражаем: у ножа своя заточенная сторона
					for (int k = 0; k < 8; k++) {
						int c = k < 4 ? k : 7 - k;
						float[] v = turn(quad[c], group, folded, false);
						buffer.addVertex(p.pose(), v[0], v[1], v[2]).setColor(color).setUv(uv[c][0], uv[c][1])
								.setOverlay(10 << 16).setLight(0xF000F0).setNormal(0, 1, 0);
					}
				}
			}
		});
		pose.popPose();
	}

	/** Рука со скином: вместе с предметом ваниль её не рисует, поэтому рисуем сами. */
	private static void arm(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector collector,
			net.minecraft.client.player.AbstractClientPlayer player, int side, float x, float y, float z, int light) {
		net.minecraft.resources.Identifier skin = player.getSkin().body().texturePath();
		int wide = String.valueOf(player.getSkin().model()).equalsIgnoreCase("slim") ? 3 : 4;
		// d — от кисти к плечу, r и u — поперёк руки
		float[] d = unit(side * 0.34f, -0.50f, 0.62f);
		float[] r = unit(-d[2], 0, d[0]);
		float[] u = {r[1] * d[2] - r[2] * d[1], r[2] * d[0] - r[0] * d[2], r[0] * d[1] - r[1] * d[0]};
		if (u[1] < 0) u = new float[]{-u[0], -u[1], -u[2]};
		float[] top = u;
		// начало развёртки руки и рукава в скине
		int su = side > 0 ? 40 : 32, sv = side > 0 ? 16 : 48, cu = side > 0 ? 40 : 48, cv = side > 0 ? 32 : 48;
		collector.submitCustomGeometry(pose, net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucent(skin), (p, buffer) -> {
			for (int layer = 0; layer < 2; layer++) {
				int ou = layer == 0 ? su : cu, ov = layer == 0 ? sv : cv;
				float half = 0.055f + layer * 0.006f, height = 0.047f * wide / 4 + layer * 0.006f;
				float[][] c = new float[8][];
				for (int i = 0; i < 8; i++) {
					float along = (i & 4) == 0 ? -0.04f - layer * 0.006f : 0.80f;
					float a = (i & 1) == 0 ? -half : half, b = (i & 2) == 0 ? -height : height;
					c[i] = new float[]{x + d[0] * along + r[0] * a + top[0] * b, y + d[1] * along + r[1] * a + top[1] * b,
							z + d[2] * along + r[2] * a + top[2] * b};
				}
				// верх, две боковые, низ; затем торец у кисти
				float[][][] faces = {{c[2], c[3], c[7], c[6]}, {c[3], c[1], c[5], c[7]}, {c[0], c[2], c[6], c[4]},
						{c[1], c[0], c[4], c[5]}, {c[0], c[1], c[3], c[2]}};
				float[] shade = {1, 0.78f, 0.78f, 0.6f, 0.85f};
				for (int f = 0; f < 5; f++) {
					int tu = ou + (f == 0 ? 4 : f == 1 ? 4 + wide : f == 2 ? 0 : f == 3 ? 8 + wide : 4 + wide);
					int tv = ov + (f == 4 ? 0 : 4);
					int tw = f == 1 || f == 2 ? 4 : wide, th = f == 4 ? 4 : 12;
					float u1 = tu / 64f, u2 = (tu + tw) / 64f, v1 = tv / 64f, v2 = (tv + th) / 64f;
					// первые две точки у кисти (низ развёртки), остальные у плеча
					float[][] uv = {{u1, v2}, {u2, v2}, {u2, v1}, {u1, v1}};
					int grey = (int) (255 * shade[f]);
					int color = 0xFF000000 | grey << 16 | grey << 8 | grey;
					for (int k = 0; k < 8; k++) {
						int n = k < 4 ? k : 7 - k;
						buffer.addVertex(p.pose(), faces[f][n][0], faces[f][n][1], faces[f][n][2]).setColor(color)
								.setUv(uv[n][0], uv[n][1]).setOverlay(10 << 16).setLight(light).setNormal(0, 1, 0);
					}
				}
			}
		});
	}

	private static float[] unit(float x, float y, float z) {
		float length = (float) Math.sqrt(x * x + y * y + z * z);
		return new float[]{x / length, y / length, z / length};
	}

	static void hand(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector collector,
			Model m, int side, float swing, float equip) {
		long now = System.currentTimeMillis();
		// как ваниль держит предмет в руке
		float root = (float) Math.sqrt(swing);
		pose.translate(side * (-0.4f * (float) Math.sin(root * Math.PI)), 0.2f * (float) Math.sin(root * Math.PI * 2),
				-0.2f * (float) Math.sin(swing * Math.PI));
		pose.translate(side * 0.56f, -0.52f - equip * 0.6f, -0.72f);
		float wide = (float) Math.sin(swing * swing * Math.PI), arc = (float) Math.sin(root * Math.PI);
		pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(side * (45 - wide * 20)));
		pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(side * arc * -20));
		pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(arc * -80));
		pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(side * -45));
		// и как стоит ванильный меч внутри руки
		pose.translate(side * 1.13f / 16, 3.2f / 16, 1.13f / 16);
		pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(side * -90));
		pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(side * 25));
		pose.scale(0.68f, 0.68f, 0.68f);
		pose.translate(-0.25f, -0.25f, 0);
		pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-45));
		pose.scale(1.15f, 1.15f, 1.15f);

		float s = (now - inspect) / 2000f;
		if (s >= 0 && s < 1) {
			float show = (float) Math.sin(s * Math.PI);
			pose.translate(-0.12f * show, 0.08f * show, 0);
			pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(360 * s * s * (3 - 2 * s)));
			pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(25 * show));
		}
		collector.submitCustomGeometry(pose, net.minecraft.client.renderer.rendertype.RenderTypes.debugFilledBox(), (p, buffer) -> {
			for (Face f : m.faces) {
				float[] n = f.n;
				int color = shade(f.color, n[0], n[1], Math.abs(n[2]));
				for (float[] v : f.p) {
					buffer.addVertex(p.pose(), v[0], v[1], v[2]).setColor(color);
				}
			}
		});
	}

	// ---------- звуки и осмотр ----------

	static void register() {
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(Weapons::tick);
	}

	private static void sound(String id, float pitch) {
		float volume = Config.INSTANCE.knifeVolume;
		if (volume <= 0) return;
		net.minecraft.client.Minecraft.getInstance().getSoundManager().play(
				net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
						net.minecraft.resources.Identifier.withDefaultNamespace(id)), pitch, volume));
	}

	private static void tick(net.minecraft.client.Minecraft mc) {
		Config c = Config.INSTANCE;
		Model m = byId(c.weapon);
		if (m == null || mc.player == null) {
			held = false;
			return;
		}
		long now = System.currentTimeMillis();
		boolean sounds = m.knife && c.knifeSounds;
		boolean has = sword(mc.player.getMainHandItem());
		int current = mc.player.getInventory().getSelectedSlot();
		if (has && (!held || current != slot)) {
			drawn = now;
			stowed = 0;
			inspect = 0;
			if (sounds && c.knifeDraw) sound(m.id.equals("butterfly") ? "block.iron_trapdoor.open" : "item.trident.return", m.pitch * 1.2f);
		} else if (!has && held) {
			stowed = now;
			inspect = 0;
			if (sounds && c.knifeSheath) sound("block.iron_trapdoor.close", m.pitch * 1.4f);
		}
		held = has;
		slot = current;

		boolean playing = mc.screen == null;
		boolean attack = playing && mc.options.keyAttack.isDown();
		// копание блока — не взмах
		boolean block = mc.hitResult != null && mc.hitResult.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK;
		if (has && attack && !attackDown && !block && now - slashAt > 120) {
			slashAt = now;
			inspect = 0;
			if (sounds && c.knifeSlash) sound("entity.player.attack.sweep", m.pitch * 1.35f);
		}
		attackDown = attack;

		int[] keys = {86, 82, 71, 89};
		boolean key = playing && org.lwjgl.glfw.GLFW.glfwGetKey(org.lwjgl.glfw.GLFW.glfwGetCurrentContext(),
				keys[Math.floorMod(c.inspectKey, keys.length)]) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
		if (has && key && !keyDown && now - inspect > 2000) {
			inspect = now;
			if (sounds && c.knifeInspect) sound("entity.sheep.shear", m.pitch * 1.5f);
		}
		keyDown = key;
	}
}
