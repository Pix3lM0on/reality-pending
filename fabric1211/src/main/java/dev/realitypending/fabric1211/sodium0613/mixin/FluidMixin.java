package dev.realitypending.fabric1211.sodium0613.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.realitypending.fabric1211.sodium0613.EmissionContext;
import net.caffeinemc.mods.sodium.client.model.quad.ModelQuadView;
import net.caffeinemc.mods.sodium.client.model.color.ColorProvider;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.buffers.ChunkModelBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.TranslucentGeometryCollector;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.builder.ChunkMeshBufferBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.minecraft.block.BlockState;
import net.minecraft.client.texture.Sprite;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DefaultFluidRenderer.class, remap = false)
abstract class FluidMixin {
    @Unique private int rp$x, rp$y, rp$z;
    @Inject(method = "render", at = @At("HEAD"))
    private void rp$owner(LevelSlice slice, BlockState state, FluidState fluid, BlockPos world, BlockPos local,
                          TranslucentGeometryCollector collector, ChunkModelBuilder builder, Material material,
                          ColorProvider<FluidState> colorProvider, Sprite[] sprites, CallbackInfo ci) {
        rp$x = world.getX(); rp$y = world.getY(); rp$z = world.getZ();
    }

    @WrapOperation(method = "writeQuad", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/builder/ChunkMeshBufferBuilder;push([Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexEncoder$Vertex;Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/material/Material;)V"))
    private void rp$quad(ChunkMeshBufferBuilder buffer, ChunkVertexEncoder.Vertex[] vertices, Material material,
                         Operation<Void> original, @Local(argsOnly = true) ModelQuadView quad) {
        EmissionContext context = EmissionContext.LOCAL.get();
        int previous = context.word;
        try {
            context.word = context.catalog == null ? 0 : context.catalog.word(rp$x, rp$y, rp$z, false,
                    quad.getSprite(), material.pass, true, vertices);
            context.word = context.tag(context.word);
            original.call(buffer, vertices, material);
        } finally { context.word = previous; }
    }
}
