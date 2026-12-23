package com.nightvisual.mixin;

import com.nightvisual.Config;
import com.nightvisual.Sky;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Камера спрашивает у мира цвет неба и положение солнца — отвечаем своими значениями. */
@Mixin(EnvironmentAttributeProbe.class)
public class SkyMixin {
	@SuppressWarnings("unchecked")
	@Inject(method = "getValue", at = @At("RETURN"), cancellable = true, require = 0)
	private <V> void nightvisual$sky(EnvironmentAttribute<V> attribute, float partialTick, CallbackInfoReturnable<V> cir) {
		Config c = Config.INSTANCE;
		Object key = attribute;
		Object value = null;
		if (c.sky) {
			if (key == EnvironmentAttributes.SKY_COLOR) value = Sky.skyColor();
			else if (key == EnvironmentAttributes.FOG_COLOR && c.skyFog) value = Sky.fogColor();
			else if (key == EnvironmentAttributes.STAR_BRIGHTNESS && c.skyStyle == 1) value = 1.0f;
		}
		if (c.skyTime) {
			if (key == EnvironmentAttributes.SUN_ANGLE || key == EnvironmentAttributes.STAR_ANGLE) value = Sky.sunAngle();
			else if (key == EnvironmentAttributes.MOON_ANGLE) value = (Sky.sunAngle() + 180) % 360;
			else if (key == EnvironmentAttributes.STAR_BRIGHTNESS && value == null) value = Sky.night() ? 0.6f : 0.0f;
		}
		if (value != null) cir.setReturnValue((V) value);
	}
}
