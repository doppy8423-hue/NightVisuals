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

		Perf.run("Шейдерное небо", Config.INSTANCE.shaderSky, () -> ShaderSky.draw(mc));

		boolean third = !mc.options.getCameraType().isFirstPerson();
		boolean hat = Config.INSTANCE.chinaHat && third && !player.isInvisible();

		PoseStack matrices = context.matrices();
		Vec3 camera = context.worldState().cameraRenderState.pos;
		VertexConsumer buffer = context.consumers().getBuffer(RenderTypes.debugFilledBox());
		// до сдвига: Target ESP считает точки относительно камеры
		Matrix4f base = matrices.last().pose();
		Perf.run("Target ESP", Config.INSTANCE.targetEsp, () -> TargetEsp.draw(buffer, base, camera, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)));
		Perf.run("Jump Circle New", Config.INSTANCE.jcNew, () -> JumpCircleNew.draw(buffer, base, camera));
		Perf.run("Kill Effect", Config.INSTANCE.killEffect, () -> KillEffect.draw(buffer, base, camera));
		Perf.run("Trails New", Config.INSTANCE.trailNew || Config.INSTANCE.totemEffect, () -> TrailNew.draw(buffer, base, camera));
		matrices.pushPose();
		matrices.translate(-camera.x, -camera.y, -camera.z);
		Matrix4f m = matrices.last().pose();

		long now = System.currentTimeMillis();
		Perf.run("Jump Circle Old", Config.INSTANCE.jumpCircle, () -> {
			for (Effects.Circle circle : Effects.CIRCLES) {
				JumpCircles.draw(buffer, m, circle.pos(), now - circle.start());
			}
		});

		if (third) Perf.run("Трейл", Config.INSTANCE.trail, () -> trail(buffer, m, now));
		if (Config.INSTANCE.cape && third) {
			Perf.run("Плащ", true, () -> Tools.cape(buffer, m, player, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)));
		}
		if (Config.INSTANCE.wings && third) {
			Perf.run("Крылья", true, () -> Wings.draw(buffer, m, player, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)));
		}
		if (Config.INSTANCE.hitbox) Perf.run("Хитбоксы", true, () -> hitboxes(buffer, m, mc, third));
		if (Config.INSTANCE.halo && third && !player.isInvisible()) {
			float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			Vec3 top = player.getPosition(pt).add(0, player.getBbHeight() + 0.45, 0);
			Perf.run("Нимб", true, () -> halves(buffer, m, top, 0.24f, 0f, 0.34f, 0f, 230, 230));
		}

		if (hat) {
			float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			Vec3 head = player.getPosition(partial).add(0, player.getBbHeight() + 0.02, 0);
			// конус: от вершины (радиус 0) к краю
			Perf.run("Шляпа", true, () -> halves(buffer, m, head, 0f, Config.INSTANCE.hatHeight, Config.INSTANCE.hatRadius, 0f, 200, 110));
		}
		matrices.popPose();
		Perf.run("Обводка блока", Config.INSTANCE.blockOutline, () -> drawOutline(context));
		Perf.run("Kill Effect", Config.INSTANCE.killEffect, () -> KillEffect.drawBodies(context.consumers(), matrices.last().pose(), camera));
	}

	private static void trail(VertexConsumer buffer, Matrix4f m, long now) {
		float life = Config.INSTANCE.trailTime * 1000f;
		float height = Config.INSTANCE.trailHeight * Config.INSTANCE.trailSize;
		Effects.Point prev = null;
		for (Effects.Point point : Effects.TRAIL) {
			if (prev != null) {
				int a1 = (int) (190 * Math.max(0, 1 - (now - prev.time()) / life)) << 24;
				int a2 = (int) (190 * Math.max(0, 1 - (now - point.time()) / life)) << 24;
				// место в волне привязано ко времени появления точки
				float o1 = (prev.time() % 900) / 900f, o2 = (point.time() % 900) / 900f;
				Vec3 a = prev.pos(), b = point.pos();
				float[][] v = {
						{(float) a.x, (float) a.y + 0.05f, (float) a.z}, {(float) a.x, (float) a.y + height, (float) a.z},
						{(float) b.x, (float) b.y + height, (float) b.z}, {(float) b.x, (float) b.y + 0.05f, (float) b.z}};
				int[] c = {a1 | Themes.shimmer(o1), a1 | Themes.shimmer(o1 + 0.3f),
						a2 | Themes.shimmer(o2 + 0.3f), a2 | Themes.shimmer(o2)};
				for (int k = 0; k < 4; k++) buffer.addVertex(m, v[k][0], v[k][1], v[k][2]).setColor(c[k]);
				for (int k = 3; k >= 0; k--) buffer.addVertex(m, v[k][0], v[k][1], v[k][2]).setColor(c[k]);
			}
			prev = point;
		}
	}

	private static void hitboxes(VertexConsumer buffer, Matrix4f m, Minecraft mc, boolean third) {
		Config cfg = Config.INSTANCE;
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		boolean sync = cfg.hitboxThemeSync;
		// с темой: низ и верх разных цветов, и они перетекают друг в друга
		int low = sync ? Themes.flow(0) : Config.hex(cfg.hitboxColor);
		int high = sync ? Themes.flow(0.5f) : low;
		int line = 0xFF000000 | low;
		int top = 0xFF000000 | high;
		for (Entity e : mc.level.entitiesForRendering()) {
			// невидимых не показываем; от 1-го лица свой хитбокс не нужен
			if (!(e instanceof LivingEntity) || e.isInvisible() || (e == mc.player && !third)) continue;
			if (e.distanceToSqr(mc.player) > cfg.hitboxDistance * cfg.hitboxDistance) continue;

			AABB box = e.getBoundingBox().move(e.getPosition(pt).subtract(e.position()));
			if (cfg.hitboxFill) solid(buffer, m, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ,
					0x40000000 | (sync ? Themes.flow(0.25f) : low));
			double w = 0.008;
			double[] xs = {box.minX, box.maxX};
			double[] ys = {box.minY, box.maxY};
			double[] zs = {box.minZ, box.maxZ};
			for (double y : ys) {
				int color = y == box.minY ? line : top;
				for (double z : zs) solid(buffer, m, box.minX - w, y - w, z - w, box.maxX + w, y + w, z + w, color);
				for (double x : xs) solid(buffer, m, x - w, y - w, box.minZ - w, x + w, y + w, box.maxZ + w, color);
			}
			// стойки из кусочков, чтобы цвет переходил снизу вверх
			int parts = sync ? 8 : 1;
			double step = (box.maxY - box.minY) / parts;
			for (int i = 0; i < parts; i++) {
				int color = Ui.mix(line, top, (i + 0.5f) / parts);
				double from = box.minY + i * step, to = from + step;
				for (double x : xs) for (double z : zs) solid(buffer, m, x - w, from, z - w, x + w, to, z + w, color);
			}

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

	/** Кольцо или конус из двух половин разного цвета темы. */
	private static void halves(VertexConsumer buffer, Matrix4f m, Vec3 center,
			float innerR, float innerY, float outerR, float outerY, int innerAlpha, int outerAlpha) {
		for (int i = 0; i < SEGMENTS; i++) {
			double a = Math.PI * 2 * i / SEGMENTS;
			double b = Math.PI * 2 * (i + 1) / SEGMENTS;
			float[][] v = {
					point(center, a, innerR, innerY), point(center, a, outerR, outerY),
					point(center, b, outerR, outerY), point(center, b, innerR, innerY)};
			int first = Themes.half(a), second = Themes.half(b);
			int[] c = {innerAlpha << 24 | first, outerAlpha << 24 | first, outerAlpha << 24 | second, innerAlpha << 24 | second};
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

		double w = Config.INSTANCE.outlineWidth;
		double[] xs = {box.minX, box.maxX};
		double[] ys = {box.minY, box.maxY};
		double[] zs = {box.minZ, box.maxZ};
		Overlay.draw(buffer -> {
			// 12 рёбер куба в виде тонких брусков
			for (double y : ys) for (double z : zs) edge(buffer, m, box, w, box.minX, y, z, box.maxX, y, z);
			for (double x : xs) for (double z : zs) edge(buffer, m, box, w, x, box.minY, z, x, box.maxY, z);
			for (double x : xs) for (double y : ys) edge(buffer, m, box, w, x, y, box.minZ, x, y, box.maxZ);
		});
		matrices.popPose();
	}

	/** Ребро из кусочков: цвет каждого зависит от его места, поэтому по рамке идёт волна. */
	private static void edge(VertexConsumer b, Matrix4f m, AABB box, double w,
			double x1, double y1, double z1, double x2, double y2, double z2) {
		int parts = 10;
		double size = box.getXsize() + box.getYsize() + box.getZsize();
		for (int i = 0; i < parts; i++) {
			double f = i / (double) parts, t = (i + 1) / (double) parts;
			double ax = x1 + (x2 - x1) * f, ay = y1 + (y2 - y1) * f, az = z1 + (z2 - z1) * f;
			double bx = x1 + (x2 - x1) * t, by = y1 + (y2 - y1) * t, bz = z1 + (z2 - z1) * t;
			float place = (float) (((ax + bx) / 2 - box.minX + (ay + by) / 2 - box.minY + (az + bz) / 2 - box.minZ) / size);
			// толщина добавляется только поперёк ребра и на его концах
			double wx0 = x1 == x2 || i == 0 ? w : 0, wx1 = x1 == x2 || i == parts - 1 ? w : 0;
			double wy0 = y1 == y2 || i == 0 ? w : 0, wy1 = y1 == y2 || i == parts - 1 ? w : 0;
			double wz0 = z1 == z2 || i == 0 ? w : 0, wz1 = z1 == z2 || i == parts - 1 ? w : 0;
			cuboid(b, m, ax - wx0, ay - wy0, az - wz0, bx + wx1, by + wy1, bz + wz1, 0xFF000000 | Themes.shimmer(place));
		}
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
