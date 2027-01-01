package com.nightvisual;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.minecraft.world.phys.AABB;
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
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;

/** Kill Effect: следит за игроками, которых ты ударил, и показывает эффект, если они умерли. */
public final class KillEffect {
	/** Кого ударили и когда в последний раз; pos и body — где он был на прошлом тике. */
	private static final class Hit {
		final Player player;
		final long time;
		final KillBody.Gear gear;
		Vec3 pos;
		float body;
		/** Когда пришло сообщение об убийстве (0 — не было). */
		long messageAt;
		/** Последнее записанное в лог — чтобы писать только изменения. */
		String seen = "";

		Hit(Player player, long time, KillBody.Gear gear) {
			this.player = player;
			this.time = time;
			this.gear = gear;
			pos = player.position();
			body = player.getYRot();
		}
	}

	private record Fx(Vec3 pos, long start, float facing, float body, int seed, Player victim, KillBody.Gear gear,
			RoboScene robo, UfoScene ufo, StageScene stage) {}

	private static final Map<UUID, Hit> HITS = new HashMap<>();
	private static final Map<UUID, Long> DONE = new HashMap<>();
	private static final List<Fx> ACTIVE = new ArrayList<>();
	private static Object world;
	/** Моя смерть: когда была, и мой режим игры на прошлом тике. */
	private static long myDeath;
	private static GameType myMode;
	private static final Logger LOG = LoggerFactory.getLogger("NightMareVisuals/KillEffect");

	public static void register() {
		AttackEntityCallback.EVENT.register((attacker, level, hand, entity, hit) -> {
			Minecraft mc = Minecraft.getInstance();
			if (Config.INSTANCE.killEffect && level.isClientSide() && attacker == mc.player && entity != attacker
					&& entity instanceof Player victim && !victim.isInvisible() && !victim.isDeadOrDying() && !out(mc, victim.getUUID())) {
				HITS.put(victim.getUUID(), new Hit(victim, System.currentTimeMillis(), KillBody.gear(victim)));
			}
			return InteractionResult.PASS; // сам удар не меняем
		});
		ClientTickEvents.END_CLIENT_TICK.register(KillEffect::tick);
		// сообщение сервера об убийстве: в нём есть и мой ник, и ник того, кого я только что бил
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> message(message.getString()));
	}

	/** Игрок выбыл: по списку игроков он в режиме наблюдателя или в креативе. */
	private static boolean out(Minecraft mc, UUID id) {
		if (mc.getConnection() == null) return false;
		PlayerInfo info = mc.getConnection().getPlayerInfo(id);
		return info != null && (info.getGameMode() == GameType.SPECTATOR || info.getGameMode() == GameType.CREATIVE);
	}

	private static boolean spectator(Minecraft mc, UUID id) {
		if (mc.getConnection() == null) return false;
		PlayerInfo info = mc.getConnection().getPlayerInfo(id);
		return info != null && info.getGameMode() == GameType.SPECTATOR;
	}

	private static void message(String text) {
		Minecraft mc = Minecraft.getInstance();
		// «»» — это обычный чат игроков, а не сообщение об убийстве
		if (mc.player == null || HITS.isEmpty() || !Config.INSTANCE.killEffect || text.indexOf('»') >= 0) return;
		long now = System.currentTimeMillis();
		for (Hit hit : HITS.values()) {
			if (now - hit.time >= 4000 || !named(text, hit.player.getName().getString())) continue;
			LOG.info("сообщение сервера: {}", text);
			// в тике подождём полсекунды: вдруг это сообщение о том, что убили меня
			if (named(text, mc.getUser().getName()) && now - myDeath > 1500) {
				hit.messageAt = now;
				return;
			}
		}
	}

	/** Сервер прислал сигнал смерти (событие 3) по этой сущности. Зовётся из DeathSignalMixin. */
	public static void onDeathEvent(LivingEntity entity) {
		confirm(entity, "сигнал смерти");
	}

	/** Сервер прислал новые данные сущности: если здоровье 0 — она умерла. Зовётся из DeathSignalMixin. */
	public static void onData(LivingEntity entity) {
		if (!HITS.isEmpty() && entity.getHealth() <= 0) confirm(entity, "здоровье 0");
	}

	private static void confirm(LivingEntity entity, String why) {
		Minecraft mc = Minecraft.getInstance();
		// себя в HITS нет никогда, поэтому моя смерть сюда не попадает
		if (HITS.isEmpty() || mc.player == null || entity == mc.player) return;
		Hit hit = HITS.get(entity.getUUID());
		if (hit == null || hit.player != entity) return;
		long now = System.currentTimeMillis();
		if (now - hit.time > 5000) return;
		LOG.info("{}: {}", hit.player.getName().getString(), why);
		HITS.remove(entity.getUUID());
		kill(mc, entity.getUUID(), hit, now);
	}

	/** Умер ли я: здоровье 0 или сервер только что перевёл меня в креатив или наблюдатели. */
	private static void watchMyself(Minecraft mc, long now) {
		GameType mode = mc.gameMode == null ? null : mc.gameMode.getPlayerMode();
		boolean moved = myMode != null && mode != myMode && (mode == GameType.CREATIVE || mode == GameType.SPECTATOR);
		myMode = mode;
		if (moved || mc.player.isDeadOrDying()) {
			myDeath = now;
			for (Hit hit : HITS.values()) hit.messageAt = 0;
		}
	}

	/** Пишет в latest.log, что клиент видит по цели после удара (только когда что-то меняется). */
	private static void log(Minecraft mc, UUID id, Hit hit) {
		PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(id);
		String seen = "здоровье=" + hit.player.getHealth() + " режим=" + (info == null ? "нет в табе" : info.getGameMode())
				+ " убран=" + hit.player.isRemoved() + " невидим=" + hit.player.isInvisible();
		if (seen.equals(hit.seen)) return;
		hit.seen = seen;
		LOG.info("{}: {}", hit.player.getName().getString(), seen);
	}

	/** Ник целым словом: «Alex» не находится внутри «Alex123». */
	private static boolean named(String text, String name) {
		return Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(name) + "(?![A-Za-z0-9_])").matcher(text).find();
	}

	private static void kill(Minecraft mc, UUID id, Hit hit, long now) {
		if (DONE.containsKey(id)) return;
		DONE.put(id, now);
		spawn(mc, hit.pos, hit.body, now, hit.player, hit.gear);
	}

	private static void tick(Minecraft mc) {
		// в настройках остался убранный эффект: берём призрака
		if (KillShapes.menuIndex(Config.INSTANCE.keStyle) < 0) Config.INSTANCE.keStyle = KillShapes.GHOST;
		// сменили мир или вышли: всё забываем
		if (mc.level != world || mc.player == null || !Config.INSTANCE.killEffect) {
			world = mc.level;
			HITS.clear();
			DONE.clear();
			myMode = null;
			if (!Config.INSTANCE.killEffect && mc.level != null) removeOld(System.currentTimeMillis());
			else ACTIVE.clear();
			stopSounds();
			return;
		}
		long now = System.currentTimeMillis();
		// пример не начинается, пока открыто меню: иначе начало не увидеть
		if (mc.screen != null) {
			ACTIVE.replaceAll(fx -> fx.victim() != null ? fx
					: new Fx(fx.pos(), now, fx.facing(), fx.body(), fx.seed(), null, fx.gear(), fx.robo(), fx.ufo(), fx.stage()));
		}
		removeOld(now);
		dirt(mc, now);
		sounds(now);
		ufoSounds(mc, now);
		stageSounds(mc, now);
		DONE.values().removeIf(at -> now - at > 3000);
		watchMyself(mc, now);
		var iterator = HITS.entrySet().iterator();
		while (iterator.hasNext()) {
			var entry = iterator.next();
			Hit hit = entry.getValue();
			Player victim = hit.player;
			long since = now - hit.time;
			log(mc, entry.getKey(), hit);
			boolean dead = victim.isDeadOrDying() || hit.messageAt > 0 && now - hit.messageAt >= 500;
			// запасные признаки; сразу после моей смерти им верить нельзя
			if (!dead && now - myDeath > 1500) {
				// убитого переводят в наблюдатели или в креатив (Feelz); бить таких нельзя, значит режим сменился после удара
				// для Meteor Shower и Toy Box креатив и пропажа (телепорт) смертью не считаются
				boolean strict = Config.INSTANCE.keStyle >= KillShapes.METEOR;
				dead = since < 3000 && (strict ? spectator(mc, entry.getKey()) : out(mc, entry.getKey()));
				// убрали сразу после удара прямо рядом со мной
				dead |= !strict && since < 1000 && victim.isRemoved() && !victim.isInvisible()
						&& hit.pos.distanceTo(mc.player.position()) < 8;
			}
			if (dead) {
				kill(mc, entry.getKey(), hit, now);
				iterator.remove();
			} else if (hit.messageAt == 0 && (since > 5000 || victim.isRemoved())) {
				iterator.remove();
			} else if (!victim.isRemoved()) {
				hit.pos = victim.position();
				hit.body = victim.getYRot();
			}
		}
	}

	private static long life() {
		// чёрной дыре нужно ровно три секунды, чтобы успеть всё показать
		if (Config.INSTANCE.keStyle == KillShapes.BLACK_HOLE) return 3000;
		if (Config.INSTANCE.keStyle == KillShapes.FALL) return (long) (BodyRig.LENGTH * 1000);
		if (Config.INSTANCE.keStyle == KillShapes.ROBO) return (long) (RoboScene.LENGTH * 1000);
		if (Config.INSTANCE.keStyle >= KillShapes.METEOR) return 4000;
		if (Config.INSTANCE.keStyle == KillShapes.UFO) return (long) (UfoScene.LENGTH * 1000);
		if (Config.INSTANCE.keStyle == KillShapes.ABYSS) return (long) (4500 / Math.max(0.3f, Config.INSTANCE.keSpeed));
		return (long) (Math.max(0.5f, Config.INSTANCE.keDuration) * 1000);
	}

	private static void removeOld(long now) {
		ACTIVE.removeIf(fx -> now - fx.start() > life());
	}

	/** body — куда смотрел убитый (градусы): так же повёрнут призрак. */
	private static void spawn(Minecraft mc, Vec3 at, float body, long now, Player victim, KillBody.Gear gear) {
		// падающее тело и круг бездны не должны висеть в воздухе
		if (Config.INSTANCE.keStyle == KillShapes.FALL || Config.INSTANCE.keStyle == KillShapes.ABYSS
				|| Config.INSTANCE.keStyle >= KillShapes.UFO) at = ground(mc, at);
		if (ACTIVE.size() >= 4) ACTIVE.remove(0);
		// портал встаёт поперёк взгляда
		float facing = (float) Math.toRadians(mc.player.getYRot());
		int seed = (int) System.nanoTime();
		RoboScene robo = null;
		if (Config.INSTANCE.keStyle == KillShapes.ROBO && gear != null) {
			float turn = (float) Math.toRadians(body);
			float side = (seed & 1) == 0 ? 1 : -1;
			// если с этой стороны стена, дрон встаёт с другой
			if (!free(mc, at, facing, side) && free(mc, at, facing, -side)) side = -side;
			robo = new RoboScene(gear.slim(), gear.cape() != null, turn, facing, side, Config.INSTANCE.keSize, seed);
		}
		UfoScene ufo = null;
		if (Config.INSTANCE.keStyle == KillShapes.UFO && gear != null) {
			ufo = new UfoScene(gear.slim(), gear.cape() != null, (float) Math.toRadians(body), Config.INSTANCE.keSize, seed);
		}
		StageScene stage = null;
		if (gear != null && Config.INSTANCE.keStyle >= KillShapes.METEOR) {
			float yaw = (float) Math.toRadians(body), size = Config.INSTANCE.keSize;
			stage = Config.INSTANCE.keStyle == KillShapes.METEOR
					? new MeteorScene(gear.slim(), gear.cape() != null, yaw, size, seed)
					: new ToyScene(gear.slim(), gear.cape() != null, yaw, size, seed);
		}
		ACTIVE.add(new Fx(at, now, facing, (float) Math.toRadians(body), seed, victim, gear, robo, ufo, stage));
	}

	/** Свободно ли место сбоку от головы, где повиснет дрон. */
	private static boolean free(Minecraft mc, Vec3 at, float facing, float side) {
		float size = Config.INSTANCE.keSize;
		// то же место, что считает RoboScene
		double fx = -Math.sin(facing), fz = Math.cos(facing);
		BlockPos pos = BlockPos.containing(at.x + (-fz * side * 1.25 + fx * 0.65) * size, at.y + 2.15 * size,
				at.z + (fx * side * 1.25 + fz * 0.65) * size);
		return mc.level.getBlockState(pos).getCollisionShape(mc.level, pos).isEmpty();
	}

	/** Кнопка в настройках: пример в трёх блоках перед тобой. */
	public static void preview() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !Config.INSTANCE.killEffect) return;
		double yaw = Math.toRadians(mc.player.getYRot());
		// в примере фигура стоит лицом к тебе
		spawn(mc, mc.player.position().add(-Math.sin(yaw) * 3.5, 0, Math.cos(yaw) * 3.5), mc.player.getYRot() + 180,
				System.currentTimeMillis(), null, KillBody.gear(mc.player));
	}

	/** Ищет пол под точкой (не дальше шести блоков). */
	private static Vec3 ground(Minecraft mc, Vec3 at) {
		for (int step = 0; step < 96; step++) {
			double y = at.y - step / 16.0 - 0.01;
			BlockPos pos = BlockPos.containing(at.x, y, at.z);
			for (AABB box : mc.level.getBlockState(pos).getCollisionShape(mc.level, pos).toAabbs()) {
				if (box.contains(at.x - pos.getX(), y - pos.getY(), at.z - pos.getZ())) {
					return new Vec3(at.x, pos.getY() + box.maxY, at.z);
				}
			}
		}
		return at;
	}

	/** Освещение в этом месте: ночью и в тени тело темнеет, как настоящий игрок. */
	private static int light(Vec3 at) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return 0xF000F0;
		BlockPos pos = BlockPos.containing(at.x, at.y + 0.5, at.z);
		return mc.level.getBrightness(LightLayer.BLOCK, pos) << 4 | mc.level.getBrightness(LightLayer.SKY, pos) << 20;
	}

	/** Robo Laser: звук лазера и взрыва, каждый один раз. */
	private static void sounds(long now) {
		if (Config.INSTANCE.keStyle != KillShapes.ROBO) return;
		for (Fx fx : ACTIVE) {
			RoboScene robo = fx.robo();
			if (robo == null) continue;
			float seconds = (now - fx.start()) / 1000f;
			if (!robo.laserPlayed && seconds >= RoboScene.LASER_SOUND) {
				robo.laserPlayed = true;
				play("robo_laser", 0.7f);
			}
			if (!robo.boomPlayed && seconds >= RoboScene.BOOM_SOUND) {
				robo.boomPlayed = true;
				play("robo_boom", 1f);
			}
		}
	}

	private static net.minecraft.client.resources.sounds.SoundInstance play(String id, float volume) {
		var sound = net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
				net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
						net.minecraft.resources.Identifier.fromNamespaceAndPath("nightvisual", id)), 1f, volume);
		Minecraft.getInstance().getSoundManager().play(sound);
		return sound;
	}

	/** Звук, который сейчас играет у каждой тарелки. */
	private static final Map<Object, net.minecraft.client.resources.sounds.SoundInstance> PLAYING = new HashMap<>();
	private static final String[] UFO_SOUNDS = {"ufo_arrive", "ufo_beam", "ufo_pull", "ufo_vanish", "ufo_leave"};

	private static void ufoSounds(Minecraft mc, long now) {
		// эффекта больше нет — его звук выключаем
		var playing = PLAYING.entrySet().iterator();
		while (playing.hasNext()) {
			var entry = playing.next();
			if (ACTIVE.stream().noneMatch(fx -> fx.ufo() == entry.getKey() || fx.stage() == entry.getKey())) {
				mc.getSoundManager().stop(entry.getValue());
				playing.remove();
			}
		}
		if (Config.INSTANCE.keStyle != KillShapes.UFO) return;
		for (Fx fx : ACTIVE) {
			UfoScene ufo = fx.ufo();
			if (ufo == null || ufo.cue >= UFO_SOUNDS.length || (now - fx.start()) / 1000f < UfoScene.CUES[ufo.cue]) continue;
			var old = PLAYING.remove(ufo);
			if (old != null) mc.getSoundManager().stop(old);
			PLAYING.put(ufo, play(UFO_SOUNDS[ufo.cue++], 0.8f));
		}
	}

	/** Звуки Meteor Shower и Toy Box: следующий сменяет предыдущий. */
	private static void stageSounds(Minecraft mc, long now) {
		for (Fx fx : ACTIVE) {
			StageScene stage = fx.stage();
			if (stage == null || stage.cue >= stage.cues().length || (now - fx.start()) / 1000f < stage.cues()[stage.cue]) continue;
			var old = PLAYING.remove(stage);
			if (old != null) mc.getSoundManager().stop(old);
			PLAYING.put(stage, play(stage.sounds()[stage.cue++], 0.85f));
		}
	}

	private static void stopSounds() {
		PLAYING.values().forEach(Minecraft.getInstance().getSoundManager()::stop);
		PLAYING.clear();
	}

	/** Комочки земли: удар коленями, удар лицом и уход под землю. */
	private static void dirt(Minecraft mc, long now) {
		if (Config.INSTANCE.keStyle != KillShapes.FALL) return;
		for (Fx fx : ACTIVE) {
			long age = now - fx.start();
			long knees = (long) (BodyRig.KNEES_HIT * 1000), face = (long) (BodyRig.FACE_HIT * 1000);
			boolean hitKnees = age >= knees && age < knees + 50, hitFace = age >= face && age < face + 50;
			boolean sinking = age >= BodyRig.FALL_TIME * 1000 && age < BodyRig.LENGTH * 1000 - 200;
			if (!hitKnees && !hitFace && !sinking) continue;
			BlockPos under = BlockPos.containing(fx.pos().x, fx.pos().y - 0.05, fx.pos().z);
			BlockState ground = mc.level.getBlockState(under);
			if (ground.isAir()) continue;
			// вперёд — туда, куда он смотрел
			double fx1 = -Math.sin(fx.body()), fz1 = Math.cos(fx.body());
			int amount = sinking ? 2 : 12;
			Effects.own = true;
			for (int i = 0; i < amount; i++) {
				double along = hitKnees ? 0 : hitFace ? 0.9 : Math.random() * 1.2 - 0.2;
				mc.level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground),
						fx.pos().x + fx1 * along + (Math.random() - 0.5) * 0.7, fx.pos().y + 0.08,
						fx.pos().z + fz1 * along + (Math.random() - 0.5) * 0.7, 0, 0.1, 0);
			}
			Effects.own = false;
		}
	}

	/** Настоящее тело прячем, пока вместо него падает наше. */
	public static boolean hides(Entity entity) {
		if (ACTIVE.isEmpty() || Config.INSTANCE.keStyle != KillShapes.FALL && Config.INSTANCE.keStyle != KillShapes.ABYSS
				&& Config.INSTANCE.keStyle != KillShapes.ROBO && Config.INSTANCE.keStyle < KillShapes.UFO) return false;
		for (Fx fx : ACTIVE) {
			if (fx.victim() == entity && fx.gear() != null
					&& (fx.victim().isDeadOrDying() || out(Minecraft.getInstance(), fx.victim().getUUID()))) return true;
		}
		return false;
	}

	/** Падающие тела рисуются картинками, поэтому отдельно и в самом конце кадра. */
	public static void drawBodies(MultiBufferSource consumers, Matrix4f base, Vec3 camera) {
		int style = Config.INSTANCE.keStyle;
		if (ACTIVE.isEmpty() || style != KillShapes.FALL && style != KillShapes.ABYSS && style != KillShapes.ROBO && style < KillShapes.UFO) return;
		long now = System.currentTimeMillis();
		if (style == KillShapes.ROBO) {
			drawRobo(consumers, base, camera, now);
			return;
		}
		if (style == KillShapes.UFO) {
			drawUfo(consumers, base, camera, now);
			return;
		}
		if (style >= KillShapes.METEOR) {
			drawStage(consumers, base, camera, now);
			return;
		}
		for (Fx fx : ACTIVE) {
			if (fx.gear() == null) continue;
			long age = now - fx.start();
			if (age >= life()) continue;
			float x = (float) (fx.pos().x - camera.x), y = (float) (fx.pos().y - camera.y), z = (float) (fx.pos().z - camera.z);
			if (style == KillShapes.ABYSS) {
				KillBody.abyss(consumers, base, fx.gear(), x, y, z, age / (float) life() * 4.5f, fx.body());
			} else {
				KillBody.draw(consumers, base, fx.gear(), x, y, z, age / 1000f, fx.body(), fx.seed(), light(fx.pos()));
			}
		}
	}

	/** Сначала все тела, потом все роботы и лучи: так каждый буфер берётся один раз. */
	private static void drawRobo(MultiBufferSource consumers, Matrix4f base, Vec3 camera, long now) {
		Config c = Config.INSTANCE;
		for (Fx fx : ACTIVE) {
			if (fx.robo() == null) continue;
			Matrix4f matrix = new Matrix4f(base).translate((float) (fx.pos().x - camera.x),
					(float) (fx.pos().y - camera.y), (float) (fx.pos().z - camera.z));
			KillBody.robo(consumers, matrix, fx.gear(), fx.robo(), (now - fx.start()) / 1000f, c.keAlpha, light(fx.pos()));
		}
		VertexConsumer buffer = consumers.getBuffer(RenderTypes.debugFilledBox());
		for (Fx fx : ACTIVE) {
			if (fx.robo() == null) continue;
			float x = (float) (fx.pos().x - camera.x), y = (float) (fx.pos().y - camera.y), z = (float) (fx.pos().z - camera.z);
			Matrix4f matrix = new Matrix4f(base).translate(x, y, z);
			fx.robo().lights(new RoboScene.Out() {
				@Override
				public void color(float px, float py, float pz, int argb) {
					buffer.addVertex(matrix, px, py, pz).setColor(argb);
				}

				@Override
				public void skin(boolean cape, float px, float py, float pz, float u, float v, int argb, boolean glowing) {}
			}, (now - fx.start()) / 1000f, x, y, z, Math.round(c.keCount), c.keGlow, c.keAlpha);
		}
	}

	/** Как у робота: сначала все тела, потом все тарелки и лучи. */
	private static void drawUfo(MultiBufferSource consumers, Matrix4f base, Vec3 camera, long now) {
		Config c = Config.INSTANCE;
		for (Fx fx : ACTIVE) {
			if (fx.ufo() == null) continue;
			Matrix4f matrix = new Matrix4f(base).translate((float) (fx.pos().x - camera.x),
					(float) (fx.pos().y - camera.y), (float) (fx.pos().z - camera.z));
			float seconds = (now - fx.start()) / 1000f;
			KillBody.scene(consumers, matrix, fx.gear(), out -> fx.ufo().body(out, seconds, c.keAlpha), light(fx.pos()));
		}
		VertexConsumer buffer = consumers.getBuffer(RenderTypes.debugFilledBox());
		for (Fx fx : ACTIVE) {
			if (fx.ufo() == null) continue;
			fx.ufo().beamColor = c.keUfoColor;
			float x = (float) (fx.pos().x - camera.x), y = (float) (fx.pos().y - camera.y), z = (float) (fx.pos().z - camera.z);
			Matrix4f matrix = new Matrix4f(base).translate(x, y, z);
			fx.ufo().lights(new RoboScene.Out() {
				@Override
				public void color(float px, float py, float pz, int argb) {
					buffer.addVertex(matrix, px, py, pz).setColor(argb);
				}

				@Override
				public void skin(boolean cape, float px, float py, float pz, float u, float v, int argb, boolean glowing) {}
			}, (now - fx.start()) / 1000f, x, y, z, Math.round(c.keCount), c.keGlow, c.keAlpha);
		}
	}

	private static void drawStage(MultiBufferSource consumers, Matrix4f base, Vec3 camera, long now) {
		Config c = Config.INSTANCE;
		for (Fx fx : ACTIVE) {
			if (fx.stage() == null) continue;
			Matrix4f matrix = new Matrix4f(base).translate((float) (fx.pos().x - camera.x),
					(float) (fx.pos().y - camera.y), (float) (fx.pos().z - camera.z));
			float seconds = (now - fx.start()) / 1000f;
			KillBody.scene(consumers, matrix, fx.gear(), out -> fx.stage().body(out, seconds, c.keAlpha), light(fx.pos()));
		}
		VertexConsumer buffer = consumers.getBuffer(RenderTypes.debugFilledBox());
		for (Fx fx : ACTIVE) {
			if (fx.stage() == null) continue;
			float x = (float) (fx.pos().x - camera.x), y = (float) (fx.pos().y - camera.y), z = (float) (fx.pos().z - camera.z);
			Matrix4f matrix = new Matrix4f(base).translate(x, y, z);
			fx.stage().lights(new RoboScene.Out() {
				@Override
				public void color(float px, float py, float pz, int argb) {
					buffer.addVertex(matrix, px, py, pz).setColor(argb);
				}

				@Override
				public void skin(boolean cape, float px, float py, float pz, float u, float v, int argb, boolean glowing) {}
			}, (now - fx.start()) / 1000f, x, y, z, Math.round(c.keCount), c.keGlow, c.keAlpha);
		}
	}

	/** base — матрица до сдвига на камеру. */
	public static void draw(VertexConsumer buffer, Matrix4f base, Vec3 camera) {
		// Robo Laser целиком рисуется в drawBodies: луч должен ложиться поверх скина
		if (ACTIVE.isEmpty() || Config.INSTANCE.keStyle == KillShapes.FALL || Config.INSTANCE.keStyle == KillShapes.ROBO
				|| Config.INSTANCE.keStyle >= KillShapes.UFO) return;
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
		if (c.keStyle >= KillShapes.GHOST && c.keStyle < KillShapes.FALL && c.keGhost == KillShapes.COSMIC) {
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
