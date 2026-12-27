package com.nightvisual;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWImage;
import org.lwjgl.system.MemoryUtil;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

/** Меняет значок окна на логотип NightMareVisuals. */
public final class WindowIcon {
	/** Вызывать только из игрового потока. */
	public static void apply() {
		long window = GLFW.glfwGetCurrentContext();
		if (window == 0) return;
		try (InputStream in = WindowIcon.class.getResourceAsStream("/assets/nightvisual/textures/window.png")) {
			if (in == null) return;
			BufferedImage image = ImageIO.read(in);
			int w = image.getWidth(), h = image.getHeight();
			ByteBuffer pixels = MemoryUtil.memAlloc(w * h * 4);
			try (GLFWImage.Buffer icons = GLFWImage.malloc(1)) {
				for (int y = 0; y < h; y++) {
					for (int x = 0; x < w; x++) {
						int argb = image.getRGB(x, y);
						pixels.put((byte) (argb >> 16)).put((byte) (argb >> 8)).put((byte) argb).put((byte) (argb >>> 24));
					}
				}
				pixels.flip();
				icons.position(0).width(w).height(h).pixels(pixels);
				GLFW.glfwSetWindowIcon(window, icons);
			} finally {
				MemoryUtil.memFree(pixels);
			}
		} catch (IOException e) {
			System.err.println("[nightvisual] cannot set window icon: " + e);
		}
	}
}
