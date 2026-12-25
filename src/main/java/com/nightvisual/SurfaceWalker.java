package com.nightvisual;

/**
 * Ведёт линию по поверхности блоков от центра круга: по полу, вверх по стене,
 * вниз с края. Ничего не знает о Minecraft, кроме вопроса «занята ли точка».
 */
final class SurfaceWalker {
	interface Solid {
		boolean at(double x, double y, double z);
	}

	/** Шаг вдоль поверхности, шестнадцатая блока. */
	static final float STEP = 0.0625f;
	private static final double E = 0.01, DROP = 3;

	/**
	 * Точки пути через каждый STEP: x, y, z (от начала) и нормаль поверхности.
	 * Путь короче нужного, если поверхность кончилась: в воздух он не выходит.
	 */
	static float[] walk(Solid world, double sx, double sy, double sz, double angle, double length) {
		double dx = Math.cos(angle), dz = Math.sin(angle);
		double x = sx, y = sy, z = sz;
		int wx = 0, wz = 0; // нормаль стены
		int mode = 0; // 0 пол, 1 вверх, -1 вниз
		int count = (int) Math.ceil(length / STEP) + 1;
		float[] out = new float[count * 6];
		int n = 0;
		put(out, n++, 0, 0, 0, 0, 1, 0);
		while (n < count) {
			if (mode == 0) {
				double nx = x + dx * STEP, nz = z + dz * STEP;
				if (world.at(nx, y + E, nz)) { // впереди стена
					boolean bx = world.at(nx, y + E, z), bz = world.at(x, y + E, nz);
					boolean useX = bx && (!bz || Math.abs(dx) >= Math.abs(dz)) || !bx && !bz && Math.abs(dx) >= Math.abs(dz);
					wx = useX ? -sign(dx) : 0;
					wz = useX ? 0 : -sign(dz);
					// придвигаемся вплотную к стене
					double t = edge(world, x, y + E, z, nx, nz, false);
					x += (nx - x) * t;
					z += (nz - z) * t;
					mode = 1;
					double rest = STEP * (1 - t); // остаток шага идёт уже по стене
					if (world.at(x, y + rest + E, z)) break;
					y += rest;
				} else if (!world.at(nx, y - E, nz)) { // край блока
					boolean ax = !world.at(nx, y - E, z), az = !world.at(x, y - E, nz);
					boolean useX = ax && (!az || Math.abs(dx) >= Math.abs(dz)) || !ax && !az && Math.abs(dx) >= Math.abs(dz);
					wx = useX ? sign(dx) : 0;
					wz = useX ? 0 : sign(dz);
					double t = Math.min(1, edge(world, x, y - E, z, nx, nz, true) + 0.02);
					x += (nx - x) * t;
					z += (nz - z) * t;
					mode = -1;
					y -= STEP * (1 - t); // остаток шага свешивается вниз
				} else {
					x = nx;
					z = nz;
				}
			} else if (mode == 1) {
				if (world.at(x, y + STEP, z)) break; // потолок
				double before = y;
				y += STEP;
				if (!world.at(x - wx * E, y + E, z - wz * E)) { // стена кончилась: выходим на верх
					double top = level(world, x - wx * E, z - wz * E, before, y);
					double over = Math.max(E * 2, y - top);
					y = top;
					x -= wx * over;
					z -= wz * over;
					mode = 0;
				}
			} else {
				double next = y - STEP;
				if (sy - next > DROP) break;
				if (world.at(x, next - E, z)) { // внизу пол
					double floor = level(world, x, z, next - E, y);
					double over = Math.max(E, floor - next);
					y = floor;
					x += wx * over;
					z += wz * over;
					mode = 0;
				} else if (world.at(x - wx * E * 2, next + E, z - wz * E * 2)) {
					y = next;
				} else {
					break; // под краем пусто: дальше не летим
				}
			}
			put(out, n++, x - sx, y - sy, z - sz, mode == 0 ? 0 : wx, mode == 0 ? 1 : 0, mode == 0 ? 0 : wz);
		}
		return java.util.Arrays.copyOf(out, n * 6);
	}

	/** Доля шага, где меняется «занято»: ищем делением пополам. */
	private static double edge(Solid world, double x, double y, double z, double nx, double nz, boolean from) {
		double low = 0, high = 1;
		for (int i = 0; i < 8; i++) {
			double mid = (low + high) / 2;
			if (world.at(x + (nx - x) * mid, y, z + (nz - z) * mid) == from) low = mid;
			else high = mid;
		}
		return from ? high : low;
	}

	/** Высота поверхности между занятой точкой low и свободной high. */
	private static double level(Solid world, double x, double z, double low, double high) {
		for (int i = 0; i < 8; i++) {
			double mid = (low + high) / 2;
			if (world.at(x, mid, z)) low = mid;
			else high = mid;
		}
		return high;
	}

	private static int sign(double v) {
		return v >= 0 ? 1 : -1;
	}

	private static void put(float[] out, int i, double x, double y, double z, double nx, double ny, double nz) {
		int at = i * 6;
		out[at] = (float) x;
		out[at + 1] = (float) y;
		out[at + 2] = (float) z;
		out[at + 3] = (float) nx;
		out[at + 4] = (float) ny;
		out[at + 5] = (float) nz;
	}
}
