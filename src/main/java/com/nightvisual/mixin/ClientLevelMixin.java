package com.nightvisual.mixin;

import com.nightvisual.Config;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.multiplayer.ClientLevel;

@Mixin(ClientLevel.class)
public class ClientLevelMixin {
	@Inject(method = {"addDestroyBlockEffect", "addBreakingBlockEffect"}, at = @At("HEAD"), cancellable = true, require = 0)
	private void nightvisual$breaking(CallbackInfo ci) {
		if (Config.INSTANCE.optimization && Config.INSTANCE.noBreakParticles) ci.cancel();
	}
}
