package com.nightvisual.mixin;

import com.nightvisual.FreeLook;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Пока смотрим по сторонам, персонаж не поворачивается. */
@Mixin(Entity.class)
public class EntityTurnMixin {
	@Inject(method = "turn", at = @At("HEAD"), cancellable = true)
	private void nightvisual$freeLook(double dx, double dy, CallbackInfo ci) {
		if ((Object) this == Minecraft.getInstance().player && FreeLook.looking()) {
			FreeLook.turn(dx, dy);
			ci.cancel();
		}
	}
}
