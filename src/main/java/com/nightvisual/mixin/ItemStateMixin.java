package com.nightvisual.mixin;

import com.nightvisual.ItemPhysics;
import com.nightvisual.ItemPhysicsState;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ItemEntityRenderState.class)
public class ItemStateMixin implements ItemPhysicsState {
	@Unique private ItemPhysics.Anim nightvisual$physics;

	@Override
	public ItemPhysics.Anim nightvisual$anim() {
		return nightvisual$physics;
	}

	@Override
	public void nightvisual$anim(ItemPhysics.Anim anim) {
		nightvisual$physics = anim;
	}
}
