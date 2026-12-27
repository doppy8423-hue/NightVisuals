package com.nightvisual.mixin;

import com.nightvisual.FreeLook;
import com.nightvisual.Zoom;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Во время зума колесо меняет кратность, а не предмет в руке. */
@Mixin(MouseHandler.class)
public class MouseScrollMixin {
	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true, require = 0)
	private void nightvisual$zoom(long window, double horizontal, double vertical, CallbackInfo ci) {
		if (Zoom.active() && vertical != 0) {
			Zoom.scroll(vertical);
			ci.cancel();
		} else if (FreeLook.wheelActive() && vertical != 0) {
			FreeLook.scroll(vertical);
			ci.cancel();
		}
	}
}
