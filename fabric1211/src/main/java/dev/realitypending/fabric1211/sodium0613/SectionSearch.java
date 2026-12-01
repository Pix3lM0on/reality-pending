package dev.realitypending.fabric1211.sodium0613;

import dev.realitypending.core.AnimationSettings;
import dev.realitypending.core.PlayerAnchor;
import java.util.BitSet;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;

/** Primitive progress only; no candidate lists or per-block objects. Completed bits survive remeshing. */
final class SectionSearch {
    private final int originX, originY, originZ;
    private final BitSet resolved = new BitSet(4096), seen = new BitSet(4096);
    private Int2LongOpenHashMap births;
    private float[] progress;
    private float[] previous;
    SearchLayout layout;
    int pending;
    boolean dirty = true;

    SectionSearch(int x, int y, int z) { originX = x; originY = y; originZ = z; }

    void adopt(SearchLayout next, long now) {
        if (next == layout) return;
        layout = next; pending = 0;
        for (int i = 0; i < next.size(); i++) {
            int owner = next.owner(i);
            if (resolved.get(owner)) continue;
            if (!seen.get(owner)) {
                seen.set(owner);
                if (births == null) births = new Int2LongOpenHashMap();
                births.put(owner, now);
            }
            float value = progress == null ? 0 : progress[owner];
            if (value >= next.opaque(i) && value >= next.transparent(i)) {
                resolved.set(owner);
                if (births != null) births.remove(owner);
            }
            else {
                pending++;
                if (progress == null) { progress = new float[4096]; previous = new float[4096]; }
                previous[owner] = value; // Remeshing can advance display to known progress, never replay older attempts.
            }
        }
        if (seen.cardinality() == resolved.cardinality()) { progress = previous = null; }
        dirty = true;
    }

    void advance(long start, long end, PlayerAnchor player, AnimationSettings settings) {
        if (pending == 0) return;
        double px = player.x() - originX, py = player.y() - originY, pz = player.z() - originZ;
        for (int i = 0; i < layout.size(); i++) {
            int owner = layout.owner(i);
            if (resolved.get(owner)) continue;
            long born = births != null && births.containsKey(owner) ? births.get(owner) : start;
            double dt = (end - Math.max(start, born)) * 1.0e-9;
            if (dt <= 0) continue;
            if (births != null) births.remove(owner);
            double dx = (owner & 15) + .5 - px, dy = ((owner >>> 4) & 15) + .5 - py,
                    dz = ((owner >>> 8) & 15) + .5 - pz;
            previous[owner] = progress[owner];
            float value = progress[owner] + (float) (dt * settings.attemptsPerSecond(Math.sqrt(dx * dx + dy * dy + dz * dz)));
            progress[owner] = value;
            // GPU interpolation may still be displaying the preceding interval. Retire only once
            // that entire interval has passed the correct ranks; the shader resolves at discovery.
            if (previous[owner] >= layout.opaque(i) && previous[owner] >= layout.transparent(i)) { resolved.set(owner); pending--; }
            dirty = true;
        }
        if (seen.cardinality() == resolved.cardinality()) { progress = previous = null; }
        if (births != null && births.isEmpty()) births = null;
    }

    void write(float[] output, int offset) {
        for (int i = 0; i < layout.size(); i++) {
            int owner = layout.owner(i);
            output[offset++] = resolved.get(owner) ? -1 : previous[owner];
            output[offset++] = resolved.get(owner) ? -1 : progress[owner];
            output[offset++] = owner;
            output[offset++] = layout.ranks(i);
        }
        dirty = false;
    }

    float progress(int owner) { return resolved.get(owner) ? -1 : progress == null ? 0 : progress[owner]; }
}
