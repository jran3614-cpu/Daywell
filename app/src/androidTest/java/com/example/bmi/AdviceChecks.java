package com.example.bmi;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Exercises the read-only advice rules and the real screen in the isolated app only. */
final class AdviceChecks {
    private final Instrumentation ins;private final Context context;private int checks;
    private AdviceChecks(Instrumentation ins,Context context){this.ins=ins;this.context=context;}
    static String run(Instrumentation ins,Context context)throws Exception{return new AdviceChecks(ins,context).run();}
    private void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private void near(double expected,double actual,String why){check(Math.abs(expected-actual)<.000001,why);}
    private void idle(){ins.waitForIdleSync();SystemClock.sleep(500);ins.waitForIdleSync();}
    private Models.Meal meal(String name,double grams,double energy,double percent,int category) {
        Models.Meal meal=new Models.Meal();meal.category=category;Models.Item item=new Models.Item();
        item.name=name;item.grams=grams;item.per100=energy;item.percent=percent;meal.items.add(item);return meal;
    }
    private Models.Profile profile(){Models.Profile p=new Models.Profile();p.height=175;p.weight=80;p.age=30;p.sex=1;p.activity=2;p.goal=2;p.target=600;return p;}
    private String texts(View view) {
        StringBuilder out=new StringBuilder();if(view instanceof TextView)out.append(((TextView)view).getText()).append('\n');
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++)out.append(texts(((ViewGroup)view).getChildAt(i)));return out.toString();
    }
    private Button button(View view,String label) {
        if(view instanceof Button && label.contentEquals(((Button)view).getText()))return (Button)view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){Button b=button(((ViewGroup)view).getChildAt(i),label);if(b!=null)return b;}return null;
    }
    private void capture(String name)throws Exception {
        SystemClock.sleep(750);Bitmap bitmap=ins.getUiAutomation().takeScreenshot();
        try(FileOutputStream out=new FileOutputStream(new File(context.getExternalFilesDir(null),name))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}bitmap.recycle();
    }
    private String run()throws Exception {
        check(context.getPackageName().endsWith(".verification"),"isolated app required");
        Models.Profile p=profile();String day=DayClock.day();
        Models.Meal rice=meal("TEST 番茄炒蛋盖饭",300,150,50,1),drink=meal("TEST 奶茶",500,80,100,3);
        Models.Meal yesterday=meal("TEST yesterday",1000,100,100,2);yesterday.day="2000-01-01";
        rice.items.get(0).source="model_edited";
        List<Models.Meal> input=new ArrayList<>(Arrays.asList(rice,drink,yesterday));String riceJson=rice.itemsJson();
        DietAdvice.Report report=DietAdvice.analyze(p,input,day);
        near(625,report.total,"half of 450 plus 400 equals 625; historical meal excluded");
        check(report.meals==2 && report.categories[1] && report.categories[3] && !report.categories[2],"confirmed category coverage only");
        check(report.over(),"625 exceeds target 600");near(25,report.total-report.target,"budget difference");
        check(report.foods.get(0).mealId.equals(drink.id),"rank uses consumed calories");near(150,report.foods.get(1).grams,"actual eaten grams");
        near(400,report.priority().kcal,"largest contributor chosen");check(report.modelEstimate,"edited model estimates remain labelled");
        check(input.get(0)==rice && rice.itemsJson().equals(riceJson),"analysis does not mutate order or food values");near(600,p.target,"target unchanged");
        p.target=625;check(!DietAdvice.analyze(p,input,day).over(),"exact budget is not over");
        p.target=1000;check(!DietAdvice.analyze(p,input,day).over(),"within budget");
        p.target=0;check(!DietAdvice.analyze(p,input,day).hasBudget,"no automatic target");
        p.target=1;p.weight=45;DietAdvice.Report low=DietAdvice.analyze(p,input,day);
        check(low.underweight && !low.hasBudget && !low.over() && low.priority()==null,"underweight overrides even a stale target");
        check(AdviceText.tip(context,low,low.foods.get(0)).equals(context.getString(R.string.advice_check,drink.items.get(0).name)),"no reduction or drink replacement for underweight");
        check(AdviceText.action(context,low).equals(context.getString(R.string.suggest_underweight)),"underweight action guard");
        check(!DietAdvice.analyze(null,input,day).hasBudget,"missing profile is neutral");
        DietAdvice.Report empty=DietAdvice.analyze(profile(),Collections.emptyList(),day);
        check(empty.meals==0 && empty.priority()==null && empty.foods.isEmpty(),"empty day is unrecorded, not a completed zero-intake day");
        DietAdvice.Report water=DietAdvice.analyze(profile(),Arrays.asList(meal("water",300,0,100,3)),day);
        check(water.meals==1 && water.total==0 && water.foods.isEmpty() && water.priority()==null,"zero-calorie drink avoids meaningless ranking and divide-by-zero");
        for(String name:new String[]{"奶茶","可乐","果汁","bubble tea","COLA","apple juice","ミルクティー","ジュース"})check(DietAdvice.hint(name)==DietAdvice.Hint.DRINK,"drink cue: "+name);
        for(String name:new String[]{"炸鸡","油条","薯条","fried chicken","deep-fried fish","天ぷら","唐揚げ"})check(DietAdvice.hint(name)==DietAdvice.Hint.FRIED,"fried cue: "+name);
        for(String name:new String[]{"无糖奶茶","無糖コーラ","sugar-free cola","unsweetened milk tea","diet soda","no sugar juice","可乐鸡翅","milk tea cake","soda bread","cola candy","chocolate","空气炸鸡","非油炸薯条","air-fried chicken","non-fried chicken","蔬菜盖饭","三明治"})check(DietAdvice.hint(name)==DietAdvice.Hint.REVIEW,"neutral fallback: "+name);
        p=profile();drink.items.get(0).percent=25;report=DietAdvice.analyze(p,input,day);near(325,report.total,"edit recomputes total");
        check(report.foods.get(0).mealId.equals(rice.id),"edit recomputes ranking");
        input.remove(rice);near(100,DietAdvice.analyze(p,input,day).total,"deletion removes contribution");
        near(1000,DietAdvice.analyze(p,input,"2000-01-01").total,"different day recomputes from its own records");
        uiChecks();return "PASS: "+checks+" food-advice calculation, safety, localization, UI and data-preservation assertions (fixtures only)\n";
    }
    private void uiChecks()throws Exception {
        AppStore store=AppStore.get(context);boolean seeded=store.profile()==null;String language=AppLocale.language(context);
        List<Models.Meal> original=store.meals(DayClock.day());StringBuilder initial=new StringBuilder();for(Models.Meal m:original)initial.append(m.id).append(m.itemsJson());
        SharedPreferences drafts=context.getSharedPreferences("drafts",0);String savedDraft=drafts.getString("meal","");
        Models.Meal food=meal("TEST 炸鸡饭",600,300,100,1),drink=meal("TEST 奶茶",500,180,100,3);
        food.items.get(0).source="model";Activity activity=null;
        Instrumentation.ActivityMonitor monitor=ins.addMonitor(AdviceActivity.class.getName(),null,false);
        try {
            if(seeded)store.saveProfile(profile());store.saveMeal(food);store.saveMeal(drink);
            // A draft is deliberately present; reading advice must neither include nor replace it.
            String pending=new org.json.JSONObject().put("id",UUID.randomUUID().toString()).put("items",new org.json.JSONArray()).toString();
            drafts.edit().putString("meal",pending).commit();
            activity=ins.startActivitySync(new Intent(context,AdviceActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));idle();
            for(String tag:new String[]{"zh-CN","en","ja"}) {
                Activity previous=activity;ins.runOnMainSync(()->AppLocale.set(previous,tag));idle();activity=monitor.getLastActivity();
                String all=texts(activity.findViewById(R.id.content));
                check(all.contains("TEST 炸鸡饭") && all.contains("TEST 奶茶") && all.contains("1800"),tag+" actual food evidence is visible");
                check(all.contains(activity.getString(R.string.advice_partial)) && all.contains(activity.getString(R.string.advice_model_note)),tag+" incomplete and estimated-data limits visible");
                capture("advice-25-"+tag+".png");
                Activity screen=activity;ins.runOnMainSync(()->((ScrollView)screen.findViewById(R.id.pageScroll)).scrollTo(0,((ViewGroup)screen.findViewById(R.id.content)).getChildAt(4).getTop()));idle();capture("advice-food-25-"+tag+".png");
            }
            Activity screen=activity;ins.runOnMainSync(()->button(screen.findViewById(R.id.content),screen.getString(R.string.advice_review_meal)).performClick());idle();
            android.view.accessibility.AccessibilityNodeInfo root=ins.getUiAutomation().getRootInActiveWindow();
            check(!root.findAccessibilityNodeInfosByText(activity.getString(R.string.pending_draft_message)).isEmpty(),"review respects an existing unrelated draft");root.recycle();
            ins.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);idle();
            check(pending.equals(drafts.getString("meal","")),"advice and navigation leave draft byte-for-byte unchanged");
            food.items.get(0).percent=50;store.saveMeal(food);Activity before=activity;ins.runOnMainSync(before::recreate);idle();activity=monitor.getLastActivity();
            check(texts(activity.findViewById(R.id.content)).contains("900"),"screen refresh reflects edited portion");
            store.deleteMeal(food.id);before=activity;Activity deleting=before;ins.runOnMainSync(deleting::recreate);idle();activity=monitor.getLastActivity();
            check(!texts(activity.findViewById(R.id.content)).contains("TEST 炸鸡饭"),"screen refresh removes deleted food");
            StringBuilder after=new StringBuilder();for(Models.Meal m:store.meals(DayClock.day()))if(!m.id.equals(drink.id))after.append(m.id).append(m.itemsJson());
            check(initial.toString().equals(after.toString()),"pre-existing meals stay unchanged");
        } finally {
            if(activity!=null){Activity closing=activity;ins.runOnMainSync(()->{AppLocale.set(closing,language);closing.finish();});idle();}
            store.deleteMeal(food.id);store.deleteMeal(drink.id);drafts.edit().putString("meal",savedDraft).commit();
            if(seeded){store.getWritableDatabase().delete("profile",null,null);store.getWritableDatabase().delete("weights",null,null);store.getWritableDatabase().delete("plans",null,null);}
            ins.removeMonitor(monitor);
        }
    }
}
