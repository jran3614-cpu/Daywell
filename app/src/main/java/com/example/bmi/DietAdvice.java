package com.example.bmi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Read-only analysis of confirmed records. It does not infer nutrient amounts or change targets. */
final class DietAdvice {
    enum Hint { REVIEW, DRINK, FRIED }
    static final class Food {
        final String mealId,name,source;
        final int category;
        final double grams,kcal;
        final Hint hint;
        Food(Models.Meal meal,Models.Item item) {
            mealId=meal.id;name=item.name;source=item.source;category=meal.category;
            grams=item.grams*item.percent/100;kcal=item.kcal();hint=hint(name);
        }
    }
    static final class Report {
        final List<Food> foods=new ArrayList<>();
        final boolean[] categories=new boolean[4];
        int meals;
        double total,target;
        boolean underweight,hasBudget,modelEstimate;
        boolean over(){return hasBudget && total>target;}
        Food priority() {
            if(underweight || !hasBudget)return null;
            return foods.isEmpty()?null:foods.get(0);
        }
    }
    static Report analyze(Models.Profile profile,List<Models.Meal> meals,String day) {
        Report report=new Report();
        if(profile!=null){report.underweight=HealthMath.bmi(profile.weight,profile.height)<18.5;
            report.hasBudget=!report.underweight && HealthMath.finite(profile.target) && profile.target>0;report.target=profile.target;}
        for(Models.Meal meal:meals) {
            if(!day.equals(meal.day))continue;
            report.meals++;if(meal.category>=0 && meal.category<4)report.categories[meal.category]=true;
            for(Models.Item item:meal.items) {
                Food food=new Food(meal,item);report.total+=food.kcal;
                if(food.kcal>0)report.foods.add(food);
                if("model".equals(item.source) || "model_edited".equals(item.source))report.modelEstimate=true;
            }
        }
        Collections.sort(report.foods,(a,b)->{int order=Double.compare(b.kcal,a.kcal);return order!=0?order:a.name.compareTo(b.name);});
        return report;
    }
    private static boolean contains(String text,String... words){for(String word:words)if(text.contains(word))return true;return false;}
    private static boolean english(String text,String words){return Pattern.compile("\\b(?:"+words+")\\b").matcher(text).find();}
    static Hint hint(String name) {
        String text=name.toLowerCase(Locale.ROOT);
        // Conservative name cues only. Explicit negations and mixed dishes fall back to neutral review.
        if(contains(text,"无糖","無糖","不加糖","无添加糖","不含糖","零糖","代糖","非油炸","非油揚げ","不油炸","空气炸","氣炸","エアフライ")
                || english(text,"unsweetened|sugar[- ]free|zero[- ]sugar|no added sugar|no sugar|diet|air[- ]fried|not fried|non[- ]fried"))return Hint.REVIEW;
        boolean mixed=contains(text,"鸡","雞","肉","饭","飯","蛋糕","面包","糖果","冰淇淋","果冻","布丁","パン","ケーキ","アイス","グミ") || english(text,"chicken|beef|pork|rice|cake|bread|candy|ice cream|pudding|jelly");
        if(!mixed && (contains(text,"奶茶","可乐","可樂","汽水","果汁","ミルクティー","コーラ","ジュース")
                || english(text,"milk tea|bubble tea|cola|soda|juice")))return Hint.DRINK;
        if(contains(text,"炸鸡","炸雞","炸薯","薯条","薯條","油条","油條","油炸","天ぷら","天妇罗","唐揚げ","から揚げ","フライド")
                || english(text,"deep[- ]fried|fried chicken|french fries|tempura"))return Hint.FRIED;
        return Hint.REVIEW;
    }
    private DietAdvice() { }
}
