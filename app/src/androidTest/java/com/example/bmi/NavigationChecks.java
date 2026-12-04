package com.example.bmi;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.File;
import java.io.FileOutputStream;

/** Native UI checks and screenshots; only runs in the isolated verification app. */
final class NavigationChecks {
    static String run(Instrumentation ins,Context context)throws Exception {
        if(!context.getPackageName().endsWith(".verification"))throw new AssertionError("isolated package required");
        AppStore store=AppStore.get(context);boolean seeded=store.profile()==null;
        Activity activity=null;int checks=0;
        try {
            if(seeded){Models.Profile p=new Models.Profile();p.height=175;p.weight=75;p.age=28;p.sex=1;p.activity=2;p.goal=2;store.saveProfile(p);}
            activity=ins.startActivitySync(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            ins.waitForIdleSync();SystemClock.sleep(500);capture(ins,context,"home-23.png");
            Activity home=activity;
            if(home.findViewById(R.id.headerAction).getVisibility()!=android.view.View.GONE)throw new AssertionError("history remains on header");checks++;
            ins.runOnMainSync(()->home.findViewById(R.id.settingsButton).performClick());ins.waitForIdleSync();SystemClock.sleep(300);
            AccessibilityNodeInfo root=ins.getUiAutomation().getRootInActiveWindow();
            for(int label:new int[]{R.string.nav_today,R.string.edit_profile,R.string.history,R.string.advice_title,R.string.body_title,R.string.language,R.string.recognition_settings,R.string.privacy}) {
                if(root.findAccessibilityNodeInfosByText(home.getString(label)).isEmpty())throw new AssertionError("missing drawer item: "+home.getString(label));checks++;
            }
            root.recycle();capture(ins,context,"sidebar-23.png");
            ins.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);ins.waitForIdleSync();
            if(home.isFinishing())throw new AssertionError("back should close drawer only");checks++;
            return "PASS: "+checks+" homepage/sidebar checks and screenshots (isolated fixture profile)\n";
        } finally {
            if(activity!=null){Activity closing=activity;ins.runOnMainSync(closing::finish);ins.waitForIdleSync();}
            if(seeded){store.getWritableDatabase().delete("profile",null,null);store.getWritableDatabase().delete("weights",null,null);store.getWritableDatabase().delete("plans",null,null);}
        }
    }
    private static void capture(Instrumentation ins,Context context,String name)throws Exception {
        Bitmap bitmap=ins.getUiAutomation().takeScreenshot();
        try(FileOutputStream out=new FileOutputStream(new File(context.getExternalFilesDir(null),name))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}finally{bitmap.recycle();}
    }
}
