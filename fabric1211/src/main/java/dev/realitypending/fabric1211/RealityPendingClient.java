package dev.realitypending.fabric1211;

import dev.realitypending.fabric1211.sodium0613.SodiumClientHooks;
import dev.realitypending.fabric1211.sodium0613.mixin.AdapterMixinPlugin;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The optional backend is loaded lazily, after the exact version/profile gate. */
public final class RealityPendingClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("Reality Pending");

    @Override
    public void onInitializeClient() {
        FabricLoader loader = FabricLoader.getInstance();
        String minecraft = version(loader, "minecraft");
        String sodium = version(loader, "sodium");
        boolean target = AdapterMixinPlugin.supported();
        LOGGER.info("Reality Pending: Minecraft {}, Sodium {}, supported profile {}", minecraft, sodium, target);
        if (target) SodiumClientHooks.register();
    }

    private static String version(FabricLoader loader, String id) {
        return loader.getModContainer(id).map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("absent");
    }
}
