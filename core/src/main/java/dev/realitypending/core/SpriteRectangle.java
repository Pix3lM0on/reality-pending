package dev.realitypending.core;

/** Normalized live-atlas bounds. UVs crossing these bounds must bypass the effect. */
public record SpriteRectangle(float minU, float minV, float maxU, float maxV) {
    public SpriteRectangle {
        if (!Float.isFinite(minU) || !Float.isFinite(minV) || !Float.isFinite(maxU)
                || !Float.isFinite(maxV) || minU < 0 || minV < 0 || maxU > 1 || maxV > 1
                || minU >= maxU || minV >= maxV) {
            throw new IllegalArgumentException("Invalid atlas rectangle");
        }
    }

    public boolean contains(float u, float v, float tolerance) {
        if (!Float.isFinite(tolerance) || tolerance < 0) throw new IllegalArgumentException("Invalid tolerance");
        return u >= minU - tolerance && u <= maxU + tolerance
                && v >= minV - tolerance && v <= maxV + tolerance;
    }
}
