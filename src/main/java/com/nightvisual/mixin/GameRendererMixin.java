package com.nightvisual.mixin;

import com.nightvisual.Aspect;
import com.nightvisual.Config;
import com.nightvisual.Zoom;
import net.minecraft.client.Camera;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.renderer.GameRenderer;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
	/** Зум: сужаем поле зрения мира, рука остаётся как была. */
	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true, require = 0)
	private void nightvisual$zoom(Camera camera, float partialTick, boolean useSetting, CallbackInfoReturnable<Float> cir) {
		if (useSetting) cir.setReturnValue(cir.getReturnValueF() / Zoom.factor());
	}

	/** Aspect Ratio: меняем только горизонтальный масштаб матрицы мира. */
	@Inject(method = "getProjectionMatrix", at = @At("RETURN"), require = 0)
	private void nightvisual$aspect(float fov, CallbackInfoReturnable<Matrix4f> cir) {
		float ratio = Aspect.ratio();
		if (ratio > 0) {
			Matrix4f m = cir.getReturnValue();
			m.m00(m.m11() / ratio);
		}
	}

	/** Отсечение невидимых чанков: при широкой картинке расширяем и его, чтобы края не пропадали. */
	@Inject(method = "getProjectionMatrixForCulling", at = @At("RETURN"), require = 0)
	private void nightvisual$aspectCulling(float fov, CallbackInfoReturnable<Matrix4f> cir) {
		float ratio = Aspect.ratio();
		if (ratio > 0) {
			Matrix4f m = cir.getReturnValue();
			m.m00(Math.min(m.m00(), m.m11() / ratio));
		}
	}

	/** Hands: после мира в глубине осталась только рука, рисуем вокруг неё свечение. */
	@Inject(method = "renderLevel", at = @At("TAIL"), require = 0)
	private void nightvisual$hands(CallbackInfo ci) {
		com.nightvisual.Hands.draw();
	}

	@Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true, require = 0)
	private void nightvisual$hurt(CallbackInfo ci) {
		if (Config.INSTANCE.removals && Config.INSTANCE.noHurtCam) ci.cancel();
	}
}
