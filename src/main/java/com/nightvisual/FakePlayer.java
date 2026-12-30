package com.nightvisual;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Манекен для настройки визуалов в одиночной игре. Живёт только на клиенте:
 * сервер о нём не знает, поэтому удары и урон мод считает сам.
 */
public final class FakePlayer {
	public static final UUID ID = UUID.fromString("6e696768-7476-4973-8000-66616b650001");
	private static final String NAME = "NightDummy";

	private static Dummy dummy;
	/** Место, где манекен стоит или вокруг которого ходит. */
	private static Vec3 anchor;
	private static int nextId = -73000;
	private static int deadTicks;

	/** Регистрировать после остальных: FAIL не даёт следующим увидеть удар. */
	static void register() {
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (!level.isClientSide() || dummy == null || entity != dummy) return InteractionResult.PASS;
			if (player instanceof LocalPlayer local) dummy.hit(local);
			return InteractionResult.FAIL; // пакет удара на сервер не уходит
		});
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
		if (!mc.hasSingleplayerServer()) {
			Config.INSTANCE.fakePlayer = false;
			mc.player.displayClientMessage(Component.literal(Lang.t(
					"[NightMareVisuals] Fake Player работает только в одиночной игре",
					"[NightMareVisuals] Fake Player works in singleplayer only")), false);
			return;
		}
		if (dummy == null) {
			place();
		} else if (dummy.isDeadOrDying()) {
			// через 3 секунды встаёт заново: эффект убийства успевает доиграть
			if (++deadTicks >= 60) spawn(mc, mc.level);
		}
	}

	/** Ставит манекен в трёх блоках перед игроком (кнопка в меню и первое появление). */
	static void place() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || !Config.INSTANCE.fakePlayer || !mc.hasSingleplayerServer()) return;
		double yaw = Math.toRadians(mc.player.getYRot());
		anchor = mc.player.position().add(-Math.sin(yaw) * 3, 0, Math.cos(yaw) * 3);
		spawn(mc, mc.level);
	}

	private static void spawn(Minecraft mc, ClientLevel level) {
		remove();
		deadTicks = 0;
		dummy = new Dummy(level);
		dummy.setId(nextId--);
		float yaw = mc.player.getYRot() + 180;
		dummy.snapTo(anchor.x, anchor.y, anchor.z, yaw, 0);
		dummy.yHeadRot = yaw;
		dummy.yBodyRot = yaw;
		dummy.setHealth(dummy.getMaxHealth());
		level.addEntity(dummy);
	}

	private static void remove() {
		if (dummy == null) return;
		if (dummy.level() instanceof ClientLevel level) level.removeEntity(dummy.getId(), Entity.RemovalReason.DISCARDED);
		dummy = null;
	}

	private static final class Dummy extends RemotePlayer {
		private Vec3 push = Vec3.ZERO;
		private double angle;

		Dummy(ClientLevel level) {
			super(level, new GameProfile(ID, NAME));
		}

		@Override
		public void tick() {
			if (!isDeadOrDying()) control();
			super.tick();
		}

		/** Отдача от ударов, падение и ходьба. */
		private void control() {
			Minecraft mc = Minecraft.getInstance();
			double fall = onGround() && push.y <= 0 ? -0.08 : (push.y - 0.08) * 0.98;
			Vec3 step = new Vec3(push.x, fall, push.z);
			boolean walking = Config.INSTANCE.fakeWalk && push.horizontalDistanceSqr() < 0.001;
			if (walking) {
				angle += 0.07;
				Vec3 goal = anchor.add(Math.cos(angle) * 2, 0, Math.sin(angle) * 2);
				double dx = goal.x - getX(), dz = goal.z - getZ();
				double length = Math.sqrt(dx * dx + dz * dz);
				double speed = Math.min(0.18, length);
				if (length > 0.01) {
					step = step.add(dx / length * speed, 0, dz / length * speed);
					face((float) Math.toDegrees(Math.atan2(-dx, dz)));
				}
			} else if (mc.player != null) {
				face((float) Math.toDegrees(Math.atan2(getX() - mc.player.getX(), mc.player.getZ() - getZ())));
			}
			move(MoverType.SELF, step);
			push = new Vec3(push.x * 0.6, onGround() ? 0 : fall, push.z * 0.6);
			// улетел в пустоту: возвращаем на место
			if (getY() < anchor.y - 32) setPos(anchor.x, anchor.y, anchor.z);
		}

		private void face(float yaw) {
			setYRot(yaw);
			yHeadRot = yaw;
			yBodyRot = yaw;
		}

		/** Удар игрока: то же, что видно при ударе по настоящему. */
		void hit(LocalPlayer attacker) {
			float charge = attacker.getAttackStrengthScale(0.5f);
			attacker.resetAttackStrengthTicker();
			// как у настоящего: пока красный, повторный удар не проходит
			if (isDeadOrDying() || hurtTime > 0) return;
			boolean crit = charge > 0.9f && attacker.fallDistance > 0 && !attacker.onGround();
			float damage = Config.INSTANCE.fakeDamage * (0.2f + charge * charge * 0.8f) * (crit ? 1.5f : 1);

			animateHurt(attacker.getYRot());
			double yaw = Math.toRadians(attacker.getYRot());
			double force = attacker.isSprinting() ? 0.7 : 0.4;
			push = new Vec3(-Math.sin(yaw) * force, 0.36, Math.cos(yaw) * force);

			if (crit) {
				attacker.crit(this);
				sound(SoundEvents.PLAYER_ATTACK_CRIT);
			} else {
				sound(SoundEvents.PLAYER_ATTACK_STRONG);
			}
			sound(SoundEvents.PLAYER_HURT);
			setHealth(Math.max(0, getHealth() - damage));
			if (isDeadOrDying()) {
				deadTicks = 0;
				sound(SoundEvents.PLAYER_DEATH);
			}
		}

		private void sound(SoundEvent sound) {
			if (level() instanceof ClientLevel level) {
				level.playLocalSound(getX(), getY(), getZ(), sound, SoundSource.PLAYERS, 1f, 1f, false);
			}
		}
	}
}
