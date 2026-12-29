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
		Sink sink = (at, x, y, z, color) -> buffer.addVertex(at, x, y, z).setColor(color);
		// до сдвига: Target ESP считает точки относительно камеры
		Matrix4f base = matrices.last().pose();
		Perf.run("Target ESP", Config.INSTANCE.targetEsp, () -> TargetEsp.draw(buffer, base, camera, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)));
		Perf.run("Jump Circle New", Config.INSTANCE.jcNew, () -> JumpCircleNew.draw(buffer, base, camera));
		Perf.run("Kill Effect", Config.INSTANCE.killEffect, () -> KillEffect.draw(buffer, base, camera));
		Perf.run("Ghost", Config.INSTANCE.trailNew || Config.INSTANCE.totemEffect, () -> TrailNew.draw(buffer, base, camera));
		Perf.run("Hit Particles", Config.INSTANCE.hitParticles, () -> HitSparks.draw(buffer, base, camera));
		matrices.pushPose();
		matrices.translate(-camera.x, -camera.y, -camera.z);
		Matrix4f m = matrices.last().pose();

		long now = System.currentTimeMillis();
		Perf.run("Jump Circle Old", Config.INSTANCE.jumpCircle, () -> {
			for (Effects.Circle circle : Effects.CIRCLES) {
				JumpCircles.draw(buffer, m, circle.pos(), now - circle.start());
			}
		});

		if (third) Perf.run("Trails", Config.INSTANCE.trail, () -> trail(buffer, m, now));
		if (Config.INSTANCE.cape && third) {
			Perf.run("Плащ", true, () -> Tools.cape(sink, m, player, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)));
		}
		if (Config.INSTANCE.wings && third) {
			Perf.run("Крылья", true, () -> Wings.draw(sink, m, player, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)));
		}
		if (Config.INSTANCE.hitbox) Perf.run("Хитбоксы", true, () -> hitboxes(buffer, m, mc, third));
		if (Config.INSTANCE.halo && third && !player.isInvisible()) {
			float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			Vec3 top = player.getPosition(pt).add(0, player.getBbHeight() + 0.45, 0);
			Perf.run("Нимб", true, () -> halves(sink, m, top, 0.24f, 0f, 0.34f, 0f, 230, 230));
		}

		if (hat) {
			float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			Vec3 head = player.getPosition(partial).add(0, player.getBbHeight() + 0.02, 0);
			// конус: от вершины (радиус 0) к краю
			Perf.run("Шляпа", true, () -> halves(sink, m, head, 0f, Config.INSTANCE.hatHeight, Config.INSTANCE.hatRadius, 0f, 200, 110));
		}
		others(sink, m, mc);
		matrices.popPose();
		Perf.run("Обводка блока", Config.INSTANCE.blockOutline, () -> drawOutline(context));
		Perf.run("Kill Effect", Config.INSTANCE.killEffect, () -> KillEffect.drawBodies(context.consumers(), matrices.last().pose(), camera));
		// крылья из пака рисуются последними: у них своя текстура и свой буфер
		matrices.pushPose();
		matrices.translate(-camera.x, -camera.y, -camera.z);
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		for (var p : mc.level.players()) {
			boolean self = p == mc.player;
			Config look = self ? Config.INSTANCE : CosmeticSync.look(p.getUUID());
			if (look == null || !look.wings || (self && !third) || p.isSpectator() || p.distanceToSqr(mc.player) > 64 * 64) continue;
			PackWings.draw(context.consumers(), matrices.last(), p, look, pt);
		}
		matrices.popPose();
	}

	/** Косметика других игроков с модом: на время отрисовки подставляем их настройки. */
	private static void others(Sink sink, Matrix4f m, Minecraft mc) {
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Config own = Config.INSTANCE;
		for (var p : mc.level.players()) {
			Config look = CosmeticSync.look(p.getUUID());
			if (p == mc.player || look == null || p.isInvisible() || p.isSpectator() || p.distanceToSqr(mc.player) > 64 * 64) continue;
			try {
				Config.INSTANCE = look;
				if (look.cape) Tools.cape(sink, m, p, pt);
				if (look.wings) Wings.draw(sink, m, p, pt);
				if (look.halo) halves(sink, m, p.getPosition(pt).add(0, p.getBbHeight() + 0.45, 0), 0.24f, 0f, 0.34f, 0f, 230, 230);
				if (look.chinaHat) halves(sink, m, p.getPosition(pt).add(0, p.getBbHeight() + 0.02, 0),
						0f, look.hatHeight, look.hatRadius, 0f, 200, 110);
			} finally {
				Config.INSTANCE = own;
			}
		}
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
	static void halves(Sink buffer, Matrix4f m, Vec3 center,
			float innerR, float innerY, float outerR, float outerY, int innerAlpha, int outerAlpha) {
		for (int i = 0; i < SEGMENTS; i++) {
			double a = Math.PI * 2 * i / SEGMENTS;
			double b = Math.PI * 2 * (i + 1) / SEGMENTS;
			float[][] v = {
					point(center, a, innerR, innerY), point(center, a, outerR, outerY),
					point(center, b, outerR, outerY), point(center, b, innerR, innerY)};
			int first = Themes.half(a), second = Themes.half(b);
			int[] c = {innerAlpha << 24 | first, outerAlpha << 24 | first, outerAlpha << 24 | second, innerAlpha << 24 | second};
			for (int k = 0; k < 4; k++) buffer.v(m, v[k][0], v[k][1], v[k][2], c[k]);
			for (int k = 3; k >= 0; k--) buffer.v(m, v[k][0], v[k][1], v[k][2], c[k]);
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
		int style = Config.INSTANCE.outlineStyle;
		Overlay.draw(buffer -> {
			if (style == 1 || style == 2 || style == 3) faces(buffer, m, box, camera, style);
			if (style == 4) {
				corners(buffer, m, box, w);
				return;
			}
			if (style == 5) {
				// мягкий ореол: те же рёбра всё толще и прозрачнее
				for (int i = 3; i >= 1; i--) edges(buffer, m, box, w * (1 + i * 2), 0x20 / i + 0x0C);
			}
			// у тумана и волны рамка тоньше, чтобы не спорила с заливкой
			edges(buffer, m, box, style == 2 || style == 3 ? w * 0.6 : w, 0xFF);
		});
		matrices.popPose();
	}

	/** 12 рёбер куба в виде тонких брусков. */
	private static void edges(VertexConsumer buffer, Matrix4f m, AABB box, double w, int alpha) {
		double[] xs = {box.minX, box.maxX};
		double[] ys = {box.minY, box.maxY};
		double[] zs = {box.minZ, box.maxZ};
		for (double y : ys) for (double z : zs) edge(buffer, m, box, w, alpha, box.minX, y, z, box.maxX, y, z);
		for (double x : xs) for (double z : zs) edge(buffer, m, box, w, alpha, x, box.minY, z, x, box.maxY, z);
		for (double x : xs) for (double y : ys) edge(buffer, m, box, w, alpha, x, y, box.minZ, x, y, box.maxZ);
	}

	/** Только уголки: по четверти ребра от каждой вершины. */
	private static void corners(VertexConsumer b, Matrix4f m, AABB box, double w) {
		double lx = box.getXsize() * 0.25, ly = box.getYsize() * 0.25, lz = box.getZsize() * 0.25;
		for (int i = 0; i < 8; i++) {
			double x = (i & 1) == 0 ? box.minX : box.maxX, y = (i & 2) == 0 ? box.minY : box.maxY;
			double z = (i & 4) == 0 ? box.minZ : box.maxZ;
			double dx = (i & 1) == 0 ? lx : -lx, dy = (i & 2) == 0 ? ly : -ly, dz = (i & 4) == 0 ? lz : -lz;
			int color = 0xFF000000 | Themes.shimmer(i / 8f);
			cuboid(b, m, Math.min(x, x + dx) - w, y - w, z - w, Math.max(x, x + dx) + w, y + w, z + w, color);
			cuboid(b, m, x - w, Math.min(y, y + dy) - w, z - w, x + w, Math.max(y, y + dy) + w, z + w, color);
			cuboid(b, m, x - w, y - w, Math.min(z, z + dz) - w, x + w, y + w, Math.max(z, z + dz) + w, color);
		}
	}

	/** Заливка граней, повёрнутых к камере: стекло (1), туман (2) или бегущая волна (3). */
	private static void faces(VertexConsumer b, Matrix4f m, AABB box, Vec3 camera, int style) {
		double[] min = {box.minX, box.minY, box.minZ}, max = {box.maxX, box.maxY, box.maxZ};
		double[] eye = {camera.x, camera.y, camera.z};
		double time = System.currentTimeMillis() % 1_000_000L / 1000.0;
		int parts = style == 1 ? 1 : 10;
		for (int axis = 0; axis < 3; axis++) {
			for (int side = 0; side < 2; side++) {
				double plane = side == 0 ? min[axis] : max[axis];
				if (side == 0 ? eye[axis] >= plane : eye[axis] <= plane) continue;
				int u = (axis + 1) % 3, v = (axis + 2) % 3;
				for (int i = 0; i < parts; i++) {
					for (int j = 0; j < parts; j++) {
						int[][] order = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
						for (int[] corner : order) {
							double[] p = new double[3];
							p[axis] = plane;
							p[u] = min[u] + (max[u] - min[u]) * (i + corner[0]) / parts;
							p[v] = min[v] + (max[v] - min[v]) * (j + corner[1]) / parts;
							b.addVertex(m, (float) p[0], (float) p[1], (float) p[2])
									.setColor(fill(box, p, style, time));
						}
					}
				}
			}
		}
	}

	/** Цвет точки грани: зависит только от её места, поэтому соседние кусочки сходятся без швов. */
	private static int fill(AABB box, double[] p, int style, double time) {
		double x = (p[0] - box.minX) / box.getXsize(), y = (p[1] - box.minY) / box.getYsize();
		double z = (p[2] - box.minZ) / box.getZsize();
		int rgb = Themes.shimmer((float) ((x + y + z) / 3));
		double strength = 0.55 + 0.45 * y;
		if (style == 2) {
			double cloud = Math.sin(x * 5 + time * 1.3) * Math.sin(y * 4 - time * 0.9 + z * 3)
					+ Math.sin((x + z) * 7 - time * 1.7 + y * 2);
			double light = Math.max(0, Math.min(1, 0.5 + cloud * 0.4));
			rgb = Ui.mix(0xFF000000 | rgb, 0xFFFFFFFF, (float) (light * light * 0.7)) & 0xFFFFFF;
			strength = 0.35 + 0.9 * light;
		} else if (style == 3) {
			double at = time * 0.6 % 1.4 - 0.2;
			strength = 0.2 + 1.3 * Math.max(0, 1 - Math.abs(y - at) * 5);
		}
		int alpha = (int) Math.max(0, Math.min(255, 255 * Config.INSTANCE.outlineFill * strength));
		return alpha << 24 | rgb;
	}

	/** Ребро из кусочков: цвет каждого зависит от его места, поэтому по рамке идёт волна. */
	private static void edge(VertexConsumer b, Matrix4f m, AABB box, double w, int alpha,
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
			cuboid(b, m, ax - wx0, ay - wy0, az - wz0, bx + wx1, by + wy1, bz + wz1, alpha << 24 | Themes.shimmer(place));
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
