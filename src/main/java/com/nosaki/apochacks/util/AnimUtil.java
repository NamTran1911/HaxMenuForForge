package com.nosaki.apochacks.util;

public final class AnimUtil {
    private AnimUtil() {
    }

    public static float expLerp(float current, float target, float speed, float dt) {
        return current + (target - current) * (1.0f - (float) Math.exp(-speed * dt));
    }

    public static float clamp01(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    public static float easeOutCubic(float t) {
        float clamped = clamp01(t);
        float inverse = 1.0f - clamped;
        return 1.0f - inverse * inverse * inverse;
    }

    public static float deltaSeconds(long previousNanos) {
        return deltaSeconds(previousNanos, System.nanoTime());
    }

    private static float deltaSeconds(long previousNanos, long nowNanos) {
        float dt = previousNanos == 0L
                ? 1.0f / 60.0f
                : (nowNanos - previousNanos) / 1_000_000_000.0f;
        return Math.max(0.001f, Math.min(0.05f, dt));
    }

    public static final class FrameClock {
        private long previousNanos;

        public float tick() {
            long now = System.nanoTime();
            float dt = deltaSeconds(previousNanos, now);
            previousNanos = now;
            return dt;
        }

        public void reset() {
            previousNanos = 0L;
        }
    }
}
