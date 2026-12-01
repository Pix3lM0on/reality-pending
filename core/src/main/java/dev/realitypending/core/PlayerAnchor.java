package dev.realitypending.core;

/** Immutable absolute player-position sample for wall-time search-rate integration. */
public record PlayerAnchor(double x, double y, double z) {
    public PlayerAnchor {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("Non-finite player position");
        }
    }

    public double distanceToBlock(int x, int y, int z) {
        double dx = (x + 0.5) - this.x;
        double dy = (y + 0.5) - this.y;
        double dz = (z + 0.5) - this.z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
