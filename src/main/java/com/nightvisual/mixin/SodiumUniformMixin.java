package com.nightvisual.mixin;

import com.nightvisual.Config;
import org.lwjgl.opengl.GL20C;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Передаёт настройки Chunk Animator в шейдер Sodium (в этот момент он уже включён). */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.shader.DefaultShaderInterface", remap = false)
public class SodiumUniformMixin {
	@Inject(method = "setupState", at = @At("TAIL"), require = 0, remap = false)
	private void nightvisual$chunkAnimator(CallbackInfo ci) {
		int location = GL20C.glGetUniformLocation(GL20C.glGetInteger(GL20C.GL_CURRENT_PROGRAM), "u_NvRise");
		if (location < 0) return;
		Config c = Config.INSTANCE;
		GL20C.glUniform2f(location, c.chunkAnimator ? c.chunkHeight : 0, Math.max(c.chunkTime, 0.1f) * 1000);
	}
}
