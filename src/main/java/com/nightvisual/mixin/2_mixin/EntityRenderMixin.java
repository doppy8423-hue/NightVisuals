package com.nightvisual.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.nightvisual.Config;
import com.nightvisual.KillEffect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

@Mixin(EntityRenderDispatcher.class)
public class EntityRenderMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true, require = 0)
	private void nightvisual$cull(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) Entity entity) {
		if (KillEffect.hides(entity)) {
			cir.setReturnValue(false);
			return;
		}
		Config c = Config.INSTANCE;
		if (c.optimization && c.noStands && (entity.getType() == EntityType.ARMOR_STAND || entity.getType() == EntityType.ITEM_FRAME
				|| entity.getType() == EntityType.GLOW_ITEM_FRAME)) {
			cir.setReturnValue(false);
		}
		if (c.optimization && c.noPaintings && entity.getType() == EntityType.PAINTING) {
			cir.setReturnValue(false);
		}
		Minecraft mc = Minecraft.getInstance();
		// кучи лута и опыта вдали почти не видно, а рисовать их дорого
		if (c.optimization && c.noFarItems && mc.player != null
				&& (entity.getType() == EntityType.ITEM || entity.getType() == EntityType.EXPERIENCE_ORB)
				&& entity.distanceToSqr(mc.player) > 24 * 24) {
			cir.setReturnValue(false);
		}
		if (c.optimization && c.noFarMobs && entity instanceof Mob && mc.player != null
				&& entity.distanceToSqr(mc.player) > c.mobDistance * c.mobDistance) {
			cir.setReturnValue(false);
		}
	}
}
