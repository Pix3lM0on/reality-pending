package dev.realitypending.fabric1211.sodium0613;

import dev.realitypending.core.PlayerAnchor;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;

/** Loaded only for the exact supported backend. Ordinary Fabric never resolves Sodium classes. */
public final class SodiumClientHooks {
    private SodiumClientHooks() { }
    public static void register() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> SodiumRuntime.connect());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> SodiumRuntime.disconnect());
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, world) -> SodiumRuntime.cancel());
        ClientChunkEvents.CHUNK_LOAD.register((world, chunk) -> SodiumRuntime.received(
                world.getRegistryKey().getValue().toString(), chunk.getPos().x, chunk.getPos().z));
        ClientChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> SodiumRuntime.unloaded(
                world.getRegistryKey().getValue().toString(), chunk.getPos().x, chunk.getPos().z));
        WorldRenderEvents.START.register(context -> {
            var client = MinecraftClient.getInstance();
            if (client.player != null) {
                SodiumRuntime.frame(new PlayerAnchor(client.player.getX(), client.player.getY(), client.player.getZ()));
            } else {
                var camera = context.camera().getPos();
                SodiumRuntime.frame(new PlayerAnchor(camera.x, camera.y, camera.z));
            }
        });
    }
}
