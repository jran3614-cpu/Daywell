package com.example.bmi;

import android.app.Instrumentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.util.UUID;

/** Explicit local developer setup. Compiled into the separate test APK only. */
public final class DeviceSetupInstrumentation extends Instrumentation {
    private String action;
    private String explicitRequestId;
    private static JSONObject connectionStatus(RecognitionConfig config) throws Exception {
        // Android can briefly report OFFLINE while the freshly installed test process is attached.
        // Status requests never call the model; recognition itself is never automatically retried.
        for(int attempt=0;;attempt++) {
            try {return RecognitionClient.status(config);}
            catch(RecognitionClient.Failure e){if(attempt>=2 || !"OFFLINE".equals(e.code))throw e;Thread.sleep(500);}
        }
    }
    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        action=args==null ? "" : args.getString("action", "");
        explicitRequestId=args==null ? "" : args.getString("requestId", "");
        start();
    }
    @Override public void onStart() {
        Bundle result=new Bundle();Context c=getTargetContext();int resultCode=0;
        File tokenFile=new File(c.getFilesDir(),"daywell-setup-token.txt");
        File sample=new File(c.getFilesDir(),"daywell-setup-sample.jpg");
        File normalized=new File(c.getCacheDir(),"daywell-setup-normalized.jpg");
        try {
            if(!BuildConfig.DEBUG || !"com.example.bmi".equals(c.getPackageName()))throw new IllegalStateException();
            if("pair".equals(action)) {
                byte[] bytes=new byte[129];int count;
                try(FileInputStream in=new FileInputStream(tokenFile)){count=in.read(bytes);}
                if(count<32 || count>128)throw new IllegalArgumentException();
                String token=new String(bytes,0,count,"UTF-8").trim();
                RecognitionConfig candidate=new RecognitionConfig("http://10.0.2.2:8787",token);
                JSONObject status=connectionStatus(candidate);
                if(!"READY".equals(status.optString("status")))throw new RecognitionClient.Failure(status.optString("status"));
                RecognitionConfig.save(c,candidate.endpoint,candidate.token);
                JSONObject savedStatus=connectionStatus(RecognitionConfig.load(c));
                result.putString("stream","PAIRED: "+savedStatus.toString()+"\n");
            } else if("status".equals(action)) {
                result.putString("stream","STATUS: "+connectionStatus(RecognitionConfig.load(c)).toString()+"\n");
            } else if("recognize-sample".equals(action)) {
                // Only the explicitly staged test image is read; no profile, draft or food log access.
                BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
                BitmapFactory.decodeFile(sample.getPath(),opts);
                if(opts.outWidth<=0 || opts.outHeight<=0 || sample.length()>20*1024*1024)throw new IllegalArgumentException();
                opts.inSampleSize=1;
                while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>1600)opts.inSampleSize*=2;
                opts.inJustDecodeBounds=false;Bitmap bitmap=BitmapFactory.decodeFile(sample.getPath(),opts);
                if(bitmap==null)throw new IllegalArgumentException();
                try(FileOutputStream out=new FileOutputStream(normalized)){if(!bitmap.compress(Bitmap.CompressFormat.JPEG,85,out))throw new IOException();}
                finally{bitmap.recycle();}
                // Fixed ID persisted before sending so interrupted runs cannot silently issue another call.
                File idFile=new File(c.getFilesDir(),"daywell-setup-request-id.txt");String requestId;
                if(!explicitRequestId.isEmpty()) {
                    requestId=UUID.fromString(explicitRequestId).toString();
                    if(!requestId.equals(explicitRequestId))throw new IllegalArgumentException();
                }
                else if(idFile.exists()) {try(BufferedReader in=new BufferedReader(new InputStreamReader(new FileInputStream(idFile),"UTF-8"))){requestId=in.readLine();}}
                else {requestId=UUID.randomUUID().toString();try(FileOutputStream out=new FileOutputStream(idFile)){out.write(requestId.getBytes("UTF-8"));}}
                RecognitionConfig config=RecognitionConfig.load(c);
                JSONObject status=connectionStatus(config);
                if(!"READY".equals(status.optString("status")))throw new RecognitionClient.Failure(status.optString("status"));
                long started=android.os.SystemClock.elapsedRealtime();
                JSONObject response=RecognitionClient.recognize(config,requestId,normalized,"zh-CN");
                long elapsed=android.os.SystemClock.elapsedRealtime()-started;
                JSONArray candidates=RecognitionClient.candidates(response);
                for(int i=0;i<candidates.length();i++)if(!candidates.getJSONObject(i).getString("percentText").isEmpty())throw new IllegalStateException();
                result.putString("stream","STATUS: "+status.toString()+"\nLIVE SAMPLE: "+response.toString()
                        +"\nCALORIE CHECK: "+calorieCheck(response).toString()+"\nREQUEST DURATION MS: "+elapsed
                        +"\nUNCONFIRMED CANDIDATES: "+candidates.length()+"; no meal was saved.\n");
            } else throw new IllegalArgumentException();
            resultCode=-1;
        }catch(RecognitionClient.Failure e){result.putString("stream","FAILED: "+e.code+"\n");}
        catch(Exception e){result.putString("stream","FAILED: "+e.getClass().getSimpleName()+"\n");}
        finally {tokenFile.delete();sample.delete();normalized.delete();}
        finish(resultCode,result);
    }

    /** Exercises the app's actual item and meal calculations on the real model response, in memory only. */
    private static JSONObject calorieCheck(JSONObject response) throws Exception {
        JSONArray foods=response.getJSONArray("foods"),checks=new JSONArray();
        Models.Meal meal=new Models.Meal();int incomplete=0;double expectedTotal=0;
        for(int n=0;n<foods.length();n++) {
            JSONObject food=foods.getJSONObject(n),check=new JSONObject().put("name",food.getString("name"));
            if(food.isNull("portionGrams") || food.isNull("kcalPer100g")) {
                incomplete++;check.put("requiresManualQuantityOrEnergy",true).put("fullPortionKcal",JSONObject.NULL);
            } else {
                Models.Item item=new Models.Item();item.name=food.getString("name");
                item.grams=food.getDouble("portionGrams");item.per100=food.getDouble("kcalPer100g");item.percent=100;
                double expected=item.grams/100.0*item.per100,whole=item.kcal();
                if(Math.abs(expected-whole)>0.000001)throw new IllegalStateException();
                item.percent=50;double half=item.kcal();
                if(Math.abs(half-whole/2)>0.000001)throw new IllegalStateException();
                item.percent=100;meal.items.add(item);expectedTotal+=expected;
                check.put("grams",item.grams).put("kcalPer100g",item.per100)
                        .put("fullPortionKcal",whole).put("halfPortionKcal",half).put("arithmeticPassed",true);
            }
            checks.put(check);
        }
        if(Math.abs(meal.total()-expectedTotal)>0.000001)throw new IllegalStateException();
        // Also run the production candidate merger, without touching user preferences or the database.
        JSONObject draft=new JSONObject().put("items",new JSONArray());
        RecognitionDraft.merge(draft,response);RecognitionDraft.merge(draft,response);
        if(draft.getJSONArray("items").length()!=foods.length())throw new IllegalStateException();
        return new JSONObject().put("foods",checks).put("incompleteFoods",incomplete)
                .put("totalFullPortionKcal",incomplete==0 && foods.length()>0 ? meal.total() : JSONObject.NULL)
                .put("candidateMergePassed",true).put("persistedMeal",false);
    }
}
