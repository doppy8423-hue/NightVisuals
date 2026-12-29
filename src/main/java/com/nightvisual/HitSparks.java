package com.nightvisual;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** Искры при ударе. Рисуются самим модом, ванильные частицы не нужны. */
public final class HitSparks {
	private record Spark(Vec3 pos, Vec3 speed, long born, float life, int color) {}

	private static final List<Spark> SPARKS = new ArrayList<>();
	private static Object world;
	private static int lastId = -1;
	private static long lastTime;

	public static void spawn(Entity target) {
		Config c = Config.INSTANCE;
		long now = System.currentTimeMillis();
		if (!c.hitParticles || !(target instanceof LivingEntity) || target.isInvisible()) return;
		// один удар могут заметить дважды
		if (target.getId() == lastId && now - lastTime < 200) return;
		lastId = target.getId();
		lastTime = now;
		Vec3 center = target.position().add(0, target.getBbHeight() * 0.6, 0);
		for (int i = 0; i < (int) c.hitCount; i++) {
			double angle = Math.random() * Math.PI * 2;
			double out = 1.5 + Math.random() * 2.5;
			Vec3 speed = new Vec3(Math.cos(angle) * out, Math.random() * 4 - 0.5, Math.sin(angle) * out);
			SPARKS.add(new Spark(center, speed, now, 0.5f + (float) Math.random() * 0.5f,
					Themes.blend((float) Math.random()) & 0xFFFFFF));
		}
		while (SPARKS.size() > 600) SPARKS.remove(0);
	}

	/** base — матрица до сдвига на камеру. */
	public static void draw(VertexConsumer buffer, Matrix4f base, Vec3 camera) {
		long now = System.currentTimeMillis();
		Object level = Minecraft.getInstance().level;
		if (level != world) {
			world = level;
			SPARKS.clear();
		}
		SPARKS.removeIf(s -> now - s.born() > s.life() * 1000);
		for (Spark s : SPARKS) {
			float t = (now - s.born()) / 1000f;
			float left = 1 - t / s.life();
			float x = (float) (s.pos().x + s.speed().x * t - camera.x);
			float y = (float) (s.pos().y + s.speed().y * t - 4.5 * t * t - camera.y);
			float z = (float) (s.pos().z + s.speed().z * t - camera.z);
			float r = 0.04f * Config.INSTANCE.hitSize * (0.4f + 0.6f * left);
			int color = (int) (255 * Math.min(1, left * 2)) << 24 | s.color();
			// три пересекающихся квадратика: искра видна с любой стороны
			quad(buffer, base, color, x - r, y - r, z, x + r, y - r, z, x + r, y + r, z, x - r, y + r, z);
			quad(buffer, base, color, x, y - r, z - r, x, y - r, z + r, x, y + r, z + r, x, y + r, z - r);
			quad(buffer, base, color, x - r, y, z - r, x + r, y, z - r, x + r, y, z + r, x - r, y, z + r);
		}
	}

	/** Обе стороны. */
	private static void quad(VertexConsumer buffer, Matrix4f m, int color, float... v) {
		for (int i = 0; i < 4; i++) buffer.addVertex(m, v[i * 3], v[i * 3 + 1], v[i * 3 + 2]).setColor(color);
		for (int i = 3; i >= 0; i--) buffer.addVertex(m, v[i * 3], v[i * 3 + 1], v[i * 3 + 2]).setColor(color);
	}
}
