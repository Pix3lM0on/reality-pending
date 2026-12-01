package dev.realitypending.fabric1211.sodium0613.mixin;

import dev.realitypending.fabric1211.sodium0613.SearchLayout;
import dev.realitypending.fabric1211.sodium0613.SectionLayoutAccess;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = RenderSection.class, remap = false)
abstract class SectionMixin implements SectionLayoutAccess {
    @Unique private SearchLayout rp$searchLayout;
    @Override public SearchLayout rp$layout() { return rp$searchLayout; }
    @Override public void rp$layout(SearchLayout layout) { rp$searchLayout = layout; }
}
