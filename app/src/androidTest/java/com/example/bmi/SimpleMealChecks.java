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
import android.widget.*;
import org.json.*;
import java.io.File;
import java.io.FileOutputStream;
import java.util.UUID;

/** Tests the actual collapsed meal screen in the isolated verification application. */
final class SimpleMealChecks {
    private final Instrumentation ins;
    private final Context context;
    private int checks;
    private SimpleMealChecks(Instrumentation ins,Context context){this.ins=ins;this.context=context;}
    static String run(Instrumentation ins,Context context)throws Exception{return new SimpleMealChecks(ins,context).run();}
    private void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private void idle(){ins.waitForIdleSync();SystemClock.sleep(350);ins.waitForIdleSync();}
    private EditText field(Activity a,int id){return (EditText)a.findViewById(id);}
    private Button button(View v,String text){
        if(v instanceof Button && text.contentEquals(((Button)v).getText()))return (Button)v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){
            Button result=button(((ViewGroup)v).getChildAt(i),text);if(result!=null)return result;
        }
        return null;
    }
    private void click(Activity a,int label){ins.runOnMainSync(()->button(a.findViewById(R.id.content),a.getString(label)).performClick());idle();}
    private void value(Activity a,int id,String value){ins.runOnMainSync(()->field(a,id).setText(value));idle();}
    private android.view.accessibility.AccessibilityNodeInfo quickField(int id) {
        android.view.accessibility.AccessibilityNodeInfo root=ins.getUiAutomation().getRootInActiveWindow();
        java.util.List<android.view.accessibility.AccessibilityNodeInfo> found=root.findAccessibilityNodeInfosByViewId(context.getPackageName()+":id/"+context.getResources().getResourceEntryName(id));
        root.recycle();if(found.isEmpty())throw new AssertionError("Quick field not visible: "+id);return found.get(0);
    }
    private void quickValue(int id,String text) {
        android.view.accessibility.AccessibilityNodeInfo node=quickField(id);android.os.Bundle args=new android.os.Bundle();
        args.putCharSequence(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,text);
        if(!node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT,args))throw new AssertionError("set quick field");node.recycle();idle();
    }
    private String quickText(int id){android.view.accessibility.AccessibilityNodeInfo node=quickField(id);String text=node.getText().toString();node.recycle();return text;}
    private void quickClick(Activity a,int label) {
        android.view.accessibility.AccessibilityNodeInfo root=ins.getUiAutomation().getRootInActiveWindow();
        for(android.view.accessibility.AccessibilityNodeInfo node:root.findAccessibilityNodeInfosByText(a.getString(label))) {
            if(node.isClickable()){node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK);node.recycle();root.recycle();idle();return;}node.recycle();
        }
        root.recycle();throw new AssertionError("quick dialog action missing");
    }
    private JSONObject food(String name,Object grams,Object energy)throws Exception{
        return new JSONObject().put("name",name).put("portionGrams",grams).put("kcalPer100g",energy)
                .put("id",UUID.randomUUID().toString()).put("notes","TEST estimate only")
                .put("nutritionSourceDescription","TEST / food-v2-dishes");
    }
    private String run()throws Exception {
        check(context.getPackageName().endsWith(".verification"),"isolated test package");
        SharedPreferences prefs=context.getSharedPreferences("drafts",0);
        String original=prefs.getString("meal",""),language=AppLocale.language(context);
        String id=UUID.randomUUID().toString(),copyId="";Activity a=null;
        AppStore store=AppStore.get(context);int before=store.meals(DayClock.day()).size();
        Instrumentation.ActivityMonitor monitor=ins.addMonitor(MealActivity.class.getName(),null,false);
        try {
            JSONObject response=new JSONObject().put("requestId",UUID.randomUUID().toString()).put("mode","test")
                    .put("foods",new JSONArray().put(food("TEST 番茄炒蛋盖饭",300,150)).put(food("TEST 牛奶",200,50)));
            JSONObject draft=new JSONObject().put("id",id).put("day",DayClock.day()).put("zone",DayClock.zone())
                    .put("time",System.currentTimeMillis()).put("category",1).put("photo","").put("camera","")
                    .put("items",new JSONArray().put(new JSONObject().put("id",UUID.randomUUID().toString()).put("source","user").put("percentText","50")));
            RecognitionDraft.merge(draft,response);
            check(draft.getJSONArray("items").length()==2,"meal choice on empty placeholder does not create extra food");
            prefs.edit().putString("meal",draft.toString()).commit();
            a=ins.startActivitySync(new Intent(context,MealActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));idle();
            check(!field(a,1001).isShown() && !field(a,1011).isShown(),"recognized dishes start collapsed");
            check("300".equals(field(a,1001).getText().toString()) && "150".equals(field(a,1003).getText().toString()),"portion and energy automatically filled");
            check(store.meals(DayClock.day()).size()==before,"recognition does not log a meal");
            click(a,R.string.meal_eat_half);
            check("50".equals(field(a,1002).getText().toString()) && "50".equals(field(a,1012).getText().toString()),"half applies to every dish");
            click(a,R.string.meal_eat_half);
            check("50".equals(field(a,1002).getText().toString()),"half twice is not a quarter");
            click(a,R.string.meal_eat_all);
            check("100".equals(field(a,1002).getText().toString()) && "100".equals(field(a,1012).getText().toString()),"all applies to every dish");
            click(a,R.string.meal_eat_half);
            for(String tag:new String[]{"en","ja","zh-CN"}) {
                Activity previous=a;ins.runOnMainSync(()->AppLocale.set(previous,tag));idle();a=monitor.getLastActivity();
                check("50".equals(field(a,1002).getText().toString()),tag+" retains meal-wide portion");
                check(!field(a,1001).isShown(),tag+" retains collapsed details");
                check(button(a.findViewById(R.id.content),a.getString(R.string.meal_eat_all))!=null,tag+" quick action available");
                Activity screenActivity=a;ins.runOnMainSync(()->((ScrollView)screenActivity.findViewById(R.id.pageScroll)).scrollTo(0,screenActivity.findViewById(R.id.meal_portion_choices).getTop()));idle();
                Bitmap screen=ins.getUiAutomation().takeScreenshot();
                try(FileOutputStream out=new FileOutputStream(new File(context.getExternalFilesDir(null),"simple-meal-"+tag+".png"))){screen.compress(Bitmap.CompressFormat.PNG,100,out);}screen.recycle();
            }
            click(a,R.string.edit_food_details);
            check(field(a,1001).isShown(),"details can be expanded");
            value(a,1002,"25");
            check("50".equals(field(a,1012).getText().toString()),"individual override leaves other dishes unchanged");
            click(a,R.string.hide_food_details);
            Activity old=a;ins.runOnMainSync(old::finish);idle();
            a=ins.startActivitySync(new Intent(context,MealActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));idle();
            check("25".equals(field(a,1002).getText().toString()) && !field(a,1001).isShown(),"reopen preserves custom portion and collapse");
            Activity saving=a;ins.runOnMainSync(()->{Button save=button(saving.findViewById(R.id.content),saving.getString(R.string.confirm_meal));save.performClick();save.performClick();});idle();
            Models.Meal meal=store.meal(id);
            check(meal!=null && Math.abs(meal.total()-162.5)<0.001,"450 kcal dish at quarter plus 100 kcal drink at half = 162.5");
            check(store.meals(DayClock.day()).size()==before+1,"duplicate confirm writes one meal");
            check("model".equals(meal.items.get(0).source),"portion choice does not rewrite nutrition provenance");
            a=ins.startActivitySync(new Intent(context,MealActivity.class).putExtra("copyMealId",id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));idle();
            JSONObject copied=new JSONObject(prefs.getString("meal","{}"));copyId=copied.getString("id");
            check(!id.equals(copyId) && store.meal(copyId)==null,"reuse creates a new unconfirmed draft");
            check("300".equals(field(a,1001).getText().toString()) && "150".equals(field(a,1003).getText().toString()),"reuse prefills weight and energy");
            check(field(a,1002).getText().length()==0 && !field(a,1001).isShown(),"reuse requires a fresh portion choice with details collapsed");
            check(!copied.getJSONArray("items").getJSONObject(0).getString("id").equals(meal.items.get(0).id),"copied dish has independent identity");
            click(a,R.string.meal_eat_all);click(a,R.string.quick_edit);
            check("300".equals(quickText(R.id.quick_grams)) && "150".equals(quickText(R.id.quick_energy)),"quick editor prefills saved estimates");
            quickValue(R.id.quick_grams,"999");quickClick(a,R.string.cancel);
            check("300".equals(field(a,1001).getText().toString()),"cancel does not modify draft weight");
            click(a,R.string.quick_edit);quickValue(R.id.quick_grams,"0");quickClick(a,R.string.apply_to_draft);
            check("0".equals(quickText(R.id.quick_grams)) && "300".equals(field(a,1001).getText().toString()),"invalid zero weight stays in editor without applying");
            quickValue(R.id.quick_grams,"240");quickValue(R.id.quick_energy,"1001");quickClick(a,R.string.apply_to_draft);
            check("1001".equals(quickText(R.id.quick_energy)),"excessive energy is rejected");
            quickValue(R.id.quick_energy,"160");quickValue(R.id.quick_percent,"101");quickClick(a,R.string.apply_to_draft);
            check("101".equals(quickText(R.id.quick_percent)),"excessive percentage is rejected");
            quickValue(R.id.quick_percent,"50");
            Activity rotating=a;ins.runOnMainSync(rotating::recreate);idle();a=monitor.getLastActivity();
            check("240".equals(quickText(R.id.quick_grams)) && "160".equals(quickText(R.id.quick_energy)) && "50".equals(quickText(R.id.quick_percent)),"recreation retains unapplied quick-edit inputs");
            for(String tag:new String[]{"en","ja","zh-CN"}) {
                Activity previous=a;ins.runOnMainSync(()->AppLocale.set(previous,tag));idle();a=monitor.getLastActivity();
                check("240".equals(quickText(R.id.quick_grams)) && "160".equals(quickText(R.id.quick_energy)) && "50".equals(quickText(R.id.quick_percent)),tag+" retains open quick editor and inputs");
                SystemClock.sleep(750);ins.waitForIdleSync();
                Bitmap screen=ins.getUiAutomation().takeScreenshot();
                try(FileOutputStream out=new FileOutputStream(new File(context.getExternalFilesDir(null),"quick-edit-"+tag+".png"))){screen.compress(Bitmap.CompressFormat.PNG,100,out);}screen.recycle();
            }
            quickClick(a,R.string.apply_to_draft);
            check(!field(a,1001).isShown() && "240".equals(field(a,1001).getText().toString()),"quick changes apply while full details stay collapsed");
            check("100".equals(field(a,1012).getText().toString()),"quick edit affects only the selected dish");
            check(store.meal(copyId)==null,"apply to draft does not log a meal");
            click(a,R.string.confirm_meal);
            check(Math.abs(store.meal(copyId).total()-292)<0.001,"custom 240g at 160 kcal/100g and 50 percent plus 100 kcal drink = 292");
            check(Math.abs(store.meal(id).total()-162.5)<0.001,"reuse leaves original meal unchanged");
            check("model_edited".equals(store.meal(copyId).items.get(0).source),"custom nutrition retains edited provenance");
            store.deleteMeal(copyId);
            store.deleteMeal(id);
            draft.getJSONArray("items").getJSONObject(0).put("gramsText","").put("expanded",false);
            prefs.edit().putString("meal",draft.toString()).commit();
            a=ins.startActivitySync(new Intent(context,MealActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));idle();
            click(a,R.string.meal_eat_all);click(a,R.string.confirm_meal);
            check(store.meal(id)==null,"unknown weight is never logged as zero");
            check(field(a,1001).isShown() && field(a,1001).getError()!=null,"missing field is expanded and identified on confirmation");
            value(a,1001,"300");click(a,R.string.confirm_meal);
            check(Math.abs(store.meal(id).total()-550)<0.001,"completed estimate with whole-meal selection saves 550 kcal");
            return "PASS: "+checks+" simplified meal UI, bulk portions, locale, persistence and validation assertions (fixture data; no model calls)\n";
        } finally {
            if(a!=null){Activity closing=a;ins.runOnMainSync(()->{AppLocale.set(closing,language);closing.finish();});idle();}
            store.deleteMeal(id);store.deleteMeal(copyId);prefs.edit().putString("meal",original).commit();ins.removeMonitor(monitor);
        }
    }
}
