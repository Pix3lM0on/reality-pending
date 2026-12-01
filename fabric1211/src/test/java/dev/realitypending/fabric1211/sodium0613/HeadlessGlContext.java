package dev.realitypending.fabric1211.sodium0613;

/** Test-only EGL bridge, separate from normal build/check because it needs native EGL libraries. */
final class HeadlessGlContext {
    private HeadlessGlContext() { }
    static native void create();
    static native void destroy();
}
