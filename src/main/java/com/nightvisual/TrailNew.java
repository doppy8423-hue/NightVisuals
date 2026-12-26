package com.nightvisual;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** Trails New: копии своего игрока, которые остаются позади и рассыпаются. Только от третьего лица. */
public final class TrailNew {
	private record Copy(Vec3 pos, long born, TrailShapes.Pose pose) {}

	private static final List<Copy> COPIES = new ArrayList<>();
	private static ClientLevel world;
	private static Vec3 last;
	private static float walked;
	private static int count;

	/** Силуэты после срабатывания тотема. */
	private static final List<Copy> TOTEMS = new ArrayList<>();
	private static final float TOTEM_LIFE = 1.8f;

	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(TrailNew::tick);
	}

	/** Игра показывает частицы тотема на e — оставляем на этом месте силуэт. */
	public static void totem(Entity e) {
		if (!(e instanceof LivingEntity living) || living.isInvisible()) return;
		if (TOTEMS.size() >= 6) TOTEMS.remove(0);
		TOTEMS.add(new Copy(living.position(), System.currentTimeMillis(), new TrailShapes.Pose(
				(float) Math.toRadians(living.yBodyRot), (float) Math.toRadians(living.getYHeadRot()),
				(float) Math.toRadians(living.getXRot()), 0, living.isCrouching(), ++count * 7919)));
	}

	private static void tick(Minecraft mc) {
		LocalPlayer p = mc.player;
		Config c = Config.INSTANCE;
		long time = System.currentTimeMillis();
		if (mc.level != world) TOTEMS.clear();
		TOTEMS.removeIf(t -> time - t.born() > (TOTEM_LIFE + TrailShapes.TAIL) * 1000);
		if (p == null || mc.level == null || !c.trailNew || mc.level != world) {
			world = mc.level;
			last = null;
			COPIES.clear();
			return;
		}
		long now = System.currentTimeMillis();
		COPIES.removeIf(copy -> now - copy.born() > (c.tnTime + TrailShapes.TAIL) * 1000);
		Vec3 pos = p.position();
		double moved = last == null ? 99 : pos.distanceTo(last);
		// только включили или телепортировались: просто запоминаем место
		if (moved > 8) {
			last = pos;
			return;
		}
		if (moved < c.tnSpace) return;
		last = pos;
		walked += (float) moved;
		if (p.isInvisible()) return;
		if (COPIES.size() >= 10) COPIES.remove(0);
		// ноги на каждой копии в другой фазе шага
		float swing = (float) Math.sin(walked * 2.3);
		COPIES.add(new Copy(pos, now, new TrailShapes.Pose((float) Math.toRadians(p.yBodyRot),
				(float) Math.toRadians(p.getYHeadRot()), (float) Math.toRadians(p.getXRot()), swing, p.isCrouching(),
				++count * 7919)));
	}

	/** base — матрица до сдвига на камеру. */
	public static void draw(VertexConsumer buffer, Matrix4f base, Vec3 camera) {
		Minecraft mc = Minecraft.getInstance();
		Config c = Config.INSTANCE;
		long now = System.currentTimeMillis();
		if (!COPIES.isEmpty() && !mc.options.getCameraType().isFirstPerson()) {
			TrailShapes.Colors colors = c.tnIce
					? new TrailShapes.Colors(0x2FE3E8, 0x1F86FF, 0xBDF2FF, c.tnAlpha)
					: themed(c, c.tnAlpha);
			for (Copy copy : COPIES) {
				ghost(buffer, base, camera, copy, colors, (now - copy.born()) / 1000f, c.tnTime, 0);
			}
		}
		// силуэт после тотема всплывает вверх и растворяется
		for (Copy t : TOTEMS) {
			if (mc.options.getCameraType().isFirstPerson() && mc.player != null && t.pos().distanceTo(mc.player.position()) < 0.8) continue;
			float age = (now - t.born()) / 1000f;
			ghost(buffer, base, camera, t, themed(c, 0.9f), age, TOTEM_LIFE, age * 0.7f);
		}
	}

	private static TrailShapes.Colors themed(Config c, float alpha) {
		return new TrailShapes.Colors(c.rgb2() & 0xFFFFFF, c.rgb() & 0xFFFFFF,
				Ui.mix(c.rgb2(), 0xFFFFFF, 0.6f) & 0xFFFFFF, alpha);
	}

	private static void ghost(VertexConsumer buffer, Matrix4f base, Vec3 camera, Copy copy, TrailShapes.Colors colors,
			float age, float life, float rise) {
		Matrix4f m = new Matrix4f(base).translate((float) (copy.pos().x - camera.x),
				(float) (copy.pos().y - camera.y) + rise, (float) (copy.pos().z - camera.z));
		TrailShapes.ghost((a, b, cc, d, color) -> {
			// с обеих сторон: копия прозрачная
			vertex(buffer, m, a, color);
			vertex(buffer, m, b, color);
			vertex(buffer, m, cc, color);
			vertex(buffer, m, d, color);
			vertex(buffer, m, d, color);
			vertex(buffer, m, cc, color);
			vertex(buffer, m, b, color);
			vertex(buffer, m, a, color);
		}, copy.pose(), colors, age, life);
	}

	private static void vertex(VertexConsumer buffer, Matrix4f m, float[] p, int color) {
		buffer.addVertex(m, p[0], p[1], p[2]).setColor(color);
	}
}
