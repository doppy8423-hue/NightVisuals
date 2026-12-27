package com.nightvisual.mixin;

import com.nightvisual.FreeLook;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ставит камеру FreeLook. getMaxZoom не даёт ей заходить в блоки. */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow private float eyeHeight;
	@Shadow private float eyeHeightOld;

	@Shadow protected abstract void setRotation(float yRot, float xRot);
	@Shadow protected abstract void setPosition(Vec3 pos);
	@Shadow protected abstract void move(float zoom, float dy, float dx);
	@Shadow private float getMaxZoom(float zoom) { throw new AssertionError(); }

	@Inject(method = "setup", at = @At("TAIL"))
	private void nightvisual$freeLook(Level level, Entity entity, boolean detached, boolean reverse, float partialTick, CallbackInfo ci) {
		if (!FreeLook.running() || !FreeLook.update()) return;
		Vec3 eye = new Vec3(
				Mth.lerp(partialTick, entity.xo, entity.getX()),
				Mth.lerp(partialTick, entity.yo, entity.getY()) + Mth.lerp(partialTick, eyeHeightOld, eyeHeight),
				Mth.lerp(partialTick, entity.zo, entity.getZ()));
		setRotation(FreeLook.yaw(), FreeLook.pitch());
		setPosition(eye);
		move(-getMaxZoom(FreeLook.distance()), 0, 0);
	}
}
