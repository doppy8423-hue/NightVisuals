package com.nightvisual.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.nightvisual.Config;
import net.minecraft.client.renderer.ItemInHandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererMixin {
	@Inject(method = "renderArmWithItem", at = @At("HEAD"))
	private void nightvisual$push(CallbackInfo ci, @Local(argsOnly = true) PoseStack poseStack) {
		poseStack.pushPose();
		Config c = Config.INSTANCE;
		if (c.handView) {
			poseStack.translate(c.handX, c.handY, c.handZ);
			poseStack.scale(c.handScale, c.handScale, c.handScale);
		}
	}

	@Inject(method = "renderArmWithItem", at = @At("RETURN"))
	private void nightvisual$pop(CallbackInfo ci, @Local(argsOnly = true) PoseStack poseStack) {
		poseStack.popPose();
	}
}
