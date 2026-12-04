package com.example.bmi;

import android.app.Instrumentation;
import android.content.Context;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import java.io.File;
import java.io.FileOutputStream;
import java.util.Locale;

/** Native instrumentation, with a separate database; does not erase app/user records. */
public final class VerificationInstrumentation extends Instrumentation {
    private int assertions;
    private boolean runUi;
    private boolean runRecognition;
    private boolean runMeal;
    private boolean runAdvice;
    private boolean runUpdates;
    private boolean runLiveUpdate;
    private void check(boolean ok,String name){assertions++;if(!ok)throw new AssertionError(name);}
    private void equal(double want,double actual,String name){check(Math.abs(want-actual)<0.00001,name+": "+actual);}
    @Override public void onCreate(Bundle args){super.onCreate(args);runLiveUpdate=args!=null && "true".equals(args.getString("liveUpdate"));runUpdates=args!=null && "true".equals(args.getString("updates"));runUi=args!=null && "true".equals(args.getString("ui"));runRecognition=args!=null && "true".equals(args.getString("recognition"));runMeal=args!=null && "true".equals(args.getString("meal"));runAdvice=args!=null && "true".equals(args.getString("advice"));start();}
    @Override public void onStart(){
        Bundle result=new Bundle();AppStore db=null;Context c=getTargetContext();
        try {
            c.deleteDatabase("verification.db");db=new AppStore(c,"verification.db");
            check(db.profile()==null,"fresh profile");check(db.meals(DayClock.day()).isEmpty(),"no food is unrecorded");
            Models.Profile p=new Models.Profile();p.height=175;p.weight=80;p.age=30;p.sex=1;p.activity=2;p.goal=2;
            db.saveProfile(p);equal(2518.2,db.profile().target,"approved automatic target");check(db.weights().size()==1,"first weight");
            int version=db.profile().version;db.saveProfile(p);check(db.profile().version==version+1,"profile version");check(db.weights().size()==1,"no duplicate unchanged weight");
            db.getWritableDatabase().execSQL("INSERT INTO plans VALUES('2020-01-01','Asia/Shanghai',1,'historical',1600,2300,2000,6000)");
            p.weight=79;db.saveProfile(p);check(db.weights().size()==2,"weight update history");
            try(Cursor cursor=db.getReadableDatabase().rawQuery("SELECT target FROM plans WHERE day='2020-01-01'",null)){cursor.moveToFirst();equal(2000,cursor.getDouble(0),"historical plan unchanged");}
            Models.Meal m=new Models.Meal();Models.Item rice=new Models.Item();rice.name="测试米饭 / ご飯";rice.grams=150;rice.percent=50;rice.per100=200;m.items.add(rice);
            Models.Item drink=new Models.Item();drink.name="测试饮品";drink.grams=200;drink.per100=50;m.items.add(drink);
            db.saveMeal(m);db.saveMeal(m);check(db.meals(m.day).size()==1,"idempotent confirmation");equal(250,db.meal(m.id).total(),"multiple portions");
            rice.percent=100;db.saveMeal(m);equal(400,db.meals(m.day).get(0).total(),"edit recomputes from items");
            db.close();db=new AppStore(c,"verification.db");equal(400,db.meal(m.id).total(),"reopen database persists");check(db.meal(m.id).items.get(0).name.equals(rice.name),"food language remains unchanged");
            db.deleteMeal(m.id);check(db.meals(m.day).isEmpty(),"delete recalculates");
            long now=System.currentTimeMillis();db.acceptSteps(5000,100000,now,7);equal(0,db.steps(DayClock.day())[0],"initial counter is baseline");
            db.acceptSteps(5010,110000,now+10000,7);db.acceptSteps(5010,110000,now+10000,7);equal(10,db.steps(DayClock.day())[0],"duplicate sensor callback");
            db.close();db=new AppStore(c,"verification.db");db.acceptSteps(5020,120000,now+20000,7);equal(20,db.steps(DayClock.day())[0],"baseline after recreation");
            db.resetBaseline();db.acceptSteps(9000,200000,now+100000,7);equal(20,db.steps(DayClock.day())[0],"no stopped-interval backfill");
            for(String tag:new String[]{"zh-CN","en","ja"}) {Configuration cfg=new Configuration(c.getResources().getConfiguration());cfg.setLocale(Locale.forLanguageTag(tag));Context localized=c.createConfigurationContext(cfg);
                check(!localized.getString(R.string.app_name).isEmpty(),tag+" resources");check(localized.getResources().getStringArray(R.array.goal_options).length==3,tag+" approved goal options");}
            String raw=PhotoStore.create(c);Bitmap bitmap=Bitmap.createBitmap(3200,1200,Bitmap.Config.ARGB_8888);bitmap.eraseColor(0xff44aa77);
            try(FileOutputStream out=new FileOutputStream(PhotoStore.file(c,raw))){bitmap.compress(Bitmap.CompressFormat.JPEG,90,out);}bitmap.recycle();
            String processed=PhotoStore.normalize(c,PhotoStore.uri(c,raw));Bitmap preview=PhotoStore.decode(c,processed,1600);check(Math.max(preview.getWidth(),preview.getHeight())<=1600,"bounded decode");preview.recycle();
            try{PhotoStore.file(c,"../wellbeing.db");throw new AssertionError("path traversal accepted");}catch(java.io.FileNotFoundException expected){assertions++;}
            PhotoStore.file(c,raw).delete();PhotoStore.file(c,processed).delete();
            String png=PhotoStore.create(c);Bitmap small=Bitmap.createBitmap(400,200,Bitmap.Config.ARGB_8888);
            try(FileOutputStream out=new FileOutputStream(PhotoStore.file(c,png))){small.compress(Bitmap.CompressFormat.PNG,100,out);}small.recycle();
            String pngResult=PhotoStore.normalize(c,PhotoStore.uri(c,png));Bitmap pngPreview=PhotoStore.decode(c,pngResult,1600);check(pngPreview.getWidth()==400 && pngPreview.getHeight()==200,"PNG gallery image");pngPreview.recycle();
            PhotoStore.file(c,png).delete();PhotoStore.file(c,pngResult).delete();
            String oriented=PhotoStore.create(c);Bitmap portrait=Bitmap.createBitmap(300,100,Bitmap.Config.ARGB_8888);
            try(FileOutputStream out=new FileOutputStream(PhotoStore.file(c,oriented))){portrait.compress(Bitmap.CompressFormat.JPEG,90,out);}portrait.recycle();
            android.media.ExifInterface exif=new android.media.ExifInterface(PhotoStore.file(c,oriented).getPath());exif.setAttribute(android.media.ExifInterface.TAG_ORIENTATION,"6");exif.saveAttributes();
            String fixed=PhotoStore.normalize(c,PhotoStore.uri(c,oriented));Bitmap fixedPreview=PhotoStore.decode(c,fixed,1600);check(fixedPreview.getWidth()==100 && fixedPreview.getHeight()==300,"EXIF rotation normalization");fixedPreview.recycle();
            PhotoStore.file(c,oriented).delete();PhotoStore.file(c,fixed).delete();
            String ui=runUi?UiFlowChecks.run(this,c):"";
            String recognition=runRecognition?RecognitionChecks.run(this,c):"";
            String meal=runMeal?SimpleMealChecks.run(this,c)+NavigationChecks.run(this,c):"";
            String advice=runAdvice?AdviceChecks.run(this,c)+NavigationChecks.run(this,c):"";
            String updates=runUpdates?UpdateKeyChecks.run(this,c):"";
            if(runLiveUpdate)updates+=UpdateLiveChecks.run(this,c);
            result.putString("stream","PASS: "+assertions+" native database, locale, photo and persistence assertions\n"+ui+recognition+meal+advice+updates);finish(-1,result);
        }catch(Throwable e){result.putString("stream","FAIL: "+e+"\n"+android.util.Log.getStackTraceString(e));finish(0,result);}
        finally{if(db!=null)db.close();c.deleteDatabase("verification.db");}
    }
}
