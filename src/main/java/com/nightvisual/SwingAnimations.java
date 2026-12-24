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
}
