package com.nightvisual;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public final class Effects {
	/** Круг после прыжка: центр и время появления. */
	public record Circle(Vec3 pos, long start) {}

	public static final List<Circle> CIRCLES = new ArrayList<>();
	public static final long CIRCLE_LIFE_MS = 900;

	private static boolean wasOnGround = true;
	private static Vec3 lastPos = Vec3.ZERO;

	public static void register() {
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide() && Config.INSTANCE.hitParticles) {
				DustParticleOptions dust = new DustParticleOptions(Config.INSTANCE.rgb(), Config.INSTANCE.hitSize);
				for (int i = 0; i < (int) Config.INSTANCE.hitCount; i++) {
					level.addParticle(dust,
							entity.getX() + (Math.random() - 0.5) * 1.2,
							entity.getY() + Math.random() * entity.getBbHeight(),
							entity.getZ() + (Math.random() - 0.5) * 1.2,
							0, 0, 0);
				}
			}
			return InteractionResult.PASS; // сам удар не меняем
		});

		ClientTickEvents.END_CLIENT_TICK.register(Effects::tick);
	}

	private static void tick(Minecraft mc) {
		LocalPlayer p = mc.player;
		if (p == null || mc.level == null) {
			CIRCLES.clear();
			return;
		}
		long now = System.currentTimeMillis();
		CIRCLES.removeIf(c -> now - c.start() > CIRCLE_LIFE_MS);

		if (Config.INSTANCE.jumpCircle && wasOnGround && !p.onGround() && p.getDeltaMovement().y > 0) {
			CIRCLES.add(new Circle(new Vec3(p.getX(), Math.floor(lastPos.y * 16) / 16 + 0.02, p.getZ()), now));
		}

		if (Config.INSTANCE.trail && p.position().distanceToSqr(lastPos) > 0.01) {
			mc.level.addParticle(new DustParticleOptions(Config.INSTANCE.rgb(), Config.INSTANCE.trailSize),
					p.getX(), p.getY() + 0.1, p.getZ(), 0, 0, 0);
		}

		wasOnGround = p.onGround();
		lastPos = p.position();
	}
}
