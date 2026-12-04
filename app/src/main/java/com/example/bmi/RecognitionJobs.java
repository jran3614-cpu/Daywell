package com.example.bmi;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Application-owned I/O. Persist completion before exposing it to any Activity. */
final class RecognitionJobs {
    static final ExecutorService IO=Executors.newSingleThreadExecutor();
    static volatile String runningId="";
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("recognition_job",0);}
    static synchronized boolean start(Context c,String draftId,String photo,String language,RecognitionConfig config,boolean reuse) {
        if(!runningId.isEmpty() || (config.personal && reuse))return false;
        Context app=c.getApplicationContext();SharedPreferences p=prefs(app);
        String requestId=reuse && draftId.equals(p.getString("id","")) && photo.equals(p.getString("photo","")) && config.endpoint.equals(p.getString("endpoint",""))
                ?p.getString("requestId",UUID.randomUUID().toString()):UUID.randomUUID().toString();
        // A retry must keep the original language too, because it is part of the request fingerprint.
        String tag=reuse?p.getString("language",language):language;
        if(!p.edit().clear().putString("id",draftId).putString("photo",photo).putString("requestId",requestId).putString("language",tag)
                .putString("endpoint",config.endpoint).putString("state","running").commit())return false;
        runningId=draftId;
        IO.execute(()->{
            try {
                JSONObject result=RecognitionClient.recognize(config,requestId,PhotoStore.file(app,photo),tag);
                p.edit().putString("response",result.toString()).putString("state","done").commit();
            }catch(RecognitionClient.Failure error){
                if(config.personal && error.code.equals("QUOTA_EXHAUSTED"))PersonalKey.prefs(app).edit().putBoolean("halted",true).commit();
                p.edit().putString("error",error.code).putString("state","error").commit();}
            catch(Exception error){p.edit().putString("error","PHOTO_ERROR").putString("state","error").commit();}
            finally{runningId="";}
        });return true;
    }
}
