package dev.realitypending.fabric1211.sodium0613.mixin;

import dev.realitypending.fabric1211.sodium0613.AdapterGate;
import dev.realitypending.fabric1211.sodium0613.ShaderPatcher;
import net.caffeinemc.mods.sodium.client.gl.shader.ShaderLoader;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ShaderLoader.class, remap = false)
abstract class ShaderLoaderMixin {
    @Inject(method = "getShaderSource", at = @At("RETURN"), cancellable = true)
    private static void rp$source(Identifier id, CallbackInfoReturnable<String> ci) {
        if (AdapterGate.extended && !ShaderPatcher.baseline && id.getNamespace().equals("sodium")) {
            ci.setReturnValue(ShaderPatcher.patch(id.getPath(), ci.getReturnValue()));
        }
    }
}
