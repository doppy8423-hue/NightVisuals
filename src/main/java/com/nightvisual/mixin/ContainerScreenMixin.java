package com.nightvisual.mixin;

import com.nightvisual.Config;
import com.nightvisual.ShulkerPreview;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Shulker Preview в сундуках и инвентаре. */
@Mixin(AbstractContainerScreen.class)
public class ContainerScreenMixin {
	@Shadow protected Slot hoveredSlot;
	@Unique private ItemStack nightvisual$opened;

	@Inject(method = "renderTooltip", at = @At("HEAD"), cancellable = true)
	private void nightvisual$preview(GuiGraphics g, int mouseX, int mouseY, CallbackInfo ci) {
		if (!Config.INSTANCE.shulker) return;
		if (nightvisual$opened != null) {
			ShulkerPreview.window(g, nightvisual$opened);
			ci.cancel();
		} else if (hoveredSlot != null && ShulkerPreview.isShulker(hoveredSlot.getItem())) {
			ShulkerPreview.tooltip(g, hoveredSlot.getItem(), mouseX, mouseY);
			ci.cancel();
		}
	}

	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
	private void nightvisual$key(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (nightvisual$opened != null) {
			if (event.isEscape() || ShulkerPreview.matches(event)) nightvisual$opened = null;
			cir.setReturnValue(true);
		} else if (Config.INSTANCE.shulker && ShulkerPreview.matches(event)
				&& hoveredSlot != null && ShulkerPreview.isShulker(hoveredSlot.getItem())) {
			nightvisual$opened = hoveredSlot.getItem().copy();
			cir.setReturnValue(true);
		}
	}

	/** Пока окно открыто, клики не трогают инвентарь; клик закрывает окно. */
	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void nightvisual$click(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
		if (nightvisual$opened != null) {
			nightvisual$opened = null;
			cir.setReturnValue(true);
		}
	}
}
