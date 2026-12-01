package dev.realitypending.fabric1211.sodium0613;

import dev.realitypending.core.TexturePool;

public final class AdapterChecks {
    public static void main(String[] args) {
        for (int x = -17; x <= 17; x++) {
            for (int y = -65; y <= 65; y++) {
                for (int z = -17; z <= 17; z++) {
                    for (TexturePool pool : TexturePool.values()) {
                        int word = QuadMetadata.encode(x, y, z, 65535, pool);
                        require(QuadMetadata.sourceId(word) == 65535);
                        require(QuadMetadata.localX(word) == (x & 15));
                        require(QuadMetadata.localY(word) == (y & 15));
                        require(QuadMetadata.localZ(word) == (z & 15));
                        require(((word >>> 28) & 1) == pool.ordinal());
                        require((word >>> 29) == 0);
                    }
                }
            }
        }
        require(QuadMetadata.encode(0, 0, 0, 0, TexturePool.OPAQUE) == 0);
        require(QuadMetadata.encode(0, 0, 0, -1, TexturePool.OPAQUE) == 0);
        require(QuadMetadata.encode(0, 0, 0, 65536, TexturePool.OPAQUE) == 0);
        require(QuadMetadata.encode(0, 0, 0, 1, null) == 0);
        require(BackendProfile.matches("1.21.1", "0.6.13+mc1.21.1", false));
        require(!BackendProfile.matches("26.1", "0.6.13+mc1.21.1", false));
        require(!BackendProfile.matches("1.21.1", "0.8.13+mc1.21.1", false));
        require(!BackendProfile.matches("1.21.1", "0.6.13+mc1.21.1", true));
        require(!BackendProfile.matches("1.21.1", null, false));
        System.out.println("Adapter contracts passed: metadata coordinates/overflow/reserved bits, exact profile gate");
        System.out.println("These checks do not compile Mixins, link shaders, or test a Minecraft runtime.");
    }

    private static void require(boolean value) {
        if (!value) throw new AssertionError("Adapter contract failed");
    }
}
