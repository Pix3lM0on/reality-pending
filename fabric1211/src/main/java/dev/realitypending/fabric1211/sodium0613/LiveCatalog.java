package dev.realitypending.fabric1211.sodium0613;

import dev.realitypending.core.*;
import dev.realitypending.fabric1211.sodium0613.mixin.SpriteContentsAccess;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteLoader;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Built once from the just-uploaded block atlas; published read-only to mesh workers. */
public final class LiveCatalog {
    private static final List<String> OPAQUE = List.of("stone", "dirt", "cobblestone", "oak_planks", "bricks",
            "sand", "gravel", "gold_ore", "diamond_ore", "red_wool", "blue_wool", "moss_block");
    private static final List<String> TRANSPARENT = List.of("glass", "white_stained_glass", "red_stained_glass",
            "blue_stained_glass", "oak_leaves", "birch_leaves", "spruce_leaves", "iron_bars", "copper_grate");
    private static final long SCAN_BUDGET = 16_777_216L;
    public final TextureCatalog metadata;
    private final Map<Sprite, Integer> ids;

    private LiveCatalog(TextureCatalog metadata, IdentityHashMap<Sprite, Integer> ids) {
        this.metadata = metadata;
        this.ids = java.util.Collections.unmodifiableMap(ids);
    }

    public static LiveCatalog build(long generation, SpriteLoader.StitchResult stitched) {
        TextureCatalog.Builder builder = new TextureCatalog.Builder(generation);
        IdentityHashMap<Sprite, Integer> ids = new IdentityHashMap<>();
        List<Map.Entry<Identifier, Sprite>> entries = new ArrayList<>(stitched.regions().entrySet());
        entries.sort(Comparator.comparing(entry -> entry.getKey().toString()));
        long remaining = SCAN_BUDGET;
        for (var entry : entries) {
            Sprite sprite = entry.getValue();
            if (sprite == stitched.missing() || !entry.getKey().getPath().startsWith("block/")) continue;
            NativeImage image = ((SpriteContentsAccess) (Object) sprite.getContents()).rp$image();
            long pixels = (long) image.getWidth() * image.getHeight();
            AlphaProfile alpha = AlphaProfile.UNKNOWN;
            if (pixels <= remaining && image.getFormat().hasOpacityChannel()) {
                remaining -= pixels;
                AlphaProfile.Scan scan = new AlphaProfile.Scan();
                // NativeImage stores all animation frames: scan the entire image, without copying it.
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int x = 0; x < image.getWidth(); x++) scan.accept(Byte.toUnsignedInt(image.getOpacity(x, y)));
                }
                alpha = scan.complete();
            }
            int id = builder.addSource(new TextureCatalog.Sprite(entry.getKey().toString(), new SpriteRectangle(
                    sprite.getMinU(), sprite.getMinV(), sprite.getMaxU(), sprite.getMaxV()), alpha, true, false));
            ids.put(sprite, id);
            // Only static candidates in the first backend. Original sprites can still be animated.
            if (image.getWidth() != sprite.getContents().getWidth()
                    || image.getHeight() != sprite.getContents().getHeight()) continue;
            if (entry.getKey().getNamespace().equals("minecraft")) {
                String name = entry.getKey().getPath().substring("block/".length());
                if (OPAQUE.contains(name)) builder.addCandidate(id, TexturePool.OPAQUE);
                if (TRANSPARENT.contains(name)) builder.addCandidate(id, TexturePool.TRANSPARENT);
            }
        }
        return new LiveCatalog(builder.build(), ids);
    }

    public int word(int x, int y, int z, boolean air, Sprite sprite, TerrainRenderPass pass,
                    boolean fluid, ChunkVertexEncoder.Vertex[] vertices) {
        Integer id = ids.get(sprite);
        if (id == null) return 0;
        TextureCatalog.FaceClass material = fluid ? TextureCatalog.FaceClass.FLUID
                : pass.isTranslucent() ? TextureCatalog.FaceClass.BLENDED
                : pass.supportsFragmentDiscard() ? TextureCatalog.FaceClass.CUTOUT : TextureCatalog.FaceClass.SOLID;
        TexturePool pool = metadata.poolForFace(air, id, material, true);
        if (pool == null) return 0;
        SpriteRectangle bounds = metadata.source(id).rectangle();
        // The original finalized float UVs must lie in one rectangle. Sodium applies its own bias afterwards.
        for (var vertex : vertices) if (!bounds.contains(vertex.u, vertex.v, 0.000001f)) return 0;
        return QuadMetadata.encode(x, y, z, id, pool);
    }

    public float[] sourceRectangles() {
        int count = Math.min(metadata.sourceCount(), 65_535);
        float[] values = new float[(count + 1) * 4];
        for (int id = 1; id <= count; id++) put(values, id * 4, metadata.source(id).rectangle());
        return values;
    }

    public float[] candidateRectangles() {
        int count = metadata.candidates(TexturePool.OPAQUE).size() + metadata.candidates(TexturePool.TRANSPARENT).size();
        float[] values = new float[Math.max(1, count) * 4];
        int offset = 0;
        for (TexturePool pool : TexturePool.values()) {
            for (int id : metadata.candidates(pool)) { put(values, offset, metadata.source(id).rectangle()); offset += 4; }
        }
        return values;
    }

    private static void put(float[] data, int offset, SpriteRectangle rectangle) {
        data[offset] = rectangle.minU(); data[offset + 1] = rectangle.minV();
        data[offset + 2] = rectangle.maxU(); data[offset + 3] = rectangle.maxV();
    }
}
