package com.example.bmi;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.*;
import android.widget.ScrollView;
import android.content.Context;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

public abstract class LocalizedActivity extends Activity {
    protected LinearLayout content;
    protected AppStore store;
    private Dialog navigationDrawer;
    @Override protected void attachBaseContext(Context c) {super.attachBaseContext(AppLocale.wrap(c));}
    @Override public void onCreate(Bundle b) {super.onCreate(b);store=AppStore.get(this);AppLocale.initialize(this);}
    protected void page(int title) {
        setContentView(R.layout.activity_main);content=findViewById(R.id.content);
        ((TextView)findViewById(R.id.headerTitle)).setText(title);
        findViewById(R.id.settingsButton).setOnClickListener(v->navigation());
        ((TextView)findViewById(R.id.headerAction)).setText(R.string.back);
        findViewById(R.id.headerAction).setOnClickListener(v->onBackPressed());
    }
    protected void beforeLanguageChange() { }
    protected void navigation() {
        beforeLanguageChange();
        if(navigationDrawer!=null && navigationDrawer.isShowing())return;
        Dialog drawer=new Dialog(this);navigationDrawer=drawer;drawer.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);LinearLayout menu=new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);int pad=Ui.dp(this,20);menu.setPadding(pad,pad,pad,pad);
        menu.setBackgroundColor(getResources().getColor(R.color.screen));scroll.addView(menu);drawer.setContentView(scroll);
        Ui.text(menu,getString(R.string.app_name),25,R.color.text,true);
        Ui.text(menu,R.string.navigation_hint,13);
        navItem(menu,drawer,R.string.nav_today,()->startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)));
        navItem(menu,drawer,R.string.edit_profile,()->startActivity(new Intent(this,ProfileActivity.class)));
        navItem(menu,drawer,R.string.history,()->startActivity(new Intent(this,HistoryActivity.class)));
        navItem(menu,drawer,R.string.advice_title,()->startActivity(new Intent(this,AdviceActivity.class)));
        extraNavigation(menu,drawer);
        navItem(menu,drawer,R.string.language,this::languages);
        navItem(menu,drawer,R.string.recognition_settings,()->startActivity(new Intent(this,RecognitionSettingsActivity.class)));
        navItem(menu,drawer,R.string.update_title,()->startActivity(new Intent(this,UpdateActivity.class)));
        navItem(menu,drawer,R.string.privacy,()->message(R.string.privacy_text));
        navItem(menu,drawer,R.string.back,()->{});
        drawer.show();Window window=drawer.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));window.setGravity(Gravity.START|Gravity.TOP);
        window.setLayout(Math.min(Ui.dp(this,320),getResources().getDisplayMetrics().widthPixels-Ui.dp(this,40)),WindowManager.LayoutParams.MATCH_PARENT);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        WindowManager.LayoutParams params=window.getAttributes();params.dimAmount=.35f;window.setAttributes(params);
    }
    protected void extraNavigation(LinearLayout menu,Dialog drawer) { }
    @Override protected void onDestroy(){if(navigationDrawer!=null)navigationDrawer.dismiss();super.onDestroy();}
    protected void navItem(LinearLayout menu,Dialog drawer,int text,Runnable action) {
        android.widget.Button item=Ui.button(menu,text,false,v->{drawer.dismiss();action.run();});
        item.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);int padding=Ui.dp(this,16);item.setPadding(padding,0,padding,0);
    }
    protected void languages() {
        new AlertDialog.Builder(this).setTitle(R.string.language).setItems(new String[]{"简体中文","English","日本語"},(d,n)->{
            beforeLanguageChange();AppLocale.set(this,new String[]{"zh-CN","en","ja"}[n]);
        }).show();
    }
    protected void message(int text) {new AlertDialog.Builder(this).setMessage(text).setPositiveButton(R.string.confirm,null).show();}
}
