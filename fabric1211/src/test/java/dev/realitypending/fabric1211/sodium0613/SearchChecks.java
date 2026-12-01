package dev.realitypending.fabric1211.sodium0613;

import dev.realitypending.core.*;

/** Exercises the actual primitive section progress implementation, including ordinary remeshing. */
public final class SearchChecks {
    private static final AnimationSettings SETTINGS = AnimationSettings.DEFAULT;
    private static final PlayerAnchor NEAR = new PlayerAnchor(.5, .5, .5);
    public static void main(String[] args) {
        noDeadline(); mixedPools(); remesh(); omittedOwner(); firstTick(); fps(); layouts();
        System.out.println("PASS: per-block search persistence, mixed pools, remesh/reappearance, no timeout, movement and FPS independence");
    }
    private static SearchLayout layout(short[] owners, float... ranks) {
        float[] absent = new float[ranks.length]; java.util.Arrays.fill(absent, -1);
        return SearchLayout.fixture(owners, ranks, absent);
    }
    private static void noDeadline() {
        SectionSearch search = new SectionSearch(0, 0, 0);
        search.adopt(layout(new short[]{0}, 12.5f), 0);
        search.advance(0, 2_000_000_000L, new PlayerAnchor(10_000, 0, 0), SETTINGS);
        require(search.pending == 1 && search.progress(0) > 4 && search.progress(0) < 5);
        search.advance(2_000_000_000L, 3_000_000_000L, NEAR, SETTINGS);
        search.advance(3_000_000_000L, 3_050_000_000L, NEAR, SETTINGS);
        require(search.pending == 0 && search.progress(0) == -1);
        search.adopt(layout(new short[]{0}, 12.9f), 3_000_000_000L);
        require(search.pending == 0 && search.progress(0) == -1);
    }
    private static void mixedPools() {
        SectionSearch search = new SectionSearch(0, 0, 0);
        search.adopt(SearchLayout.fixture(new short[]{0}, new float[]{1}, new float[]{9}), 0);
        search.advance(0, 100_000_000, NEAR, SETTINGS);
        float[] data = new float[4]; search.write(data, 0);
        require(data[0] == 0 && data[1] == 2 && data[2] == 0 && search.pending == 1);
        search.advance(100_000_000, 500_000_000, NEAR, SETTINGS);
        search.advance(500_000_000, 550_000_000, NEAR, SETTINGS);
        require(search.pending == 0);
    }
    private static void remesh() {
        SectionSearch search = new SectionSearch(0, 0, 0);
        search.adopt(layout(new short[]{0, 1}, 12.5f, 12.5f), 0);
        search.advance(0, 100_000_000, NEAR, SETTINGS);
        float a = search.progress(0), b = search.progress(1);
        search.adopt(layout(new short[]{1, 0}, 12.5f, 12.5f), 100_000_000);
        require(search.progress(0) == a && search.progress(1) == b);
        float[] data = new float[8]; search.write(data, 0);
        require(data[0] == b && data[1] == b && data[2] == 1 && data[4] == a && data[5] == a && data[6] == 0);
    }
    private static void omittedOwner() {
        SectionSearch search = new SectionSearch(0, 0, 0);
        search.adopt(layout(new short[]{0, 1}, 12, 0), 0);
        search.advance(0, 100_000_000, NEAR, SETTINGS);
        float before = search.progress(0);
        search.adopt(layout(new short[]{1}, 0), 100_000_000);
        require(search.pending == 0);
        search.adopt(layout(new short[]{0, 1}, 12, 0), 200_000_000);
        require(search.progress(0) == before && search.progress(1) == -1);
    }
    private static void firstTick() {
        SectionSearch search = new SectionSearch(0, 0, 0);
        search.adopt(layout(new short[]{0}, 12), 25_000_000);
        search.adopt(layout(new short[]{0}, 12), 40_000_000); // A rebuild must not reset its birth/progress.
        search.advance(0, 50_000_000, NEAR, SETTINGS);
        require(search.progress(0) == .5f);
    }
    private static void layouts() {
        TextureCatalog.Builder textures = new TextureCatalog.Builder(1);
        SpriteRectangle bounds = new SpriteRectangle(0, 0, 1, 1);
        int stone = textures.addSource(new TextureCatalog.Sprite("stone", bounds, AlphaProfile.FULLY_OPAQUE, true, false));
        int dirt = textures.addSource(new TextureCatalog.Sprite("dirt", bounds, AlphaProfile.FULLY_OPAQUE, true, false));
        textures.addCandidate(stone, TexturePool.OPAQUE); textures.addCandidate(dirt, TexturePool.OPAQUE);
        SearchLayout.Builder builder = new SearchLayout.Builder(); builder.reset(textures.build(), -16, -64, 32);
        int first = builder.tag(QuadMetadata.encode(-16, -64, 32, stone, TexturePool.OPAQUE));
        int same = builder.tag(QuadMetadata.encode(-16, -64, 32, stone, TexturePool.OPAQUE));
        int second = builder.tag(QuadMetadata.encode(-15, -64, 32, dirt, TexturePool.OPAQUE));
        require((first & 4095) == 0 && (same & 4095) == 0 && (second & 4095) == 1);
        SearchLayout single = builder.build();
        int seed = CandidateSequence.seed(-16, -64, 32, TexturePool.OPAQUE);
        require(single.opaque(0) == CandidateSequence.discoveryThreshold(seed, 2, 0));
        builder.tag(QuadMetadata.encode(-16, -64, 32, dirt, TexturePool.OPAQUE));
        SearchLayout compound = builder.build();
        require(compound.opaque(0) == CandidateSequence.discoveryThreshold(seed, 2, -1));
        require(single.opaque(0) == CandidateSequence.discoveryThreshold(seed, 2, 0)); // Immutable snapshot.
    }
    private static float simulate(int fps) {
        SectionSearch search = new SectionSearch(0, 0, 0);
        search.adopt(layout(new short[]{0}, 12.5f), 0);
        FixedSearchClock clock = new FixedSearchClock(20);
        for (int frame = 0; frame <= fps; frame++) {
            long now = Math.round(frame * 1e9 / fps);
            clock.advance(now, new PlayerAnchor(256 - now * 1e-9 * 64, .5, .5),
                    (start, end, player) -> search.advance(start, end, player, SETTINGS));
        }
        return search.progress(0);
    }
    private static void fps() {
        float baseline = simulate(1);
        for (int fps : new int[]{7, 30, 60, 144}) require(simulate(fps) == baseline);
    }
    private static void require(boolean value) { if (!value) throw new AssertionError("Search progress check failed"); }
}
