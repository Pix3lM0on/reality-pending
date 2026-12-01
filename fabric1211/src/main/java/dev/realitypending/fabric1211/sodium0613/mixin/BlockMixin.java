package dev.realitypending.fabric1211.sodium0613.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.realitypending.fabric1211.sodium0613.EmissionContext;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.builder.ChunkMeshBufferBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import net.caffeinemc.mods.sodium.client.render.frapi.render.AbstractBlockRenderContext;
import net.minecraft.client.texture.Sprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BlockRenderer.class, remap = false)
abstract class BlockMixin extends AbstractBlockRenderContext {
    @WrapOperation(method = "bufferQuad", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/builder/ChunkMeshBufferBuilder;push([Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexEncoder$Vertex;I)V"))
    private void rp$quad(ChunkMeshBufferBuilder buffer, ChunkVertexEncoder.Vertex[] vertices, int material,
                         Operation<Void> original, @Local Sprite sprite, @Local(ordinal = 0) TerrainRenderPass pass) {
        EmissionContext context = EmissionContext.LOCAL.get();
        int previous = context.word;
        try {
            context.word = context.catalog == null ? 0 : context.catalog.word(pos.getX(), pos.getY(), pos.getZ(),
                    state.isAir(), sprite, pass, false, vertices);
            context.word = context.tag(context.word);
            original.call(buffer, vertices, material);
        } finally { context.word = previous; }
    }
}
