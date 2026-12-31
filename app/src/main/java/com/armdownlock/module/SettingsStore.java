package com.armdownlock.module;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;

final class SettingsStore {
    static final String SYSTEM_UI = "com.android.systemui";
    static final String AUTHORITY = "com.armdownlock.module.settings";
    static final Uri URI = Uri.parse("content://" + AUTHORITY + "/config");
    static final String CFG = "config", REPORT = "report";
    static final String NORMAL = "normal", DOWN = "down", ENABLED = "enabled", DRY = "dry";
    static final String ANGLE = "angle", HOLD = "hold", PAUSE = "pause";
    static final String STATUS = "status", STATUS_TIME = "status_time";
    private final Context context;
    private final SharedPreferences p, diag;

    SettingsStore(Context c) {
        context = c.createDeviceProtectedStorageContext();
        p = context.getSharedPreferences("settings", Context.MODE_PRIVATE);
        diag = context.getSharedPreferences("diagnostic", Context.MODE_PRIVATE);
    }
    float[] vector(String key) {
        if (!p.contains(key+"0") || !p.contains(key+"1") || !p.contains(key+"2")) return null;
        return PoseEngine.unit(new float[]{p.getFloat(key+"0",0),p.getFloat(key+"1",0),p.getFloat(key+"2",0)});
    }
    boolean calibrated() {
        return vector(NORMAL)!=null && vector(DOWN)!=null && PoseEngine.angle(vector(NORMAL),vector(DOWN))>=35;
    }
    boolean enabled() { return p.getBoolean(ENABLED,false) && calibrated(); }
    boolean dry() { return p.getBoolean(DRY,true); }
    int angle() { return p.getInt(ANGLE,18); }
    int hold() { return p.getInt(HOLD,900); }
    // Writes are small; commit makes config visible to the provider before notification.
    private void changed(SharedPreferences.Editor e) {
        if (!e.commit()) throw new IllegalStateException("Cannot save settings");
        context.getContentResolver().notifyChange(URI,null);
    }
    void saveVector(String key,float[] v) {
        changed(p.edit().putBoolean(ENABLED,false).putFloat(key+"0",v[0]).putFloat(key+"1",v[1]).putFloat(key+"2",v[2]));
    }
    void setEnabled(boolean v) { changed(p.edit().putBoolean(ENABLED,v && calibrated())); }
    void setDry(boolean v) { changed(p.edit().putBoolean(DRY,v)); }
    void setAngle(int v) { changed(p.edit().putInt(ANGLE,Math.max(10,Math.min(25,v)))); }
    void setHold(int v) { changed(p.edit().putInt(HOLD,Math.max(500,Math.min(2500,v)))); }
    void pause(boolean v) { changed(p.edit().putLong(PAUSE,v ? SystemClock.elapsedRealtime()+12000 : 0)); }
    void clearCalibration() {
        changed(p.edit().putBoolean(ENABLED,false).remove(NORMAL+"0").remove(NORMAL+"1").remove(NORMAL+"2")
                .remove(DOWN+"0").remove(DOWN+"1").remove(DOWN+"2"));
    }
    Bundle snapshot() {
        Bundle b = new Bundle();
        long remaining = p.getLong(PAUSE,0)-SystemClock.elapsedRealtime();
        b.putBoolean(PAUSE,remaining>0 && remaining<=12000);
        b.putBoolean(ENABLED,enabled()); b.putBoolean(DRY,dry());
        b.putInt(ANGLE,angle()); b.putInt(HOLD,hold());
        b.putFloatArray(NORMAL,vector(NORMAL)); b.putFloatArray(DOWN,vector(DOWN));
        return b;
    }
    void record(String status) {
        diag.edit().putString(STATUS,status).putLong(STATUS_TIME,System.currentTimeMillis()).apply();
    }
    String status() { return diag.getString(STATUS,"尚未收到系统界面运行状态。"); }
    long statusTime() { return diag.getLong(STATUS_TIME,0); }
}
