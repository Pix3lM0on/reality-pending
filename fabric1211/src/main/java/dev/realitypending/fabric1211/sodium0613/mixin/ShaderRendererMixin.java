package dev.realitypending.fabric1211.sodium0613.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.realitypending.fabric1211.sodium0613.*;
import net.caffeinemc.mods.sodium.client.gl.shader.GlProgram;
import net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ChunkShaderInterface;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ChunkShaderOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ShaderChunkRenderer.class, remap = false)
abstract class ShaderRendererMixin {
    @WrapMethod(method = "createShader")
    private GlProgram<ChunkShaderInterface> rp$fallback(String path, ChunkShaderOptions options,
                                                       Operation<GlProgram<ChunkShaderInterface>> original) {
        try { return original.call(path, options); }
        catch (RuntimeException failure) {
            if (!AdapterGate.extended) throw failure;
            SodiumRuntime.disable(failure);
            ShaderPatcher.baseline = true;
            try { return original.call(path, options); }
            finally { ShaderPatcher.baseline = false; }
        }
    }
    @Inject(method = "delete", at = @At("HEAD"))
    private void rp$delete(CallbackInfo ci) { SodiumRuntime.rendererDeleted(); }
}
