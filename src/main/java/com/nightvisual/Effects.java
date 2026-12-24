package com.nightvisual;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public final class Effects {
	/** Круг после прыжка: центр и время появления. */
	public record Circle(Vec3 pos, long start) {}

	public static final List<Circle> CIRCLES = new ArrayList<>();

	/** Точка трейла. */
	public record Point(Vec3 pos, long time) {}

	public static final java.util.ArrayDeque<Point> TRAIL = new java.util.ArrayDeque<>();

	/** true, пока частицы создаёт сам мод (их не трогает «Убрать частицы»). */
	public static boolean own;
	public static LivingEntity target;
	public static long targetTime;

	private static boolean wasOnGround = true;
	private static Vec3 lastPos = Vec3.ZERO;

	public static void register() {
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide() && entity instanceof LivingEntity living && !living.isInvisible()) {
				target = living;
				targetTime = System.currentTimeMillis();
			}
			if (level.isClientSide() && Config.INSTANCE.hitParticles) {
				DustParticleOptions dust = new DustParticleOptions(Themes.blend((float) Math.random()), Config.INSTANCE.hitSize);
				own = true;
				for (int i = 0; i < (int) Config.INSTANCE.hitCount; i++) {
					level.addParticle(dust,
							entity.getX() + (Math.random() - 0.5) * 1.2,
							entity.getY() + Math.random() * entity.getBbHeight(),
							entity.getZ() + (Math.random() - 0.5) * 1.2,
							0, 0, 0);
				}
				own = false;
			}
			return InteractionResult.PASS; // сам удар не меняем
		});

		ClientTickEvents.END_CLIENT_TICK.register(Effects::tick);
	}

	/** Gamma: незаметное ночное зрение только на твоём клиенте. */
	private static void applyGamma(Minecraft mc) {
		Config c = Config.INSTANCE;
		// вернуть яркость, которую меняла версия 1.3
		if (c.gammaApplied) {
			mc.options.gamma().set(c.previousGamma);
			c.gammaApplied = false;
			c.save();
		}
		MobEffectInstance current = mc.player.getEffect(MobEffects.NIGHT_VISION);
		boolean ours = current != null && !current.showIcon() && !current.isVisible();
		if (c.gamma) {
			if (current == null || (ours && current.getDuration() < 600)) {
				mc.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 1200, 0, false, false, false));
			}
		} else if (ours) {
			mc.player.removeEffect(MobEffects.NIGHT_VISION);
		}
	}

	private static void tick(Minecraft mc) {
		LocalPlayer p = mc.player;
		if (p == null || mc.level == null) {
			CIRCLES.clear();
			TRAIL.clear();
			return;
		}
		long now = System.currentTimeMillis();
		CIRCLES.removeIf(c -> now - c.start() > JumpCircles.lifeMillis());

		if (Config.INSTANCE.jumpCircle && wasOnGround && !p.onGround() && p.getDeltaMovement().y > 0) {
			CIRCLES.add(new Circle(new Vec3(p.getX(), Math.floor(lastPos.y * 16) / 16 + 0.02, p.getZ()), now));
		}

		long life = (long) (Config.INSTANCE.trailTime * 1000);
		while (!TRAIL.isEmpty() && now - TRAIL.peekFirst().time() > life) TRAIL.pollFirst();
		if (!Config.INSTANCE.trail) {
			TRAIL.clear();
		} else if (p.position().distanceToSqr(lastPos) > 0.0004) {
			// после телепорта не тянем полосу через всю карту
			if (p.position().distanceToSqr(lastPos) > 64) TRAIL.clear();
			TRAIL.addLast(new Point(p.position(), now));
		}

		applyGamma(mc);

		// без Target HUD цель по прицелу выбираем здесь
		if (Config.INSTANCE.targetEsp && !Config.INSTANCE.targetHud
				&& mc.crosshairPickEntity instanceof LivingEntity looked && !looked.isInvisible()) {
			target = looked;
			targetTime = now;
		}

		if (Config.INSTANCE.fireflies) {
			own = true;
			mc.level.addParticle(new DustParticleOptions(Themes.blend((float) Math.random()), 0.5f),
					p.getX() + (Math.random() - 0.5) * 16, p.getY() + Math.random() * 5,
					p.getZ() + (Math.random() - 0.5) * 16, 0, 0, 0);
			own = false;
		}

		wasOnGround = p.onGround();
		lastPos = p.position();
	}
}
