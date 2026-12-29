package com.nightvisual;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/** Свободный обзор: камера крутится вокруг, персонаж смотрит и идёт как раньше. Сквозь блоки не проходит. */
public final class FreeLook {
	private static KeyMapping key;
	/** running: камера наша (включая плавный возврат); looking: мышь крутит камеру. */
	private static boolean running, looking;
	private static CameraType before;
	private static float targetYaw, targetPitch, yaw, pitch, distance, wheel;
	private static long last;

	public static void register(KeyMapping.Category category) {
		key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.nightvisual.freelook", InputConstants.Type.KEYSYM, InputConstants.KEY_LALT, category));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			boolean clicked = false;
			while (key.consumeClick()) clicked = !clicked;
			if (client.player == null || client.level == null || !client.player.isAlive()) {
				stop();
				return;
			}
			boolean want = looking;
			if (!Config.INSTANCE.freeLook) want = false;
			else if (Config.INSTANCE.freeLookMode == 1) {
				if (clicked) want = !want;
			} else want = key.isDown() && client.screen == null;

			if (want && !looking) start(client);
			looking = want;
		});
	}

	private static void start(Minecraft client) {
		LocalPlayer player = client.player;
		boolean front = Config.INSTANCE.freeLookView == 1;
		if (!running) {
			before = client.options.getCameraType();
			distance = before == CameraType.FIRST_PERSON ? 0 : 4;
			yaw = player.getYRot();
			pitch = player.getXRot();
			last = System.nanoTime();
			running = true;
			client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		}
		targetYaw = player.getYRot() + (front ? 180 : 0);
		targetPitch = front ? -player.getXRot() : player.getXRot();
		wheel = Config.INSTANCE.freeLookDistance;
	}

	private static void stop() {
		if (running) Minecraft.getInstance().options.setCameraType(before);
		running = false;
		looking = false;
	}

	public static boolean running() {
		return running;
	}

	public static boolean looking() {
		return looking && Minecraft.getInstance().screen == null;
	}

	/** Движение мыши уходит в камеру, а не в персонажа. */
	public static void turn(double dx, double dy) {
		float invert = Config.INSTANCE.freeLookInvert ? -1 : 1;
		targetYaw += (float) dx * 0.15f;
		targetPitch = Mth.clamp(targetPitch + (float) dy * 0.15f * invert, -90, 90);
	}

	public static boolean wheelActive() {
		return looking() && Config.INSTANCE.freeLookScroll;
	}

	public static void scroll(double amount) {
		wheel = Mth.clamp(wheel + (amount > 0 ? -0.5f : 0.5f), 1, 12);
	}

	/** Считается каждый кадр. Возвращает false, если пора вернуть обычную камеру. */
	public static boolean update() {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		// нажали F5 во время обзора: не мешаем
		if (player == null || client.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
			running = false;
			looking = false;
			return false;
		}
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - last) / 1.0e9f);
		last = now;
		Config c = Config.INSTANCE;

		float home = before == CameraType.FIRST_PERSON ? 0 : 4;
		float turnRate, moveRate;
		if (looking) {
			turnRate = 40 - c.freeLookSmooth * 0.35f;
			moveRate = c.freeLookFlyOut * 0.2f;
		} else {
			targetYaw = player.getYRot();
			targetPitch = player.getXRot();
			turnRate = moveRate = c.freeLookReturn * 0.2f;
		}
		float turn = 1 - (float) Math.exp(-turnRate * dt);
		yaw += Mth.wrapDegrees(targetYaw - yaw) * turn;
		pitch += (targetPitch - pitch) * turn;
		distance += ((looking ? wheel : home) - distance) * (1 - (float) Math.exp(-moveRate * dt));

		if (!looking && Math.abs(distance - home) < 0.08f && Math.abs(Mth.wrapDegrees(targetYaw - yaw)) < 1
				&& Math.abs(targetPitch - pitch) < 1) {
			stop();
			return false;
		}
		return true;
	}

	public static float yaw() {
		return yaw;
	}

	public static float pitch() {
		return pitch;
	}

	public static float distance() {
		return distance;
	}
}
