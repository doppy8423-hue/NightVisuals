package com.nightvisual;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

import java.util.HashMap;
import java.util.Map;

/** Новые секции чанков плавно опускаются сверху (без Sodium). Только картинка: блоки и хитбоксы на месте. */
public final class ChunkAnimator {
	/** секция -> когда впервые нарисована */
	private static final Map<Long, Long> SEEN = new HashMap<>();
	private static Object level;

	public static Matrix4fc apply(Matrix4fc view, int x, int y, int z) {
		Config c = Config.INSTANCE;
		Minecraft mc = Minecraft.getInstance();
		if (level != mc.level) {
			level = mc.level;
			SEEN.clear();
		}
		if (!c.chunkAnimator || mc.player == null) return view;
		long now = System.nanoTime();
		long start = SEEN.computeIfAbsent(BlockPos.asLong(x, y, z), k -> now);
		float t = (now - start) / (c.chunkTime * 1.0e9f);
		// под ногами не анимируем, чтобы не казалось, что пол пропал
		if (t >= 1 || Math.abs(x + 8 - mc.player.getX()) < 24 && Math.abs(z + 8 - mc.player.getZ()) < 24) return view;
		float left = (1 - t) * (1 - t) * (1 - t);
		return new Matrix4f(view).translate(0, left * c.chunkHeight, 0);
	}
}
