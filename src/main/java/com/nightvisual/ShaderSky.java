package com.nightvisual;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * Shader Sky: куб вокруг камеры на самой дальней глубине, цвет считает свой шейдер.
 * Настройки передаются через стандартный блок DynamicTransforms.
 */
public final class ShaderSky {
	public static final String[] NAMES = {"Purple Galaxy", "Night Sky", "Sunset", "Aurora", "Crystal Sky"};
	/** Свои цвета пресетов: подставляются при выборе, работают без Theme Sync. */
	private static final String[][] COLORS = {
			{"#8A3DFF", "#2F8CFF"}, {"#2A3D8F", "#6E8FE0"}, {"#4A2B8C", "#FF7A45"},
			{"#21F09A", "#2FA8FF"}, {"#5B6CFF", "#7FE0FF"}};
	private static final int AURORA = 3;

	private static RenderPipeline pipeline;
	private static ByteBufferBuilder allocator;
	private static MappableRingBuffer vertexBuffer;

	// цвета и пресет меняются плавно
	private static final float[] shown = new float[9];
	private static boolean started;
	private static int preset, previous;
	private static float blend = 1, time;
	private static long last;

	public static void select(int index) {
		Config c = Config.INSTANCE;
		c.ssPreset = index;
		c.ssColorA = COLORS[index][0];
		c.ssColorB = COLORS[index][1];
	}

	private static int current() {
		return Math.max(0, Math.min(NAMES.length - 1, Config.INSTANCE.ssPreset));
	}

	/** Цвета, к которым стремится небо: из темы или свои. */
	private static int[] wanted() {
		Config c = Config.INSTANCE;
		if (c.ssThemeSync) return new int[]{c.rgb(), c.rgb2(), c.rgb3()};
		int a = Config.hex(c.ssColorA), b = Config.hex(c.ssColorB);
		return new int[]{a, b, Ui.mix(Ui.mix(a, b, 0.5f), 0xFFFFFF, 0.35f) & 0xFFFFFF};
	}

	private static void update() {
		long now = System.nanoTime();
		float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1.0e9f);
		last = now;
		// время копится, поэтому смена скорости не даёт скачка
		time = (time + dt * Config.INSTANCE.ssSpeed) % 10000f;

		int[] colors = wanted();
		float follow = started ? 1 - (float) Math.exp(-dt * 3) : 1;
		for (int i = 0; i < 9; i++) {
			float target = (colors[i / 3] >> (16 - i % 3 * 8) & 0xFF) / 255f;
			shown[i] += (target - shown[i]) * follow;
		}
		int now2 = current();
		if (!started) {
			preset = previous = now2;
			started = true;
		} else if (now2 != preset) {
			previous = preset;
			preset = now2;
			blend = 0;
		}
		blend = Math.min(1, blend + dt / 1.2f);
	}

	private static float[] pick(int at) {
		return new float[]{shown[at], shown[at + 1], shown[at + 2]};
	}

	/** Цвет у горизонта (такой же, как в шейдере): в него красится туман, чтобы не было полосы. */
	public static int fogColor() {
		Config c = Config.INSTANCE;
		float[] a = pick(0), b = pick(3), accent = pick(6), rgb = new float[3];
		for (int i = 0; i < 3; i++) {
			rgb[i] = switch (current()) {
				case 1 -> b[i] * 0.14f + new float[]{0.012f, 0.018f, 0.045f}[i];
				case 2 -> b[i] + (accent[i] - b[i]) * 0.25f;
				case 3 -> b[i] * 0.11f + a[i] * 0.07f + new float[]{0.008f, 0.015f, 0.035f}[i];
				case 4 -> (b[i] + (1 - b[i]) * 0.25f) * 0.55f;
				default -> b[i] * 0.2f + a[i] * 0.1f + new float[]{0.012f, 0.006f, 0.03f}[i];
			};
		}
		float grey = rgb[0] * 0.299f + rgb[1] * 0.587f + rgb[2] * 0.114f;
		int result = 0xFF000000;
		for (int i = 0; i < 3; i++) {
			float v = (grey + (rgb[i] - grey) * c.ssSat) * c.ssBright;
			result |= (int) (Math.max(0, Math.min(1, v)) * 255) << (16 - i * 8);
		}
		return result;
	}

	public static void draw(Minecraft mc) {
		Config c = Config.INSTANCE;
		if (!c.shaderSky || mc.level == null || mc.player == null) {
			started = false;
			return;
		}
		// под водой и в лаве неба не видно
		if (mc.player.isUnderWater() || mc.player.isInLava()) return;
		update();

		if (pipeline == null) {
			pipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
					.withLocation(NightVisual.id("pipeline/shader_sky"))
					.withVertexShader(NightVisual.id("core/sky"))
					.withFragmentShader(NightVisual.id("core/sky"))
					.withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
					.withDepthWrite(false)
					.withCull(false)
					.build());
			allocator = new ByteBufferBuilder(RenderType.SMALL_BUFFER_SIZE);
		}

		BufferBuilder builder = new BufferBuilder(allocator, pipeline.getVertexFormatMode(), pipeline.getVertexFormat());
		cube(builder);
		try (MeshData mesh = builder.buildOrThrow()) {
			int size = mesh.drawState().vertexCount() * mesh.drawState().format().getVertexSize();
			if (vertexBuffer == null) {
				vertexBuffer = new MappableRingBuffer(() -> "nightvisual sky", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_MAP_WRITE, size);
			}
			CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
			try (GpuBuffer.MappedView view = encoder.mapBuffer(vertexBuffer.currentBuffer().slice(0, mesh.vertexBuffer().remaining()), false, true)) {
				MemoryUtil.memCopy(mesh.vertexBuffer(), view.data());
			}
			submit(mc, mesh.drawState().indexCount());
		}
		vertexBuffer.rotate();
	}

	private static void submit(Minecraft mc, int indexCount) {
		Config c = Config.INSTANCE;
		RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(pipeline.getVertexFormatMode());
		GpuBuffer index = indices.getBuffer(indexCount);
		// всё, что нужно шейдеру: цвета, время и ползунки
		Matrix4f data = new Matrix4f(
				shown[0], shown[1], shown[2], time,
				shown[3], shown[4], shown[5], 0,
				c.ssBright, c.ssSat, c.ssGlow, c.ssGradient,
				c.ssStars, c.ssStarAlpha, c.ssCloud, preset == AURORA || previous == AURORA ? c.ssAurora : 0);
		GpuBufferSlice uniforms = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrix(),
				new Vector4f(shown[6], shown[7], shown[8], c.ssOpacity), new Vector3f(preset, previous, blend), data);
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "nightvisual sky",
				mc.getMainRenderTarget().getColorTextureView(), OptionalInt.empty(),
				mc.getMainRenderTarget().getDepthTextureView(), OptionalDouble.empty())) {
			pass.setPipeline(pipeline);
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", uniforms);
			pass.setVertexBuffer(0, vertexBuffer.currentBuffer());
			pass.setIndexBuffer(index, indices.type());
			pass.drawIndexed(0, 0, indexCount, 1);
		}
	}

	/** Куб 20×20×20 вокруг камеры: направление на точку шейдер берёт из её координат. */
	private static void cube(BufferBuilder b) {
		float s = 10;
		float[][][] faces = {
				{{-s, -s, -s}, {s, -s, -s}, {s, s, -s}, {-s, s, -s}}, {{-s, -s, s}, {s, -s, s}, {s, s, s}, {-s, s, s}},
				{{-s, -s, -s}, {-s, -s, s}, {-s, s, s}, {-s, s, -s}}, {{s, -s, -s}, {s, -s, s}, {s, s, s}, {s, s, -s}},
				{{-s, s, -s}, {s, s, -s}, {s, s, s}, {-s, s, s}}, {{-s, -s, -s}, {s, -s, -s}, {s, -s, s}, {-s, -s, s}}};
		for (float[][] face : faces) {
			for (float[] v : face) b.addVertex(v[0], v[1], v[2]).setColor(0xFFFFFFFF);
		}
	}
}
