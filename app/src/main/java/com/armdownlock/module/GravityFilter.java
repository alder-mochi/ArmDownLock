package com.armdownlock.module;

/** TYPE_GRAVITY is preferred; accelerometer fallback uses a low-pass filter. */
public final class GravityFilter {
    private float[] filtered;
    public void reset() { filtered = null; }
    public float[] add(float x, float y, float z, boolean direct) {
        double n = Math.sqrt((double)x*x + (double)y*y + (double)z*z);
        if (!Double.isFinite(n) || n < 6.5 || n > 13.5) return null;
        if (direct) return PoseEngine.unit(new float[]{x,y,z});
        if (filtered == null) filtered = new float[]{x,y,z};
        else {
            filtered[0] = 0.72f*filtered[0]+0.28f*x;
            filtered[1] = 0.72f*filtered[1]+0.28f*y;
            filtered[2] = 0.72f*filtered[2]+0.28f*z;
        }
        return PoseEngine.unit(filtered);
    }
}
