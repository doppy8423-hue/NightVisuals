package com.nightvisual;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

/** Ставит тяжёлые настройки самой игры на минимум и помнит, что было, чтобы вернуть. */
final class Boost {
	static void apply() {
		Options o = Minecraft.getInstance().options;
		java.util.Map<String, Float> old = Config.INSTANCE.sizes;
		// повторное нажатие не должно затереть запомненные значения
		if (!old.containsKey("boost.render")) {
			old.put("boost.render", (float) o.renderDistance().get());
			old.put("boost.simulation", (float) o.simulationDistance().get());
			old.put("boost.entities", o.entityDistanceScaling().get().floatValue());
			old.put("boost.blend", (float) o.biomeBlendRadius().get());
			old.put("boost.vsync", o.enableVsync().get() ? 1f : 0f);
			old.put("boost.shadows", o.entityShadows().get() ? 1f : 0f);
			old.put("boost.ao", o.ambientOcclusion().get() ? 1f : 0f);
		}
		o.renderDistance().set(Math.min(8, o.renderDistance().get()));
		o.simulationDistance().set(5);
		o.entityDistanceScaling().set(0.5);
		o.biomeBlendRadius().set(0);
		o.enableVsync().set(false);
		o.entityShadows().set(false);
		o.ambientOcclusion().set(false);
		save(o);
		Tools.note("Boost", true);
	}

	static void restore() {
		Options o = Minecraft.getInstance().options;
		java.util.Map<String, Float> old = Config.INSTANCE.sizes;
		if (!old.containsKey("boost.render")) return;
		o.renderDistance().set(Math.round(old.remove("boost.render")));
		o.simulationDistance().set(Math.round(old.remove("boost.simulation")));
		o.entityDistanceScaling().set((double) old.remove("boost.entities"));
		o.biomeBlendRadius().set(Math.round(old.remove("boost.blend")));
		o.enableVsync().set(old.remove("boost.vsync") > 0);
		o.entityShadows().set(old.remove("boost.shadows") > 0);
		o.ambientOcclusion().set(old.remove("boost.ao") > 0);
		save(o);
		Tools.note("Boost", false);
	}

	private static void save(Options o) {
		o.save();
		Config.INSTANCE.save();
	}
}
