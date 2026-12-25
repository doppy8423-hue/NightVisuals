package com.nightvisual;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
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

	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(TrailNew::tick);
	}

	private static void tick(Minecraft mc) {
		LocalPlayer p = mc.player;
		Config c = Config.INSTANCE;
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
		if (COPIES.isEmpty() || Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
		Config c = Config.INSTANCE;
		long now = System.currentTimeMillis();
		TrailShapes.Colors colors = c.tnIce
				? new TrailShapes.Colors(0x2FE3E8, 0x1F86FF, 0xBDF2FF, c.tnAlpha)
				: new TrailShapes.Colors(c.rgb2() & 0xFFFFFF, c.rgb() & 0xFFFFFF,
						Ui.mix(c.rgb2(), 0xFFFFFF, 0.6f) & 0xFFFFFF, c.tnAlpha);
		for (Copy copy : COPIES) {
			Matrix4f m = new Matrix4f(base).translate((float) (copy.pos().x - camera.x),
					(float) (copy.pos().y - camera.y), (float) (copy.pos().z - camera.z));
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
			}, copy.pose(), colors, (now - copy.born()) / 1000f, c.tnTime);
		}
	}

	private static void vertex(VertexConsumer buffer, Matrix4f m, float[] p, int color) {
		buffer.addVertex(m, p[0], p[1], p[2]).setColor(color);
	}
}
