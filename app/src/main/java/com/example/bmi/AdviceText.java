package com.example.bmi;

import android.content.Context;

/** Localized explanations kept separate from the numeric report. */
final class AdviceText {
    static String summary(Context c,DietAdvice.Report report) {
        if(report.meals==0)return c.getString(R.string.suggest_empty);
        if(!report.hasBudget)return c.getString(R.string.advice_no_budget,ProfileActivity.raw(report.total));
        return c.getString(report.over()?R.string.advice_over:R.string.advice_within,
                ProfileActivity.raw(report.total),ProfileActivity.raw(report.target),ProfileActivity.raw(Math.abs(report.target-report.total)));
    }
    static String action(Context c,DietAdvice.Report report) {
        if(report.underweight)return c.getString(R.string.suggest_underweight);
        if(report.meals==0)return c.getString(R.string.advice_start);
        DietAdvice.Food food=report.priority();
        return food==null?c.getString(R.string.advice_balanced):tip(c,report,food);
    }
    static String tip(Context c,DietAdvice.Report report,DietAdvice.Food food) {
        if(!report.hasBudget)return c.getString(R.string.advice_check,food.name);
        if(food.hint==DietAdvice.Hint.DRINK)return c.getString(R.string.advice_drink,food.name);
        if(food.hint==DietAdvice.Hint.FRIED)return c.getString(R.string.advice_fried,food.name);
        return c.getString(report.over()?R.string.advice_portion:R.string.advice_check,food.name);
    }
    private AdviceText() { }
}
