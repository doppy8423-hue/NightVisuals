package com.nightvisual;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

import java.util.List;
import java.util.Set;

/** Скин, броня и предмет убитого и рисование его падающей фигуры. */
final class KillBody {
	private static final Set<String> ARMOR = Set.of("leather", "chainmail", "copper", "iron", "golden", "diamond", "netherite", "turtle");
	/** Картинки по номерам BodyRig: null — этой вещи нет. */
	record Gear(Identifier[] textures, boolean slim, boolean[] leather, Identifier cape) {}

	/** Запоминаем внешний вид заранее: после смерти вещи уже пропадают. */
	static Gear gear(Player player) {
		if (!(player instanceof AbstractClientPlayer client)) return null;
		Identifier[] textures = new Identifier[6];
		boolean[] leather = new boolean[6];
		textures[BodyRig.SKIN] = client.getSkin().body().texturePath();
		boolean slim = String.valueOf(client.getSkin().model()).equalsIgnoreCase("slim");
		armor(player, EquipmentSlot.HEAD, BodyRig.HELMET, "humanoid", textures, leather);
		armor(player, EquipmentSlot.CHEST, BodyRig.CHEST, "humanoid", textures, leather);
		armor(player, EquipmentSlot.LEGS, BodyRig.LEGGINGS, "humanoid_leggings", textures, leather);
		armor(player, EquipmentSlot.FEET, BodyRig.BOOTS, "humanoid", textures, leather);
		String hand = name(player.getItemBySlot(EquipmentSlot.MAINHAND));
		if (hand.matches("(wooden|stone|copper|iron|golden|diamond|netherite)_(sword|axe|pickaxe|shovel|hoe)|mace")) {
			textures[BodyRig.HAND] = Identifier.withDefaultNamespace("textures/item/" + hand + ".png");
		}
		// под элитрами плаща не видно
		var cape = client.getSkin().cape();
		boolean elytra = name(player.getItemBySlot(EquipmentSlot.CHEST)).equals("elytra");
		return new Gear(textures, slim, leather, cape == null || elytra ? null : cape.texturePath());
	}

	private static String name(ItemStack stack) {
		return stack.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
	}

	private static void armor(Player player, EquipmentSlot slot, int at, String layer, Identifier[] textures, boolean[] leather) {
		String item = name(player.getItemBySlot(slot));
		int cut = item.lastIndexOf('_');
		if (cut < 0) return;
		String material = item.substring(0, cut);
		if (!ARMOR.contains(material)) return;
		leather[at] = material.equals("leather");
		String file = material.equals("golden") ? "gold" : material.equals("turtle") ? "turtle_scute" : material;
		textures[at] = Identifier.withDefaultNamespace("textures/entity/equipment/" + layer + "/" + file + ".png");
	}

	private static final int[] CORNERS = {0, 3, 2, 1};

	private static void vertex(VertexConsumer out, Matrix4f matrix, float[] p, int corner, float x, float y, float z,
			int color, int light) {
		int i = corner * 5;
		out.addVertex(matrix, x + p[i], y + p[i + 1], z + p[i + 2]).setColor(color).setUv(p[i + 3], p[i + 4])
				.setOverlay(10 << 16).setLight(light).setNormal(0, 1, 0);
	}

	/** Скин в «Бездне» всегда освещён полностью, иначе тёмные скины не видно. */
	private static final int FULL_BRIGHT = 15728880;

	/**
	 * «Бездна»: только скин, без брони и предмета. Стоит, потом вскидывает руки, вырывается и уходит в круг.
	 * t — время эффекта 0..4.5, те же отметки, что в KillShapes.abyss.
	 */
	static void abyss(MultiBufferSource consumers, Matrix4f matrix, Gear gear, float x, float y, float z,
			float t, float yaw) {
		Config c = Config.INSTANCE;
		Identifier skin = gear.textures()[BodyRig.SKIN];
		int alpha = (int) (255 * c.keAlpha * smooth(t / 0.3f) * (1 - smooth((t - 3.4f) / 0.4f)));
		if (skin == null || alpha <= 2) return;
		BodyRig.Kit kit = new BodyRig.Kit(gear.slim(), false, false, false, false, false, false);
		float drag = smooth((t - 2.3f) / 1.2f);
		float shake = 0.02f * c.keSize * smooth((t - 1.2f) / 1.5f);
		x += (float) Math.sin(t * 29) * shake;
		z += (float) Math.cos(t * 23) * shake;
		// всё, что ушло ниже пола, игра сама не показывает
		y -= drag * 2.0f * c.keSize;
		VertexConsumer out = consumers.getBuffer(RenderTypes.entityTranslucent(skin));
		// вырываться начинает, когда из круга лезут щупальца
		for (BodyRig.Quad quad : BodyRig.struggle(kit, t, smooth((t - 0.7f) / 0.5f), yaw, c.keSize)) {
			// темнеет, пока тонет
			int shade = (int) (255 * quad.shade() * (1 - 0.35f * drag));
			int color = alpha << 24 | shade << 16 | shade << 8 | shade;
			for (int i : CORNERS) vertex(out, matrix, quad.p(), i, x, y, z, color, FULL_BRIGHT);
		}
	}

	/** Robo Laser: настоящий скин и плащ, из которых выгорают кусочки. */
	static void robo(MultiBufferSource consumers, Matrix4f matrix, Gear gear, RoboScene scene, float seconds,
			float opacity, int light) {
		scene(consumers, matrix, gear, out -> scene.body(out, seconds, opacity), light);
	}

	/** Скин и плащ, точки которых отдаёт сцена (робот или тарелка). */
	static void scene(MultiBufferSource consumers, Matrix4f matrix, Gear gear,
			java.util.function.Consumer<RoboScene.Out> body, int light) {
		Identifier skin = gear.textures()[BodyRig.SKIN];
		if (skin == null) return;
		scenePass(consumers.getBuffer(RenderTypes.entityTranslucent(skin)), matrix, body, light, false);
		if (gear.cape() != null) {
			scenePass(consumers.getBuffer(RenderTypes.entityTranslucent(gear.cape())), matrix, body, light, true);
		}
	}

	private static void scenePass(VertexConsumer out, Matrix4f matrix, java.util.function.Consumer<RoboScene.Out> body,
			int light, boolean wantCape) {
		body.accept(new RoboScene.Out() {
			@Override
			public void color(float x, float y, float z, int argb) {}

			@Override
			public void skin(boolean cape, float x, float y, float z, float u, float v, int argb, boolean glowing) {
				if (cape != wantCape) return;
				out.addVertex(matrix, x, y, z).setColor(argb).setUv(u, v).setOverlay(10 << 16)
						.setLight(glowing ? FULL_BRIGHT : light).setNormal(0, 1, 0);
			}
		});
	}

	private static float smooth(float v) {
		v = Math.max(0, Math.min(1, v));
		return v * v * (3 - 2 * v);
	}

	/** x, y, z — ноги убитого относительно камеры. */
	static void draw(MultiBufferSource consumers, Matrix4f matrix, Gear gear, float x, float y, float z,
			float seconds, float yaw, int seed, int light) {
		Config c = Config.INSTANCE;
		BodyRig.Kit kit = new BodyRig.Kit(gear.slim(), gear.textures()[1] != null, gear.textures()[2] != null,
				gear.textures()[3] != null, gear.textures()[4] != null, gear.textures()[5] != null, c.keHead);
		List<BodyRig.Quad> quads = BodyRig.build(kit, seconds, yaw, c.keSize, (seed & 1) == 0 ? 1 : -1);
		// растворяется только в самом конце, когда уже почти ушёл под землю
		int alpha = (int) (255 * c.keAlpha * Math.max(0, Math.min(1, (BodyRig.LENGTH - seconds) / 0.35f)));
		if (alpha <= 2) return;
		// по одной картинке за раз: у каждой свой буфер
		for (int tex = 0; tex < 6; tex++) {
			Identifier texture = gear.textures()[tex];
			if (texture == null) continue;
			VertexConsumer out = consumers.getBuffer(RenderTypes.entityTranslucent(texture));
			for (BodyRig.Quad quad : quads) {
				if (quad.tex() != tex) continue;
				int rgb = gear.leather()[tex] ? 0xA06540 : 0xFFFFFF;
				int color = alpha << 24 | (int) ((rgb >> 16 & 255) * quad.shade()) << 16
						| (int) ((rgb >> 8 & 255) * quad.shade()) << 8 | (int) ((rgb & 255) * quad.shade());
				float[] p = quad.p();
				// в первые мгновения краснеет, как от удара
				if (seconds < 0.35f) {
					float hurt = 1 - 0.45f * (1 - seconds / 0.35f);
					color = color & 0xFFFF0000 | (int) ((color >> 8 & 255) * hurt) << 8 | (int) ((color & 255) * hurt);
				}
				// обход против часовой стрелки; предмет виден с обеих сторон
				for (int i : CORNERS) vertex(out, matrix, p, i, x, y, z, color, light);
				if (tex == BodyRig.HAND) {
					for (int i = 3; i >= 0; i--) vertex(out, matrix, p, CORNERS[i], x, y, z, color, light);
				}
			}
		}
	}
}
