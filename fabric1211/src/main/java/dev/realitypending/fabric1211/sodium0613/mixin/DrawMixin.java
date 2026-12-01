package dev.realitypending.fabric1211.sodium0613.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.realitypending.fabric1211.sodium0613.SodiumRuntime;
import net.caffeinemc.mods.sodium.client.gl.device.CommandList;
import net.caffeinemc.mods.sodium.client.gl.device.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderListIterable;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DefaultChunkRenderer.class, remap = false)
abstract class DrawMixin {
    @WrapMethod(method = "render")
    private void rp$pass(ChunkRenderMatrices matrices, CommandList commands, ChunkRenderListIterable lists,
                         TerrainRenderPass pass, CameraTransform camera, Operation<Void> original) {
        SodiumRuntime.PassState state = SodiumRuntime.beginPass();
        try { original.call(matrices, commands, lists, pass, camera); }
        finally { SodiumRuntime.endPass(state); }
    }

    @WrapOperation(method = "fillCommandBuffer", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/DefaultChunkRenderer;addNonIndexedDrawCommands(Lnet/caffeinemc/mods/sodium/client/gl/device/MultiDrawBatch;JI)V"))
    private static void rp$solid(MultiDrawBatch batch, long mesh, int mask, Operation<Void> original,
                                 @Local(argsOnly = true) RenderRegion region, @Local(ordinal = 3) int slot) {
        int before = batch.size;
        original.call(batch, mesh, mask);
        if (batch.size > before) SodiumRuntime.submitted(region, slot);
    }

    @WrapOperation(method = "fillCommandBuffer", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/DefaultChunkRenderer;addIndexedDrawCommands(Lnet/caffeinemc/mods/sodium/client/gl/device/MultiDrawBatch;JI)V"))
    private static void rp$transparent(MultiDrawBatch batch, long mesh, int mask, Operation<Void> original,
                                       @Local(argsOnly = true) RenderRegion region, @Local(ordinal = 3) int slot) {
        int before = batch.size;
        original.call(batch, mesh, mask);
        if (batch.size > before) SodiumRuntime.submitted(region, slot);
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/DefaultChunkRenderer;executeDrawBatch(Lnet/caffeinemc/mods/sodium/client/gl/device/CommandList;Lnet/caffeinemc/mods/sodium/client/gl/tessellation/GlTessellation;Lnet/caffeinemc/mods/sodium/client/gl/device/MultiDrawBatch;)V"))
    private void rp$bind(CallbackInfo ci, @Local RenderRegion region) { SodiumRuntime.bindRegion(region); }
}
