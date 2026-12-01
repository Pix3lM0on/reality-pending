package dev.realitypending.core;

import java.util.Objects;

public record ColumnKey(String dimension, int x, int z) {
    public ColumnKey { Objects.requireNonNull(dimension); }

    public long packedPosition() {
        return ((long) x << 32) | (z & 0xffff_ffffL);
    }
}
