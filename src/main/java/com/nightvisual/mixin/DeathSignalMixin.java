package com.nightvisual.mixin;

import com.nightvisual.KillEffect;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ловит от сервера смерть сущности: сигнал смерти и новое здоровье. */
@Mixin(LivingEntity.class)
public abstract class DeathSignalMixin {
	@Inject(method = "handleEntityEvent", at = @At("HEAD"), require = 0)
	private void nightvisual$deathEvent(byte id, CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (id == 3 && self.level().isClientSide()) KillEffect.onDeathEvent(self);
	}

	@Inject(method = "onSyncedDataUpdated", at = @At("TAIL"), require = 0)
	private void nightvisual$data(EntityDataAccessor<?> key, CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self.level().isClientSide()) KillEffect.onData(self);
	}
}
