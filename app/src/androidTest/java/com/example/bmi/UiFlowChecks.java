package com.example.bmi;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.io.File;
import java.io.FileOutputStream;

/** Drives actual framework Activities on the isolated verification installation. */
final class UiFlowChecks {
    private final Instrumentation ins;
    private final Context context;
    private int checks;
    private UiFlowChecks(Instrumentation i,Context c){ins=i;context=c;}
    static String run(Instrumentation i,Context c) throws Exception{return new UiFlowChecks(i,c).run();}
    private void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private void idle(){ins.waitForIdleSync();SystemClock.sleep(350);ins.waitForIdleSync();}
    private Activity latest(Instrumentation.ActivityMonitor monitor){idle();Activity a=monitor.getLastActivity();if(a==null)throw new AssertionError("Activity not shown");return a;}
    private Activity open(Class<?> type){Activity a=ins.startActivitySync(new Intent(context,type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));idle();return a;}
    private void value(Activity a,int id,String text){ins.runOnMainSync(()->((EditText)a.findViewById(id)).setText(text));}
    private String value(Activity a,int id){return ((EditText)a.findViewById(id)).getText().toString();}
    private void choose(Activity a,int id,int n){ins.runOnMainSync(()->((Spinner)a.findViewById(id)).setSelection(n));idle();}
    private Button button(View view,String text){if(view instanceof Button && text.contentEquals(((Button)view).getText()))return (Button)view;
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int n=0;n<group.getChildCount();n++){Button b=button(group.getChildAt(n),text);if(b!=null)return b;}}return null;}
    private void click(Activity a,int label){ins.runOnMainSync(()->{Button b=button(a.findViewById(R.id.content),a.getString(label));if(b==null)throw new AssertionError("Missing button "+label);b.performClick();});idle();}
    private void language(Activity a,String tag){ins.runOnMainSync(()->AppLocale.set(a,tag));idle();}
    private void screenshot(String name) throws Exception{idle();Bitmap bitmap=ins.getUiAutomation().takeScreenshot();try(FileOutputStream out=new FileOutputStream(new File(context.getExternalFilesDir(null),name))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}bitmap.recycle();}
    private String run() throws Exception {
        check(context.getPackageName().endsWith(".verification"),"UI tests require isolated application ID");
        AppStore store=AppStore.get(context);check(store.profile()==null,"UI test requires a fresh verification installation");
        Instrumentation.ActivityMonitor profiles=ins.addMonitor(ProfileActivity.class.getName(),null,false);
        Instrumentation.ActivityMonitor mains=ins.addMonitor(MainActivity.class.getName(),null,false);
        Instrumentation.ActivityMonitor meals=ins.addMonitor(MealActivity.class.getName(),null,false);
        open(MainActivity.class);Activity profile=latest(profiles);
        check(profile.getResources().getConfiguration().locale.getLanguage().equals("zh"),"fresh English-system device defaults to Chinese");
        check(((Spinner)profile.findViewById(104)).getSelectedItemPosition()==0,"sex not preselected");
        check(((Spinner)profile.findViewById(106)).getSelectedItemPosition()==0,"goal not preselected");
        screenshot("first-use-zh.png");click(profile,R.string.save_profile);check(((EditText)profile.findViewById(101)).getError()!=null,"empty validation");
        value(profile,101,"175");value(profile,102,"80");value(profile,103,"17");choose(profile,104,1);choose(profile,105,2);choose(profile,106,2);
        click(profile,R.string.save_profile);check(store.profile()==null,"minor profile rejected");
        value(profile,103,"30");value(profile,102,"NaN");click(profile,R.string.save_profile);check(store.profile()==null,"NaN rejected");value(profile,102,"80");
        value(profile,107,"5000");language(profile,"ja");profile=latest(profiles);
        check(value(profile,102).equals("80"),"profile input survives language");check(((Spinner)profile.findViewById(106)).getSelectedItemPosition()==2,"goal survives language");
        Activity beforeRotation=profile;ins.runOnMainSync(()->beforeRotation.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));profile=latest(profiles);
        check(value(profile,107).equals("5000"),"profile input survives rotation");Activity rotated=profile;ins.runOnMainSync(()->rotated.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));profile=latest(profiles);
        language(profile,"zh-CN");profile=latest(profiles);click(profile,R.string.save_profile);
        check(store.profile()!=null,"profile saved");check(Math.abs(store.profile().target-2518.2)<0.0001,"UI plan target");
        Activity main=latest(mains);screenshot("home-empty-zh.png");
        Activity meal=open(MealActivity.class);String originalDraft=context.getSharedPreferences("drafts",0).getString("meal","");check(!originalDraft.isEmpty(),"draft persisted before confirmation");
        value(meal,1000,"测试米饭");value(meal,1001,"150");value(meal,1002,"50");click(meal,R.string.confirm_meal);
        check(store.meals(DayClock.day()).isEmpty(),"incomplete food not counted");
        value(meal,1003,"200");click(meal,R.string.add_food);
        value(meal,1010,"测试牛奶");value(meal,1011,"200");value(meal,1012,"100");value(meal,1013,"50");choose(meal,201,1);
        language(meal,"en");meal=latest(meals);check(value(meal,1000).equals("测试米饭"),"confirmed-content language untouched");check(value(meal,1011).equals("200"),"multi-food draft survives language");
        Activity oldMeal=meal;ins.runOnMainSync(oldMeal::recreate);meal=latest(meals);check(value(meal,1002).equals("50"),"portion survives recreation");
        Activity toSave=meal;ins.runOnMainSync(()->{Button save=button(toSave.findViewById(R.id.content),toSave.getString(R.string.confirm_meal));save.performClick();save.performClick();});idle();
        check(store.meals(DayClock.day()).size()==1,"rapid duplicate save yields one meal");check(Math.abs(store.meals(DayClock.day()).get(0).total()-250)<0.0001,"UI multiple-food intake equals 250");
        main=latest(mains);screenshot("home-en.png");language(main,"ja");main=latest(mains);screenshot("home-ja.png");language(main,"zh-CN");main=latest(mains);screenshot("home-zh.png");
        String mealId=store.meals(DayClock.day()).get(0).id;
        Activity editing=ins.startActivitySync(new Intent(context,MealActivity.class).putExtra("mealId",mealId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));idle();
        value(editing,1001,"200");click(editing,R.string.confirm_meal);check(Math.abs(store.meal(mealId).total()-300)<0.0001,"UI editing recalculates daily intake");
        Activity reopened=open(ProfileActivity.class);value(reopened,102,"79");click(reopened,R.string.save_profile);check(store.weights().size()==2,"UI weight edit appends history");
        Activity history=open(HistoryActivity.class);screenshot("history-zh.png");ins.runOnMainSync(history::finish);idle();
        // Keep a deliberately incomplete draft for external force-stop/relaunch verification.
        Activity draft=open(MealActivity.class);value(draft,1000,"未完成测试餐");value(draft,1001,"123");value(draft,1002,"75");
        ins.runOnMainSync(draft::finish);idle();
        check(!context.getSharedPreferences("drafts",0).getString("meal","").isEmpty(),"back navigation retains draft");
        return "PASS: "+checks+" real Activity UI assertions; screenshots in verification app external files\n";
    }
}
