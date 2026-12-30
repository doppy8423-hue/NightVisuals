package com.nightvisual;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.UUID;

/**
 * Манекен для настройки визуалов. Живёт только на клиенте:
 * сервер о нём не знает. Стоит на месте, не падает и не умирает.
 */
public final class FakePlayer {
	public static final UUID ID = UUID.fromString("6e696768-7476-4973-8000-66616b650001");
	private static final String NAME = "NightDummy";

	private static Dummy dummy;
	/** Место, где манекен стоит или вокруг которого ходит. */
	private static Vec3 anchor;
	private static int nextId = -73000;

	/** Регистрировать после остальных: FAIL не даёт следующим увидеть удар. */
	static void register() {
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (!level.isClientSide() || dummy == null || entity != dummy) return InteractionResult.PASS;
			if (player instanceof LocalPlayer local) dummy.hit(local);
			return InteractionResult.FAIL; // пакет удара на сервер не уходит
		});
		// правый клик по манекену тоже не отправляем
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
				level.isClientSide() && entity == dummy ? InteractionResult.FAIL : InteractionResult.PASS);
		ClientTickEvents.END_CLIENT_TICK.register(FakePlayer::tick);
	}

	private static void tick(Minecraft mc) {
		// другой мир или выход: старый манекен пропал вместе с миром
		if (dummy != null && dummy.level() != mc.level) dummy = null;
		if (mc.player == null || mc.level == null) return;
		if (!Config.INSTANCE.fakePlayer) {
			remove();
			return;
		}
		if (dummy == null) place();
	}

	/** Ставит манекен в трёх блоках перед игроком (кнопка в меню и первое появление). */
	static void place() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || !Config.INSTANCE.fakePlayer) return;
		double yaw = Math.toRadians(mc.player.getYRot());
		Vec3 at = mc.player.position().add(-Math.sin(yaw) * 3, 0, Math.cos(yaw) * 3);
		anchor = new Vec3(at.x, ground(mc.level, at.x, at.y, at.z), at.z);
		spawn(mc, mc.level);
	}

	private static void spawn(Minecraft mc, ClientLevel level) {
		remove();
		dummy = new Dummy(level);
		dummy.setId(nextId--);
		float yaw = mc.player.getYRot() + 180;
		dummy.snapTo(anchor.x, anchor.y, anchor.z, yaw, 0);
		dummy.yHeadRot = yaw;
		dummy.yBodyRot = yaw;
		dummy.setNoGravity(true);
		dummy.setHealth(dummy.getMaxHealth());
		level.addEntity(dummy);
	}

	/** Верх ближайшего блока под точкой. Если пола нет (пустота), остаётся высота игрока. */
	private static double ground(ClientLevel level, double x, double y, double z) {
		BlockPos start = BlockPos.containing(x, y + 1, z);
		for (int down = 0; down <= 8; down++) {
			BlockPos pos = start.below(down);
			VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
			if (!shape.isEmpty()) return pos.getY() + shape.max(Direction.Axis.Y);
		}
		return y;
	}

	private static void remove() {
		if (dummy == null) return;
		if (dummy.level() instanceof ClientLevel level) level.removeEntity(dummy.getId(), Entity.RemovalReason.DISCARDED);
		dummy = null;
	}

	private static final class Dummy extends RemotePlayer {
		private double angle;

		Dummy(ClientLevel level) {
			super(level, new GameProfile(ID, NAME));
		}

		@Override
		public void tick() {
			control();
			super.tick();
		}

		/** Его нельзя толкнуть, и он сам никого не толкает. */
		@Override
		public boolean isPushable() {
			return false;
		}

		@Override
		protected void pushEntities() {
		}

		/** Стоит лицом к игроку или ходит по кругу. */
		private void control() {
			Minecraft mc = Minecraft.getInstance();
			if (Config.INSTANCE.fakeWalk && level() instanceof ClientLevel level) {
				angle += 0.07;
				double x = anchor.x + Math.cos(angle) * 2, z = anchor.z + Math.sin(angle) * 2;
				face((float) Math.toDegrees(Math.atan2(getX() - x, z - getZ())));
				setPos(x, ground(level, x, anchor.y, z), z);
			} else {
				setPos(anchor.x, anchor.y, anchor.z);
				if (mc.player != null) {
					face((float) Math.toDegrees(Math.atan2(getX() - mc.player.getX(), mc.player.getZ() - getZ())));
				}
			}
		}

		private void face(float yaw) {
			setYRot(yaw);
			yHeadRot = yaw;
			yBodyRot = yaw;
		}

		/** Удар игрока: краснеет и звучит, но не отлетает и не теряет здоровье. */
		void hit(LocalPlayer attacker) {
			float charge = attacker.getAttackStrengthScale(0.5f);
			attacker.resetAttackStrengthTicker();
			if (hurtTime > 0) return;
			animateHurt(attacker.getYRot());
			if (charge > 0.9f && attacker.fallDistance > 0 && !attacker.onGround()) {
				attacker.crit(this);
				sound(SoundEvents.PLAYER_ATTACK_CRIT);
			} else {
				sound(SoundEvents.PLAYER_ATTACK_STRONG);
			}
			sound(SoundEvents.PLAYER_HURT);
		}

		private void sound(SoundEvent sound) {
			if (level() instanceof ClientLevel level) {
				level.playLocalSound(getX(), getY(), getZ(), sound, SoundSource.PLAYERS, 1f, 1f, false);
			}
		}
	}
}
