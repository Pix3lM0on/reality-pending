package dev.realitypending.fabric1211.sodium0613.mixin;

import dev.realitypending.fabric1211.sodium0613.EpochTagged;
import dev.realitypending.fabric1211.sodium0613.SearchLayout;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = ChunkBuildOutput.class, remap = false)
abstract class OutputMixin implements EpochTagged {
    @Unique private long rp$generation = -1;
    @Unique private SearchLayout rp$searchLayout;
    @Override public SearchLayout rp$layout() { return rp$searchLayout; }
    @Override public void rp$layout(SearchLayout layout) { rp$searchLayout = layout; }
    @Override public long rp$epoch() { return rp$generation; }
    @Override public void rp$epoch(long value) { rp$generation = value; }
}
