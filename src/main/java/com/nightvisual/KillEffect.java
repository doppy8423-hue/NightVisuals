package com.nightvisual;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Kill Effect: следит за игроками, которых ты ударил, и показывает эффект, если они умерли. */
public final class KillEffect {
	/** Кого ударили и когда в последний раз. */
	private record Hit(Player player, long time) {}

	private record Fx(Vec3 pos, long start, float facing, float body, int seed) {}

	private static final Map<UUID, Hit> HITS = new HashMap<>();
	private static final Map<UUID, Long> DONE = new HashMap<>();
	private static final List<Fx> ACTIVE = new ArrayList<>();
	private static Object world;

	public static void register() {
		AttackEntityCallback.EVENT.register((attacker, level, hand, entity, hit) -> {
			Minecraft mc = Minecraft.getInstance();
			if (Config.INSTANCE.killEffect && level.isClientSide() && attacker == mc.player && entity != attacker
					&& entity instanceof Player victim && !victim.isInvisible() && !victim.isDeadOrDying()) {
				HITS.put(victim.getUUID(), new Hit(victim, System.currentTimeMillis()));
			}
			return InteractionResult.PASS; // сам удар не меняем
		});
		ClientTickEvents.END_CLIENT_TICK.register(KillEffect::tick);
	}

	private static void tick(Minecraft mc) {
		// сменили мир или вышли: всё забываем
		if (mc.level != world || mc.player == null || !Config.INSTANCE.killEffect) {
			world = mc.level;
			HITS.clear();
			DONE.clear();
			if (!Config.INSTANCE.killEffect && mc.level != null) removeOld(System.currentTimeMillis());
			else ACTIVE.clear();
			return;
		}
		long now = System.currentTimeMillis();
		removeOld(now);
		DONE.values().removeIf(at -> now - at > 3000);
		var iterator = HITS.entrySet().iterator();
		while (iterator.hasNext()) {
			var entry = iterator.next();
			Player victim = entry.getValue().player();
			long since = now - entry.getValue().time();
			boolean dead = victim.isDeadOrDying();
			// на некоторых серверах вместо смерти игрока сразу переводят в наблюдатели
			if (!dead && since < 2000 && mc.getConnection() != null) {
				PlayerInfo info = mc.getConnection().getPlayerInfo(entry.getKey());
				dead = info != null && info.getGameMode() == GameType.SPECTATOR;
			}
			if (dead) {
				if (!DONE.containsKey(entry.getKey())) {
					DONE.put(entry.getKey(), now);
					spawn(mc, victim.position(), victim.getYRot(), now);
				}
				iterator.remove();
			} else if (since > 5000 || victim.isRemoved()) {
				iterator.remove();
			}
		}
	}

	private static long life() {
		// чёрной дыре нужно ровно три секунды, чтобы успеть всё показать
		if (Config.INSTANCE.keStyle == KillShapes.BLACK_HOLE) return 3000;
		return (long) (Math.max(0.5f, Config.INSTANCE.keDuration) * 1000);
	}

	private static void removeOld(long now) {
		ACTIVE.removeIf(fx -> now - fx.start() > life());
	}

	/** body — куда смотрел убитый (градусы): так же повёрнут призрак. */
	private static void spawn(Minecraft mc, Vec3 at, float body, long now) {
		if (ACTIVE.size() >= 4) ACTIVE.remove(0);
		// портал встаёт поперёк взгляда
		float facing = (float) Math.toRadians(mc.player.getYRot());
		ACTIVE.add(new Fx(at, now, facing, (float) Math.toRadians(body), (int) System.nanoTime()));
	}

	/** Кнопка в настройках: пример в трёх блоках перед тобой. */
	public static void preview() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !Config.INSTANCE.killEffect) return;
		double yaw = Math.toRadians(mc.player.getYRot());
		// в примере фигура стоит лицом к тебе
		spawn(mc, mc.player.position().add(-Math.sin(yaw) * 3.5, 0, Math.cos(yaw) * 3.5), mc.player.getYRot() + 180,
				System.currentTimeMillis());
	}

	/** base — матрица до сдвига на камеру. */
	public static void draw(VertexConsumer buffer, Matrix4f base, Vec3 camera) {
		if (ACTIVE.isEmpty()) return;
		Config c = Config.INSTANCE;
		long now = System.currentTimeMillis();
		int c1, c2, c3;
		if (c.keThemeSync) {
			c1 = c.rgb();
			c2 = c.rgb2();
			c3 = c.rgb3();
		} else {
			c1 = Config.hex(c.keColorA);
			c2 = Config.hex(c.keColorB);
			c3 = Ui.mix(c1, c2, 0.5f) & 0xFFFFFF;
		}
		// космический призрак всегда фиолетово-синий, от темы не зависит
		if (c.keStyle >= KillShapes.GHOST && c.keGhost == KillShapes.COSMIC) {
			c1 = 0x8A3DFF;
			c2 = 0x2F6BFF;
			c3 = 0xB56BFF;
		}
		KillShapes.Look look = new KillShapes.Look(c.keStyle, c.keGhost, c.keSize, c.keSpeed,
				Math.round(c.keCount), c.keGlow, c.keAlpha, c1, c2, c3);
		for (Fx fx : ACTIVE) {
			float x = (float) (fx.pos().x - camera.x), y = (float) (fx.pos().y - camera.y), z = (float) (fx.pos().z - camera.z);
			long age = now - fx.start();
			KillShapes.draw(buffer, new Matrix4f(base).translate(x, y, z), look, x, y, z,
					age / (float) life(), age / 1000f, c.keStyle >= KillShapes.GHOST ? fx.body() : fx.facing(), fx.seed());
		}
	}
}
