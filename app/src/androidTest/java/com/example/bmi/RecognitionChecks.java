package com.example.bmi;

import android.app.*;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.util.UUID;

/** Uses only the explicitly marked local fixture, on the isolated verification package. */
final class RecognitionChecks {
    private final Instrumentation ins;
    private final Context context;
    private int assertions;
    private static final String TOKEN="daywell_emulator_fixture_token_2026";
    private RecognitionChecks(Instrumentation ins,Context c){this.ins=ins;this.context=c;}
    static String run(Instrumentation i,Context c) throws Exception{return new RecognitionChecks(i,c).run();}
    private void check(boolean ok,String text){assertions++;if(!ok)throw new AssertionError(text);}
    private void idle(){ins.waitForIdleSync();SystemClock.sleep(250);ins.waitForIdleSync();}
    private void value(Activity a,int id,String text){ins.runOnMainSync(()->((EditText)a.findViewById(id)).setText(text));}
    private Button button(View v,String text){if(v instanceof Button && text.contentEquals(((Button)v).getText()))return (Button)v;
        if(v instanceof ViewGroup)for(int n=0;n<((ViewGroup)v).getChildCount();n++){Button found=button(((ViewGroup)v).getChildAt(n),text);if(found!=null)return found;}return null;}
    private void click(Activity a,int resource){ins.runOnMainSync(()->{Button b=button(a.findViewById(R.id.content),a.getString(resource));if(b==null)throw new AssertionError("button");b.performClick();});idle();}
    private void rejects(JSONObject response,String id,String why)throws Exception{try{RecognitionClient.validate(response,id);throw new AssertionError(why);}catch(RecognitionClient.Failure error){check("INVALID_RESPONSE".equals(error.code),why);}}
    private String run() throws Exception {
        check(context.getPackageName().endsWith(".verification"),"isolated package");
        SharedPreferences draftPrefs=context.getSharedPreferences("drafts",0);
        check(draftPrefs.getString("meal","").isEmpty(),"recognition UI tests require no existing verification draft");
        String originalEndpoint=RecognitionConfig.prefs(context).getString("endpoint",""),originalToken=RecognitionConfig.prefs(context).getString("token",""),originalLanguage=AppLocale.language(context);
        String photo=PhotoStore.create(context),mealId=UUID.randomUUID().toString();
        Activity activity=null;
        try {
            Bitmap bitmap=Bitmap.createBitmap(40,30,Bitmap.Config.ARGB_8888);bitmap.eraseColor(0xffabcdef);
            try(FileOutputStream out=new FileOutputStream(PhotoStore.file(context,photo))){bitmap.compress(Bitmap.CompressFormat.JPEG,80,out);}bitmap.recycle();
            RecognitionConfig.save(context,"http://10.0.2.2:8788",TOKEN);
            RecognitionConfig config=RecognitionConfig.load(context);check(config.token.equals(TOKEN),"Android Keystore roundtrip");
            check(!RecognitionConfig.prefs(context).getString("token","").contains(TOKEN),"no plaintext token in preferences");
            for(String endpoint:new String[]{"http://example.com","https://user:pass@example.com","https://example.com/path","https://example.com/?token=x"}){
                try{RecognitionConfig.validateEndpoint(endpoint);throw new AssertionError("unsafe endpoint");}catch(IllegalArgumentException|java.net.URISyntaxException expected){assertions++;}}
            try{RecognitionConfig.save(context,"https://example.com","");throw new AssertionError("token forwarded to new host");}catch(IllegalArgumentException expected){assertions++;}
            check("test".equals(RecognitionClient.status(config).getString("mode")),"fixture explicitly labelled");
            try{RecognitionClient.status(new RecognitionConfig(config.endpoint,"wrong-token"));throw new AssertionError("wrong token accepted");}
            catch(RecognitionClient.Failure error){check("AUTH_REQUIRED".equals(error.code),"HTTP bearer authentication enforced");}
            try{RecognitionClient.status(new RecognitionConfig("http://10.0.2.2:8799",TOKEN));throw new AssertionError("offline service accepted");}
            catch(RecognitionClient.Failure error){check("OFFLINE".equals(error.code) || "TIMEOUT".equals(error.code),"unreachable connection remains a network error: "+error.code);}
            for(String[] scenario:new String[][]{{"401","AUTH_REQUIRED"},{"403","QUOTA_EXHAUSTED"},{"429","PROVIDER_RATE_LIMITED"},{"504","UPSTREAM_TIMEOUT"},{"502","UPSTREAM_FAILURE"},{"503","NOT_CONFIGURED"}}) {
                String status=scenario[0];
                try{RecognitionClient.recognize(config,"00000000-0000-4000-8000-000000000"+status,PhotoStore.file(context,photo),"zh-CN");throw new AssertionError("failure accepted");}
                catch(RecognitionClient.Failure error){check(scenario[1].equals(error.code),"distinct HTTP error "+status);}
            }
            String requestId=UUID.randomUUID().toString();JSONObject result=RecognitionClient.recognize(config,requestId,PhotoStore.file(context,photo),"zh-CN");
            check("partial".equals(result.getString("status")),"HTTP candidate result");
            JSONObject duplicate=RecognitionClient.recognize(config,requestId,PhotoStore.file(context,photo),"zh-CN");
            check(result.toString().equals(duplicate.toString()),"HTTP retry returns stable candidates");
            JSONArray candidates=RecognitionClient.candidates(result);check(candidates.getJSONObject(1).getString("gramsText").isEmpty(),"unknown grams are not zero");
            check(candidates.getJSONObject(0).getString("percentText").isEmpty(),"actual eaten percentage requires user input");
            JSONObject bad=new JSONObject(result.toString());bad.put("requestId",UUID.randomUUID().toString());rejects(bad,requestId,"reject wrong request");
            for(String key:new String[]{"portionGrams","kcalPer100g","portionUnit","requiresConfirmation","nutritionSourceType"}) {
                bad=new JSONObject(result.toString());bad.getJSONArray("foods").getJSONObject(0).put(key,"unexpected");rejects(bad,requestId,"invalid field "+key);
            }
            bad=new JSONObject(result.toString());bad.getJSONArray("foods").getJSONObject(0).put("portionGrams",-1);rejects(bad,requestId,"negative portion rejected");
            bad=new JSONObject(result.toString());bad.getJSONArray("foods").getJSONObject(0).put("kcalPer100g",1001);rejects(bad,requestId,"energy outside range rejected");
            bad=new JSONObject(result.toString());bad.getJSONArray("foods").getJSONObject(1).put("id",bad.getJSONArray("foods").getJSONObject(0).getString("id"));rejects(bad,requestId,"duplicate candidate ID rejected");
            JSONObject nonFood=new JSONObject(result.toString()).put("status","no_food").put("foods",new JSONArray());RecognitionClient.validate(nonFood,requestId);check(RecognitionClient.candidates(nonFood).length()==0,"non-food response is an ordinary empty result");
            JSONObject manual=new JSONObject().put("id",UUID.randomUUID().toString()).put("name","manual test").put("gramsText","10").put("percentText","100").put("energyText","100").put("source","user");
            JSONObject draft=new JSONObject().put("id",mealId).put("day",DayClock.day()).put("zone",DayClock.zone()).put("time",System.currentTimeMillis()).put("category",0).put("photo",photo).put("camera","").put("items",new JSONArray().put(manual));
            JSONObject merge=new JSONObject(draft.toString());RecognitionDraft.merge(merge,result);RecognitionDraft.merge(merge,result);
            check(merge.getJSONArray("items").length()==3,"merge is idempotent and preserves manual food");
            JSONObject full=new JSONObject(draft.toString());JSONArray many=new JSONArray();for(int i=0;i<30;i++)many.put(new JSONObject(manual.toString()));full.put("items",many);
            try{RecognitionDraft.merge(full,result);throw new AssertionError("oversize merge accepted");}catch(JSONException expected){check(full.getJSONArray("items").length()==30 && !full.has("appliedRecognition"),"oversize merge is atomic");}
            draftPrefs.edit().putString("meal",draft.toString()).commit();
            int before=AppStore.get(context).meals(DayClock.day()).size();
            Instrumentation.ActivityMonitor monitor=ins.addMonitor(MealActivity.class.getName(),null,false);
            activity=ins.startActivitySync(new Intent(context,MealActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));idle();
            check(RecognitionJobs.start(context,mealId,photo,"zh-CN",config,false),"first job accepted");
            check(!RecognitionJobs.start(context,mealId,photo,"zh-CN",config,false),"duplicate concurrent job prevented");
            Activity original=activity;ins.runOnMainSync(()->AppLocale.set(original,"ja"));idle();
            activity=monitor.getLastActivity();Activity rotating=activity;ins.runOnMainSync(()->rotating.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));idle();
            long deadline=SystemClock.elapsedRealtime()+15000;
            while(!"consumed".equals(RecognitionJobs.prefs(context).getString("state","")) && SystemClock.elapsedRealtime()<deadline){SystemClock.sleep(200);ins.waitForIdleSync();}
            check("consumed".equals(RecognitionJobs.prefs(context).getString("state","")),"completion survives language and rotation");
            activity=monitor.getLastActivity();ins.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);idle();
            check(AppStore.get(context).meals(DayClock.day()).size()==before,"candidate response never auto records");
            check(((EditText)activity.findViewById(1000)).getText().toString().equals("manual test"),"manual row survives online result");
            check(((EditText)activity.findViewById(1012)).getText().toString().isEmpty(),"eaten percentage blank in UI");
            Activity portrait=activity;ins.runOnMainSync(()->portrait.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));idle();activity=monitor.getLastActivity();
            click(activity,R.string.confirm_meal);check(AppStore.get(context).meal(mealId)==null,"unknown input blocks confirmation");
            value(activity,1012,"100");value(activity,1021,"100");value(activity,1022,"100");value(activity,1023,"25");
            Activity screenshotActivity=activity;ins.runOnMainSync(()->((ScrollView)screenshotActivity.findViewById(R.id.pageScroll)).scrollTo(0,0));idle();
            Bitmap screen=ins.getUiAutomation().takeScreenshot();try(FileOutputStream out=new FileOutputStream(new File(context.getExternalFilesDir(null),"recognition-candidates.png"))){screen.compress(Bitmap.CompressFormat.PNG,100,out);}screen.recycle();
            Activity confirming=activity;ins.runOnMainSync(()->{Button b=button(confirming.findViewById(R.id.content),confirming.getString(R.string.confirm_meal));b.performClick();b.performClick();});idle();
            Models.Meal saved=AppStore.get(context).meal(mealId);check(saved!=null && saved.items.size()==3,"one confirmed multi-food meal");
            check(Math.abs(saved.total()-230)<0.001,"confirmed portions total 230 kcal");
            check("model".equals(saved.items.get(1).source),"model source retained");check("model_edited".equals(saved.items.get(2).source) && !saved.items.get(2).origin.isEmpty(),"edited source retains model provenance");
            check(AppStore.get(context).meals(DayClock.day()).size()==before+1,"double confirmation creates one row");
            return "PASS: "+assertions+" recognition contract, Keystore, real HTTP, lifecycle and confirmation assertions (TEST service; no provider calls)\n";
        } finally {
            if(activity!=null){Activity closing=activity;ins.runOnMainSync(()->{AppLocale.set(closing,originalLanguage);closing.finish();});idle();}
            AppStore.get(context).deleteMeal(mealId);draftPrefs.edit().remove("meal").commit();RecognitionJobs.prefs(context).edit().clear().commit();
            RecognitionConfig.prefs(context).edit().putString("endpoint",originalEndpoint).putString("token",originalToken).commit();
            PhotoStore.deleteUnused(context,photo);
        }
    }
}
