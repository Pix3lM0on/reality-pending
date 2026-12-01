package dev.realitypending.core;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Render-thread encounter state. Receipt admits a column; submission records its first draw.
 * The adapter must call terrainSubmitted only after appending actual world terrain commands.
 * No mesh builder, renderer, or per-block state is reachable from this class.
 */
public final class AnimationSession {
    private final Thread owner = Thread.currentThread();
    private final AnimationSettings settings;
    private final EncounterHistory history;
    private final Map<ColumnKey, ColumnEncounter> columns = new HashMap<>();
    private boolean connected;
    private boolean hasFrame;
    private long frameNanos;

    public AnimationSession(AnimationSettings settings) {
        this.settings = Objects.requireNonNull(settings);
        history = new EncounterHistory(settings.historyLimit());
    }

    /** A new connection, not a dimension transition or renderer rebuild. */
    public void connect() {
        checkThread();
        reset();
        connected = true;
    }

    public void disconnect() {
        checkThread();
        reset();
        connected = false;
    }

    /** Record receipts even while disabled, preventing later replay on activation. */
    public boolean chunkReceived(ColumnKey column, boolean backendReady) {
        checkThread();
        Objects.requireNonNull(column);
        if (!connected || !history.firstEncounter(column)) return false;
        if (!backendReady || columns.size() >= settings.activeColumnLimit()) return false;
        columns.put(column, null); // admitted, but not yet drawn
        return true;
    }

    /** Once per world frame. This validates time; it does not freeze the player's position. */
    public void beginFrame(long nowNanos, PlayerAnchor playerOrCameraFallback) {
        checkThread();
        Objects.requireNonNull(playerOrCameraFallback);
        if (!connected) throw new IllegalStateException("No world session");
        if (hasFrame && nowNanos - frameNanos < 0) {
            throw new IllegalArgumentException("Clock must be monotonic");
        }
        frameNanos = nowNanos;
        hasFrame = true;
    }

    /** Null means ordinary rendering. Never call this for shadows, previews, or culled faces. */
    public ColumnEncounter terrainSubmitted(ColumnKey column) {
        checkThread();
        if (!connected || !hasFrame || !columns.containsKey(column)) return null;
        ColumnEncounter animation = columns.get(column);
        if (animation == null) {
            animation = new ColumnEncounter(frameNanos);
            columns.put(column, animation);
        }
        return animation;
    }

    public void chunkUnloaded(ColumnKey column) {
        checkThread();
        columns.remove(column);
    }

    /** Resource/backend/dimension change or disable: consume pending encounters, keep history. */
    public void cancelPending() {
        checkThread();
        columns.clear();
        hasFrame = false;
    }

    public int activeColumnCount() { checkThread(); return columns.size(); }
    public int seenColumnCount() { checkThread(); return history.size(); }

    private void reset() {
        columns.clear();
        history.clear();
        hasFrame = false;
    }

    private void checkThread() {
        if (Thread.currentThread() != owner) throw new IllegalStateException("Use the render thread");
    }
}
