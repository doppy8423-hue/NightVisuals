package com.nightvisual.mixin;

import net.minecraft.client.OptionInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Позволяет поставить яркость выше 100% для функции Gamma. */
@Mixin(OptionInstance.class)
public interface OptionAccessor {
	@Accessor("value")
	void nightvisual$setValue(Object value);
}
