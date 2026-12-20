package com.sbrat.compat;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

import java.util.List;
import java.util.Set;

/**
 * Skips mixins marked {@link OnlyOnMinecraft} for another Minecraft version, so the one jar can carry a mixin for
 * each form of a target that changed between versions.
 */
public final class MixinPlugin implements IMixinConfigPlugin {
	private static final String ONLY_ON = Type.getDescriptor(OnlyOnMinecraft.class);
	private Version minecraft;

	@Override
	public void onLoad(String mixinPackage) {
		minecraft = FabricLoader.getInstance().getModContainer("minecraft").map(m -> m.getMetadata().getVersion()).orElse(null);
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		String predicate = onlyOn(mixinClassName);
		if (predicate == null || minecraft == null) return true;
		try {
			return VersionPredicate.parse(predicate).test(minecraft);
		} catch (Exception e) {
			throw new IllegalStateException("Bad @OnlyOnMinecraft(\"" + predicate + "\") on " + mixinClassName, e);
		}
	}

	private static String onlyOn(String mixinClassName) {
		try {
			ClassNode node = MixinService.getService().getBytecodeProvider().getClassNode(mixinClassName);
			if (node.invisibleAnnotations == null) return null;
			for (AnnotationNode a : node.invisibleAnnotations) {
				if (ONLY_ON.equals(a.desc) && a.values != null && a.values.size() == 2) return (String) a.values.get(1);
			}
			return null;
		} catch (Exception e) {
			throw new IllegalStateException("Couldn't read mixin " + mixinClassName, e);
		}
	}

	@Override public String getRefMapperConfig() { return null; }
	@Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
	@Override public List<String> getMixins() { return null; }
	@Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
	@Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
