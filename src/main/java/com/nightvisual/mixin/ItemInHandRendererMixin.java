package com.nightvisual.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import com.nightvisual.Config;
import com.nightvisual.SwingAnimations;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.renderer.ItemInHandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererMixin {
	@Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
	private void nightvisual$push(CallbackInfo ci, @Local(argsOnly = true) PoseStack poseStack,
			@Local(argsOnly = true) AbstractClientPlayer player, @Local(argsOnly = true) InteractionHand hand,
			@Local(argsOnly = true) ItemStack stack, @Local(argsOnly = true, ordinal = 2) LocalFloatRef swing,
			@Local(argsOnly = true, ordinal = 3) LocalFloatRef equip,
			@Local(argsOnly = true) SubmitNodeCollector collector,
			@Local(argsOnly = true) int light) {
		poseStack.pushPose();
		Config c = Config.INSTANCE;
		if (c.handView) {
			HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
			com.nightvisual.ViewModel.apply(poseStack, arm);
		}
		// своя поза и удар только для меча и инструментов в основной руке, остальное как в ванили
		boolean knife = SwingAnimations.knife() && stack.getItem().getDescriptionId().endsWith("_sword");
		if (c.swing && !knife && hand == InteractionHand.MAIN_HAND && stack.getItem().getDescriptionId().matches(".*_(sword|pickaxe|axe|shovel|hoe)")) {
			SwingAnimations.apply(poseStack, swing.get(), player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1);
			swing.set(0);
			// предмет не проседает после каждого удара
			equip.set(0);
		}
		// свой меч или нож: рисуем сами, а ваниль пропускаем (поэтому матрицу возвращаем здесь же)
		if (SwingAnimations.weapon(poseStack, collector, player, hand, stack, swing.get(), equip.get(), light)) {
			poseStack.popPose();
			ci.cancel();
		}
	}

	@Inject(method = "renderArmWithItem", at = @At("RETURN"))
	private void nightvisual$pop(CallbackInfo ci, @Local(argsOnly = true) PoseStack poseStack) {
		poseStack.popPose();
	}
}
