package dev.realitypending.fabric1211.sodium0613.mixin;

import dev.realitypending.fabric1211.sodium0613.SodiumRuntime;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.texture.SpriteLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SpriteAtlasTexture.class)
abstract class AtlasMixin {
    @Inject(method = "upload", at = @At("RETURN"))
    @SuppressWarnings("deprecation")
    private void rp$catalog(SpriteLoader.StitchResult stitched, CallbackInfo ci) {
        SpriteAtlasTexture atlas = (SpriteAtlasTexture) (Object) this;
        if (atlas.getId().equals(SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE)) SodiumRuntime.uploaded(stitched);
    }
}
