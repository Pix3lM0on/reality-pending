package dev.realitypending.core;

/** Fixed search policy. Distance changes attempts/second, never a resolution deadline. */
public record AnimationSettings(double nearAttemptsPerSecond, double farAttemptsPerSecond,
                                double distanceScale, int updatesPerSecond,
                                int historyLimit, int activeColumnLimit) {
    public static final AnimationSettings DEFAULT = new AnimationSettings(20, 2, 32, 20, 131_072, 1_024);
    public AnimationSettings {
        if (!Double.isFinite(nearAttemptsPerSecond) || !Double.isFinite(farAttemptsPerSecond)
                || farAttemptsPerSecond <= 0 || nearAttemptsPerSecond < farAttemptsPerSecond
                || nearAttemptsPerSecond > 120 || !Double.isFinite(distanceScale) || distanceScale <= 0
                || updatesPerSecond < 1 || updatesPerSecond > 120 || 1_000_000_000L % updatesPerSecond != 0
                || historyLimit < 1 || historyLimit > 1_048_576 || activeColumnLimit < 1 || activeColumnLimit > historyLimit) {
            throw new IllegalArgumentException("Invalid search policy");
        }
    }
    public double attemptsPerSecond(double distance) {
        if (!Double.isFinite(distance) || distance < 0) throw new IllegalArgumentException("Invalid distance");
        return farAttemptsPerSecond + (nearAttemptsPerSecond - farAttemptsPerSecond) / (1 + distance / distanceScale);
    }
}
