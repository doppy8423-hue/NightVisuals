package com.nightvisual;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;

/** Содержимое шалкера: сетка при наведении и большое окно по V. Только смотреть. */
public final class ShulkerPreview {
	private static KeyMapping key;

	public static void register(KeyMapping.Category category) {
		key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.nightvisual.shulker", InputConstants.Type.KEYSYM, InputConstants.KEY_V, category));

		// V без открытых меню: шалкер в руке
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (key.consumeClick()) {
				if (!Config.INSTANCE.shulker || client.player == null || client.screen != null) continue;
				ItemStack stack = client.player.getMainHandItem();
				if (!isShulker(stack)) stack = client.player.getOffhandItem();
				if (isShulker(stack)) client.setScreen(new Window(stack.copy()));
			}
		});
	}

	public static boolean matches(KeyEvent event) {
		return key != null && key.matches(event);
	}

	public static boolean isShulker(ItemStack stack) {
		return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof ShulkerBoxBlock;
	}

	private static int boxColor(ItemStack stack) {
		DyeColor dye = ((ShulkerBoxBlock) ((BlockItem) stack.getItem()).getBlock()).getColor();
		return dye == null ? 0xFF976797 : 0xFF000000 | dye.getTextureDiffuseColor();
	}

	/** Маленькая сетка у курсора. */
	public static void tooltip(GuiGraphics g, ItemStack stack, int mouseX, int mouseY) {
		int w = 9 * 18 + 12, h = 3 * 18 + 36;
		int x = mouseX + 10, y = mouseY - 10;
		if (x + w > g.guiWidth() - 4) x = mouseX - w - 10;
		x = Math.max(4, x);
		y = Math.max(4, Math.min(y, g.guiHeight() - h - 4));
		g.nextStratum();
		panel(g, stack, x, y, w, h, 18, false);
	}

	/** Большое окно по центру экрана. */
	public static void window(GuiGraphics g, ItemStack stack) {
		int w = 9 * 22 + 20, h = 3 * 22 + 56;
		g.nextStratum();
		g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x90000000);
		panel(g, stack, (g.guiWidth() - w) / 2, (g.guiHeight() - h) / 2, w, h, 22, true);
	}

	private static void panel(GuiGraphics g, ItemStack stack, int x, int y, int w, int h, int cell, boolean big) {
		NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
		stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
		int used = 0, total = 0;
		for (ItemStack item : items) {
			if (!item.isEmpty()) used++;
			total += item.getCount();
		}

		int color = boxColor(stack);
		if (big) Ui.round(g, x - 3, y - 3, w + 6, h + 6, 11, color & 0x40FFFFFF);
		Ui.round(g, x - 1, y - 1, w + 2, h + 2, 9, color);
		Ui.round(g, x, y, w, h, 8, Ui.mix(0xF5100C18, color | 0xF5000000, 0.18f));

		int pad = big ? 10 : 6;
		int textX = x + pad;
		if (big) {
			g.renderItem(stack, x + pad, y + pad + 1);
			textX += 22;
		}
		Ui.title(g, stack.getHoverName().getString(), textX, y + pad, 0xFFFFFFFF);
		int top = y + (big ? 34 : 19);
		if (big) Ui.small(g, used + "/27 slots    " + total + " items", textX, y + pad + 13, 0xFFB8B0C8);

		var font = Minecraft.getInstance().font;
		for (int i = 0; i < 27; i++) {
			int sx = x + pad + i % 9 * cell, sy = top + i / 9 * cell;
			Ui.round(g, sx, sy, cell - 2, cell - 2, 3, 0x30FFFFFF);
			ItemStack item = items.get(i);
			if (item.isEmpty()) continue;
			int off = (cell - 2 - 16) / 2;
			g.renderItem(item, sx + off, sy + off);
			g.renderItemDecorations(font, item, sx + off, sy + off);
		}

		int bar = y + h - (big ? 12 : 12), barW = w - pad * 2;
		if (big) {
			Ui.round(g, x + pad, bar, barW, 3, 1, 0x30FFFFFF);
			Ui.round(g, x + pad, bar, barW * used / 27, 3, 1, color);
		} else {
			Ui.small(g, used + "/27  " + total + " items", x + pad, bar + 2, 0xFFB8B0C8);
			String open = "[" + key.getTranslatedKeyMessage().getString() + "] open";
			Ui.small(g, open, x + w - pad - Ui.smallWidth(open), bar + 2, 0xFF807890);
		}
	}

	/** Окно для шалкера в руке. */
	private static final class Window extends Screen {
		private final ItemStack stack;

		private Window(ItemStack stack) {
			super(Component.literal("Shulker Preview"));
			this.stack = stack;
		}

		@Override
		public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
			window(g, stack);
		}

		@Override
		public boolean keyPressed(KeyEvent event) {
			if (matches(event)) {
				onClose();
				return true;
			}
			return super.keyPressed(event);
		}

		@Override
		public boolean isPauseScreen() {
			return false;
		}
	}
}
