package com.armdownlock.module;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.PowerManager;
import android.os.SystemClock;
import java.util.Arrays;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

final class LockRuntime implements SensorEventListener {
    private final Context context;
    private final SensorManager sensors;
    private final PowerManager power;
    private final AudioManager audio;
    private final HandlerThread thread = new HandlerThread("ArmDownLock");
    private Handler worker;
    private Sensor gravity;
    private boolean listening, dryRun, failed, providerReachable;
    private PoseEngine engine;
    private String configKey = "";
    private final GravityFilter filter = new GravityFilter();

    LockRuntime(Context c) {
        context=c;
        sensors=c.getSystemService(SensorManager.class);
        power=c.getSystemService(PowerManager.class);
        audio=c.getSystemService(AudioManager.class);
    }
    void start() {
        thread.start(); worker=new Handler(thread.getLooper());
        worker.post(()->{
            try {
                if(sensors==null || power==null) { fail("缺少传感器或电源服务",null); return; }
                gravity=sensors.getDefaultSensor(Sensor.TYPE_GRAVITY);
                if(gravity==null) gravity=sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
                if(gravity==null) { fail("设备没有可用重力/加速度传感器",null); return; }
                IntentFilter events=new IntentFilter();
                events.addAction(Intent.ACTION_SCREEN_ON);
                events.addAction(Intent.ACTION_SCREEN_OFF);
                BroadcastReceiver receiver=new BroadcastReceiver(){
                    @Override public void onReceive(Context c,Intent i) {
                        try {
                            if(Intent.ACTION_SCREEN_OFF.equals(i.getAction())) suspend();
                            else if(Intent.ACTION_SCREEN_ON.equals(i.getAction())) resume();
                        } catch(Throwable t) { fail("屏幕状态监听失败",t); }
                    }
                };
                if(Build.VERSION.SDK_INT>=33)
                    context.registerReceiver(receiver,events,null,worker,Context.RECEIVER_NOT_EXPORTED);
                else context.registerReceiver(receiver,events,null,worker);
                try {
                    context.getContentResolver().registerContentObserver(SettingsStore.URI,false,
                        new ContentObserver(worker){
                            @Override public void onChange(boolean selfChange) { refresh(); }
                        });
                } catch(Throwable t) { log("Config observer unavailable; periodic recheck is active: "+t); }
                log("SystemUI connected / "+gravity.getName());
                report("系统界面已连接；"+gravity.getName());
                if(power.isInteractive()) resume();
            } catch(Throwable t) { fail("初始化失败",t); }
        });
    }
    private final Runnable poll = new Runnable(){
        @Override public void run(){
            if(failed) return;
            try {
                if(power.isInteractive()) { refresh(); worker.postDelayed(this,5000); }
                else suspend();
            } catch(Throwable t) { fail("轮询配置失败",t); }
        }
    };
    private void resume(){
        if(failed) return;
        configKey="";
        if(engine!=null) engine.reset(SystemClock.elapsedRealtime());
        filter.reset();
        worker.removeCallbacks(poll);
        refresh();
        worker.postDelayed(poll,5000);
    }
    private void suspend(){
        worker.removeCallbacks(poll);
        stopSensor(); configKey="";
        if(engine!=null) engine.reset(SystemClock.elapsedRealtime());
    }
    private void refresh(){
        if(failed) return;
        try {
            if(!power.isInteractive()) { stopSensor(); return; }
            Bundle b=context.getContentResolver().call(SettingsStore.URI,SettingsStore.CFG,null,null);
            if(b==null) throw new IllegalStateException("No config");
            if(!providerReachable) {
                providerReachable=true;
                log("Configuration provider connected");
                report("系统界面连接正常，配置已读取。");
            }
            boolean enabled=b.getBoolean(SettingsStore.ENABLED,false), paused=b.getBoolean(SettingsStore.PAUSE,false);
            boolean dry=b.getBoolean(SettingsStore.DRY,true);
            float[] normal=b.getFloatArray(SettingsStore.NORMAL), down=b.getFloatArray(SettingsStore.DOWN);
            int angle=b.getInt(SettingsStore.ANGLE,18), hold=b.getInt(SettingsStore.HOLD,900);
            String key=enabled+"/"+paused+"/"+dry+"/"+angle+"/"+hold+"/"+Arrays.toString(normal)+"/"+Arrays.toString(down);
            if(key.equals(configKey)) return;
            configKey=key;
            stopSensor();
            engine=null; dryRun=dry;
            if(!enabled || paused) return;
            engine=new PoseEngine(normal,down,angle,hold);
            engine.reset(SystemClock.elapsedRealtime());
            filter.reset();
            listening=sensors.registerListener(this,gravity,100000,0,worker);
            if(!listening) fail("无法启动姿态传感器",null);
            else log("Motion detection active ("+(dryRun?"dry run":"lock")+")");
        } catch(Throwable t) {
            // A blocked/unavailable provider means no locking. Retry while screen is on.
            stopSensor(); engine=null; configKey="";
            if(providerReachable) log("Configuration unavailable: "+t);
            providerReachable=false;
        }
    }
    private void stopSensor(){
        if(listening && sensors!=null) sensors.unregisterListener(this);
        listening=false; filter.reset();
    }
    @Override public void onSensorChanged(SensorEvent e) {
        if(failed || !listening || engine==null) return;
        try {
            long now=SystemClock.elapsedRealtime();
            float[] u=filter.add(e.values[0],e.values[1],e.values[2],gravity.getType()==Sensor.TYPE_GRAVITY);
            if(u==null) { engine.reset(now); return; }
            if(!engine.update(now,u)) return;
            // Always re-read current state before performing the action.
            if(!power.isInteractive()) { suspend(); return; }
            Bundle latest=context.getContentResolver().call(SettingsStore.URI,SettingsStore.CFG,null,null);
            if(latest==null || !latest.getBoolean(SettingsStore.ENABLED,false)
                    || latest.getBoolean(SettingsStore.PAUSE,true)
                    || latest.getBoolean(SettingsStore.DRY,true)!=dryRun) { configKey=""; refresh(); return; }
            String latestKey=latest.getBoolean(SettingsStore.ENABLED,false)+"/"+
                    latest.getBoolean(SettingsStore.PAUSE,false)+"/"+latest.getBoolean(SettingsStore.DRY,true)+"/"+
                    latest.getInt(SettingsStore.ANGLE,18)+"/"+latest.getInt(SettingsStore.HOLD,900)+"/"+
                    Arrays.toString(latest.getFloatArray(SettingsStore.NORMAL))+"/"+
                    Arrays.toString(latest.getFloatArray(SettingsStore.DOWN));
            if(!latestKey.equals(configKey)) { configKey=""; refresh(); return; }
            if(audio!=null && audio.getMode()!=AudioManager.MODE_NORMAL) {
                log("Suppressed in non-normal audio mode");
                report("识别到垂手，但通话/通信音频模式中已跳过。"); return;
            }
            if(dryRun) { log("Dry-run: lowered pose detected"); report("测试成功：识别到垂手姿态（未锁屏）。"); return; }
            if(context.checkSelfPermission("android.permission.DEVICE_POWER")!=PackageManager.PERMISSION_GRANTED) {
                fail("当前系统界面缺少 DEVICE_POWER 权限，已停止自动操作",null); return;
            }
            // POWER_BUTTON reason (4), no NO_DOZE flag: preserves native AOD and raise-to-wake.
            XposedHelpers.callMethod(power,"goToSleep",new Class<?>[]{long.class,int.class,int.class},
                    SystemClock.uptimeMillis(),4,0);
            log("Sleep requested");
            report("已请求系统按电源键方式息屏。");
            suspend();
            // If the system ignored sleep, re-arm only after a new grace + viewing pose.
            worker.postDelayed(()->{ if(!failed && power.isInteractive()) resume(); },2200);
        } catch(Throwable t) { fail("姿态锁屏失败，已停止自动操作",t); }
    }
    @Override public void onAccuracyChanged(Sensor sensor,int accuracy) {}
    private void report(String message){
        try {
            Bundle b=new Bundle(); b.putString(SettingsStore.STATUS,message);
            context.getContentResolver().call(SettingsStore.URI,SettingsStore.REPORT,null,b);
        } catch(Throwable ignored){}
    }
    private void log(String message){ XposedBridge.log("ArmDownLock: "+message); }
    private void fail(String message,Throwable t){
        failed=true;
        try { stopSensor(); } catch(Throwable ignored){}
        if(worker!=null) worker.removeCallbacks(poll);
        log(message+(t==null?"":": "+t));
        report(message+"；请检查 LSPosed 日志并重启系统界面。");
    }
}
