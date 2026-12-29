package com.nightvisual.mixin;

import com.nightvisual.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Свой туман: подменяем расстояния перед тем, как они уйдут в видеокарту. */
@Mixin(FogRenderer.class)
public class FogMixin {
	/** Под водой, в лаве и в снегу туман не трогаем. */
	private static boolean nightvisual$active() {
		Minecraft mc = Minecraft.getInstance();
		return Config.INSTANCE.fog && mc.level != null
				&& mc.gameRenderer.getMainCamera().getFluidInCamera() == FogType.NONE;
	}

	@ModifyVariable(method = "updateBuffer", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private float nightvisual$fogStart(float value) {
		return nightvisual$active() ? Config.INSTANCE.fogDistance * 0.15f : value;
	}

	@ModifyVariable(method = "updateBuffer", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
	private float nightvisual$fogEnd(float value) {
		return nightvisual$active() ? Config.INSTANCE.fogDistance : value;
	}
}
