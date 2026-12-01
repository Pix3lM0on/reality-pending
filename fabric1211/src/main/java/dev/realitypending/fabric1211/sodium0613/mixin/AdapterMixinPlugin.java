package dev.realitypending.fabric1211.sodium0613.mixin;

import dev.realitypending.fabric1211.sodium0613.BackendProfile;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import java.util.List;
import java.util.Set;

/** Does not resolve a single Sodium class while deciding whether the optional adapter can apply. */
public final class AdapterMixinPlugin implements IMixinConfigPlugin {
    @Override public void onLoad(String mixinPackage) { }
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String target, String mixin) {
        FabricLoader loader = FabricLoader.getInstance();
        return BackendProfile.matches(version(loader, "minecraft"), version(loader, "sodium"), loader.isModLoaded("iris"))
                && !loader.isModLoaded("chunksfadein") && !loader.isModLoaded("chunks_fade_in");
    }
    public static boolean supported() {
        return new AdapterMixinPlugin().shouldApplyMixin("", "");
    }
    private static String version(FabricLoader loader, String id) {
        return loader.getModContainer(id).map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("absent");
    }
    @Override public void acceptTargets(Set<String> mine, Set<String> others) { }
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) { }
    @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) { }
}
