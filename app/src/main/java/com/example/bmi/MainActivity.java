package com.example.bmi;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.os.*;
import android.widget.*;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class MainActivity extends LocalizedActivity {
    private final Handler refreshHandler=new Handler(Looper.getMainLooper());
    private final Runnable refresh=new Runnable(){public void run(){render();refreshHandler.postDelayed(this,15000);}};
    private boolean openingProfile;
    @Override public void onCreate(Bundle b){super.onCreate(b);page(R.string.app_name);openingProfile=b!=null && b.getBoolean("openingProfile");}
    @Override protected void onResume(){
        super.onResume();
        AppUpdates.automatic(this);
        if(store.profile()==null){if(!openingProfile){openingProfile=true;startActivityForResult(new Intent(this,ProfileActivity.class),90);}return;}
        openingProfile=false;render();refreshHandler.postDelayed(refresh,15000);
    }
    @Override protected void onPause(){refreshHandler.removeCallbacks(refresh);super.onPause();}
    @Override protected void onSaveInstanceState(Bundle out){out.putBoolean("openingProfile",openingProfile);super.onSaveInstanceState(out);}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==90){openingProfile=false;if(store.profile()==null)finish();}}
    private Locale locale(){return Locale.forLanguageTag(AppLocale.language(this));}
    private void render() {
        if(isFinishing() || isDestroyed())return;
        Models.Profile p=store.profile();if(p==null)return;store.ensurePlan();
        int scroll=((ScrollView)findViewById(R.id.pageScroll)).getScrollY();content.removeAllViews();
        findViewById(R.id.settingsButton).setOnClickListener(v->navigation());
        findViewById(R.id.headerAction).setVisibility(android.view.View.GONE);
        Ui.text(content,DateFormat.getDateInstance(DateFormat.FULL,locale()).format(new Date()),13,R.color.muted,false);
        Ui.text(content,getString(R.string.home_title),25,R.color.text,true);
        if(AppUpdates.available(this)!=null)Ui.button(content,R.string.update_new,false,v->startActivity(new Intent(this,UpdateActivity.class)));
        String day=DayClock.day();List<Models.Meal> meals=store.meals(day);double total=0;for(Models.Meal m:meals)total+=m.total();
        LinearLayout hero=Ui.card(content,true);Ui.text(hero,getString(R.string.intake_title),15,R.color.hero_muted,false);
        if(p.target>0) {
            double balance=p.target-total;Ui.text(hero,getString(balance<0?R.string.exceeded:R.string.remaining),14,R.color.hero_muted,false);
            Ui.text(hero,getString(R.string.kcal_value,Math.abs(balance)),36,R.color.white,true);
            Ui.text(hero,getString(R.string.target_value,p.target),14,R.color.hero_muted,false);
        }else Ui.text(hero,getString(R.string.plan_underweight),18,R.color.white,true);
        Ui.text(hero,meals.isEmpty()?getString(R.string.no_food):getString(R.string.recorded_value,total),16,R.color.white,false);
        if(p.target>0){ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(1000);bar.setProgress((int)Math.min(1000,1000*total/p.target));bar.setContentDescription(getString(R.string.recorded_value,total));hero.addView(bar,new LinearLayout.LayoutParams(-1,Ui.dp(this,8)));}
        Ui.text(hero,getString(R.string.partial_day),12,R.color.hero_muted,false);
        LinearLayout quick=Ui.card(content,false);
        Ui.button(quick,R.string.take_photo,true,v->quickMeal(0));
        LinearLayout actions=new LinearLayout(this);actions.setOrientation(LinearLayout.HORIZONTAL);quick.addView(actions);
        Button gallery=Ui.button(actions,R.string.select_photo,false,v->quickMeal(1));
        Button manual=Ui.button(actions,R.string.manual_entry,false,v->quickMeal(2));
        Ui.pair(gallery,manual);
        if(!store.recentMeals().isEmpty())Ui.button(quick,R.string.reuse_meal,false,v->reuseMeal());
        LinearLayout food=Ui.card(content,false);Ui.title(food,R.string.food_title);
        if(meals.isEmpty())Ui.text(food,R.string.no_food,14);
        String[] categories=getResources().getStringArray(R.array.meal_categories);
        int shown=0;for(Models.Meal m:meals) {
            if(shown++==3)break;
            StringBuilder names=new StringBuilder();for(Models.Item i:m.items){if(names.length()>0)names.append(" · ");names.append(i.name);}
            TextView entry=Ui.text(food,getString(R.string.meal_summary,categories[m.category],m.total())+"\n"+names,15,R.color.text,false);
            entry.setMinHeight(Ui.dp(this,48));entry.setBackgroundResource(android.R.drawable.list_selector_background);entry.setOnClickListener(v->mealActions(m));
        }

        if(!getSharedPreferences("drafts",MODE_PRIVATE).getString("meal","").isEmpty())Ui.button(food,R.string.resume_draft,false,v->startActivity(new Intent(this,MealActivity.class)));
        LinearLayout movement=Ui.card(content,false);Ui.title(movement,R.string.steps_title);
        long[] steps=store.steps(DayClock.day());if(steps[1]>0)Ui.text(movement,getString(R.string.steps_value,steps[0]),30,R.color.text,true);
        Ui.text(movement,getString(R.string.steps_goal,PlanPolicy.steps(p.activity,p.stepTarget)),14,R.color.muted,false);
        Ui.text(movement,stepStatus(),14);Ui.text(movement,R.string.steps_incomplete,12);

        LinearLayout notes=Ui.card(content,false);Ui.title(notes,R.string.suggestions);
        DietAdvice.Report advice=DietAdvice.analyze(p,meals,day);
        Ui.text(notes,AdviceText.summary(this,advice),14,R.color.text,false);
        Ui.text(notes,AdviceText.action(this,advice),15,R.color.text,false);
        Ui.button(notes,R.string.advice_details,false,v->startActivity(new Intent(this,AdviceActivity.class)));
        findViewById(R.id.pageScroll).post(()->((ScrollView)findViewById(R.id.pageScroll)).scrollTo(0,scroll));
    }
    private void mealActions(Models.Meal m) {
        new AlertDialog.Builder(this).setItems(new String[]{getString(R.string.edit),getString(R.string.delete_meal)},(d,n)->{
            if(n==0)MealNavigation.edit(this,m.id);
            else if(!PhotoJobs.runningId.isEmpty())message(R.string.photo_processing);
            else if(!RecognitionJobs.runningId.isEmpty())message(R.string.recognition_running);
            else new AlertDialog.Builder(this).setMessage(R.string.delete_message).setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.confirm,(dialog,which)->{MealNavigation.remove(this,m);render();}).show();
        }).show();
    }
    @Override protected void extraNavigation(LinearLayout menu,android.app.Dialog drawer) {
        navItem(menu,drawer,R.string.body_title,this::bodyOverview);
        navItem(menu,drawer,StepService.running?R.string.stop_steps:R.string.enable_steps,this::toggleSteps);
    }
    private void bodyOverview() {
        Models.Profile p=store.profile();if(p==null)return;
        ScrollView scroll=new ScrollView(this);LinearLayout container=new LinearLayout(this);container.setOrientation(LinearLayout.VERTICAL);scroll.addView(container);
        LinearLayout body=Ui.card(container,false);Ui.title(body,R.string.body_title);
        Ui.text(body,getString(R.string.weight_value,p.weight),28,R.color.text,true);
        double bmi=HealthMath.bmi(p.weight,p.height);
        Ui.text(body,getString(R.string.bmi_value,bmi)+" · "+getResources().getStringArray(R.array.bmi_categories)[HealthMath.bmiCategory(bmi)],17,R.color.text,true);
        Ui.text(body,R.string.bmi_note,12);
        double ree=HealthMath.resting(p.weight,p.height,p.age,p.sex);
        if(ree>0){Ui.text(body,getString(R.string.ree_value,ree),15,R.color.text,false);Ui.text(body,R.string.ree_note,12);Ui.text(body,getString(R.string.tdee_value,PlanPolicy.expenditure(ree,p.activity)),15,R.color.text,false);}
        Ui.text(body,getString(R.string.plan_basis,PlanPolicy.factor(p.activity)),12,R.color.muted,false);
        if(p.goal==2 && bmi>=18.5 && bmi<24)Ui.text(body,R.string.plan_normal_weight,13);
        Ui.text(body,getString(R.string.updated,DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT,locale()).format(new Date(p.updated))),12,R.color.muted,false);
        Ui.button(body,R.string.edit_profile,false,v->startActivity(new Intent(this,ProfileActivity.class)));
        new AlertDialog.Builder(this).setView(scroll).setPositiveButton(R.string.back,null).show();
    }
    private void quickMeal(int mode) {
        Intent intent=new Intent(this,MealActivity.class);
        if(getSharedPreferences("drafts",MODE_PRIVATE).getString("meal","").isEmpty())intent.putExtra("mode",mode);
        startActivity(intent);
    }
    private void reuseMeal() {
        if(!getSharedPreferences("drafts",MODE_PRIVATE).getString("meal","").isEmpty()){Toast.makeText(this,R.string.reuse_pending_draft,Toast.LENGTH_LONG).show();quickMeal(2);return;}
        List<Models.Meal> recent=store.recentMeals();String[] labels=new String[recent.size()];
        for(int n=0;n<recent.size();n++){Models.Meal meal=recent.get(n);StringBuilder names=new StringBuilder();for(Models.Item item:meal.items){if(names.length()>0)names.append(" · ");names.append(item.name);}labels[n]=meal.day+"\n"+names;}
        new AlertDialog.Builder(this).setTitle(R.string.reuse_meal).setItems(labels,(d,n)->startActivity(new Intent(this,MealActivity.class).putExtra("copyMealId",recent.get(n).id))).show();
    }
    private int stepStatus() {
        if(((SensorManager)getSystemService(SENSOR_SERVICE)).getDefaultSensor(Sensor.TYPE_STEP_COUNTER)==null)return R.string.steps_no_sensor;
        if(Build.VERSION.SDK_INT>=29 && checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION)!=PackageManager.PERMISSION_GRANTED)return R.string.steps_denied;
        if(StepService.running)return store.steps(DayClock.day())[1]==0?R.string.steps_waiting:R.string.steps_collecting;
        return getSharedPreferences("settings",MODE_PRIVATE).getBoolean("counting",false)?R.string.steps_interrupted:R.string.steps_off;
    }
    private void toggleSteps() {
        if(StepService.running){startService(new Intent(this,StepService.class).setAction(StepService.STOP));content.postDelayed(this::render,300);return;}
        if(((SensorManager)getSystemService(SENSOR_SERVICE)).getDefaultSensor(Sensor.TYPE_STEP_COUNTER)==null){message(R.string.steps_no_sensor);return;}
        new AlertDialog.Builder(this).setTitle(R.string.permission_title).setMessage(R.string.permission_message).setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.confirm,(d,n)->{
            if(Build.VERSION.SDK_INT>=29 && checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.ACTIVITY_RECOGNITION},40);
            else enableSteps();
        }).show();
    }
    private void enableSteps() {
        try {Intent i=new Intent(this,StepService.class).setAction(StepService.START);if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);
            if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED && !getSharedPreferences("settings",MODE_PRIVATE).getBoolean("notificationAsked",false)){
                getSharedPreferences("settings",MODE_PRIVATE).edit().putBoolean("notificationAsked",true).apply();requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},41);
            }
        }catch(RuntimeException e){message(R.string.steps_interrupted);}
        content.postDelayed(this::render,500);
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);
        if(request==40){if(results.length>0 && results[0]==PackageManager.PERMISSION_GRANTED)enableSteps();else message(R.string.steps_denied);}
        if(request==41 && results.length>0 && results[0]!=PackageManager.PERMISSION_GRANTED)message(R.string.notification_denied);render();
    }
}
