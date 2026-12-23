package com.nightvisual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/** Свои анимации удара от первого лица. Меняется только картинка. */
public final class SwingAnimations {
	/**
	 * p — ход удара от 0 до 1, side — 1 правая рука, -1 левая.
	 * Всё вращается вокруг точки, где держится предмет.
	 */
	public static void apply(PoseStack pose, float p, int side) {
		Config c = Config.INSTANCE;
		float k = c.swingPower;
		float wave = (float) Math.sin(p * Math.PI);
		float fast = (float) Math.sin(Math.sqrt(p) * Math.PI);
		float px = side * 0.56f, py = -0.52f, pz = -0.72f;
		pose.translate(px, py, pz);

		switch (c.swingStyle) {
			case 1 -> { // плавный
				pose.mulPose(Axis.ZP.rotationDegrees(side * -20 * fast * k));
				pose.mulPose(Axis.XP.rotationDegrees(-35 * fast * k));
			}
			case 2 -> { // вращение: полный круг
				float turn = p * p * (3 - 2 * p);
				pose.mulPose(Axis.XP.rotationDegrees(-360 * turn));
			}
			case 3 -> { // выпад вперёд
				pose.translate(-side * 0.18f * wave * k, 0.06f * wave * k, -0.38f * wave * k);
				pose.mulPose(Axis.XP.rotationDegrees(-18 * wave * k));
			}
			case 4 -> { // взмах сбоку
				pose.mulPose(Axis.YP.rotationDegrees(side * 55 * fast * k));
				pose.mulPose(Axis.ZP.rotationDegrees(side * 30 * fast * k));
				pose.mulPose(Axis.XP.rotationDegrees(-20 * fast * k));
			}
			default -> { // рубящий
				pose.translate(0, -0.06f * wave * k, -0.05f * wave * k);
				pose.mulPose(Axis.XP.rotationDegrees(-80 * fast * k));
			}
		}
		pose.translate(-px, -py, -pz);
	}
}
