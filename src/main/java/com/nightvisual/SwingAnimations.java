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
			net.minecraft.world.item.ItemStack stack, float swing, float equip) {
		Weapons.Model m = Weapons.byId(Config.INSTANCE.weapon);
		if (m == null || hand != net.minecraft.world.InteractionHand.MAIN_HAND || player.isScoping() || !Weapons.sword(stack)) return false;
		Weapons.hand(pose, collector, m, player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1, swing, equip);
		return true;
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

		// ---------- ножи ----------
		m = knife("m9", "M9 Bayonet", 1.0f);
		grip(m, 0x2F3628, 0x171A14);
		ribbon(m, 0, 0.016f, 0.2f, 0x8D96A6, 0xD5DBE6, -.045f, .11f, .045f, .11f, -.045f, .42f, .045f, .42f,
				-.022f, .48f, .050f, .48f, .030f, .60f, .034f, .60f);
		for (int i = 0; i < 4; i++) {
			float y = .17f + i * .055f;
			ribbon(m, 0, 0.012f, 1, 0x6C7482, 0x6C7482, -.043f, y, -.043f, y + .045f, -.068f, y + .04f, -.068f, y + .04f);
		}
		ribbon(m, 0, 0.022f, 1, 0x565D69, 0x565D69, -.085f, .115f, -.085f, .09f, .065f, .115f, .065f, .09f);
		ring(m, -.11f, .105f, .022f, .044f, 0x565D69);
		ribbon(m, 0, 0.026f, 1, 0x565D69, 0x565D69, -.032f, -.17f, .032f, -.17f, -.038f, -.14f, .038f, -.14f);

		m = knife("karambit", "Karambit", 1.15f);
		grip(m, 0x1B1426, 0x8B4DF0);
		curve(m, 0.018f, 0.2f, 0x2C1A55, 0xC98CFF, .17f, .11f, .17f, 180, 62, .085f, 0, 9);
		ring(m, 0, -.205f, .030f, .056f, 0x6D3BC4);

		m = knife("butterfly", "Butterfly Knife", 1.25f);
		ribbon(m, 0, 0.012f, 0.2f, 0xB9C2D4, 0xF5F7FF, -.028f, .09f, .028f, .09f, -.036f, .38f, .036f, .38f,
				-.024f, .48f, .034f, .48f, .010f, .56f, .010f, .56f);
		ribbon(m, 0, 0.006f, 1, 0x8B4DF0, 0xC98CFF, -.006f, .13f, .006f, .13f, -.006f, .40f, .006f, .40f);
		for (int side = -1; side <= 1; side += 2) {
			int group = side < 0 ? 1 : 2;
			float a = side * .006f, b = side * .048f;
			ribbon(m, group, 0.020f, 1, 0x5B2AA8, 0x7B42D6, Math.min(a, b), -.24f, Math.max(a, b), -.24f,
					Math.min(a, b), .11f, Math.max(a, b), .11f);
			for (int i = 0; i < 3; i++) {
				float y = -.17f + i * .08f;
				ribbon(m, group, 0.023f, 1, 0x1A1028, 0x1A1028, side * .018f, y, side * .036f, y, side * .018f, y + .04f, side * .036f, y + .04f);
			}
		}
		gem(m, -.024f, .095f, .013f, .028f, 0xE8ECF5);
		gem(m, .024f, .095f, .013f, .028f, 0xE8ECF5);

		m = knife("talon", "Talon Knife", 1.08f);
		grip(m, 0x23232B, 0xC9CED8);
		curve(m, 0.018f, 0.2f, 0x2B2D36, 0xD9DEE8, .27f, .11f, .27f, 180, 112, .098f, 0, 8);
		ribbon(m, 0, 0.022f, 1, 0x8A90A0, 0x8A90A0, -.06f, .12f, -.06f, .095f, .058f, .12f, .058f, .095f);
		ribbon(m, 0, 0.026f, 1, 0x8A90A0, 0x8A90A0, -.030f, -.16f, .030f, -.16f, -.010f, -.20f, .045f, -.19f);

		m = knife("kunai", "Kunai", 1.3f);
		ribbon(m, 0, 0.022f, 0.15f, 0x3C4250, 0x9AA3B5, -.016f, .10f, .016f, .10f, -.090f, .23f, .090f, .23f, 0, .54f, 0, .54f);
		ribbon(m, 0, 0.018f, 1, 0x30333E, 0x30333E, -.020f, -.13f, .020f, -.13f, -.020f, .10f, .020f, .10f);
		for (int i = 0; i < 4; i++) {
			float y = -.115f + i * .052f;
			ribbon(m, 0, 0.023f, 1, 0x7A35C8, 0x7A35C8, -.026f, y, .026f, y - .008f, -.026f, y + .03f, .026f, y + .022f);
		}
		ring(m, 0, -.175f, .028f, .048f, 0x4A5060);

		m = knife("stiletto", "Stiletto", 1.4f);
		grip(m, 0x121217, 0xD9A93A);
		ribbon(m, 0, 0.014f, 0.15f, 0xAFB8C8, 0xFFFFFF, -.022f, .11f, .022f, .11f, -.018f, .46f, .018f, .46f, 0, .68f, 0, .68f);
		ribbon(m, 0, 0.020f, 1, 0xD9A93A, 0xD9A93A, -.085f, .13f, -.085f, .11f, -.02f, .118f, -.02f, .085f,
				.02f, .118f, .02f, .085f, .085f, .13f, .085f, .11f);
		gem(m, 0, -.165f, .028f, .03f, 0xD9A93A);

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

	private static Model knife(String id, String name, float pitch) {
		Model m = new Model(id, name, true, pitch);
		ALL.add(m);
		return m;
	}

	/** Обычная рукоять ножа с поясками. */
	private static void grip(Model m, int color, int band) {
		ribbon(m, 0, 0.024f, 1, color, color, -.030f, -.15f, .030f, -.15f, -.036f, -.03f, .036f, -.03f, -.030f, .10f, .030f, .10f);
		for (int i = 0; i < 3; i++) {
			float y = -.11f + i * .07f;
			ribbon(m, 0, 0.028f, 1, band, band, -.036f, y, .036f, y, -.036f, y + .014f, .036f, y + .014f);
		}
	}

	/** Изогнутый клинок по дуге: ширина сходится к острию. */
	private static void curve(Model m, float t, float edge, int from, int to, float cx, float cy, float radius,
			float start, float end, float width, float tipWidth, int steps) {
		float[] data = new float[(steps + 1) * 4];
		for (int i = 0; i <= steps; i++) {
			float k = i / (float) steps;
			double a = Math.toRadians(start + (end - start) * k);
			float half = (width + (tipWidth - width) * k * k) / 2;
			float x = (float) Math.cos(a), y = (float) Math.sin(a);
			data[i * 4] = cx + x * (radius + half);
			data[i * 4 + 1] = cy + y * (radius + half);
			data[i * 4 + 2] = cx + x * (radius - half);
			data[i * 4 + 3] = cy + y * (radius - half);
		}
		ribbon(m, 0, t, edge, from, to, data);
	}

	private static void ring(Model m, float x, float y, float inner, float outer, int color) {
		float[] data = new float[11 * 4];
		for (int i = 0; i <= 10; i++) {
			double a = Math.PI * 2 * i / 10;
			data[i * 4] = x + (float) Math.cos(a) * outer;
			data[i * 4 + 1] = y + (float) Math.sin(a) * outer;
			data[i * 4 + 2] = x + (float) Math.cos(a) * inner;
			data[i * 4 + 3] = y + (float) Math.sin(a) * inner;
		}
		ribbon(m, 0, 0.018f, 1, color, color, data);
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
		float t = (now - drawn) / 600f;
		if (t >= 0 && t < 1) return (float) (180 * (1 - t) * (1 - t) + 45 * Math.sin(t * Math.PI * 3) * (1 - t));
		float s = (now - inspect) / 1600f;
		if (s >= 0 && s < 1) return (float) Math.abs(Math.sin(s * Math.PI * 3)) * 165 * (1 - s * 0.3f);
		return 0;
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
		float size = m.knife ? 1.25f : 1.15f;
		pose.scale(size, size, size);

		float s = (now - inspect) / 1600f;
		if (s >= 0 && s < 1) {
			float show = (float) Math.sin(s * Math.PI);
			pose.translate(-0.12f * show, 0.08f * show, 0);
			pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(360 * s * s * (3 - 2 * s)));
			pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(25 * show));
		}
		float fold = m.id.equals("butterfly") ? folded(now) : 0;
		collector.submitCustomGeometry(pose, net.minecraft.client.renderer.rendertype.RenderTypes.debugFilledBox(), (p, buffer) -> {
			for (Face f : m.faces) {
				float[] n = turn(f.n, f.group, fold, true);
				int color = shade(f.color, n[0], n[1], Math.abs(n[2]));
				for (float[] point : f.p) {
					float[] v = turn(point, f.group, fold, false);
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
		if (has && key && !keyDown && now - inspect > 1600) {
			inspect = now;
			if (sounds && c.knifeInspect) sound("entity.sheep.shear", m.pitch * 1.5f);
		}
		keyDown = key;
	}
}
