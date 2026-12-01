package dev.realitypending.fabric1211.sodium0613;

import dev.realitypending.core.CandidateSequence;
import dev.realitypending.core.TexturePool;
import dev.realitypending.core.TextureCatalog;
import java.util.Arrays;

/** Immutable sparse block records matching the indices baked into one section's vertices. */
public final class SearchLayout {
    private final short[] owners;
    private final float[] opaque, transparent;
    private final short[] ranks;
    private SearchLayout(short[] owners, float[] opaque, float[] transparent, short[] ranks) {
        this.owners = owners; this.opaque = opaque; this.transparent = transparent; this.ranks = ranks;
    }
    public int size() { return owners.length; }
    public int owner(int index) { return Short.toUnsignedInt(owners[index]); }
    public float opaque(int index) { return opaque[index]; }
    public float transparent(int index) { return transparent[index]; }
    public int ranks(int index) { return Short.toUnsignedInt(ranks[index]); }

    public static final class Builder {
        private final int[] indices = new int[4096];
        private final short[] owners = new short[4096];
        private final int[] opaque = new int[4096], transparent = new int[4096];
        private TextureCatalog catalog;
        private int x, y, z, size;
        public void reset(TextureCatalog catalog, int x, int y, int z) {
            this.catalog = catalog; this.x = x; this.y = y; this.z = z; size = 0;
            Arrays.fill(indices, -1);
        }
        /** The lower 12 bits become a sparse record index; source/pool bits remain unchanged. */
        public int tag(int word) {
            int owner = word & 4095, source = QuadMetadata.sourceId(word);
            int index = indices[owner];
            if (index < 0) {
                index = size++; indices[owner] = index; owners[index] = (short) owner;
                opaque[index] = transparent[index] = -1;
            }
            int[] originals = (word & (1 << 28)) == 0 ? opaque : transparent;
            if (originals[index] < 0) originals[index] = source;
            else if (originals[index] != source) originals[index] = 0; // Compound original appearance.
            return (word & ~4095) | index;
        }
        public SearchLayout build() {
            float[] a = new float[size], b = new float[size];
            short[] ranks = new short[size];
            for (int i = 0; i < size; i++) {
                int owner = Short.toUnsignedInt(owners[i]);
                int wx = x + (owner & 15), wy = y + ((owner >>> 4) & 15), wz = z + ((owner >>> 8) & 15);
                a[i] = threshold(wx, wy, wz, TexturePool.OPAQUE, opaque[i]);
                b[i] = threshold(wx, wy, wz, TexturePool.TRANSPARENT, transparent[i]);
                int ra = opaque[i] < 0 ? 127 : Math.round(a[i] + CandidateSequence.jitter(CandidateSequence.seed(wx, wy, wz, TexturePool.OPAQUE)));
                int rb = transparent[i] < 0 ? 127 : Math.round(b[i] + CandidateSequence.jitter(CandidateSequence.seed(wx, wy, wz, TexturePool.TRANSPARENT)));
                ranks[i] = (short) (ra | (rb << 7));
            }
            return new SearchLayout(Arrays.copyOf(owners, size), a, b, ranks);
        }
        private float threshold(int x, int y, int z, TexturePool pool, int source) {
            if (source < 0) return -1;
            int matching = source == 0 ? -1 : catalog.candidates(pool).indexOf(source);
            return CandidateSequence.discoveryThreshold(CandidateSequence.seed(x, y, z, pool),
                    catalog.candidates(pool).size(), matching);
        }
    }

    // Test fixture factory, keeping mutable construction arrays out of production callers.
    static SearchLayout fixture(short[] owners, float[] opaque, float[] transparent) {
        short[] ranks = new short[owners.length];
        for (int i = 0; i < ranks.length; i++) ranks[i] = (short) ((opaque[i] < 0 ? 127 : Math.round(opaque[i]))
                | ((transparent[i] < 0 ? 127 : Math.round(transparent[i])) << 7));
        return new SearchLayout(owners.clone(), opaque.clone(), transparent.clone(), ranks);
    }
}
