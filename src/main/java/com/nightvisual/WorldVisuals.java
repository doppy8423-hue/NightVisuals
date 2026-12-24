package com.nightvisual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.BlockOutlineRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.VoxelShape;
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

		boolean third = !mc.options.getCameraType().isFirstPerson();
		boolean hat = Config.INSTANCE.chinaHat && third && !player.isInvisible();

		PoseStack matrices = context.matrices();
		Vec3 camera = context.worldState().cameraRenderState.pos;
		VertexConsumer buffer = context.consumers().getBuffer(RenderTypes.debugFilledBox());
		// до сдвига: Target ESP считает точки относительно камеры
		TargetEsp.draw(buffer, matrices.last().pose(), camera, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		matrices.pushPose();
		matrices.translate(-camera.x, -camera.y, -camera.z);
		Matrix4f m = matrices.last().pose();

		long now = System.currentTimeMillis();
		for (Effects.Circle circle : Effects.CIRCLES) {
			JumpCircles.draw(buffer, m, circle.pos(), now - circle.start());
		}

		if (third) trail(buffer, m, now);
		if (Config.INSTANCE.wings && third) {
			Wings.draw(buffer, m, player, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		}
		if (Config.INSTANCE.hitbox) hitboxes(buffer, m, mc, third);
		if (Config.INSTANCE.halo && third && !player.isInvisible()) {
			float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			Vec3 top = player.getPosition(pt).add(0, player.getBbHeight() + 0.45, 0);
			int gold = Config.INSTANCE.argb(230);
			ring(buffer, m, top, 0.24f, 0f, 0.34f, 0f, gold, gold);
		}

		if (hat) {
			float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			Vec3 head = player.getPosition(partial).add(0, player.getBbHeight() + 0.02, 0);
			// конус: от вершины (радиус 0) к краю
			ring(buffer, m, head, 0f, Config.INSTANCE.hatHeight, Config.INSTANCE.hatRadius, 0f,
					Config.INSTANCE.argb(200), 0x6E000000 | Config.INSTANCE.rgb2());
		}
		matrices.popPose();
		drawOutline(context);
	}

	private static void trail(VertexConsumer buffer, Matrix4f m, long now) {
		float life = Config.INSTANCE.trailTime * 1000f;
		float height = Config.INSTANCE.trailHeight * Config.INSTANCE.trailSize;
		Effects.Point prev = null;
		for (Effects.Point point : Effects.TRAIL) {
			if (prev != null) {
				int c1 = ((int) (170 * Math.max(0, 1 - (now - prev.time()) / life)) << 24) | Themes.blend((now - prev.time()) / (float) life);
				int c2 = ((int) (170 * Math.max(0, 1 - (now - point.time()) / life)) << 24) | Themes.blend((now - point.time()) / (float) life);
				Vec3 a = prev.pos(), b = point.pos();
				float[][] v = {
						{(float) a.x, (float) a.y + 0.05f, (float) a.z}, {(float) a.x, (float) a.y + height, (float) a.z},
						{(float) b.x, (float) b.y + height, (float) b.z}, {(float) b.x, (float) b.y + 0.05f, (float) b.z}};
				int[] c = {c1, c1, c2, c2};
				for (int k = 0; k < 4; k++) buffer.addVertex(m, v[k][0], v[k][1], v[k][2]).setColor(c[k]);
				for (int k = 3; k >= 0; k--) buffer.addVertex(m, v[k][0], v[k][1], v[k][2]).setColor(c[k]);
			}
			prev = point;
		}
	}

	private static void hitboxes(VertexConsumer buffer, Matrix4f m, Minecraft mc, boolean third) {
		Config cfg = Config.INSTANCE;
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		int rgb = Config.hex(cfg.hitboxColor);
		int line = 0xFF000000 | rgb;
		for (Entity e : mc.level.entitiesForRendering()) {
			// невидимых не показываем; от 1-го лица свой хитбокс не нужен
			if (!(e instanceof LivingEntity) || e.isInvisible() || (e == mc.player && !third)) continue;
			if (e.distanceToSqr(mc.player) > cfg.hitboxDistance * cfg.hitboxDistance) continue;

			AABB box = e.getBoundingBox().move(e.getPosition(pt).subtract(e.position()));
			if (cfg.hitboxFill) solid(buffer, m, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, 0x40000000 | rgb);
			double w = 0.008;
			double[] xs = {box.minX, box.maxX};
			double[] ys = {box.minY, box.maxY};
			double[] zs = {box.minZ, box.maxZ};
			for (double y : ys) for (double z : zs) solid(buffer, m, box.minX - w, y - w, z - w, box.maxX + w, y + w, z + w, line);
			for (double x : xs) for (double z : zs) solid(buffer, m, x - w, box.minY - w, z - w, x + w, box.maxY + w, z + w, line);
			for (double x : xs) for (double y : ys) solid(buffer, m, x - w, y - w, box.minZ - w, x + w, y + w, box.maxZ + w, line);

			if (cfg.hitboxEye) {
				Vec3 eye = e.getEyePosition(pt);
				Vec3 end = eye.add(e.getViewVector(pt).scale(1.5));
				float ax = (float) eye.x, ay = (float) eye.y, az = (float) eye.z;
				float bx = (float) end.x, by = (float) end.y, bz = (float) end.z;
				float t = 0.01f;
				quad(buffer, m, new float[][]{{ax, ay - t, az}, {bx, by - t, bz}, {bx, by + t, bz}, {ax, ay + t, az}}, line);
				quad(buffer, m, new float[][]{{ax - t, ay, az}, {bx - t, by, bz}, {bx + t, by, bz}, {ax + t, ay, az}}, line);
			}
		}
	}

	/** Четырёхугольник, видимый с обеих сторон. */
	private static void quad(VertexConsumer b, Matrix4f m, float[][] v, int color) {
		for (int k = 0; k < 4; k++) b.addVertex(m, v[k][0], v[k][1], v[k][2]).setColor(color);
		for (int k = 3; k >= 0; k--) b.addVertex(m, v[k][0], v[k][1], v[k][2]).setColor(color);
	}

	private static void solid(VertexConsumer b, Matrix4f m, double x1, double y1, double z1,
			double x2, double y2, double z2, int color) {
		float a = (float) x1, c = (float) y1, d = (float) z1;
		float e = (float) x2, f = (float) y2, g = (float) z2;
		quad(b, m, new float[][]{{a, c, d}, {e, c, d}, {e, f, d}, {a, f, d}}, color);
		quad(b, m, new float[][]{{e, c, g}, {a, c, g}, {a, f, g}, {e, f, g}}, color);
		quad(b, m, new float[][]{{a, c, g}, {a, c, d}, {a, f, d}, {a, f, g}}, color);
		quad(b, m, new float[][]{{e, c, d}, {e, c, g}, {e, f, g}, {e, f, d}}, color);
		quad(b, m, new float[][]{{a, f, d}, {e, f, d}, {e, f, g}, {a, f, g}}, color);
		quad(b, m, new float[][]{{a, c, g}, {e, c, g}, {e, c, d}, {a, c, d}}, color);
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

	/** false = не рисовать ванильную обводку. */
	private static boolean outline(WorldRenderContext context, BlockOutlineRenderState state) {
		return !Config.INSTANCE.blockOutline;
	}

	/** Своя обводка: рисуется поверх всего, поэтому снег и соседние блоки её не прячут. */
	private static void drawOutline(WorldRenderContext context) {
		Minecraft mc = Minecraft.getInstance();
		if (!Config.INSTANCE.blockOutline || mc.level == null || mc.options.hideGui) return;
		if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
		VoxelShape shape = mc.level.getBlockState(hit.getBlockPos()).getShape(mc.level, hit.getBlockPos());
		if (shape.isEmpty()) return;

		AABB box = shape.bounds().move(hit.getBlockPos()).inflate(0.003);
		Vec3 camera = context.worldState().cameraRenderState.pos;
		PoseStack matrices = context.matrices();
		matrices.pushPose();
		matrices.translate(-camera.x, -camera.y, -camera.z);
		Matrix4f m = matrices.last().pose();

		int color = Config.INSTANCE.argb(255);
		double w = Config.INSTANCE.outlineWidth;
		double[] xs = {box.minX, box.maxX};
		double[] ys = {box.minY, box.maxY};
		double[] zs = {box.minZ, box.maxZ};
		Overlay.draw(buffer -> {
			// 12 рёбер куба в виде тонких брусков
			for (double y : ys) for (double z : zs) cuboid(buffer, m, box.minX - w, y - w, z - w, box.maxX + w, y + w, z + w, color);
			for (double x : xs) for (double z : zs) cuboid(buffer, m, x - w, box.minY - w, z - w, x + w, box.maxY + w, z + w, color);
			for (double x : xs) for (double y : ys) cuboid(buffer, m, x - w, y - w, box.minZ - w, x + w, y + w, box.maxZ + w, color);
		});
		matrices.popPose();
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
