package com.nightvisual.mixin;

import com.nightvisual.Config;
import com.nightvisual.ShaderSky;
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
			else if (key == EnvironmentAttributes.CLOUD_COLOR && c.skyFog) value = Sky.cloudColor();
			else if (key == EnvironmentAttributes.STAR_BRIGHTNESS && Sky.stars() > 0) value = Sky.stars();
		}
		// туман в цвет горизонта Shader Sky, чтобы на краю прорисовки не было полосы
		if (c.shaderSky && c.ssFog && key == EnvironmentAttributes.FOG_COLOR) value = ShaderSky.fogColor();
		if (c.fog) {
			if (key == EnvironmentAttributes.FOG_START_DISTANCE) value = c.fogDistance * 0.25f;
			else if (key == EnvironmentAttributes.FOG_END_DISTANCE) value = c.fogDistance;
		}
		if (c.skyTime) {
			if (key == EnvironmentAttributes.SUN_ANGLE || key == EnvironmentAttributes.STAR_ANGLE) value = Sky.sunAngle();
			else if (key == EnvironmentAttributes.MOON_ANGLE) value = (Sky.sunAngle() + 180) % 360;
			else if (key == EnvironmentAttributes.STAR_BRIGHTNESS && value == null) value = Sky.night() ? 0.6f : 0.0f;
		}
		if (value != null) cir.setReturnValue((V) value);
	}
}
