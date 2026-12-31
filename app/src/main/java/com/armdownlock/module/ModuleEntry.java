package com.armdownlock.module;

import android.app.Application;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.atomic.AtomicBoolean;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class ModuleEntry implements IXposedHookLoadPackage {
    private static final AtomicBoolean STARTED = new AtomicBoolean();
    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam p) {
        if(!SettingsStore.SYSTEM_UI.equals(p.packageName) || !SettingsStore.SYSTEM_UI.equals(p.processName)) return;
        try {
            XposedHelpers.findAndHookMethod(Application.class,"attach",Context.class,new XC_MethodHook(){
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if(!STARTED.compareAndSet(false,true)) return;
                    Application app=(Application)param.thisObject;
                    // Never block SystemUI start; the runtime owns a dedicated worker.
                    new Handler(Looper.getMainLooper()).postDelayed(()->{
                        try { new LockRuntime(app).start(); }
                        catch(Throwable err) { XposedBridge.log("ArmDownLock: initialization failed: "+err); }
                    },1800);
                }
            });
        } catch(Throwable err) { XposedBridge.log("ArmDownLock: hook failed: "+err); }
    }
}
