package dev.realitypending.fabric1211.sodium0613;

import dev.realitypending.core.TexturePool;

/** 0.6.13-only layout. encode() captures the owner; SearchLayout.Builder replaces its low
 * 12 bits with a sparse record index before writing vertices. Local getters decode only raw words. */
public final class QuadMetadata {
    private QuadMetadata() { }

    public static int encode(int worldX, int worldY, int worldZ, int sourceId, TexturePool pool) {
        if (sourceId <= 0 || sourceId > 0xffff || pool == null) return 0;
        return (worldX & 15) | ((worldY & 15) << 4) | ((worldZ & 15) << 8)
                | (sourceId << 12) | (pool == TexturePool.TRANSPARENT ? 1 << 28 : 0);
    }

    public static int sourceId(int word) { return (word >>> 12) & 0xffff; }
    public static int localX(int word) { return word & 15; }
    public static int localY(int word) { return (word >>> 4) & 15; }
    public static int localZ(int word) { return (word >>> 8) & 15; }
}
