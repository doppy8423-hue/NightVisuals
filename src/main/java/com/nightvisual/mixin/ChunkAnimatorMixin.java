package com.nightvisual.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.nightvisual.ChunkAnimator;
import net.minecraft.client.renderer.DynamicUniforms;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
public class ChunkAnimatorMixin {
	@WrapOperation(method = "prepareChunkRenders", require = 0,
			at = @At(value = "NEW", target = "net/minecraft/client/renderer/DynamicUniforms$ChunkSectionInfo"))
	private DynamicUniforms.ChunkSectionInfo nightvisual$rise(Matrix4fc view, int x, int y, int z, float visibility,
			int width, int height, Operation<DynamicUniforms.ChunkSectionInfo> original) {
		return original.call(ChunkAnimator.apply(view, x, y, z), x, y, z, visibility, width, height);
	}
}
