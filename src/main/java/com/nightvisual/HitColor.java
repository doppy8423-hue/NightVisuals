package com.nightvisual;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Перекрашивает красную вспышку, которой игра отмечает урон. */
final class HitColor {
	/** Обычный красный из игры. */
	private static final int VANILLA = 0xB2FF0000;
	private static int applied = VANILLA;

	static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(HitColor::tick);
	}

	private static void tick(Minecraft mc) {
		Config c = Config.INSTANCE;
		int color = VANILLA;
		if (c.hitColor) {
			int rgb = c.hitColorTheme ? c.rgb() : Config.hex(c.hitColorHex);
			// прозрачность здесь обратная: сколько останется от самого скина
			int keep = 255 - Math.round(255 * Math.max(0.1f, Math.min(0.9f, c.hitColorPower)));
			color = keep << 24 | rgb;
		}
		if (color == applied || mc.gameRenderer == null) return;
		applied = color;
		OverlayTexture overlay = mc.gameRenderer.overlayTexture();
		try {
			// поле ищем по типу: так не нужен лишний миксин
			for (java.lang.reflect.Field field : OverlayTexture.class.getDeclaredFields()) {
				if (field.getType() != DynamicTexture.class) continue;
				field.setAccessible(true);
				DynamicTexture texture = (DynamicTexture) field.get(overlay);
				NativeImage image = texture.getPixels();
				if (image == null) return;
				// верхняя половина картинки отвечает за урон
				for (int y = 0; y < 8; y++) {
					for (int x = 0; x < 16; x++) image.setPixel(x, y, color);
				}
				texture.upload();
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			System.err.println("[nightvisual] hit color: " + e);
		}
	}
}
