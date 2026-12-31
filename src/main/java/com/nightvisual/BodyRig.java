package com.nightvisual;

import java.util.ArrayList;
import java.util.List;

/**
 * Фигура игрока для эффекта «Падение на колени»: считает, где какой кусок скина
 * и брони в каждый момент. Ничего не знает о Minecraft.
 */
final class BodyRig {
	/** Четырёхугольник: tex — чья картинка, p — четыре раза x, y, z, u, v. */
	record Quad(int tex, float[] p, float shade) {}

	static final int SKIN = 0, HELMET = 1, CHEST = 2, LEGGINGS = 3, BOOTS = 4, HAND = 5;

	/** Что надето и как лежит. */
	record Kit(boolean slim, boolean helmet, boolean chest, boolean leggings, boolean boots, boolean hand, boolean headOff) {}

	/** Сколько секунд падает и лежит, и сколько длится всё вместе с уходом под землю. */
	static final float FALL_TIME = 3.7f, LENGTH = 4.9f;
	/** Когда колени и лицо касаются земли (секунды). */
	static final float DROP = 0.5f, KNEES_HIT = 1.2f, FACE_HIT = 2.7f;

	// пиксель модели игрока в блоках
	private static final float PX = 0.9375f / 16;
	private static final float KNEE = 6, HIP = 12, NECK = 24;

	private final List<Quad> quads = new ArrayList<>();
	private final float size, gx, gz;
	// поза в этот момент
	private float kneel, fall, seconds, side, sink, bob;
	private boolean headOff;
	/** «Вырывается»: 0 — стоит спокойно, 1 — в полную силу; time — секунды эффекта. */
	private float struggle, time;

	private BodyRig(float yaw, float size) {
		this.size = size;
		gx = (float) Math.cos(yaw);
		gz = (float) Math.sin(yaw);
	}

	/**
	 * @param seconds возраст в секундах, yaw — куда смотрел (радианы),
	 * @param side в какую сторону отлетает голова (-1 или 1)
	 * @return точки относительно ног убитого
	 */
	static List<Quad> build(Kit kit, float seconds, float yaw, float size, float side) {
		BodyRig rig = new BodyRig(yaw, size);
		rig.seconds = seconds;
		rig.side = side;
		rig.headOff = kit.headOff();
		// сначала стоит и пошатывается, потом падает на колени всё быстрее
		float k = Math.max(0, Math.min(1, (seconds - DROP) / (KNEES_HIT - DROP)));
		rig.kneel = k * k;
		float stagger = seconds < KNEES_HIT ? (float) Math.sin(seconds / KNEES_HIT * Math.PI * 3) * 0.09f * (1 - k) : 0;
		rig.bob = bounce(seconds - KNEES_HIT, 0.24f) * 0.9f;
		// на коленях чуть отклоняется назад, потом валится лицом вниз
		float f = Math.max(0, Math.min(1, (seconds - 2.05f) / (FACE_HIT - 2.05f)));
		float sway = seconds > KNEES_HIT && seconds < 2.2f
				? (float) Math.sin((seconds - KNEES_HIT) / (2.2f - KNEES_HIT) * Math.PI * 2) * 0.07f : 0;
		rig.fall = f * f * 1.53f + stagger + sway * (1 - f) - bounce(seconds - FACE_HIT, 0.24f) * 0.13f;
		// полежал — и проваливается под землю: всё, что ниже пола, игра сама не показывает
		rig.sink = smooth((seconds - FALL_TIME) / (LENGTH - FALL_TIME)) * 0.8f * size;
		rig.body(kit);
		return rig.quads;
	}

	/** Стоящая фигура, которая вскидывает руки, брыкается и мотает головой. */
	static List<Quad> struggle(Kit kit, float time, float amount, float yaw, float size) {
		BodyRig rig = new BodyRig(yaw, size);
		rig.struggle = Math.max(0, Math.min(1, amount));
		rig.time = time;
		rig.body(kit);
		return rig.quads;
	}

	private static float wave(float time, float speed, float phase) {
		return (float) Math.sin(time * speed + phase);
	}

	/** Корпус с руками и головой дёргается из стороны в сторону вокруг пояса. */
	private float[] jerk(float x, float y, float z) {
		float lean = wave(time, 8, 0) * 0.16f * struggle, twist = wave(time, 6, 1.3f) * 0.4f * struggle;
		float cos = (float) Math.cos(twist), sin = (float) Math.sin(twist);
		float nx = x * cos - z * sin, nz = x * sin + z * cos;
		float c = (float) Math.cos(lean), s = (float) Math.sin(lean), dy = y - HIP;
		return new float[]{nx * c + dy * s, HIP - nx * s + dy * c, nz};
	}

	private static float smooth(float t) {
		t = Math.max(0, Math.min(1, t));
		return t * t * (3 - 2 * t);
	}

	/** Один короткий отскок: 0 → 1 → 0 за время length после удара. */
	private static float bounce(float t, float length) {
		return t <= 0 || t >= length ? 0 : (float) Math.sin(t / length * Math.PI);
	}

	/** Как двигается часть тела. */
	private interface Bone {
		float[] move(float x, float y, float z);
	}

	/** Поворот в плоскости «вверх-вперёд» вокруг точки (py, 0): плюс — наклон вперёд. */
	private static float[] tilt(float x, float y, float z, float py, float angle) {
		float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
		float dy = y - py;
		return new float[]{x, py + dy * cos - z * sin, dy * sin + z * cos};
	}

	private float kneeHeight() {
		return KNEE - 3.7f * kneel + bob;
	}

	/** Всё, что выше колен: садится вместе с ними и потом падает вперёд. */
	private float[] upper(float x, float y, float z) {
		float drop = KNEE - kneeHeight();
		return tilt(x, y - drop, z, kneeHeight(), fall);
	}

	/** Голень уходит назад и ложится на землю. */
	private float[] shin(float x, float y, float z) {
		float drop = KNEE - kneeHeight();
		return tilt(x, y - drop, z, kneeHeight(), kneel * 1.5708f);
	}

	private Bone arm(float shoulder, float outward) {
		return (x, y, z) -> {
			if (struggle > 0) {
				// руки вскинуты вверх и молотят воздух, каждая в своём ритме
				float a = outward * (0.25f + 0.35f * wave(time, 13, outward)) * struggle;
				float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
				float dx = x - shoulder, dy = y - 22;
				float[] p = tilt(shoulder + dx * cos - dy * sin, 22 + dx * sin + dy * cos, z, 22,
						-(2.8f + 0.45f * wave(time, 11, outward * 1.6f)) * struggle);
				p = upper(p[0], p[1], p[2]);
				return jerk(p[0], p[1], p[2]);
			}
			// руки повисают и чуть расходятся
			float down = Math.max(0, Math.min(1, fall / 1.53f));
			float a = outward * (0.12f * kneel + 0.2f * down);
			float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
			float dx = x - shoulder, dy = y - 22;
			float nx = shoulder + dx * cos - dy * sin, ny = 22 + dx * sin + dy * cos;
			float[] p = tilt(nx, ny, z, 22, -0.25f * kneel * (1 - down)
					// падая, пытается подставить руки, потом они ложатся вдоль тела
					- 0.7f * (float) Math.sin(down * Math.PI) - 0.1f * bob);
			return upper(p[0], p[1], p[2]);
		};
	}

	/** Голова: пока не слетела — на шее, потом летит по дуге и остаётся лежать. */
	private float[] head(float x, float y, float z) {
		if (struggle > 0) {
			// голова запрокинута и мотается
			float turn = wave(time, 10, 0.5f) * 0.55f * struggle;
			float cos = (float) Math.cos(turn), sin = (float) Math.sin(turn);
			float[] p = tilt(x * cos - z * sin, y, x * sin + z * cos, NECK, -0.3f * struggle);
			return jerk(p[0], p[1], p[2]);
		}
		float leave = KNEES_HIT + 0.1f;
		if (!headOff || seconds < leave) return upper(x, y, z);
		float t = seconds - leave;
		float start = (NECK + 4 - 3.7f) * PX;
		float up = 2.1f, gravity = 9, ground = 4 * PX;
		float land = (up + (float) Math.sqrt(up * up + 2 * gravity * (start - ground))) / gravity;
		float flight = Math.min(t, land);
		float height = Math.max(ground, start + up * flight - gravity / 2 * flight * flight) / PX
				+ bounce(t - land, 0.26f) * 2.6f + bounce(t - land - 0.26f, 0.16f);
		float away = side * (1.25f * flight + 0.18f * smooth((t - land) / 0.4f)) / PX;
		// в полёте крутится и останавливается ровно на грани
		float spin = (float) (Math.PI * 2) * Math.min(1, t / land) * -side;
		float cos = (float) Math.cos(spin), sin = (float) Math.sin(spin);
		float dx = x, dy = y - (NECK + 4);
		return new float[]{away + dx * cos - dy * sin, height + dx * sin + dy * cos, z};
	}

	private void body(Kit kit) {
		Bone head = this::head, shin = this::shin;
		Bone torso = struggle > 0 ? this::jerk : this::upper;
		float armWide = kit.slim() ? 3 : 4;
		Bone right = arm(-4, -1), left = arm(4, 1);

		// кожа и второй слой одежды
		part(SKIN, 64, head, -4, 24, -4, 8, 8, 8, 0, 0, 0, 8, 0, false);
		part(SKIN, 64, head, -4, 24, -4, 8, 8, 8, 32, 0, 0, 8, 0.5f, false);
		part(SKIN, 64, torso, -4, 12, -2, 8, 12, 4, 16, 16, 0, 12, 0, false);
		part(SKIN, 64, torso, -4, 12, -2, 8, 12, 4, 16, 32, 0, 12, 0.25f, false);
		part(SKIN, 64, right, -4 - armWide, 12, -2, armWide, 12, 4, 40, 16, 0, 12, 0, false);
		part(SKIN, 64, right, -4 - armWide, 12, -2, armWide, 12, 4, 40, 32, 0, 12, 0.25f, false);
		part(SKIN, 64, left, 4, 12, -2, armWide, 12, 4, 32, 48, 0, 12, 0, false);
		part(SKIN, 64, left, 4, 12, -2, armWide, 12, 4, 48, 48, 0, 12, 0.25f, false);
		legs(SKIN, 64, -4, 0, 16, 0, false);
		legs(SKIN, 64, -4, 0, 32, 0.25f, false);
		legs(SKIN, 64, 0, 16, 48, 0, false);
		legs(SKIN, 64, 0, 0, 48, 0.25f, false);

		// броня: текстуры 64x32, левая сторона — зеркало правой
		if (kit.helmet()) part(HELMET, 32, head, -4, 24, -4, 8, 8, 8, 0, 0, 0, 8, 1, false);
		if (kit.chest()) {
			part(CHEST, 32, torso, -4, 12, -2, 8, 12, 4, 16, 16, 0, 12, 1.01f, false);
			part(CHEST, 32, right, -8, 12, -2, 4, 12, 4, 40, 16, 0, 12, 0.9f, false);
			part(CHEST, 32, left, 4, 12, -2, 4, 12, 4, 40, 16, 0, 12, 0.9f, true);
		}
		if (kit.leggings()) {
			part(LEGGINGS, 32, torso, -4, 12, -2, 8, 12, 4, 16, 16, 0, 12, 0.5f, false);
			legs(LEGGINGS, 32, -4, 0, 16, 0.5f, false);
			legs(LEGGINGS, 32, 0, 0, 16, 0.5f, true);
		}
		if (kit.boots()) {
			legs(BOOTS, 32, -4, 0, 16, 1, false);
			legs(BOOTS, 32, 0, 0, 16, 1, true);
		}
		if (kit.hand()) item(right, -4 - armWide / 2);
	}

	/** Нога из двух половин: бедро остаётся на колене, голень ложится назад. */
	private void legs(int tex, int high, float x, int u, int v, float grow, boolean mirror) {
		Bone thigh = this::upper, shin = this::shin;
		if (struggle > 0) {
			// ноги брыкаются по очереди
			float kick = wave(time, 9, x < 0 ? 0 : (float) Math.PI) * 0.55f * struggle;
			thigh = shin = (px, py, pz) -> tilt(px, py, pz, HIP, kick);
		}
		part(tex, high, thigh, x, KNEE, -2, 4, 6, 4, u, v, 0, 12, grow, mirror);
		part(tex, high, shin, x, 0, -2, 4, 6, 4, u, v, 6, 12, grow, mirror);
	}

	/**
	 * Коробка с развёрткой скина.
	 * @param skip сколько пикселей картинки пропустить сверху, full — высота всей конечности
	 */
	private void part(int tex, int texHigh, Bone bone, float x, float y, float z, float w, float h, float d,
			int u, int v, int skip, int full, float grow, boolean mirror) {
		float x1 = x - grow, x2 = x + w + grow, y1 = y - grow, y2 = y + h + grow, z1 = z - grow, z2 = z + d + grow;
		float top = v + d + skip, bottom = top + h;
		// стороны: вид спереди, сзади, справа и слева от игрока
		float sideA = u, front = u + d, sideB = u + d + w, back = u + d * 2 + w;
		float rightU = mirror ? sideB : sideA, leftU = mirror ? sideA : sideB;
		face(tex, texHigh, bone, mirror, 0.95f, front, top, front + w, bottom,
				x1, y2, z2, x2, y2, z2, x2, y1, z2, x1, y1, z2);
		face(tex, texHigh, bone, mirror, 0.8f, back, top, back + w, bottom,
				x2, y2, z1, x1, y2, z1, x1, y1, z1, x2, y1, z1);
		face(tex, texHigh, bone, mirror, 0.78f, rightU, top, rightU + d, bottom,
				x1, y2, z1, x1, y2, z2, x1, y1, z2, x1, y1, z1);
		face(tex, texHigh, bone, mirror, 0.78f, leftU, top, leftU + d, bottom,
				x2, y2, z2, x2, y2, z1, x2, y1, z1, x2, y1, z2);
		face(tex, texHigh, bone, mirror, 1, front, v, front + w, v + d,
				x1, y2, z1, x2, y2, z1, x2, y2, z2, x1, y2, z2);
		face(tex, texHigh, bone, mirror, 0.6f, front + w, v, front + w * 2, v + d,
				x1, y1, z2, x2, y1, z2, x2, y1, z1, x1, y1, z1);
	}

	private void face(int tex, int texHigh, Bone bone, boolean mirror, float shade, float u1, float v1, float u2, float v2,
			float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
			float dx, float dy, float dz) {
		if (mirror) {
			float swap = u1;
			u1 = u2;
			u2 = swap;
		}
		float[] p = new float[20];
		put(p, 0, bone.move(ax, ay, az), u1 / 64, v1 / texHigh);
		put(p, 1, bone.move(bx, by, bz), u2 / 64, v1 / texHigh);
		put(p, 2, bone.move(cx, cy, cz), u2 / 64, v2 / texHigh);
		put(p, 3, bone.move(dx, dy, dz), u1 / 64, v2 / texHigh);
		quads.add(new Quad(tex, p, shade));
	}

	/** Меч или инструмент: плоская картинка предмета в правой руке. */
	private void item(Bone arm, float x) {
		float s = 13, z0 = -0.15f * s, y0 = 13 - 0.15f * s;
		// несколько слоёв картинки рядом дают толщину, как у настоящего предмета
		for (int layer = -2; layer <= 2; layer++) {
			float at = x + layer * 0.22f;
			float[] p = new float[20];
			put(p, 0, arm.move(at, y0 + s, z0), 0, 0);
			put(p, 1, arm.move(at, y0 + s, z0 + s), 1, 0);
			put(p, 2, arm.move(at, y0, z0 + s), 1, 1);
			put(p, 3, arm.move(at, y0, z0), 0, 1);
			quads.add(new Quad(HAND, p, Math.abs(layer) == 2 ? 1 : 0.7f));
		}
	}

	/** Из пикселей модели в блоки, с поворотом по взгляду; под землю ничего не уходит. */
	private void put(float[] p, int i, float[] at, float u, float v) {
		float x = at[0] * PX * size, y = Math.max(0.005f, at[1] * PX * size), z = at[2] * PX * size;
		p[i * 5] = gx * x - gz * z;
		p[i * 5 + 1] = y - sink;
		p[i * 5 + 2] = gz * x + gx * z;
		p[i * 5 + 3] = u;
		p[i * 5 + 4] = v;
	}
}
