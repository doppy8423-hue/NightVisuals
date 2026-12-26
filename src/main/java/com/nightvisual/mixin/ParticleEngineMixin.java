package com.nightvisual.mixin;

import com.nightvisual.Config;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.nightvisual.Effects;
import com.nightvisual.TrailNew;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;

@Mixin(ParticleEngine.class)
public class ParticleEngineMixin {
	@Inject(method = "createTrackingEmitter(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/particles/ParticleOptions;I)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void nightvisual$totem(Entity entity, ParticleOptions particle, int time, CallbackInfo ci) {
		if (Config.INSTANCE.totemEffect && particle.getType() == ParticleTypes.TOTEM_OF_UNDYING) {
			TrailNew.totem(entity);
			// свой эффект вместо обычных зелёно-жёлтых частиц
			ci.cancel();
		}
	}

	@Inject(method = "createParticle", at = @At("HEAD"), cancellable = true, require = 0)
	private void nightvisual$particle(CallbackInfoReturnable<Particle> cir) {
		if (Config.INSTANCE.optimization && Config.INSTANCE.noParticles && !Effects.own) cir.setReturnValue(null);
	}
}
