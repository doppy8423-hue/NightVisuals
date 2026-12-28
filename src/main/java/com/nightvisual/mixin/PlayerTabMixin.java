package com.nightvisual.mixin;

import com.nightvisual.CosmeticSync;
import com.nightvisual.NightVisual;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Значок N в табе перед ником игрока с модом. */
@Mixin(PlayerTabOverlay.class)
public class PlayerTabMixin {
	@Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
	private void nightvisual$badge(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
		if (!CosmeticSync.uses(info.getProfile().id())) return;
		Component badge = Component.literal("\uE000").withStyle(Style.EMPTY
				.withFont(new FontDescription.Resource(NightVisual.id("badge"))).withColor(0xFFFFFF));
		cir.setReturnValue(Component.empty().append(badge).append(" ").append(cir.getReturnValue()));
	}
}
