package com.example.bmi;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import org.json.JSONArray;
import org.json.JSONException;
import java.util.ArrayList;
import java.util.List;

/** All persisted numbers are numeric; record dates/zones are immutable after confirmation. */
public final class AppStore extends SQLiteOpenHelper {
    private static AppStore instance;
    public static synchronized AppStore get(Context c) {
        if (instance == null) instance = new AppStore(c.getApplicationContext());
        return instance;
    }
    private AppStore(Context c) { this(c,"wellbeing.db"); }
    AppStore(Context c,String name) { super(c, name, null, 1); }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE profile(id INTEGER PRIMARY KEY CHECK(id=1),version INTEGER,height REAL,weight REAL,age INTEGER,sex INTEGER,activity INTEGER,goal INTEGER,target REAL,step_target INTEGER,updated INTEGER)");
        db.execSQL("CREATE TABLE weights(id INTEGER PRIMARY KEY AUTOINCREMENT,weight REAL,time INTEGER,zone TEXT)");
        db.execSQL("CREATE TABLE plans(day TEXT,zone TEXT,profile_version INTEGER,formula TEXT,ree REAL,tdee REAL,target REAL,steps INTEGER,PRIMARY KEY(day,zone))");
        db.execSQL("CREATE TABLE meals(id TEXT PRIMARY KEY,day TEXT NOT NULL,zone TEXT NOT NULL,time INTEGER,category INTEGER,photo TEXT,items TEXT NOT NULL)");
        db.execSQL("CREATE INDEX meals_day ON meals(day,time)");
        db.execSQL("CREATE TABLE step_days(day TEXT,zone TEXT,steps INTEGER NOT NULL DEFAULT 0,incomplete INTEGER NOT NULL DEFAULT 1,samples INTEGER NOT NULL DEFAULT 0,first_time INTEGER,last_time INTEGER,PRIMARY KEY(day,zone))");
        db.execSQL("CREATE TABLE baseline(id INTEGER PRIMARY KEY CHECK(id=1),valid INTEGER,value INTEGER,elapsed INTEGER,wall INTEGER,boot INTEGER,day TEXT,zone TEXT)");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int old, int next) {
        // First persistent schema. Future versions must add transactional migrations here.
        throw new IllegalStateException("No migration from " + old + " to " + next);
    }
    public synchronized Models.Profile profile() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT * FROM profile WHERE id=1", null)) {
            if (!c.moveToFirst()) return null;
            Models.Profile p = new Models.Profile(); p.version = c.getInt(1); p.height = c.getDouble(2);
            p.weight = c.getDouble(3); p.age = c.getInt(4); p.sex = c.getInt(5); p.activity = c.getInt(6);
            p.goal = c.getInt(7); p.target = c.getDouble(8); p.stepTarget = c.getInt(9); p.updated = c.getLong(10); return p;
        }
    }
    public synchronized void saveProfile(Models.Profile p) {
        p.target=PlanPolicy.target(p.weight,p.height,p.age,p.sex,p.activity,p.goal);
        SQLiteDatabase db = getWritableDatabase(); db.beginTransaction();
        try {
            Models.Profile old = profile(); p.version = old == null ? 1 : old.version + 1; p.updated = System.currentTimeMillis();
            ContentValues v = new ContentValues(); v.put("id",1); v.put("version",p.version); v.put("height",p.height);
            v.put("weight",p.weight); v.put("age",p.age); v.put("sex",p.sex); v.put("activity",p.activity);
            v.put("goal",p.goal); v.put("target",p.target); v.put("step_target",p.stepTarget); v.put("updated",p.updated);
            db.insertWithOnConflict("profile",null,v,SQLiteDatabase.CONFLICT_REPLACE);
            if (old == null || old.weight != p.weight) {
                ContentValues w = new ContentValues(); w.put("weight",p.weight); w.put("time",p.updated); w.put("zone",DayClock.zone()); db.insertOrThrow("weights",null,w);
            }
            savePlan(db,p); db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
    private void savePlan(SQLiteDatabase db, Models.Profile p) {
        ContentValues v = new ContentValues(); v.put("day",DayClock.day()); v.put("zone",DayClock.zone()); v.put("profile_version",p.version);
        v.put("formula",PlanPolicy.STANDARDS_APPROVED ? PlanPolicy.FORMULA_VERSION : "pending");
        if (PlanPolicy.STANDARDS_APPROVED) v.put("ree",HealthMath.resting(p.weight,p.height,p.age,p.sex)); else v.putNull("ree");
        v.put("tdee",PlanPolicy.expenditure(HealthMath.resting(p.weight,p.height,p.age,p.sex),p.activity)); v.put("target",p.target); v.put("steps",PlanPolicy.steps(p.activity,p.stepTarget));
        db.insertWithOnConflict("plans",null,v,SQLiteDatabase.CONFLICT_REPLACE);
    }
    public synchronized void ensurePlan() {
        Models.Profile p = profile(); if (p == null) return;
        try (Cursor c = getReadableDatabase().rawQuery("SELECT profile_version FROM plans WHERE day=? AND zone=?",new String[]{DayClock.day(),DayClock.zone()})) {
            if (!c.moveToFirst()) savePlan(getWritableDatabase(),p);
        }
    }
    public synchronized void saveMeal(Models.Meal meal) throws JSONException {
        if (meal.items.isEmpty() || meal.items.size() > 30) throw new IllegalArgumentException("items");
        meal.total();
        ContentValues v = new ContentValues(); v.put("id",meal.id); v.put("day",meal.day); v.put("zone",meal.zone); v.put("time",meal.time);
        v.put("category",meal.category); v.put("photo",meal.photo); v.put("items",meal.itemsJson());
        SQLiteDatabase db = getWritableDatabase(); db.beginTransaction();
        try { db.insertWithOnConflict("meals",null,v,SQLiteDatabase.CONFLICT_REPLACE); db.setTransactionSuccessful(); }
        finally { db.endTransaction(); }
    }
    private Models.Meal readMeal(Cursor c) {
        Models.Meal m = new Models.Meal(); m.id=c.getString(0);m.day=c.getString(1);m.zone=c.getString(2);m.time=c.getLong(3);m.category=c.getInt(4);m.photo=c.getString(5);
        try { JSONArray a = new JSONArray(c.getString(6)); for(int i=0;i<a.length();i++)m.items.add(Models.Item.from(a.getJSONObject(i))); }
        catch(JSONException e) { throw new IllegalStateException("Invalid stored meal",e); } return m;
    }
    public synchronized List<Models.Meal> meals(String day) {
        List<Models.Meal> list = new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT * FROM meals WHERE day=? ORDER BY time DESC",new String[]{day})) { while(c.moveToNext()) list.add(readMeal(c)); } return list;
    }
    public synchronized Models.Meal meal(String id) {
        try(Cursor c=getReadableDatabase().rawQuery("SELECT * FROM meals WHERE id=?",new String[]{id})) { return c.moveToFirst()?readMeal(c):null; }
    }
    public synchronized List<Models.Meal> recentMeals() {
        List<Models.Meal> list=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT * FROM meals ORDER BY time DESC LIMIT 6",null)) {
            while(c.moveToNext())list.add(readMeal(c));
        }
        return list;
    }
    public synchronized void deleteMeal(String id) { getWritableDatabase().delete("meals","id=?",new String[]{id}); }
    public synchronized boolean photoUsed(String path) {
        try(Cursor c=getReadableDatabase().rawQuery("SELECT 1 FROM meals WHERE photo=? LIMIT 1",new String[]{path})) {return c.moveToFirst();}
    }
    public synchronized List<String> mealDays() {
        List<String> list=new ArrayList<>(); try(Cursor c=getReadableDatabase().rawQuery("SELECT DISTINCT day FROM meals ORDER BY day DESC",null)) {while(c.moveToNext())list.add(c.getString(0));} return list;
    }
    public synchronized List<double[]> weights() {
        List<double[]> list=new ArrayList<>(); try(Cursor c=getReadableDatabase().rawQuery("SELECT weight,time FROM weights ORDER BY time DESC LIMIT 100",null)) {while(c.moveToNext())list.add(new double[]{c.getDouble(0),c.getLong(1)});} return list;
    }
    public synchronized StepAccumulator.State baseline() {
        StepAccumulator.State s=new StepAccumulator.State();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT * FROM baseline WHERE id=1",null)) {
            if(c.moveToFirst()){s.valid=c.getInt(1)==1;s.value=c.getLong(2);s.elapsed=c.getLong(3);s.wall=c.getLong(4);s.boot=c.getLong(5);s.day=c.getString(6);s.zone=c.getString(7);}
        } return s;
    }
    public synchronized void resetBaseline() { getWritableDatabase().delete("baseline",null,null); }
    public synchronized void acceptSteps(long value,long elapsed,long wall,long boot) {
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try {
            StepAccumulator.State s=baseline();String oldDay=s.day,oldZone=s.zone;
            StepAccumulator.Result result=StepAccumulator.accept(s,value,elapsed,wall,boot,DayClock.day(wall,DayClock.zone()),DayClock.zone());
            ContentValues initial=new ContentValues();initial.put("day",s.day);initial.put("zone",s.zone);initial.put("first_time",wall);
            db.insertWithOnConflict("step_days",null,initial,SQLiteDatabase.CONFLICT_IGNORE);
            db.execSQL("UPDATE step_days SET steps=steps+?,samples=samples+1,last_time=?,incomplete=MAX(incomplete,?) WHERE day=? AND zone=?",new Object[]{result.delta,wall,result.incomplete?1:0,s.day,s.zone});
            if(result.incomplete && !oldDay.isEmpty())db.execSQL("UPDATE step_days SET incomplete=1 WHERE day=? AND zone=?",new Object[]{oldDay,oldZone});
            ContentValues v=new ContentValues();v.put("id",1);v.put("valid",s.valid?1:0);v.put("value",s.value);v.put("elapsed",s.elapsed);v.put("wall",s.wall);v.put("boot",s.boot);v.put("day",s.day);v.put("zone",s.zone);
            db.insertWithOnConflict("baseline",null,v,SQLiteDatabase.CONFLICT_REPLACE);db.setTransactionSuccessful();
        } finally {db.endTransaction();}
    }
    public synchronized long[] steps(String day) {
        try(Cursor c=getReadableDatabase().rawQuery("SELECT COALESCE(SUM(steps),0),COALESCE(SUM(samples),0),COALESCE(MAX(incomplete),1) FROM step_days WHERE day=?",new String[]{day})) {c.moveToFirst();return new long[]{c.getLong(0),c.getLong(1),c.getLong(2)};}
    }
}
