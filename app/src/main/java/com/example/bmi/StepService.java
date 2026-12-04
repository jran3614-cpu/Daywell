package com.example.bmi;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.hardware.*;
import android.os.*;
import android.provider.Settings;

public final class StepService extends Service implements SensorEventListener {
    public static final String START="com.example.bmi.START_STEPS",STOP="com.example.bmi.STOP_STEPS";
    public static volatile boolean running;
    private SensorManager sensors;
    private AppStore store;
    private long boot,lastNotification;
    private static final int NOTIFICATION=7;
    @Override public void onCreate(){super.onCreate();store=AppStore.get(this);sensors=(SensorManager)getSystemService(SENSOR_SERVICE);}
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        if(intent!=null && STOP.equals(intent.getAction())) {stopCounting();return START_NOT_STICKY;}
        if(intent==null && !getSharedPreferences("settings",MODE_PRIVATE).getBoolean("counting",false)){stopSelf();return START_NOT_STICKY;}
        startForeground(NOTIFICATION,notification());
        if(Build.VERSION.SDK_INT>=29 && checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION)!=PackageManager.PERMISSION_GRANTED){stopCounting();return START_NOT_STICKY;}
        Sensor sensor=sensors.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        if(sensor==null){stopCounting();return START_NOT_STICKY;}
        if(intent!=null && START.equals(intent.getAction()))store.resetBaseline();
        boot=bootId();
        try {
            if(!running && !sensors.registerListener(this,sensor,SensorManager.SENSOR_DELAY_NORMAL)){stopCounting();return START_NOT_STICKY;}
        }catch(SecurityException e){stopCounting();return START_NOT_STICKY;}
        running=true;getSharedPreferences("settings",MODE_PRIVATE).edit().putBoolean("counting",true).commit();
        return START_STICKY;
    }
    private long bootId() {
        if(Build.VERSION.SDK_INT>=24) {
            int n=Settings.Global.getInt(getContentResolver(),Settings.Global.BOOT_COUNT,-1);if(n>=0)return n;
        }
        SharedPreferences p=getSharedPreferences("steps",MODE_PRIVATE);long now=System.currentTimeMillis()-SystemClock.elapsedRealtime();
        long old=p.getLong("bootAnchor",Long.MIN_VALUE);
        if(old!=Long.MIN_VALUE && Math.abs(old-now)<120000)return old;
        p.edit().putLong("bootAnchor",now).commit();return now;
    }
    private Notification notification() {
        Context c=AppLocale.wrap(this);NotificationManager manager=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        if(Build.VERSION.SDK_INT>=26)manager.createNotificationChannel(new NotificationChannel("steps",c.getString(R.string.notification_channel),NotificationManager.IMPORTANCE_LOW));
        int flags=PendingIntent.FLAG_UPDATE_CURRENT;if(Build.VERSION.SDK_INT>=23)flags|=PendingIntent.FLAG_IMMUTABLE;
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),flags);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,StepService.class).setAction(STOP),flags);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,"steps"):new Notification.Builder(c);
        long count=store.steps(DayClock.day())[0];
        return b.setSmallIcon(R.drawable.ic_steps).setContentTitle(c.getString(R.string.notification_title))
                .setContentText(c.getString(R.string.notification_text,count)).setContentIntent(open).setOngoing(true)
                .setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_SERVICE).addAction(0,c.getString(R.string.stop_steps),stop).build();
    }
    private void stopCounting(){getSharedPreferences("settings",MODE_PRIVATE).edit().putBoolean("counting",false).commit();store.resetBaseline();sensors.unregisterListener(this);running=false;stopForeground(true);stopSelf();}
    @Override public void onSensorChanged(SensorEvent e) {
        if(!running || e.sensor.getType()!=Sensor.TYPE_STEP_COUNTER || !HealthMath.finite(e.values[0]) || e.values[0]<0)return;
        if(Build.VERSION.SDK_INT>=29 && checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION)!=PackageManager.PERMISSION_GRANTED){stopCounting();return;}
        long elapsed=e.timestamp/1000000;long wall=System.currentTimeMillis()-(SystemClock.elapsedRealtime()-elapsed);
        store.acceptSteps((long)e.values[0],elapsed,wall,boot);
        if(SystemClock.elapsedRealtime()-lastNotification>10000){((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(NOTIFICATION,notification());lastNotification=SystemClock.elapsedRealtime();}
    }
    @Override public void onAccuracyChanged(Sensor s,int n) { }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){super.onConfigurationChanged(config);if(running)((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(NOTIFICATION,notification());}
    @Override public void onDestroy(){sensors.unregisterListener(this);running=false;super.onDestroy();}
}
