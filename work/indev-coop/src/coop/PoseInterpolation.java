package coop;

/** Time-based blending for entity and player snapshots. */
class PoseInterpolation {
    private static final long BLEND_NANOS = Wire.TICK_NANOS * 3 / 2;
    private final int[] angles;
    private final long blendNanos;
    private float[] from;
    private float[] target;
    private long start;

    PoseInterpolation() { this(3, 4, 6); }

    PoseInterpolation(int... angles) { this(BLEND_NANOS, angles); }

    PoseInterpolation(long blendNanos, int[] angles) {
        this.blendNanos = blendNanos;
        this.angles = angles;
    }

    void update(float[] next, long now) {
        if (target == null || Math.abs(next[0] - target[0]) > 8
                || Math.abs(next[1] - target[1]) > 8 || Math.abs(next[2] - target[2]) > 8) {
            from = next.clone();
        } else {
            float amount = progress(now);
            for (int i = 0; i < from.length; i++) from[i] = value(i, amount);
            for (int angle : angles) {
                next[angle] = from[angle] + (float) Math.IEEEremainder(next[angle] - from[angle], 360);
            }
        }
        target = next;
        start = now;
    }

    float progress(long now) {
        return Math.max(0, Math.min(1, (float) (now - start) / blendNanos));
    }

    float value(int component, float amount) {
        return from[component] + (target[component] - from[component]) * amount;
    }
}
