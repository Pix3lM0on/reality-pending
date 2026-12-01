package dev.realitypending.core;

import java.util.HashMap;
import java.util.Map;

/** Exact primitive history. Never evicts: exhausting its budget disables new admissions. */
final class EncounterHistory {
    private final Map<String, LongSet> dimensions = new HashMap<>();
    private final int limit;
    private int size;

    EncounterHistory(int limit) { this.limit = limit; }

    boolean firstEncounter(ColumnKey column) {
        // Once full, even duplicates can return false without a lookup.
        if (size >= limit) return false;
        LongSet positions = dimensions.computeIfAbsent(column.dimension(), ignored -> new LongSet());
        if (!positions.add(column.packedPosition())) return false;
        size++;
        return true;
    }

    int size() { return size; }

    void clear() {
        dimensions.clear();
        size = 0;
    }

    private static final class LongSet {
        private long[] keys = new long[16];
        private int size;
        private boolean zero;

        boolean add(long key) {
            if (key == 0) {
                if (zero) return false;
                zero = true;
                return true;
            }
            int slot = slot(key, keys.length);
            while (keys[slot] != 0) {
                if (keys[slot] == key) return false;
                slot = (slot + 1) & (keys.length - 1);
            }
            if ((size + 1) * 2 > keys.length) {
                long[] previous = keys;
                keys = new long[keys.length * 2];
                for (long value : previous) if (value != 0) insert(value);
            }
            insert(key);
            size++;
            return true;
        }

        private void insert(long key) {
            int slot = slot(key, keys.length);
            while (keys[slot] != 0) slot = (slot + 1) & (keys.length - 1);
            keys[slot] = key;
        }

        private static int slot(long key, int length) {
            key ^= key >>> 33;
            key *= 0xff51afd7ed558ccdL;
            key ^= key >>> 33;
            return (int) key & (length - 1);
        }
    }
}
