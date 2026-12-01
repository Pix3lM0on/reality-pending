package dev.realitypending.core;

import java.util.ArrayDeque;
import java.util.Objects;

/** Fixed wall-time integration with interpolated player motion; render FPS never counts attempts. */
public final class FixedSearchClock {
    @FunctionalInterface public interface Step {
        void advance(long startNanos, long endNanos, PlayerAnchor midpoint);
    }
    private record Sample(long time, PlayerAnchor player) { }
    private final long interval;
    private final ArrayDeque<Sample> path = new ArrayDeque<>();
    private long origin, lastFrame, tick;
    public FixedSearchClock(int updatesPerSecond) {
        if (updatesPerSecond < 1 || 1_000_000_000L % updatesPerSecond != 0) throw new IllegalArgumentException("Invalid update rate");
        interval = 1_000_000_000L / updatesPerSecond;
    }
    public void reset() { path.clear(); }
    /** Render one completed integration interval behind, so interpolation never predicts/rewinds. */
    public float fraction(long now) {
        return path.isEmpty() ? 0 : (float) Math.max(0, Math.min(1, (double) (now - origin - tick) / interval));
    }
    public void advance(long now, PlayerAnchor player, Step step) {
        Objects.requireNonNull(player); Objects.requireNonNull(step);
        if (path.isEmpty()) {
            origin = lastFrame = now; tick = 0; path.add(new Sample(0, player)); return;
        }
        if (now - lastFrame < 0) throw new IllegalArgumentException("Non-monotonic clock");
        lastFrame = now;
        long time = now - origin;
        if (path.getLast().time == time) path.removeLast();
        path.addLast(new Sample(time, player));
        while (time - tick >= interval) {
            PlayerAnchor midpoint = sample(tick + interval / 2);
            step.advance(origin + tick, origin + tick + interval, midpoint);
            tick += interval;
            // Keep the last sample before the next integration interval, plus newer samples.
            while (path.size() > 1) {
                Sample first = path.removeFirst();
                if (path.getFirst().time > tick) { path.addFirst(first); break; }
            }
        }
    }
    private PlayerAnchor sample(long time) {
        Sample previous = path.getFirst();
        for (Sample next : path) {
            if (next.time >= time) {
                if (next.time == previous.time) return previous.player;
                double f = (double) (time - previous.time) / (next.time - previous.time);
                return new PlayerAnchor(previous.player.x() + (next.player.x() - previous.player.x()) * f,
                        previous.player.y() + (next.player.y() - previous.player.y()) * f,
                        previous.player.z() + (next.player.z() - previous.player.z()) * f);
            }
            previous = next;
        }
        return previous.player;
    }
}
