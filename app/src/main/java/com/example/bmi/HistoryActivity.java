package com.example.bmi;

import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;
import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

public final class HistoryActivity extends LocalizedActivity {
    @Override public void onCreate(Bundle b){super.onCreate(b);page(R.string.history);}
    @Override protected void onResume(){super.onResume();content.removeAllViews();
        if(store.mealDays().isEmpty())Ui.text(content,R.string.history_empty,16);
        for(String day:store.mealDays()){
            LinearLayout card=Ui.card(content,false);Ui.text(card,day,18,R.color.text,true);
            for(Models.Meal meal:store.meals(day)){
                StringBuilder names=new StringBuilder();for(Models.Item item:meal.items){if(names.length()>0)names.append(" · ");names.append(item.name);}
                android.widget.Button button=Ui.button(card,R.string.edit,false,v->MealNavigation.edit(this,meal.id));
                button.setText(getString(R.string.meal_summary,getResources().getStringArray(R.array.meal_categories)[meal.category],meal.total())+"\n"+names);
            }
        }
        LinearLayout weights=Ui.card(content,false);Ui.title(weights,R.string.weight_history);
        DateFormat f=DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT,Locale.forLanguageTag(AppLocale.language(this)));
        for(double[] w:store.weights())Ui.text(weights,getString(R.string.weight_value,w[0])+" · "+f.format(new Date((long)w[1])),15,R.color.text,false);
    }
}
