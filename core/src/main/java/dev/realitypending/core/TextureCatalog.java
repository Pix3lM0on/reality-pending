package dev.realitypending.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Immutable atlas snapshot. Identifier strings have no dependency on a game's identifier class. */
public final class TextureCatalog {
    public record Sprite(String id, SpriteRectangle rectangle, AlphaProfile alpha,
                         boolean blockAtlas, boolean placeholder) {
        public Sprite {
            Objects.requireNonNull(id);
            Objects.requireNonNull(rectangle);
            Objects.requireNonNull(alpha);
        }
    }

    public enum FaceClass { SOLID, CUTOUT, BLENDED, FLUID, UNSUPPORTED }

    private final long generation;
    private final List<Sprite> sources;
    private final List<Integer> opaque;
    private final List<Integer> transparent;

    private TextureCatalog(long generation, List<Sprite> sources, List<Integer> opaque, List<Integer> transparent) {
        this.generation = generation;
        this.sources = List.copyOf(sources);
        this.opaque = List.copyOf(opaque);
        this.transparent = List.copyOf(transparent);
    }

    public long generation() { return generation; }
    public int sourceCount() { return sources.size(); }
    public Sprite source(int id) { return id > 0 && id <= sources.size() ? sources.get(id - 1) : null; }
    public List<Integer> candidates(TexturePool pool) {
        return switch (pool) { case OPAQUE -> opaque; case TRANSPARENT -> transparent; };
    }

    /** Called with the final effective material, after any renderer pass downgrade. */
    public TexturePool poolForFace(boolean air, int sourceId, FaceClass faceClass, boolean ordinaryAlphaSemantics) {
        Objects.requireNonNull(faceClass);
        Sprite sprite = source(sourceId);
        if (air || sprite == null || !ordinaryAlphaSemantics || faceClass == FaceClass.UNSUPPORTED
                || sprite.alpha() == AlphaProfile.UNKNOWN || sprite.alpha() == AlphaProfile.EMPTY) return null;
        TexturePool pool;
        if (faceClass == FaceClass.SOLID) {
            if (sprite.alpha() != AlphaProfile.FULLY_OPAQUE) return null;
            pool = TexturePool.OPAQUE;
        } else {
            pool = TexturePool.TRANSPARENT;
        }
        return candidates(pool).isEmpty() ? null : pool;
    }

    public static final class Builder {
        private final long generation;
        private final List<Sprite> sources = new ArrayList<>();
        private final Map<String, Integer> ids = new HashMap<>();
        private final List<Integer> opaque = new ArrayList<>();
        private final List<Integer> transparent = new ArrayList<>();

        public Builder(long generation) {
            if (generation < 0) throw new IllegalArgumentException("Negative atlas generation");
            this.generation = generation;
        }

        /** Zero is pass-through. Ambiguous/missing sprites never acquire a source ID. */
        public int addSource(Sprite sprite) {
            Objects.requireNonNull(sprite);
            if (!sprite.blockAtlas() || sprite.placeholder()) return 0;
            Integer existing = ids.get(sprite.id());
            if (existing != null) {
                if (!sources.get(existing - 1).equals(sprite)) throw new IllegalArgumentException("Conflicting sprite ID");
                return existing;
            }
            // Catalog storage is generic; the 16-bit cap belongs to the backend's metadata codec.
            int id = sources.size() + 1;
            sources.add(sprite);
            ids.put(sprite.id(), id);
            return id;
        }

        public boolean addCandidate(int sourceId, TexturePool pool) {
            Objects.requireNonNull(pool);
            if (sourceId <= 0 || sourceId > sources.size()) return false;
            Sprite sprite = sources.get(sourceId - 1);
            AlphaProfile required = pool == TexturePool.OPAQUE
                    ? AlphaProfile.FULLY_OPAQUE : AlphaProfile.TRANSPARENT_WITH_CONTENT;
            if (sprite.alpha() != required) return false;
            List<Integer> entries = pool == TexturePool.OPAQUE ? opaque : transparent;
            if (!entries.contains(sourceId)) entries.add(sourceId);
            return true;
        }

        public TextureCatalog build() { return new TextureCatalog(generation, sources, opaque, transparent); }
    }
}
