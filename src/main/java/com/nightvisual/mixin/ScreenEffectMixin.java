package com.nightvisual.mixin;

import com.nightvisual.Config;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.renderer.ScreenEffectRenderer;

@Mixin(ScreenEffectRenderer.class)
public class ScreenEffectMixin {
	@Inject(method = "renderFire", at = @At("HEAD"), cancellable = true, require = 0)
	private static void nightvisual$fire(CallbackInfo ci) {
		if (Config.INSTANCE.removals && Config.INSTANCE.noFire) ci.cancel();
	}

	@Inject(method = "renderWater", at = @At("HEAD"), cancellable = true, require = 0)
	private static void nightvisual$water(CallbackInfo ci) {
		if (Config.INSTANCE.removals && Config.INSTANCE.noWater) ci.cancel();
	}
}
