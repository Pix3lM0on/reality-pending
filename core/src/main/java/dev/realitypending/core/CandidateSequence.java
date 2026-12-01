package dev.realitypending.core;

/** CPU reference for the shader: int overflow and unsigned modulo must match GLSL uint. */
public final class CandidateSequence {
    private CandidateSequence() { }

    public static int seed(int x, int y, int z, TexturePool pool) {
        return mix(x ^ mix(y) ^ Integer.rotateLeft(mix(z), 16) ^
                (pool == TexturePool.OPAQUE ? 0x9e3779b9 : 0x85ebca6b));
    }

    /** A non-wrapping seeded affine permutation; exhausted searches never attempt a candidate twice. */
    public static int index(int seed, int phase, int poolSize) {
        if (poolSize < 0 || phase < 0) throw new IllegalArgumentException("Negative sequence input");
        if (poolSize == 0 || phase >= poolSize) return -1;
        if (poolSize == 1) return 0;
        int offset = Integer.remainderUnsigned(seed, poolSize);
        int step = step(seed, poolSize);
        return (int) ((offset + (long) phase * step) % poolSize);
    }

    /** Used once when meshing a block's appearance, not once per frame or fragment. */
    public static int rank(int seed, int candidate, int poolSize) {
        if (candidate < 0 || candidate >= poolSize) throw new IllegalArgumentException("Candidate outside pool");
        if (poolSize == 1) return 0;
        long a = step(seed, poolSize), b = poolSize, x = 1, y = 0;
        while (b != 0) {
            long q = a / b, remainder = a - q * b; a = b; b = remainder;
            long next = x - q * y; x = y; y = next;
        }
        long offset = Integer.remainderUnsigned(seed, poolSize);
        return (int) Math.floorMod((candidate - offset) * Math.floorMod(x, poolSize), poolSize);
    }

    /** Independent fractional attempt offsets prevent neighboring blocks from sharing phase boundaries. */
    public static float jitter(int seed) { return (mix(seed ^ 0x68bc21eb) >>> 8) * (1.0f / 16_777_216.0f); }

    /** Every logical pool contains its contextual original appearance, at index basePoolSize. */
    public static float discoveryThreshold(int seed, int basePoolSize, int matchingSourceIndex) {
        int count = basePoolSize + 1;
        int correctRank = rank(seed, basePoolSize, count);
        if (matchingSourceIndex >= 0) correctRank = Math.min(correctRank, rank(seed, matchingSourceIndex, count));
        return correctRank - jitter(seed);
    }

    private static int gcd(int a, int b) {
        while (b != 0) { int remainder = a % b; a = b; b = remainder; }
        return a;
    }

    private static int step(int seed, int count) {
        int step = 1 + Integer.remainderUnsigned(mix(seed), count - 1);
        while (gcd(step, count) != 1) step = step == count - 1 ? 1 : step + 1;
        return step;
    }

    private static int mix(int value) {
        value ^= value >>> 16;
        value *= 0x7feb352d;
        value ^= value >>> 15;
        value *= 0x846ca68b;
        return value ^ (value >>> 16);
    }
}
