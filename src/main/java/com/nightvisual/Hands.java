package com.nightvisual;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.OptionalInt;

/**
 * Hands: свечение, обводка и заливка руки и предмета от первого лица.
 * Перед рукой игра очищает глубину, поэтому всё, что есть в глубине после мира, — это рука.
 */
public final class Hands {
	public static final String[] COLORS_RU = {"Тема", "Белый", "Фиолетовый", "Голубой", "Красный", "Зелёный"};
	public static final String[] COLORS_EN = {"Theme", "White", "Purple", "Blue", "Red", "Green"};
	private static final int[] COLORS = {0, 0xFFFFFF, 0x9B4DFF, 0x3FC8FF, 0xFF3B4E, 0x4DFF88};

	private static RenderPipeline pipeline;
	private static GpuBuffer vertexBuffer;
	private static int indexCount;

	public static void draw() {
		Config c = Config.INSTANCE;
		Minecraft mc = Minecraft.getInstance();
		if (!c.hands || mc.level == null || mc.player == null || mc.options.hideGui
				|| !mc.options.getCameraType().isFirstPerson() || !c.handGlow && !c.handOutline && !c.handFill) return;

		if (pipeline == null) {
			pipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
					.withLocation(NightVisual.id("pipeline/hands"))
					.withVertexShader(NightVisual.id("core/hands"))
					.withFragmentShader(NightVisual.id("core/hands"))
					.withSampler("DepthSampler")
					.withBlend(BlendFunction.TRANSLUCENT)
					.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
					.withDepthWrite(false)
					.withCull(false)
					.build());
		}
		if (vertexBuffer == null) build();

		int first = c.handColor <= 0 || c.handColor >= COLORS.length ? c.rgb() : COLORS[c.handColor];
		int second = c.handColor <= 0 || c.handColor >= COLORS.length ? c.rgb2() : first;
		float time = (System.currentTimeMillis() % 100000L) / 1000f;
		Matrix4f data = new Matrix4f(
				(second >> 16 & 0xFF) / 255f, (second >> 8 & 0xFF) / 255f, (second & 0xFF) / 255f, time,
				c.handGlow ? c.handGlowSize : 0, c.handGlowPower, c.handOutline ? c.handOutlineWidth : 0,
				c.handFill ? c.handFillAlpha : 0,
				c.handPulse ? 1 : 0, 0, 0, 0,
				0, 0, 0, 0);
		GpuBufferSlice uniforms = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrix(),
				new Vector4f((first >> 16 & 0xFF) / 255f, (first >> 8 & 0xFF) / 255f, (first & 0xFF) / 255f, 1),
				new Vector3f(), data);
		RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(pipeline.getVertexFormatMode());
		GpuBuffer index = indices.getBuffer(indexCount);
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "nightvisual hands",
				mc.getMainRenderTarget().getColorTextureView(), OptionalInt.empty())) {
			pass.setPipeline(pipeline);
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", uniforms);
			pass.bindTexture("DepthSampler", mc.getMainRenderTarget().getDepthTextureView(),
					RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			pass.setVertexBuffer(0, vertexBuffer);
			pass.setIndexBuffer(index, indices.type());
			pass.drawIndexed(0, 0, indexCount, 1);
		}
	}

	/** Прямоугольник на экране: верхнюю пятую часть не считаем, руки там не бывает. */
	private static void build() {
		try (ByteBufferBuilder allocator = new ByteBufferBuilder(256)) {
			BufferBuilder b = new BufferBuilder(allocator, pipeline.getVertexFormatMode(), pipeline.getVertexFormat());
			b.addVertex(-1, -1, 0).setColor(0xFFFFFFFF);
			b.addVertex(1, -1, 0).setColor(0xFFFFFFFF);
			b.addVertex(1, 0.6f, 0).setColor(0xFFFFFFFF);
			b.addVertex(-1, 0.6f, 0).setColor(0xFFFFFFFF);
			try (MeshData mesh = b.buildOrThrow()) {
				indexCount = mesh.drawState().indexCount();
				vertexBuffer = RenderSystem.getDevice().createBuffer(() -> "nightvisual hands", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
			}
		}
	}
}
