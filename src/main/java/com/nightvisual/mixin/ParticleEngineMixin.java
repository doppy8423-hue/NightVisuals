package com.nightvisual.mixin;

import com.nightvisual.Config;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.nightvisual.Effects;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;

@Mixin(ParticleEngine.class)
public class ParticleEngineMixin {
	@Inject(method = "createParticle", at = @At("HEAD"), cancellable = true, require = 0)
	private void nightvisual$particle(CallbackInfoReturnable<Particle> cir) {
		if (Config.INSTANCE.optimization && Config.INSTANCE.noParticles && !Effects.own) cir.setReturnValue(null);
	}
}
