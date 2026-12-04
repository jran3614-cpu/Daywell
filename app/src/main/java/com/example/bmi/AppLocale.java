package com.example.bmi;

import android.app.Activity;
import android.app.LocaleManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;
import android.os.LocaleList;
import java.util.Locale;

public final class AppLocale {
    private AppLocale() { }
    public static String language(Context c) {
        SharedPreferences p=c.getSharedPreferences("settings",Context.MODE_PRIVATE);
        String tag=p.getString("language",null);
        if(tag==null) {tag=p.contains("chinese")?(p.getBoolean("chinese",true)?"zh-CN":"en"):"zh-CN";p.edit().putString("language",tag).commit();}
        if(Build.VERSION.SDK_INT>=33 && p.getBoolean("system_locale_initialized",false)) {
            LocaleList list=c.getSystemService(LocaleManager.class).getApplicationLocales();
            if(!list.isEmpty()) {tag=list.get(0).toLanguageTag();p.edit().putString("language",tag).apply();}
        }
        return tag;
    }
    public static Context wrap(Context c) {
        Configuration config=new Configuration(c.getResources().getConfiguration());
        config.setLocale(Locale.forLanguageTag(language(c)));return c.createConfigurationContext(config);
    }
    public static void initialize(Context c) {
        if(Build.VERSION.SDK_INT>=33) {
            SharedPreferences p=c.getSharedPreferences("settings",Context.MODE_PRIVATE);
            if(!p.getBoolean("system_locale_initialized",false)) {
                String tag=language(c);p.edit().putBoolean("system_locale_initialized",true).commit();
                c.getSystemService(LocaleManager.class).setApplicationLocales(LocaleList.forLanguageTags(tag));
            }
        }
    }
    public static void set(Activity a,String tag) {
        a.getSharedPreferences("settings",Context.MODE_PRIVATE).edit().putString("language",tag).commit();
        if(Build.VERSION.SDK_INT>=33) a.getSystemService(LocaleManager.class).setApplicationLocales(LocaleList.forLanguageTags(tag));
        else a.recreate();
    }
}
