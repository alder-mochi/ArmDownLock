package com.armdownlock.module;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

public final class SettingsActivity extends Activity implements SensorEventListener {
    private SettingsStore store;
    private SensorManager sensors;
    private Sensor gravity;
    private TextView normalLabel, downLabel, calibration, status, angleLabel, holdLabel, captureLabel;
    private Switch enabled, dry;
    private Button normalButton, downButton, resetButton;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final GravityFilter filter=new GravityFilter();
    private boolean updating, resumed;
    private String capturing;
    private long start, finish;
    private int samples;
    private double sumX,sumY,sumZ;
    private LinearLayout content;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        store=new SettingsStore(this);
        sensors=getSystemService(SensorManager.class);
        if(sensors!=null) {
            gravity=sensors.getDefaultSensor(Sensor.TYPE_GRAVITY);
            if(gravity==null) gravity=sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22),dp(20),dp(22),dp(24));
        scroll.addView(content);
        setContentView(scroll);
        if(Build.VERSION.SDK_INT>=30) scroll.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars());
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom); return insets;
        });

        text("侧位自动锁屏",28,0xff172a42);
        text("下垂姿态检测 · 保留 HyperOS 抬手亮屏",15,0xff526578);
        space(14);
        enabled=new Switch(this); enabled.setText("启用自动姿态检测"); add(enabled);
        dry=new Switch(this); dry.setText("测试模式（仅记录识别，不息屏）"); add(dry);
        text("首次使用请先校准并保持测试模式，离开设置后按自己的习惯抬手、垂手。",14,0xff526578);
        enabled.setOnCheckedChangeListener((b,value)->{
            if(updating) return;
            if(value && !store.calibrated()) {
                Toast.makeText(this,"请先完成两种不同姿态的校准",Toast.LENGTH_SHORT).show(); render(); return;
            }
            store.setEnabled(value); render();
        });
        dry.setOnCheckedChangeListener((b,value)->{if(!updating) store.setDry(value);});
        space(18);
        text("姿态校准",20,0xff172a42);
        text("每次点击后有 3 秒准备时间，再保持姿态静止 2 秒，结束时会振动。",14,0xff526578);
        normalLabel=text("",15,0xff172a42);
        normalButton=button("校准正常抬手看屏姿态",()->beginCapture(SettingsStore.NORMAL));
        downLabel=text("",15,0xff172a42);
        downButton=button("校准自然垂手姿态",()->beginCapture(SettingsStore.DOWN));
        captureLabel=text("",15,0xff345c89);
        calibration=text("",14,0xff526578);
        resetButton=button("清除两种姿态校准",()->{cancelCapture();store.clearCalibration();render();});
        space(18);
        text("灵敏度",20,0xff172a42);
        angleLabel=text("",15,0xff172a42);
        SeekBar angleBar=new SeekBar(this); angleBar.setMax(15); angleBar.setProgress(store.angle()-10); add(angleBar);
        angleBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar b,int p,boolean user){angleLabel.setText("角度容差："+(p+10)+"°");}
            @Override public void onStartTrackingTouch(SeekBar b){}
            @Override public void onStopTrackingTouch(SeekBar b){store.setAngle(b.getProgress()+10);}
        });
        holdLabel=text("",15,0xff172a42);
        SeekBar holdBar=new SeekBar(this); holdBar.setMax(20); holdBar.setProgress((store.hold()-500)/100); add(holdBar);
        holdBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar b,int p,boolean user){holdLabel.setText("持续时间："+(500+p*100)+" 毫秒");}
            @Override public void onStartTrackingTouch(SeekBar b){}
            @Override public void onStopTrackingTouch(SeekBar b){store.setHold(500+b.getProgress()*100);}
        });
        angleLabel.setText("角度容差："+store.angle()+"°");
        holdLabel.setText("持续时间："+store.hold()+" 毫秒");
        text("若识别不灵敏，先重新校准；若误触，减小角度容差或延长持续时间。",14,0xff526578);
        space(18);
        text("运行诊断",20,0xff172a42);
        status=text("",15,0xff172a42);
        button("刷新运行状态",this::render);
        text("作用域仅需「系统界面」。设置页面打开时自动暂停检测，退出后恢复。开启 HyperOS 自带抬手亮屏即可配合使用。",14,0xff526578);
        text("注意：只能判断手机相对重力的姿态，无法直接知道手臂是否下垂。正常使用姿态与下垂姿态至少相差 35°。",14,0xff526578);
        render();
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void add(View v){ LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.topMargin=dp(7); content.addView(v,p); }
    private void space(int n){View v=new View(this);content.addView(v,new LinearLayout.LayoutParams(1,dp(n)));}
    private TextView text(String s,int size,int color){TextView v=new TextView(this);v.setText(s); v.setTextSize(size); v.setTextColor(color);add(v);return v;}
    private Button button(String label,Runnable action){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setOnClickListener(v->action.run());add(b);return b;}
    private void render(){
        if(enabled==null) return;
        updating=true; enabled.setChecked(store.enabled());dry.setChecked(store.dry());updating=false;
        float[] n=store.vector(SettingsStore.NORMAL), d=store.vector(SettingsStore.DOWN);
        normalLabel.setText(n==null?"正常看屏：未校准":"正常看屏：已校准");
        downLabel.setText(d==null?"自然垂手：未校准":"自然垂手：已校准");
        if(n!=null && d!=null) {
            double diff=PoseEngine.angle(n,d);
            calibration.setText(String.format(Locale.CHINA,"两种姿态相差 %.1f°。%s",diff,diff>=35?"校准有效。":"太相似，请重新校准；无法安全区分。"));
        } else calibration.setText("请分别记录真实看屏及自然下垂时的手机姿态。");
        long stamp=store.statusTime();
        status.setText(store.status()+(stamp>0?"\n"+DateFormat.getDateTimeInstance().format(new Date(stamp)):""));
    }
    private final Runnable heartbeat=new Runnable(){
        @Override public void run(){if(!resumed)return;store.pause(true);render();handler.postDelayed(this,4000);}
    };
    @Override protected void onResume(){super.onResume();resumed=true;handler.removeCallbacks(heartbeat);heartbeat.run();}
    @Override protected void onPause(){resumed=false;handler.removeCallbacks(heartbeat);cancelCapture();store.pause(false);super.onPause();}
    private void beginCapture(String key){
        if(gravity==null){captureLabel.setText("找不到可用传感器。");return;}
        cancelCapture();filter.reset();capturing=key;samples=0;sumX=sumY=sumZ=0;
        start=SystemClock.elapsedRealtime()+3000;finish=start+2000;
        normalButton.setEnabled(false);downButton.setEnabled(false);resetButton.setEnabled(false);
        if(!sensors.registerListener(this,gravity,100000)){cancelCapture();captureLabel.setText("无法读取传感器。");return;}
        handler.post(tick);
    }
    private final Runnable tick=new Runnable(){
        @Override public void run(){
            if(capturing==null)return;
            long now=SystemClock.elapsedRealtime();
            if(now>=finish){completeCapture();return;}
            if(now<start) captureLabel.setText("请调整姿态："+((start-now+999)/1000)+" 秒后采样");
            else captureLabel.setText("正在采样，请保持静止…");
            handler.postDelayed(this,150);
        }
    };
    @Override public void onSensorChanged(SensorEvent e){
        if(capturing==null)return;
        long now=SystemClock.elapsedRealtime();
        float[] u=filter.add(e.values[0],e.values[1],e.values[2],gravity.getType()==Sensor.TYPE_GRAVITY);
        if(u!=null && now>=start && now<finish){samples++;sumX+=u[0];sumY+=u[1];sumZ+=u[2];}
    }
    @Override public void onAccuracyChanged(Sensor s,int accuracy){}
    private void completeCapture(){
        String key=capturing;
        float[] u=PoseEngine.unit(new float[]{(float)sumX,(float)sumY,(float)sumZ});
        double coherence=Math.sqrt(sumX*sumX+sumY*sumY+sumZ*sumZ)/Math.max(1,samples);
        cancelCapture();
        if(samples<10 || u==null || coherence<0.982){captureLabel.setText("姿态不稳定或样本不足，请重新校准。");buzz(100);return;}
        store.saveVector(key,u);render();
        captureLabel.setText("已记录姿态。重新启用检测后生效。");buzz(200);
    }
    private void buzz(long ms){try{Vibrator v=(Vibrator)getSystemService(Context.VIBRATOR_SERVICE);if(v!=null && v.hasVibrator())v.vibrate(VibrationEffect.createOneShot(ms,VibrationEffect.DEFAULT_AMPLITUDE));}catch(Exception ignored){}}
    private void cancelCapture(){
        capturing=null;handler.removeCallbacks(tick);
        if(sensors!=null)sensors.unregisterListener(this);
        if(normalButton!=null){normalButton.setEnabled(true);downButton.setEnabled(true);resetButton.setEnabled(true);}
    }
}
