package com.example.bmi;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/** Shows evidence and possible next-meal changes without writing any stored records. */
public final class AdviceActivity extends LocalizedActivity {
    private String renderedDay="";
    private final Handler dayHandler=new Handler(Looper.getMainLooper());
    private final Runnable dayCheck=new Runnable(){public void run(){if(!DayClock.day().equals(renderedDay))render();dayHandler.postDelayed(this,15000);}};
    @Override public void onCreate(Bundle saved){super.onCreate(saved);page(R.string.advice_title);}
    @Override protected void onResume(){super.onResume();render();dayHandler.removeCallbacks(dayCheck);dayHandler.postDelayed(dayCheck,15000);}
    @Override protected void onPause(){dayHandler.removeCallbacks(dayCheck);super.onPause();}
    private void render() {
        int y=((ScrollView)findViewById(R.id.pageScroll)).getScrollY();content.removeAllViews();
        String day=DayClock.day();renderedDay=day;DietAdvice.Report report=DietAdvice.analyze(store.profile(),store.meals(day),day);
        LinearLayout overview=Ui.card(content,false);Ui.title(overview,R.string.advice_title);
        Ui.text(overview,AdviceText.summary(this,report),17,R.color.text,true);
        Ui.text(overview,AdviceText.action(this,report),15,R.color.text,false);
        Ui.text(overview,R.string.advice_partial,12);
        if(report.meals==0)Ui.button(overview,R.string.manual_entry,true,v->startActivity(new Intent(this,MealActivity.class)));
        else {
            StringBuilder coverage=new StringBuilder();String[] categories=getResources().getStringArray(R.array.meal_categories);
            for(int i=0;i<4;i++)if(report.categories[i]){if(coverage.length()>0)coverage.append(" / ");coverage.append(categories[i]);}
            Ui.text(overview,getString(R.string.advice_coverage,report.meals,coverage),13,R.color.muted,false);
            LinearLayout next=Ui.card(content,false);Ui.title(next,R.string.advice_next);
            Ui.text(next,report.underweight?R.string.advice_underweight_next:R.string.advice_balanced,15);
            if(report.over())Ui.text(next,R.string.advice_no_compensate,14);
        }
        if(!report.foods.isEmpty()) {
            Ui.text(content,R.string.advice_contributors,19);Ui.text(content,R.string.advice_rank_note,12);
            for(int i=0;i<Math.min(3,report.foods.size());i++) {
                DietAdvice.Food food=report.foods.get(i);LinearLayout card=Ui.card(content,false);
                Ui.text(card,food.name,19,R.color.text,true);
                if(food.category>=0 && food.category<4)Ui.text(card,getResources().getStringArray(R.array.meal_categories)[food.category],12,R.color.muted,false);
                Ui.text(card,getString(R.string.advice_food_amount,ProfileActivity.raw(food.grams),ProfileActivity.raw(food.kcal),100*food.kcal/report.total),15,R.color.text,false);
                int source="model".equals(food.source)?R.string.source_model:"model_edited".equals(food.source)?R.string.source_model_edited:R.string.source_user;
                Ui.text(card,source,12);Ui.text(card,AdviceText.tip(this,report,food),14,R.color.text,false);
                Ui.button(card,R.string.advice_review_meal,false,v->MealNavigation.edit(this,food.mealId));
            }
        }
        LinearLayout basis=Ui.card(content,false);Ui.title(basis,R.string.advice_basis);
        Ui.text(basis,R.string.advice_limits,13);
        if(report.modelEstimate)Ui.text(basis,R.string.advice_model_note,13);
        Ui.button(basis,R.string.advice_who,false,v->open("https://www.who.int/news-room/fact-sheets/detail/healthy-diet"));
        Ui.button(basis,R.string.advice_nhs,false,v->open("https://www.nhs.uk/live-well/healthy-weight/managing-your-weight/tips-to-help-you-lose-weight/"));
        findViewById(R.id.pageScroll).post(()->((ScrollView)findViewById(R.id.pageScroll)).scrollTo(0,y));
    }
    private void open(String url){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(android.content.ActivityNotFoundException e){message(R.string.advice_no_browser);}}
}
