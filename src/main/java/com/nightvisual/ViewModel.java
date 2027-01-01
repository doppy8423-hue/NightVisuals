package com.nightvisual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.HumanoidArm;
import org.lwjgl.glfw.GLFW;

/** Положение рук: у каждой руки свои сдвиг, размер и поворот. В чате настраивается мышкой. */
public final class ViewModel {
	/** Какую руку сейчас показывают ползунки меню: 0 — правая, 1 — левая. */
	public static int edited;
	/** Что тащим мышкой в чате: -1 — ничего, иначе рука; и какой кнопкой. */
	private static int dragged = -1, button;
	private static double lastX, lastY;

	private static float clamp(float v, float min, float max) {
		return Math.max(min, Math.min(max, v));
	}

	/** Сдвигает матрицу перед отрисовкой руки. Поворот и размер — вокруг самой руки, а не вокруг камеры. */
	public static void apply(PoseStack pose, HumanoidArm arm) {
		Config c = Config.INSTANCE;
		boolean left = arm == HumanoidArm.LEFT;
		float px = left ? -0.56f : 0.56f, py = -0.52f, pz = -0.72f;
		float scale = left ? c.handLScale : c.handScale;
		pose.translate((left ? c.handLX : c.handX) + px, (left ? c.handLY : c.handY) + py, (left ? c.handLZ : c.handZ) + pz);
		pose.mulPose(Axis.YP.rotationDegrees(left ? c.handLYaw : c.handYaw));
		pose.mulPose(Axis.XP.rotationDegrees(left ? c.handLPitch : c.handPitch));
		pose.mulPose(Axis.ZP.rotationDegrees(left ? c.handLRoll : c.handRoll));
		pose.scale(scale, scale, scale);
		pose.translate(-px, -py, -pz);
	}

	/** Обе руки как в обычном Майнкрафте. */
	public static void reset() {
		Config c = Config.INSTANCE;
		c.handX = c.handY = c.handZ = c.handYaw = c.handPitch = c.handRoll = 0;
		c.handLX = c.handLY = c.handLZ = c.handLYaw = c.handLPitch = c.handLRoll = 0;
		c.handScale = c.handLScale = 1;
		c.save();
	}

	/** Рука под мышкой (внизу справа или слева), или -1: тогда мышь работает как обычно. */
	private static int at(double x, double y, int width, int height) {
		Minecraft mc = Minecraft.getInstance();
		if (!Config.INSTANCE.handView || mc.player == null || y < height * 0.45) return -1;
		int side = x > width * 0.6 ? 0 : x < width * 0.4 ? 1 : -1;
		// пустую вторую руку игра не показывает — не мешаем листать чат
		boolean offhandLeft = mc.player.getMainArm() == HumanoidArm.RIGHT;
		if (side == (offhandLeft ? 1 : 0) && mc.player.getOffhandItem().isEmpty()) return -1;
		return side;
	}

	private static boolean down(int key, int other) {
		long window = GLFW.glfwGetCurrentContext();
		return GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS || GLFW.glfwGetKey(window, other) == GLFW.GLFW_PRESS;
	}

	public static boolean press(double x, double y, int pressed, int width, int height) {
		if (pressed != 0 && pressed != 1) return false;
		dragged = at(x, y, width, height);
		button = pressed;
		lastX = x;
		lastY = y;
		return dragged >= 0;
	}

	/** Левая кнопка двигает руку, правая поворачивает. */
	public static boolean drag(double x, double y, int height) {
		if (dragged < 0) return false;
		Config c = Config.INSTANCE;
		float dx = (float) (x - lastX), dy = (float) (y - lastY);
		lastX = x;
		lastY = y;
		boolean left = dragged == 1;
		if (button == 0) {
			if (left) {
				c.handLX = clamp(c.handLX + dx / height, -0.8f, 0.8f);
				c.handLY = clamp(c.handLY - dy / height, -0.8f, 0.8f);
			} else {
				c.handX = clamp(c.handX + dx / height, -0.8f, 0.8f);
				c.handY = clamp(c.handY - dy / height, -0.8f, 0.8f);
			}
		} else if (left) {
			c.handLYaw = clamp(c.handLYaw + dx * 0.6f, -180, 180);
			c.handLPitch = clamp(c.handLPitch + dy * 0.6f, -180, 180);
		} else {
			c.handYaw = clamp(c.handYaw + dx * 0.6f, -180, 180);
			c.handPitch = clamp(c.handPitch + dy * 0.6f, -180, 180);
		}
		return true;
	}

	public static void release() {
		if (dragged >= 0) {
			dragged = -1;
			Config.INSTANCE.save();
		}
	}

	/** Колесо — размер, с Shift — поворот влево-вправо, с Ctrl — сдвиг влево-вправо. */
	public static boolean scroll(double x, double y, double amount, int width, int height) {
		int side = at(x, y, width, height);
		if (side < 0 || amount == 0) return false;
		Config c = Config.INSTANCE;
		float step = (float) Math.signum(amount);
		boolean left = side == 1;
		if (down(GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT)) {
			if (left) c.handLYaw = clamp(c.handLYaw + step * 5, -180, 180);
			else c.handYaw = clamp(c.handYaw + step * 5, -180, 180);
		} else if (down(GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL)) {
			if (left) c.handLX = clamp(c.handLX + step * 0.03f, -0.8f, 0.8f);
			else c.handX = clamp(c.handX + step * 0.03f, -0.8f, 0.8f);
		} else if (left) {
			c.handLScale = clamp(c.handLScale + step * 0.05f, 0.3f, 1.8f);
		} else {
			c.handScale = clamp(c.handScale + step * 0.05f, 0.3f, 1.8f);
		}
		c.save();
		return true;
	}
}
