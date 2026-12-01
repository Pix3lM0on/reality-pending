package dev.realitypending.core;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

public final class CoreChecks {
    private static int checks;
    private static final AnimationSettings SETTINGS = AnimationSettings.DEFAULT;
    private static final PlayerAnchor ORIGIN = new PlayerAnchor(.5, .5, .5);
    private static final ColumnKey COLUMN = new ColumnKey("minecraft:overworld", -1, 2);
    public static void main(String[] args) throws InterruptedException {
        check("receipt waits for submission; no deadline retires an encountered column", CoreChecks::submissionClock);
        check("distance changes positive search rates, never an expiry", CoreChecks::rates);
        check("each candidate visited once; exhausted permutations do not wrap", CoreChecks::permutations);
        check("original appearance is reachable and discovery ends the search", CoreChecks::discovery);
        check("independent offsets/ranks allow distant blocks to win by luck", CoreChecks::independence);
        check("fixed integration is independent of 7/30/60/144 FPS and dropped frames", CoreChecks::fpsIndependence);
        check("movement changes speed without rewinding or resetting progress", CoreChecks::movement);
        check("signed monotonic clock wrap and rollback checks", CoreChecks::clocks);
        check("reload/dimension transition consumes encounters", CoreChecks::cancelPending);
        check("fresh connection resets history; dimensions remain independent", CoreChecks::sessionBoundaries);
        check("disabled receipts and budget skips remain consumed", CoreChecks::admissionLimits);
        check("exact history never evicts or replays entries", CoreChecks::historyLimit);
        check("primitive exact history matches the reference", CoreChecks::historyReference);
        check("repeated packets cannot reset a started search", CoreChecks::duplicateStress);
        check("all-frame alpha classification", CoreChecks::alpha);
        check("exactly two pools, no borrowing, air always bypasses", CoreChecks::pools);
        check("unsupported and ambiguous materials bypass", CoreChecks::materials);
        check("catalog snapshots remain immutable", CoreChecks::snapshots);
        check("UV bounds reject crossing and invalid floats", CoreChecks::rectangles);
        check("settings reject invalid rates/budgets", CoreChecks::invalidSettings);
        threadOwnership();
        System.out.println("PASS " + (++checks) + ": worker mutation rejected");
        System.out.println("Core checks passed: " + checks);
    }
    private static void submissionClock() {
        AnimationSession session = connected(SETTINGS);
        require(session.chunkReceived(COLUMN, true));
        require(session.terrainSubmitted(COLUMN) == null);
        session.beginFrame(1, ORIGIN);
        ColumnEncounter stamp = session.terrainSubmitted(COLUMN);
        session.beginFrame(86_400_000_000_000L, ORIGIN);
        require(session.terrainSubmitted(COLUMN) == stamp);
        require(session.activeColumnCount() == 1);
        require(!session.chunkReceived(COLUMN, true));
        session.chunkUnloaded(COLUMN);
        require(!session.chunkReceived(COLUMN, true));
    }
    private static void rates() {
        require(SETTINGS.attemptsPerSecond(0) == 20);
        require(SETTINGS.attemptsPerSecond(32) == 11);
        double previous = Double.POSITIVE_INFINITY;
        for (int distance = 0; distance < 1_000_000; distance += 13) {
            double rate = SETTINGS.attemptsPerSecond(distance);
            require(rate <= previous && rate > 2); previous = rate;
        }
    }
    private static void permutations() {
        for (int count = 1; count <= 65; count++) for (int seed = -100; seed < 100; seed++) {
            Set<Integer> visited = new HashSet<>();
            for (int attempt = 0; attempt < count; attempt++) {
                int candidate = CandidateSequence.index(seed, attempt, count);
                require(candidate >= 0 && candidate < count && visited.add(candidate));
                require(CandidateSequence.rank(seed, candidate, count) == attempt);
            }
            require(CandidateSequence.index(seed, count, count) == -1);
            require(CandidateSequence.index(seed, count * 2, count) == -1);
        }
    }
    private static void discovery() {
        for (int count = 1; count <= 64; count++) for (int seed = -50; seed < 50; seed++) {
            float threshold = CandidateSequence.discoveryThreshold(seed, count, -1);
            int rank = CandidateSequence.rank(seed, count, count + 1);
            require(threshold == rank - CandidateSequence.jitter(seed));
            require(CandidateSequence.index(seed, rank, count + 1) == count);
            int match = count / 2;
            float matching = CandidateSequence.discoveryThreshold(seed, count, match);
            require(matching <= threshold);
            require(matching == Math.min(rank, CandidateSequence.rank(seed, match, count + 1)) - CandidateSequence.jitter(seed));
        }
    }
    private static void independence() {
        Set<Float> offsets = new HashSet<>(); boolean luckyFar = false, unluckyNear = false;
        for (int x = 0; x < 200; x++) {
            int seed = CandidateSequence.seed(x, 0, 0, TexturePool.OPAQUE);
            offsets.add(CandidateSequence.jitter(seed));
            float threshold = CandidateSequence.discoveryThreshold(seed, 12, -1);
            if (x < 16 && threshold >= 5) unluckyNear = true;
            if (x > 64 && threshold <= 0) luckyFar = true;
        }
        require(offsets.size() > 190 && luckyFar && unluckyNear);
    }
    private static double simulate(int fps, boolean moving) {
        FixedSearchClock clock = new FixedSearchClock(20);
        double[] progress = {0}; int[] steps = {0};
        FixedSearchClock.Step step = (start, end, player) -> {
            progress[0] += (end - start) * 1e-9 * SETTINGS.attemptsPerSecond(player.distanceToBlock(20, 0, 0)); steps[0]++;
        };
        for (int frame = 0; frame <= fps * 4; frame++) {
            long time = Math.round(frame * 1e9 / fps);
            clock.advance(time, new PlayerAnchor(moving ? time * 1e-9 * 5 : 0, .5, .5), step);
        }
        require(steps[0] == 80); return progress[0];
    }
    private static void fpsIndependence() {
        for (boolean moving : new boolean[]{false, true}) {
            double expected = simulate(1, moving);
            for (int fps : new int[]{7, 30, 60, 144}) require(Math.abs(simulate(fps, moving) - expected) < 1e-9);
        }
        FixedSearchClock clock = new FixedSearchClock(20);
        clock.advance(0, ORIGIN, (a,b,p) -> {});
        clock.advance(75_000_000, ORIGIN, (a,b,p) -> {});
        require(clock.fraction(75_000_000) == .5f);
        clock.advance(100_000_000, ORIGIN, (a,b,p) -> {});
        require(clock.fraction(100_000_000) == 0);
    }
    private static void movement() {
        FixedSearchClock clock = new FixedSearchClock(20); double[] progress = {0};
        FixedSearchClock.Step step = (start, end, player) -> progress[0] += .05 * SETTINGS.attemptsPerSecond(player.distanceToBlock(0, 0, 0));
        clock.advance(0, new PlayerAnchor(100, .5, .5), step);
        clock.advance(1_000_000_000, new PlayerAnchor(100, .5, .5), step);
        double distant = progress[0];
        clock.advance(2_000_000_000L, ORIGIN, step); double approaching = progress[0];
        clock.advance(3_000_000_000L, ORIGIN, step);
        require(approaching > distant && progress[0] > approaching);
        require(progress[0] - approaching > distant);
    }
    private static void clocks() {
        FixedSearchClock clock = new FixedSearchClock(20); int[] count = {0};
        clock.advance(Long.MAX_VALUE - 100, ORIGIN, (a,b,p) -> count[0]++);
        clock.advance(Long.MIN_VALUE + 100_000_000L, ORIGIN, (a,b,p) -> count[0]++);
        require(count[0] == 2);
        rejects(() -> clock.advance(Long.MIN_VALUE, ORIGIN, (a,b,p) -> {}));
    }

    private static void cancelPending() {
        AnimationSession session = connected(SETTINGS);
        ColumnKey second = new ColumnKey(COLUMN.dimension(), 6, 8);
        session.chunkReceived(COLUMN, true);
        session.chunkReceived(second, true);
        session.beginFrame(0, ORIGIN);
        session.terrainSubmitted(COLUMN);
        session.cancelPending();
        require(session.activeColumnCount() == 0);
        require(!session.chunkReceived(COLUMN, true));
        require(!session.chunkReceived(second, true));
        session.beginFrame(10, ORIGIN);
        require(session.terrainSubmitted(COLUMN) == null);
        require(session.terrainSubmitted(second) == null);
    }

    private static void sessionBoundaries() {
        AnimationSession session = connected(SETTINGS);
        require(session.chunkReceived(COLUMN, true));
        require(session.chunkReceived(new ColumnKey("minecraft:the_nether", COLUMN.x(), COLUMN.z()), true));
        require(session.seenColumnCount() == 2);
        session.disconnect();
        require(session.seenColumnCount() == 0 && session.activeColumnCount() == 0);
        require(!session.chunkReceived(COLUMN, true));
        session.connect();
        require(session.chunkReceived(COLUMN, true));
        session.connect();
        require(session.chunkReceived(COLUMN, true));
    }

    private static void admissionLimits() {
        AnimationSession session = connected(new AnimationSettings(20, 2, 32, 20, 8, 1));
        require(!session.chunkReceived(COLUMN, false));
        require(!session.chunkReceived(COLUMN, true));
        ColumnKey accepted = new ColumnKey("world", 0, 0);
        ColumnKey skipped = new ColumnKey("world", 1, 0);
        require(session.chunkReceived(accepted, true));
        require(!session.chunkReceived(skipped, true));
        session.chunkUnloaded(accepted);
        require(!session.chunkReceived(skipped, true));
        require(session.activeColumnCount() == 0);
        require(session.chunkReceived(new ColumnKey("world", 2, 0), true));
    }

    private static void historyLimit() {
        AnimationSession session = connected(new AnimationSettings(20, 2, 32, 20, 2, 1));
        session.chunkReceived(COLUMN, false);
        session.chunkReceived(new ColumnKey("world", 0, 0), false);
        for (int i = 0; i < 10_000; i++) {
            require(!session.chunkReceived(new ColumnKey("new_dimension_" + i, i, i), true));
        }
        require(session.seenColumnCount() == 2 && session.activeColumnCount() == 0);
        require(!session.chunkReceived(COLUMN, true));
    }

    private static void historyReference() {
        EncounterHistory history = new EncounterHistory(200_000);
        Set<ColumnKey> reference = new HashSet<>();
        Random random = new Random(0x5eed);
        for (int i = 0; i < 150_000; i++) {
            ColumnKey key = new ColumnKey(i % 3 == 0 ? "a" : "b", random.nextInt(512) - 256, random.nextInt(512) - 256);
            require(history.firstEncounter(key) == reference.add(key));
        }
        ColumnKey zero = new ColumnKey("zero", 0, 0);
        require(history.firstEncounter(zero));
        require(!history.firstEncounter(zero));
        ColumnKey extreme = new ColumnKey("extreme", Integer.MIN_VALUE, Integer.MAX_VALUE);
        require(history.firstEncounter(extreme));
        require(!history.firstEncounter(extreme));
        require(history.size() == reference.size() + 2);
    }

    private static void duplicateStress() {
        AnimationSession session = connected(SETTINGS);
        session.chunkReceived(COLUMN, true);
        session.beginFrame(0, ORIGIN);
        ColumnEncounter snapshot = session.terrainSubmitted(COLUMN);
        for (int i = 0; i < 100_000; i++) {
            require(!session.chunkReceived(COLUMN, true));
            require(session.terrainSubmitted(COLUMN) == snapshot);
        }
        require(session.seenColumnCount() == 1 && session.activeColumnCount() == 1);
    }

    private static void alpha() {
        AlphaProfile.Scan scan = new AlphaProfile.Scan();
        require(scan.complete() == AlphaProfile.UNKNOWN);
        scan.accept(255);
        require(scan.complete() == AlphaProfile.FULLY_OPAQUE);
        scan.accept(254); // A later animation frame invalidates opacity proof.
        require(scan.complete() == AlphaProfile.TRANSPARENT_WITH_CONTENT);
        AlphaProfile.Scan empty = new AlphaProfile.Scan();
        empty.accept(0);
        require(empty.complete() == AlphaProfile.EMPTY);
        rejects(() -> empty.accept(256));
        rejects(() -> empty.accept(-1));
    }

    private static void pools() {
        TextureCatalog.Builder builder = new TextureCatalog.Builder(1);
        int stone = builder.addSource(sprite("stone", AlphaProfile.FULLY_OPAQUE));
        int glass = builder.addSource(sprite("glass", AlphaProfile.TRANSPARENT_WITH_CONTENT));
        require(builder.addCandidate(stone, TexturePool.OPAQUE));
        require(!builder.addCandidate(stone, TexturePool.TRANSPARENT));
        require(!builder.addCandidate(glass, TexturePool.OPAQUE));
        TextureCatalog noTransparent = builder.build();
        require(noTransparent.poolForFace(false, glass, TextureCatalog.FaceClass.CUTOUT, true) == null);
        require(builder.addCandidate(glass, TexturePool.TRANSPARENT));
        builder.addCandidate(glass, TexturePool.TRANSPARENT);
        TextureCatalog catalog = builder.build();
        require(TexturePool.values().length == 2);
        require(catalog.candidates(TexturePool.TRANSPARENT).size() == 1);
        for (TextureCatalog.FaceClass material : TextureCatalog.FaceClass.values()) {
            require(catalog.poolForFace(true, stone, material, true) == null);
        }
        require(catalog.poolForFace(false, stone, TextureCatalog.FaceClass.SOLID, true) == TexturePool.OPAQUE);
        require(catalog.poolForFace(false, glass, TextureCatalog.FaceClass.BLENDED, true) == TexturePool.TRANSPARENT);
        require(catalog.poolForFace(false, glass, TextureCatalog.FaceClass.FLUID, true) == TexturePool.TRANSPARENT);
        // A full-alpha sprite on a genuinely cutout material still uses the transparent pool.
        require(catalog.poolForFace(false, stone, TextureCatalog.FaceClass.CUTOUT, true) == TexturePool.TRANSPARENT);
    }

    private static void materials() {
        TextureCatalog.Builder builder = new TextureCatalog.Builder(1);
        int glass = builder.addSource(sprite("glass", AlphaProfile.TRANSPARENT_WITH_CONTENT));
        int unknown = builder.addSource(sprite("unknown", AlphaProfile.UNKNOWN));
        int empty = builder.addSource(sprite("empty", AlphaProfile.EMPTY));
        builder.addCandidate(glass, TexturePool.TRANSPARENT);
        TextureCatalog catalog = builder.build();
        require(catalog.poolForFace(false, glass, TextureCatalog.FaceClass.SOLID, true) == null);
        require(catalog.poolForFace(false, glass, TextureCatalog.FaceClass.UNSUPPORTED, true) == null);
        require(catalog.poolForFace(false, glass, TextureCatalog.FaceClass.CUTOUT, false) == null);
        require(catalog.poolForFace(false, unknown, TextureCatalog.FaceClass.CUTOUT, true) == null);
        require(catalog.poolForFace(false, empty, TextureCatalog.FaceClass.CUTOUT, true) == null);
        require(catalog.poolForFace(false, 0, TextureCatalog.FaceClass.CUTOUT, true) == null);
        require(catalog.poolForFace(false, 999, TextureCatalog.FaceClass.CUTOUT, true) == null);
        require(builder.addSource(new TextureCatalog.Sprite("item", rectangle(), AlphaProfile.FULLY_OPAQUE, false, false)) == 0);
        require(builder.addSource(new TextureCatalog.Sprite("missing", rectangle(), AlphaProfile.FULLY_OPAQUE, true, true)) == 0);
    }

    private static void snapshots() {
        TextureCatalog.Builder builder = new TextureCatalog.Builder(7);
        int id = builder.addSource(sprite("stone", AlphaProfile.FULLY_OPAQUE));
        builder.addCandidate(id, TexturePool.OPAQUE);
        TextureCatalog first = builder.build();
        int secondId = builder.addSource(sprite("sand", AlphaProfile.FULLY_OPAQUE));
        builder.addCandidate(secondId, TexturePool.OPAQUE);
        require(first.sourceCount() == 1 && first.candidates(TexturePool.OPAQUE).size() == 1);
        require(builder.build().sourceCount() == 2);
        require(first.generation() == 7);
        require(new TextureCatalog.Builder(8).build().generation() != first.generation());
        boolean immutable = false;
        try { first.candidates(TexturePool.OPAQUE).add(42); }
        catch (UnsupportedOperationException expected) { immutable = true; }
        require(immutable);
        require(builder.addSource(sprite("stone", AlphaProfile.FULLY_OPAQUE)) == id);
        rejects(() -> builder.addSource(sprite("stone", AlphaProfile.UNKNOWN)));
    }

    private static void rectangles() {
        SpriteRectangle rectangle = rectangle();
        require(rectangle.contains(.25f, .5f, 0));
        require(!rectangle.contains(.1f, .5f, 0));
        require(!rectangle.contains(Float.NaN, .5f, 0));
        require(!rectangle.contains(Float.POSITIVE_INFINITY, .5f, 0));
        rejects(() -> rectangle.contains(.25f, .5f, -1));
        rejects(() -> new SpriteRectangle(0, 0, Float.NaN, 1));
        rejects(() -> new SpriteRectangle(1, 0, 0, 1));
    }

    private static void invalidSettings() {
        rejects(() -> new AnimationSettings(20, 2, 0, 20, 10, 1));
        rejects(() -> new AnimationSettings(Double.NaN, 2, 32, 20, 10, 1));
        rejects(() -> new AnimationSettings(20, 0, 32, 20, 10, 1));
        rejects(() -> new AnimationSettings(20, 2, 32, 20, 10, 11));
        rejects(() -> SETTINGS.attemptsPerSecond(-1));
        rejects(() -> new PlayerAnchor(Double.NaN, 0, 0));
    }

    private static void threadOwnership() throws InterruptedException {
        AnimationSession session = connected(SETTINGS);
        AtomicReference<Throwable> caught = new AtomicReference<>();
        Thread worker = new Thread(() -> {
            try { session.chunkReceived(COLUMN, true); }
            catch (Throwable failure) { caught.set(failure); }
        });
        worker.start();
        worker.join();
        require(caught.get() instanceof IllegalStateException);
    }

    private static AnimationSession connected(AnimationSettings settings) {
        AnimationSession session = new AnimationSession(settings);
        session.connect();
        return session;
    }

    private static SpriteRectangle rectangle() { return new SpriteRectangle(.25f, .25f, .5f, .75f); }
    private static TextureCatalog.Sprite sprite(String id, AlphaProfile alpha) {
        return new TextureCatalog.Sprite(id, rectangle(), alpha, true, false);
    }

    private static void require(boolean value) {
        if (!value) throw new AssertionError("Behavioral check failed");
    }

    private static void rejects(Runnable action) {
        boolean rejected = false;
        try { action.run(); } catch (IllegalArgumentException expected) { rejected = true; }
        require(rejected);
    }

    private static void check(String name, Runnable action) {
        action.run();
        System.out.println("PASS " + (++checks) + ": " + name);
    }
}
