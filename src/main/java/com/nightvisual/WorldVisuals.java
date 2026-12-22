package com.nightvisual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.BlockOutlineRenderState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class WorldVisuals {
	private static final int SEGMENTS = 48;

	public static void register() {
		WorldRenderEvents.BEFORE_TRANSLUCENT.register(WorldVisuals::render);
		WorldRenderEvents.BEFORE_BLOCK_OUTLINE.register(WorldVisuals::outline);
	}

	private static void render(WorldRenderContext context) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null) return;

		boolean hat = Config.INSTANCE.chinaHat && !mc.options.getCameraType().isFirstPerson()
				&& !player.isInvisible();
		if (!hat && Effects.CIRCLES.isEmpty()) return;

		PoseStack matrices = context.matrices();
		Vec3 camera = context.worldState().cameraRenderState.pos;
		matrices.pushPose();
		matrices.translate(-camera.x, -camera.y, -camera.z);
		Matrix4f m = matrices.last().pose();
		VertexConsumer buffer = context.consumers().getBuffer(RenderTypes.debugFilledBox());

		long now = System.currentTimeMillis();
		for (Effects.Circle circle : Effects.CIRCLES) {
			float t = Math.min(1f, (now - circle.start()) / (float) Effects.CIRCLE_LIFE_MS);
			float radius = 0.3f + t * (Config.INSTANCE.circleRadius - 0.3f);
			int color = Config.INSTANCE.argb((int) (220 * (1 - t)));
			ring(buffer, m, circle.pos(), radius - 0.12f, 0f, radius, 0f, color, color);
		}

		if (hat) {
			float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			Vec3 head = player.getPosition(partial).add(0, player.getBbHeight() + 0.02, 0);
			// конус: от вершины (радиус 0) к краю
			ring(buffer, m, head, 0f, Config.INSTANCE.hatHeight, Config.INSTANCE.hatRadius, 0f,
					Config.INSTANCE.argb(200), Config.INSTANCE.argb(110));
		}
		matrices.popPose();
	}

	/** Кольцо или конус из четырёхугольников, видимый с обеих сторон. */
	private static void ring(VertexConsumer buffer, Matrix4f m, Vec3 center,
			float innerR, float innerY, float outerR, float outerY, int innerColor, int outerColor) {
		for (int i = 0; i < SEGMENTS; i++) {
			double a = Math.PI * 2 * i / SEGMENTS;
			double b = Math.PI * 2 * (i + 1) / SEGMENTS;
			float[][] v = {
					point(center, a, innerR, innerY), point(center, a, outerR, outerY),
					point(center, b, outerR, outerY), point(center, b, innerR, innerY)};
			int[] c = {innerColor, outerColor, outerColor, innerColor};
			for (int k = 0; k < 4; k++) buffer.addVertex(m, v[k][0], v[k][1], v[k][2]).setColor(c[k]);
			for (int k = 3; k >= 0; k--) buffer.addVertex(m, v[k][0], v[k][1], v[k][2]).setColor(c[k]);
		}
	}

	private static float[] point(Vec3 c, double angle, float r, float y) {
		return new float[]{(float) (c.x + Math.cos(angle) * r), (float) (c.y + y), (float) (c.z + Math.sin(angle) * r)};
	}

	/** Заменяет стандартную обводку блока цветной. false = не рисовать ванильную. */
	private static boolean outline(WorldRenderContext context, BlockOutlineRenderState state) {
		if (!Config.INSTANCE.blockOutline || state.shape().isEmpty()) return true;

		Vec3 camera = context.worldState().cameraRenderState.pos;
		AABB box = state.shape().bounds().move(state.pos()).inflate(0.003);
		PoseStack matrices = context.matrices();
		matrices.pushPose();
		matrices.translate(-camera.x, -camera.y, -camera.z);
		Matrix4f m = matrices.last().pose();
		VertexConsumer buffer = context.consumers().getBuffer(RenderTypes.debugFilledBox());

		int color = Config.INSTANCE.argb(255);
		double w = Config.INSTANCE.outlineWidth;
		double[] xs = {box.minX, box.maxX};
		double[] ys = {box.minY, box.maxY};
		double[] zs = {box.minZ, box.maxZ};
		// 12 рёбер куба в виде тонких брусков
		for (double y : ys) for (double z : zs) cuboid(buffer, m, box.minX - w, y - w, z - w, box.maxX + w, y + w, z + w, color);
		for (double x : xs) for (double z : zs) cuboid(buffer, m, x - w, box.minY - w, z - w, x + w, box.maxY + w, z + w, color);
		for (double x : xs) for (double y : ys) cuboid(buffer, m, x - w, y - w, box.minZ - w, x + w, y + w, box.maxZ + w, color);

		matrices.popPose();
		return false;
	}

	private static void cuboid(VertexConsumer b, Matrix4f m, double x1, double y1, double z1,
			double x2, double y2, double z2, int color) {
		float a = (float) x1, c = (float) y1, d = (float) z1;
		float e = (float) x2, f = (float) y2, g = (float) z2;
		float[][] v = {
				{a, c, d}, {e, c, d}, {e, f, d}, {a, f, d},
				{e, c, g}, {a, c, g}, {a, f, g}, {e, f, g},
				{a, c, g}, {a, c, d}, {a, f, d}, {a, f, g},
				{e, c, d}, {e, c, g}, {e, f, g}, {e, f, d},
				{a, f, d}, {e, f, d}, {e, f, g}, {a, f, g},
				{a, c, g}, {e, c, g}, {e, c, d}, {a, c, d}};
		for (float[] p : v) b.addVertex(m, p[0], p[1], p[2]).setColor(color);
	}
}
