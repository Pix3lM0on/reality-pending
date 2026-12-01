package dev.realitypending.fabric1211.sodium0613.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.realitypending.fabric1211.sodium0613.*;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildContext;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.world.cloned.ChunkRenderContext;
import org.joml.Vector3dc;
import net.caffeinemc.mods.sodium.client.util.task.CancellationToken;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ChunkBuilderMeshingTask.class, remap = false)
abstract class MeshingMixin {
    @Unique private LiveCatalog rp$catalog;
    @Unique private int rp$x, rp$y, rp$z;
    @Inject(method = "<init>", at = @At("RETURN"))
    private void rp$snapshot(RenderSection section, int frame, Vector3dc camera, ChunkRenderContext render, CallbackInfo ci) {
        rp$catalog = SodiumRuntime.catalog;
        rp$x = section.getOriginX(); rp$y = section.getOriginY(); rp$z = section.getOriginZ();
    }

    @WrapMethod(method = "execute(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildContext;Lnet/caffeinemc/mods/sodium/client/util/task/CancellationToken;)Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;")
    private ChunkBuildOutput rp$job(ChunkBuildContext build, CancellationToken cancellation, Operation<ChunkBuildOutput> original) {
        EmissionContext context = EmissionContext.LOCAL.get();
        LiveCatalog previousCatalog = context.catalog;
        int previousWord = context.word;
        SearchLayout.Builder previousBuilder = context.builder;
        try {
            context.catalog = rp$catalog; context.word = 0;
            context.builder = previousBuilder == null ? context.scratch : new SearchLayout.Builder();
            context.builder.reset(rp$catalog == null ? null : rp$catalog.metadata, rp$x, rp$y, rp$z);
            ChunkBuildOutput result = original.call(build, cancellation);
            if (result != null) {
                ((EpochTagged) result).rp$epoch(rp$catalog == null ? -1 : rp$catalog.metadata.generation());
                ((EpochTagged) result).rp$layout(context.builder.build());
            }
            return result;
        } finally { context.catalog = previousCatalog; context.word = previousWord; context.builder = previousBuilder; }
    }
}
