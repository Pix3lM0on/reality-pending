package dev.realitypending.fabric1211.sodium0613.mixin;

import dev.realitypending.fabric1211.sodium0613.*;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.ArrayList;
import java.util.Collection;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.caffeinemc.mods.sodium.client.gl.device.CommandList;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegionManager;

@Mixin(value = RenderSectionManager.class, remap = false)
abstract class ManagerMixin {
    @Redirect(method = "<init>", at = @At(value = "FIELD", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkMeshFormats;COMPACT:Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexType;"), require = 2)
    private ChunkVertexType rp$format() { return AdapterGate.select(ChunkMeshFormats.COMPACT); }

    @WrapOperation(method = "processChunkBuildResults", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/region/RenderRegionManager;uploadResults(Lnet/caffeinemc/mods/sodium/client/gl/device/CommandList;Ljava/util/Collection;)V"))
    private void rp$accepted(RenderRegionManager manager, CommandList commands, Collection<BuilderTaskOutput> results, Operation<Void> original) {
        // This is the already-filtered collection. Sort-only results must not replace the search layout.
        for (BuilderTaskOutput result : results) if (result instanceof ChunkBuildOutput) {
            ((SectionLayoutAccess) result.render).rp$layout(((EpochTagged) result).rp$layout());
        }
        original.call(manager, commands, results);
    }

    @Inject(method = "processChunkBuildResults", at = @At("HEAD"))
    private void rp$stale(ArrayList<BuilderTaskOutput> results, CallbackInfoReturnable<Boolean> ci) {
        results.removeIf(result -> {
            if (!(result instanceof ChunkBuildOutput) || ((EpochTagged) result).rp$epoch() == SodiumRuntime.generation()) return false;
            result.destroy();
            // This is a resource-generation recovery rebuild, never an animation-phase rebuild.
            ((RenderSectionManager) (Object) this).scheduleRebuild(result.render.getChunkX(), result.render.getChunkY(), result.render.getChunkZ(), false);
            return true;
        });
    }
}
