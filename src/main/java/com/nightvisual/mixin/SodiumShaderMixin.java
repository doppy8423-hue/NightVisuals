package com.nightvisual.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Chunk Animator для Sodium: дописывает в вершинный шейдер ландшафта падение сверху.
 * Время появления секции Sodium уже хранит в u_chunkFades (-1: рядом с игроком или уже была построена).
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gl.shader.ShaderLoader", remap = false)
public class SodiumShaderMixin {
	@Inject(method = "getShaderSource", at = @At("RETURN"), cancellable = true, require = 0, remap = false)
	private static void nightvisual$chunkAnimator(CallbackInfoReturnable<String> cir) {
		String source = cir.getReturnValue();
		String position = "vec3 position = _vert_position + translation;";
		if (!source.contains(position) || !source.contains("u_chunkFades")) return;
		source = source.replace("void main() {", "uniform vec2 u_NvRise; // высота, длительность в мс\n\nvoid main() {");
		source = source.replace(position, position + """

				int nvStart = u_chunkFades[int(_draw_id) >> 2][int(_draw_id) & 3];
				if (u_NvRise.x > 0.0 && nvStart >= 0) {
					float nvLeft = 1.0 - clamp(float(u_CurrentTime - nvStart) / u_NvRise.y, 0.0, 1.0);
					position.y += nvLeft * nvLeft * nvLeft * u_NvRise.x;
				}""");
		cir.setReturnValue(source);
	}
}
