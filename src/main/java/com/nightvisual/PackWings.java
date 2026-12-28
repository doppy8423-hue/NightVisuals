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

	private record Model(Map<String, JsonObject> bones, JsonObject anim, float length, float texW, float texH) {}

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
			JsonObject anim = anims.entrySet().isEmpty() ? new JsonObject() : anims.entrySet().iterator().next().getValue().getAsJsonObject();
			JsonObject d = geo.getAsJsonObject("description");
			return new Model(bones, anim, anim.has("animation_length") ? anim.get("animation_length").getAsFloat() : 1,
					d.get("texture_width").getAsFloat(), d.get("texture_height").getAsFloat());
		} catch (Exception e) {
			System.err.println("[nightvisual] bad wing " + id + ": " + e);
			return new Model(Map.of(), new JsonObject(), 1, 64, 64);
		}
	}

	static void draw(MultiBufferSource buffers, PoseStack.Pose pose, AbstractClientPlayer player, Config c, float partial) {
		int index = c.wingStyle - FIRST;
		if (index < 0 || index >= list().size()) return;
		if (player.isInvisible() || player.isFallFlying() || player.isVisuallySwimming() || player.isSleeping()
				|| player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) return;
		String id = list().get(index).id();
		Model model = MODELS.computeIfAbsent(id, PackWings::load);
		float length = Math.max(0.05f, model.length());
		float time = (float) ((System.nanoTime() / 1.0e9 * c.wingSpeed) % length);

		float yaw = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
		Vec3 pos = player.getPosition(partial);
		// модель смотрит на -Z, крылья за спиной на +Z; X уже отражён
		Matrix4f root = new Matrix4f(pose.pose())
				.translate((float) pos.x, (float) pos.y - (player.isCrouching() ? 0.25f : 0), (float) pos.z)
				.rotateY((float) Math.toRadians(180 - yaw))
				.scale(c.wingSize * 0.9375f / 16f);
		VertexConsumer buffer = buffers.getBuffer(RenderTypes.entityTranslucent(NightVisual.id("textures/wings/" + id + ".png")));
		int color = ((int) (255 * c.wingAlpha) << 24) | 0xFFFFFF;

		Map<String, Matrix4f> cache = new HashMap<>();
		for (var bone : model.bones().entrySet()) {
			if (!bone.getValue().has("cubes")) continue;
			Matrix4f m = new Matrix4f(root).mul(matrix(model, bone.getKey(), time, cache, 0));
			for (JsonElement e : bone.getValue().getAsJsonArray("cubes")) cube(buffer, pose, m, e.getAsJsonObject(), model, color);
		}
	}

	private static Matrix4f matrix(Model model, String name, float time, Map<String, Matrix4f> cache, int depth) {
		JsonObject bone = model.bones().get(name);
		if (bone == null || depth > 16) return new Matrix4f();
		Matrix4f done = cache.get(name);
		if (done != null) return done;
		Matrix4f m = new Matrix4f();
		if (bone.has("parent")) m.set(matrix(model, bone.get("parent").getAsString(), time, cache, depth + 1));
		float[] rot = vec(bone.get("rotation"), 0), move = {0, 0, 0}, size = {1, 1, 1};
		JsonObject bones = model.anim().getAsJsonObject("bones");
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
			e = o.has("post") ? o.get("post") : o.get("pre");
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
		if (e == null || !e.isJsonObject() || e.getAsJsonObject().has("post")) return vec(e, def);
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

	private static void cube(VertexConsumer out, PoseStack.Pose pose, Matrix4f boneMatrix, JsonObject q, Model model, int color) {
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
				u = bu + box[f][0]; v = bv + box[f][1]; du = box[f][2]; dv = box[f][3];
			}
			if (du == 0 || dv == 0) continue;
			float[][] tex = {{u, v}, {u + du, v}, {u + du, v + dv}, {u, v + dv}};
			for (int k = 0; k < 4; k++) {
				Vector3f p = m.transformPosition(new Vector3f(faces[f][k][0], faces[f][k][1], faces[f][k][2]));
				out.addVertex(p.x, p.y, p.z).setColor(color).setUv(tex[k][0] / model.texW(), tex[k][1] / model.texH())
						.setOverlay(10 << 16).setLight(15728880).setNormal(pose, 0, 1, 0);
			}
		}
	}
}
