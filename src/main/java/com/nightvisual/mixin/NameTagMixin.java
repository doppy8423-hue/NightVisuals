package com.nightvisual.mixin;

import com.nightvisual.CosmeticSync;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Значок N перед ником над головой. */
@Mixin(EntityRenderer.class)
public class NameTagMixin {
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void nightvisual$badge(Entity entity, EntityRenderState state, float partial, CallbackInfo ci) {
		if (entity instanceof Player && state.nameTag != null && CosmeticSync.uses(entity.getUUID())) {
			state.nameTag = CosmeticSync.withBadge(state.nameTag);
		}
	}
}
