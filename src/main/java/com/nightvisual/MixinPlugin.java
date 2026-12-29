package com.nightvisual;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** Sodium переписывает отрисовку чанков: вместе с ним у Chunk Animator свои миксины. */
public class MixinPlugin implements IMixinConfigPlugin {
	@Override
	public boolean shouldApplyMixin(String target, String mixin) {
		boolean sodium = FabricLoader.getInstance().isModLoaded("sodium");
		if (mixin.endsWith("ChunkAnimatorMixin")) return !sodium;
		return sodium || !mixin.contains(".Sodium");
	}

	@Override public void onLoad(String mixinPackage) {}
	@Override public String getRefMapperConfig() { return null; }
	@Override public void acceptTargets(Set<String> mine, Set<String> others) {}
	@Override public List<String> getMixins() { return null; }
	@Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
	@Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
