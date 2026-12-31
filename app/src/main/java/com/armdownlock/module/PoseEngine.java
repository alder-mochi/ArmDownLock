package com.armdownlock.module;

/** Gravity-vector classifier. No Android dependencies; tested with deterministic synthetic samples. */
public final class PoseEngine {
    public static final long WAKE_GRACE_MS = 1800, NORMAL_DWELL_MS = 350, ARM_WINDOW_MS = 12000;
    private static final long MAX_SAMPLE_GAP_MS = 400;
    private final float[] normal, down;
    private final double tolerance, normalTolerance;
    private final long hold;
    private long graceUntil, normalSince = -1, armedUntil = -1, downSince = -1, last = -1;
    private float[] previous;

    public PoseEngine(float[] normal, float[] down, double tolerance, long holdMillis) {
        this.normal = unit(normal);
        this.down = unit(down);
        if (this.normal == null || this.down == null || angle(this.normal, this.down) < 35)
            throw new IllegalArgumentException("Postures must differ by at least 35 degrees.");
        if (tolerance < 10 || tolerance > 25 || holdMillis < 500 || holdMillis > 2500)
            throw new IllegalArgumentException("Invalid thresholds");
        this.tolerance = tolerance;
        this.normalTolerance = Math.min(30, angle(this.normal, this.down) * 0.48);
        this.hold = holdMillis;
    }
    public void reset(long now) {
        graceUntil = now + WAKE_GRACE_MS;
        normalSince = armedUntil = downSince = last = -1;
        previous = null;
    }
    public boolean update(long now, float[] gravity) {
        float[] u = unit(gravity);
        if (u == null || now < last || (last >= 0 && now - last > MAX_SAMPLE_GAP_MS)) {
            reset(now);
            return false;
        }
        boolean spike = previous != null && angle(previous, u) > 12;
        previous = u;
        last = now;
        if (now < graceUntil) return false;
        double a = angle(u, normal), b = angle(u, down);
        boolean atNormal = a <= normalTolerance && b > tolerance + 6;
        boolean atDown = b <= tolerance && b + 10 < a;
        if (atNormal && !spike) {
            if (normalSince < 0) normalSince = now;
            if (now - normalSince >= NORMAL_DWELL_MS) armedUntil = now + ARM_WINDOW_MS;
            downSince = -1;
            return false;
        }
        normalSince = -1;
        if (now > armedUntil || !atDown || spike) {
            downSince = -1;
            return false;
        }
        if (downSince < 0) downSince = now;
        if (now - downSince < hold) return false;
        reset(now); // one lock per confirmed raised-to-lowered transition
        return true;
    }
    public static float[] unit(float[] v) {
        if (v == null || v.length < 3) return null;
        double n = Math.sqrt((double)v[0]*v[0] + (double)v[1]*v[1] + (double)v[2]*v[2]);
        if (!Double.isFinite(n) || n < 0.001) return null;
        return new float[]{(float)(v[0]/n), (float)(v[1]/n), (float)(v[2]/n)};
    }
    public static double angle(float[] v, float[] w) {
        float[] a = unit(v), b = unit(w);
        if (a == null || b == null) return Double.NaN;
        double dot = (double)a[0]*b[0] + (double)a[1]*b[1] + (double)a[2]*b[2];
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, dot))));
    }
}
