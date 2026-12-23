package com.nightvisual.mixin;

import com.nightvisual.Config;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.renderer.LevelRenderer;

@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
	@Inject(method = "addWeatherPass", at = @At("HEAD"), cancellable = true, require = 0)
	private void nightvisual$weather(CallbackInfo ci) {
		if (Config.INSTANCE.optimization && Config.INSTANCE.noWeather) ci.cancel();
	}

	@Inject(method = "addCloudsPass", at = @At("HEAD"), cancellable = true, require = 0)
	private void nightvisual$clouds(CallbackInfo ci) {
		if (Config.INSTANCE.optimization && Config.INSTANCE.noClouds) ci.cancel();
	}
}
