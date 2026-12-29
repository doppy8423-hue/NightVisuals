package com.nightvisual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;

import java.util.Map;
import java.util.WeakHashMap;

/** Предметы кувыркаются в падении и плавно ложатся на пол. */
public final class ItemPhysics {
	public static final class Anim {
		float angle, spin;
		long last;
	}

	private static final Map<ItemEntity, Anim> ANIMS = new WeakHashMap<>();
	private static final RandomSource RANDOM = RandomSource.create();

	private static boolean flat(AABB box) {
		return box.getZsize() <= 0.0625;
	}

	public static void extract(ItemEntity entity, ItemEntityRenderState state) {
		ItemPhysicsState holder = (ItemPhysicsState) state;
		if (!Config.INSTANCE.itemPhysics || state.item.isEmpty()) {
			holder.nightvisual$anim(null);
			return;
		}
		boolean flat = flat(state.item.getModelBoundingBox());
		boolean resting = entity.onGround() || entity.isInWater();
		long now = System.nanoTime();
		Anim a = ANIMS.computeIfAbsent(entity, e -> {
			Anim n = new Anim();
			n.angle = resting && flat ? 90 : 0;
			n.spin = (float) Math.toDegrees(e.bobOffs);
			n.last = now;
			return n;
		});
		float dt = Math.min(0.1f, (now - a.last) / 1.0e9f);
		a.last = now;
		if (resting) {
			float target = flat ? Math.round((a.angle - 90) / 180) * 180 + 90 : Math.round(a.angle / 360) * 360;
			a.angle += (target - a.angle) * (1 - (float) Math.exp(-12 * dt));
		} else {
			a.angle = (a.angle + 360 * Config.INSTANCE.itemSpin * dt) % 360;
		}
		holder.nightvisual$anim(a);
	}

	/** true — нарисовали сами, ванильную отрисовку пропускаем. */
	public static boolean submit(ItemEntityRenderState state, PoseStack pose, SubmitNodeCollector collector) {
		Anim a = ((ItemPhysicsState) state).nightvisual$anim();
		if (a == null || state.item.isEmpty()) return false;
		AABB box = state.item.getModelBoundingBox();
		double halfY = box.getYsize() / 2, halfZ = box.getZsize() / 2;
		// плоские копии стопки лежат друг на друге
		if (flat(box)) halfZ += box.getZsize() * 1.5 * Math.max(0, state.count - 1) / 2;
		double rad = Math.toRadians(a.angle);
		// сколько поднять, чтобы нижний край касался пола при любом наклоне
		float lift = (float) (Math.abs(Math.cos(rad)) * halfY + Math.abs(Math.sin(rad)) * halfZ) + 0.005f;
		pose.pushPose();
		pose.translate(0, lift, 0);
		pose.mulPose(Axis.YP.rotationDegrees(a.spin));
		pose.mulPose(Axis.XP.rotationDegrees(a.angle));
		pose.translate(-box.getCenter().x, -box.getCenter().y, -box.getCenter().z);
		ItemEntityRenderer.submitMultipleFromCount(pose, collector, state.lightCoords, state, RANDOM);
		pose.popPose();
		return true;
	}
}
