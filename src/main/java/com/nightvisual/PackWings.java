package com.nightvisual;

import com.google.gson.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Крылья из пака: настоящие кости и ключевые кадры (Bedrock geometry + animation). */
public final class PackWings {
	/** В Config.wingStyle номера 0..5 заняты старыми крыльями. */
	static final int FIRST = 6;

	record Wing(String id, String ru, String en) {}

	private record Model(Map<String, JsonObject> bones, JsonObject idle, JsonObject moving, float texW, float texH) {}

	/** Поправка посадки в пикселях модели: {вверх, назад}. Без неё эти модели висят у ног или внутри тела. */
	private static final Map<String, float[]> FIT = Map.of(
			"068_spider_wings", new float[]{16, 0},
			"069_vulcano_wings", new float[]{14, 0},
			"072_aurum", new float[]{14, 0},
			"070_ghoul", new float[]{4, 0},
			"077_trident", new float[]{0, 3},
			"061_black_hole", new float[]{0, 2},
			"082_techno", new float[]{0, 1.5f});

	private static List<Wing> list;
	private static final Map<String, Model> MODELS = new HashMap<>();

	static List<Wing> list() {
		if (list != null) return list;
		list = new ArrayList<>();
		try (var in = Minecraft.getInstance().getResourceManager().open(NightVisual.id("wings/list.txt"))) {
			for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
				String[] p = line.split("\\|");
				if (p.length == 3) list.add(new Wing(p[0], p[1], p[2]));
			}
		} catch (Exception e) {
			System.err.println("[nightvisual] no wing list: " + e);
		}
		return list;
	}

	/** Картинка крыльев по номеру из Config.wingStyle: 0..5 старые, дальше из пака. */
	static Identifier preview(int style) {
		return style < FIRST ? NightVisual.id("textures/wings/preview/old_" + style + ".png") : preview(list().get(style - FIRST));
	}

	private static final String[] OLD_RU = {"Демон", "Ангел (старый)", "Неон", "Чёрные", "Фиолетовые", "Прозрачные"};
	private static final String[] OLD_EN = {"Demon", "Angel (old)", "Neon", "Black", "Purple", "Glass"};

	static int count() {
		return FIRST + list().size();
	}

	static String name(int style, boolean english) {
		if (style < 0 || style >= count()) return "";
		if (style < FIRST) return (english ? OLD_EN : OLD_RU)[style];
		Wing w = list().get(style - FIRST);
		return english ? w.en() : w.ru();
	}

	static Identifier preview(Wing w) {
		return NightVisual.id("textures/wings/preview/" + w.id() + ".png");
	}

	private static JsonObject read(String path) throws Exception {
		try (Reader r = new InputStreamReader(Minecraft.getInstance().getResourceManager()
				.open(NightVisual.id(path)), StandardCharsets.UTF_8)) {
			return JsonParser.parseReader(r).getAsJsonObject();
		}
	}

	private static Model load(String id) {
		try {
			JsonObject geo = read("wings/" + id + "/geometry.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
			Map<String, JsonObject> bones = new LinkedHashMap<>();
			for (JsonElement b : geo.getAsJsonArray("bones")) bones.put(b.getAsJsonObject().get("name").getAsString(), b.getAsJsonObject());
			JsonObject anims = read("wings/" + id + "/animation.json").getAsJsonObject("animations");
			JsonObject idle = animation(anims, "idle", "main");
			if (idle == null) idle = fallback(anims);
			JsonObject moving = animation(anims, "moving", "walking", "walk");
			JsonObject d = geo.getAsJsonObject("description");
			return new Model(bones, idle, moving == null ? idle : moving,
					d.get("texture_width").getAsFloat(), d.get("texture_height").getAsFloat());
		} catch (Exception e) {
			System.err.println("[nightvisual] bad wing " + id + ": " + e);
			return new Model(Map.of(), new JsonObject(), new JsonObject(), 64, 64);
		}
	}

	/** Анимация по слову в имени; варианты для воды и приседа пропускаются. */
	private static JsonObject animation(JsonObject anims, String... words) {
		for (String word : words) {
			for (var e : anims.entrySet()) {
				List<String> parts = Arrays.asList(e.getKey().toLowerCase(Locale.ROOT).split("\\."));
				if (parts.contains(word) && !parts.contains("water") && !parts.contains("sneak")) return e.getValue().getAsJsonObject();
			}
		}
		return null;
	}

	/** Первая анимация, кроме «gui»: та уменьшает модель и сдвигает её для окна в паке. */
	private static JsonObject fallback(JsonObject anims) {
		for (var e : anims.entrySet()) if (!e.getKey().contains("gui")) return e.getValue().getAsJsonObject();
		return new JsonObject();
	}

	static void draw(MultiBufferSource buffers, PoseStack.Pose pose, AbstractClientPlayer player, Config c, float partial) {
		int index = c.wingStyle - FIRST;
		if (index < 0 || index >= list().size()) return;
		if (player.isInvisible() || player.isFallFlying() || player.isVisuallySwimming() || player.isSleeping()
				|| player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) return;
		String id = list().get(index).id();
		Model model = MODELS.computeIfAbsent(id, PackWings::load);
		boolean walks = Math.hypot(player.getX() - player.xo, player.getZ() - player.zo) > 0.05;
		JsonObject anim = walks ? model.moving() : model.idle();

		float yaw = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
		Vec3 pos = player.getPosition(partial);
		// модель смотрит на -Z, крылья за спиной на +Z; X уже отражён
		Matrix4f root = new Matrix4f(pose.pose())
				.translate((float) pos.x, (float) pos.y, (float) pos.z)
				.rotateY((float) Math.toRadians(180 - yaw))
				.scale(0.9375f / 16f);
		// присед: крылья наклоняются вместе со спиной
		if (player.isCrouching()) root.translate(0, 18.8f, 0).rotateX(-0.5f).translate(0, -24, 0);
		VertexConsumer buffer = buffers.getBuffer(RenderTypes.entityTranslucent(NightVisual.id("textures/wings/" + id + ".png")));
		int color = ((int) (255 * c.wingAlpha) << 24) | 0xFFFFFF;
		faces(id, model, anim, root, c, (quad, paired) -> {
			for (float[] p : quad) {
				buffer.addVertex(p[0], p[1], p[2]).setColor(color).setUv(p[3] / model.texW(), p[4] / model.texH())
						.setOverlay(10 << 16).setLight(15728880).setNormal(pose, 0, 1, 0);
			}
		});
	}

	/** Грань крыла: четыре угла {x, y, z, u, v}; paired — есть ли у кубика противоположная грань. */
	interface Face {
		void quad(float[][] corners, boolean paired);
	}

	/** Крылья в окне меню (без игрока в мире): root переводит пиксели модели в блоки. */
	static void shape(Config c, Matrix4f root, java.util.function.BiConsumer<Identifier, float[]> sheet, Face out) {
		int index = c.wingStyle - FIRST;
		if (index < 0 || index >= list().size()) return;
		String id = list().get(index).id();
		Model model = MODELS.computeIfAbsent(id, PackWings::load);
		sheet.accept(NightVisual.id("textures/wings/" + id + ".png"), new float[]{model.texW(), model.texH()});
		faces(id, model, model.idle(), new Matrix4f(root), c, out);
	}

	private static void faces(String id, Model model, JsonObject anim, Matrix4f root, Config c, Face out) {
		float length = anim.has("animation_length") ? Math.max(0.05f, anim.get("animation_length").getAsFloat()) : 1;
		float time = (float) ((System.nanoTime() / 1.0e9 * c.wingSpeed) % length);
		float[] fit = FIT.getOrDefault(id, new float[]{0, 0});
		// размер растёт от точки крепления на спине, а не от ног
		root.translate(0, 21, 2).scale(c.wingSize).translate(0, -21, -2).translate(0, fit[0], fit[1]);

		Map<String, Matrix4f> cache = new HashMap<>();
		for (var bone : model.bones().entrySet()) {
			if (!bone.getValue().has("cubes")) continue;
			Matrix4f m = new Matrix4f(root).mul(matrix(model, anim, bone.getKey(), time, cache, 0));
			for (JsonElement e : bone.getValue().getAsJsonArray("cubes")) cube(out, m, e.getAsJsonObject(), model,
					bone.getValue().has("mirror") && bone.getValue().get("mirror").getAsBoolean());
		}
	}

	private static Matrix4f matrix(Model model, JsonObject anim, String name, float time, Map<String, Matrix4f> cache, int depth) {
		JsonObject bone = model.bones().get(name);
		if (bone == null || depth > 16) return new Matrix4f();
		Matrix4f done = cache.get(name);
		if (done != null) return done;
		Matrix4f m = new Matrix4f();
		if (bone.has("parent")) m.set(matrix(model, anim, bone.get("parent").getAsString(), time, cache, depth + 1));
		float[] rot = vec(bone.get("rotation"), 0), move = {0, 0, 0}, size = {1, 1, 1};
		JsonObject bones = anim.getAsJsonObject("bones");
		if (bones != null && bones.has(name)) {
			JsonObject a = bones.getAsJsonObject(name);
			float[] extra = sample(a.get("rotation"), time, 0);
			for (int i = 0; i < 3; i++) rot[i] += extra[i];
			move = sample(a.get("position"), time, 0);
			size = sample(a.get("scale"), time, 1);
		}
		float[] p = vec(bone.get("pivot"), 0);
		m.translate(-move[0], move[1], move[2]);
		turn(m, p, rot, size);
		cache.put(name, m);
		return m;
	}

	private static void turn(Matrix4f m, float[] p, float[] rot, float[] size) {
		m.translate(-p[0], p[1], p[2])
				.rotateZYX((float) Math.toRadians(rot[2]), (float) Math.toRadians(-rot[1]), (float) Math.toRadians(-rot[0]))
				.scale(size[0], size[1], size[2])
				.translate(p[0], -p[1], -p[2]);
	}

	private static float[] vec(JsonElement e, float def) {
		float[] v = {def, def, def};
		if (e == null) return v;
		if (e.isJsonObject()) {
			JsonObject o = e.getAsJsonObject();
			// «vector» — формат GeckoLib, «post»/«pre» — Bedrock
			e = o.has("vector") ? o.get("vector") : o.has("post") ? o.get("post") : o.get("pre");
			return vec(e, def);
		}
		for (int i = 0; i < 3; i++) {
			JsonElement n = e.isJsonArray() ? e.getAsJsonArray().get(i) : e;
			if (n.isJsonPrimitive() && n.getAsJsonPrimitive().isNumber()) v[i] = n.getAsFloat();
		}
		return v;
	}

	/** Значение в момент time: линейно между соседними кадрами. */
	private static float[] sample(JsonElement e, float time, float def) {
		if (e == null || !e.isJsonObject() || e.getAsJsonObject().has("post")
				|| e.getAsJsonObject().has("vector")) return vec(e, def);
		float before = -1, after = Float.MAX_VALUE;
		JsonElement a = null, b = null;
		for (var key : e.getAsJsonObject().entrySet()) {
			float t = Float.parseFloat(key.getKey());
			if (t <= time && t > before) { before = t; a = key.getValue(); }
			if (t > time && t < after) { after = t; b = key.getValue(); }
		}
		if (a == null) return vec(b, def);
		if (b == null) return vec(a, def);
		float[] x = vec(a, def), y = vec(b, def);
		float k = (time - before) / (after - before);
		for (int i = 0; i < 3; i++) x[i] += (y[i] - x[i]) * k;
		return x;
	}

	private static void cube(Face out, Matrix4f boneMatrix, JsonObject q, Model model, boolean mirrored) {
		float[] o = vec(q.get("origin"), 0), s = vec(q.get("size"), 0);
		float grow = q.has("inflate") ? q.get("inflate").getAsFloat() : 0;
		float x1 = -(o[0] + s[0]) - grow, x2 = -o[0] + grow, y1 = o[1] - grow, y2 = o[1] + s[1] + grow;
		float z1 = o[2] - grow, z2 = o[2] + s[2] + grow;
		Matrix4f m = boneMatrix;
		if (q.has("rotation")) {
			m = new Matrix4f(boneMatrix);
			turn(m, vec(q.get("pivot"), 0), vec(q.get("rotation"), 0), new float[]{1, 1, 1});
		}
		JsonElement uv = q.get("uv");
		if (uv == null) return;
		String[] names = {"north", "south", "east", "west", "up", "down"};
		float[][][] faces = {
				{{x2, y2, z1}, {x1, y2, z1}, {x1, y1, z1}, {x2, y1, z1}},
				{{x1, y2, z2}, {x2, y2, z2}, {x2, y1, z2}, {x1, y1, z2}},
				{{x2, y2, z2}, {x2, y2, z1}, {x2, y1, z1}, {x2, y1, z2}},
				{{x1, y2, z1}, {x1, y2, z2}, {x1, y1, z2}, {x1, y1, z1}},
				{{x1, y2, z1}, {x2, y2, z1}, {x2, y2, z2}, {x1, y2, z2}},
				{{x1, y1, z2}, {x2, y1, z2}, {x2, y1, z1}, {x1, y1, z1}}};
		float w = (float) Math.floor(s[0]), h = (float) Math.floor(s[1]), d = (float) Math.floor(s[2]);
		boolean mirror = !uv.isJsonObject() && (q.has("mirror") ? q.get("mirror").getAsBoolean() : mirrored);
		for (int f = 0; f < 6; f++) {
			float u, v, du, dv;
			if (uv.isJsonObject()) {
				JsonObject face = uv.getAsJsonObject().getAsJsonObject(names[f]);
				if (face == null) continue;
				u = face.getAsJsonArray("uv").get(0).getAsFloat();
				v = face.getAsJsonArray("uv").get(1).getAsFloat();
				du = face.getAsJsonArray("uv_size").get(0).getAsFloat();
				dv = face.getAsJsonArray("uv_size").get(1).getAsFloat();
			} else {
				float bu = uv.getAsJsonArray().get(0).getAsFloat(), bv = uv.getAsJsonArray().get(1).getAsFloat();
				float[][] box = {{d, d, w, h}, {d * 2 + w, d, w, h}, {0, d, d, h}, {d + w, d, d, h}, {d, 0, w, d}, {d + w, 0, w, d}};
				// зеркальный куб: боковые грани меняются местами, каждая отражается по горизонтали
				int from = mirror && (f == 2 || f == 3) ? 5 - f : f;
				u = bu + box[from][0]; v = bv + box[from][1]; du = box[from][2]; dv = box[from][3];
				if (mirror) { u += du; du = -du; }
			}
			if (du == 0 || dv == 0) continue;
			float[][] tex = {{u, v}, {u + du, v}, {u + du, v + dv}, {u, v + dv}};
			float[][] quad = new float[4][];
			for (int k = 0; k < 4; k++) {
				Vector3f p = m.transformPosition(new Vector3f(faces[f][k][0], faces[f][k][1], faces[f][k][2]));
				quad[k] = new float[]{p.x, p.y, p.z, tex[k][0], tex[k][1]};
			}
			out.quad(quad, !uv.isJsonObject() || uv.getAsJsonObject().has(names[f ^ 1]));
		}
	}
}
