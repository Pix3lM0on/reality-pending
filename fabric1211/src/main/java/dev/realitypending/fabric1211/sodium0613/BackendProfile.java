package dev.realitypending.fabric1211.sodium0613;

/** Detection only. A matching version is necessary but never sufficient to activate GPU hooks. */
public final class BackendProfile {
    public static final String SODIUM_VERSION = "0.6.13+mc1.21.1";
    private BackendProfile() { }

    public static boolean matches(String minecraft, String sodium, boolean irisPresent) {
        return "1.21.1".equals(minecraft) && SODIUM_VERSION.equals(sodium) && !irisPresent;
    }
}
