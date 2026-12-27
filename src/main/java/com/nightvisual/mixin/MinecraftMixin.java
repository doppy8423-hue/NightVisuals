package com.nightvisual.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Название окна игры. */
@Mixin(Minecraft.class)
public class MinecraftMixin {
	@Inject(method = "createTitle", at = @At("HEAD"), cancellable = true, require = 0)
	private void nightvisual$title(CallbackInfoReturnable<String> cir) {
		cir.setReturnValue("NightMareVisuals  |  Minecraft 1.21.11");
	}
}
