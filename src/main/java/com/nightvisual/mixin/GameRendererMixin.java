package com.nightvisual.mixin;

import com.nightvisual.Config;
import com.nightvisual.Zoom;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.renderer.GameRenderer;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
	/** Зум: сужаем поле зрения мира, рука остаётся как была. */
	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true, require = 0)
	private void nightvisual$zoom(Camera camera, float partialTick, boolean useSetting, CallbackInfoReturnable<Float> cir) {
		if (useSetting) cir.setReturnValue(cir.getReturnValueF() / Zoom.factor());
	}

	@Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true, require = 0)
	private void nightvisual$hurt(CallbackInfo ci) {
		if (Config.INSTANCE.removals && Config.INSTANCE.noHurtCam) ci.cancel();
	}
}
