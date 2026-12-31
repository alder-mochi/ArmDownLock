package com.armdownlock.module;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Process;

/** Explicitly authenticated Binder interface. Other apps cannot read or modify configuration. */
public final class ConfigProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }
    private void enforceSystemUi() {
        Context c=getContext();
        int uid=Binder.getCallingUid();
        if(uid==Process.myUid()) return;
        try {
            if(uid==c.getPackageManager().getPackageUid(SettingsStore.SYSTEM_UI,0)
                    && SettingsStore.SYSTEM_UI.equals(getCallingPackage())) return;
        } catch(Exception ignored) {}
        throw new SecurityException("Only SystemUI or this app may access configuration");
    }
    @Override public Bundle call(String method,String arg,Bundle extras) {
        enforceSystemUi();
        long token=Binder.clearCallingIdentity();
        try {
            SettingsStore store=new SettingsStore(getContext());
            if(SettingsStore.CFG.equals(method)) return store.snapshot();
            if(SettingsStore.REPORT.equals(method)) {
                if(extras!=null) {
                    String s=extras.getString(SettingsStore.STATUS,"");
                    if(s.length()>200) s=s.substring(0,200);
                    store.record(s);
                }
                return new Bundle();
            }
            throw new IllegalArgumentException("Unknown method");
        } finally { Binder.restoreCallingIdentity(token); }
    }
    @Override public Cursor query(Uri u,String[] p,String s,String[] a,String sort) { throw new UnsupportedOperationException(); }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u,ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u,String s,String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u,ContentValues v,String s,String[] a) { throw new UnsupportedOperationException(); }
}
