package dev.realitypending.core;

/** Known classifications require scanning every pixel of every frame in the adapter. */
public enum AlphaProfile {
    UNKNOWN, FULLY_OPAQUE, TRANSPARENT_WITH_CONTENT, EMPTY;

    /** No pixel copies needed: adapters can stream NativeImage alpha values here once per reload. */
    public static final class Scan {
        private long pixels;
        private boolean opaque = true;
        private boolean visible;

        public void accept(int alpha) {
            if (alpha < 0 || alpha > 255) throw new IllegalArgumentException("Alpha outside byte range");
            pixels++;
            opaque &= alpha == 255;
            visible |= alpha != 0;
        }

        /** Call only after all frames were scanned; an incomplete scan must remain UNKNOWN. */
        public AlphaProfile complete() {
            if (pixels == 0) return UNKNOWN;
            if (!visible) return EMPTY;
            return opaque ? FULLY_OPAQUE : TRANSPARENT_WITH_CONTENT;
        }
    }
}
