package dev.realitypending.fabric1211.sodium0613.mixin;

import dev.realitypending.fabric1211.sodium0613.SodiumRuntime;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RenderRegion.class, remap = false)
abstract class RegionMixin {
    @Inject(method = "delete", at = @At("HEAD"))
    private void rp$delete(CallbackInfo ci) { SodiumRuntime.regionDeleted((RenderRegion) (Object) this); }
}
