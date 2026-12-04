package com.example.bmi;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Application-owned work survives Activity recreation; output is persisted before UI consumption. */
final class PhotoJobs {
    static final ExecutorService IO=Executors.newSingleThreadExecutor();
    static volatile String runningId="";
    private PhotoJobs() { }
    static void start(Context context,String draftId,Uri uri) {
        Context c=context.getApplicationContext();SharedPreferences p=c.getSharedPreferences("photo_job",Context.MODE_PRIVATE);
        runningId=draftId;p.edit().clear().putString("id",draftId).putString("state","running").commit();
        IO.execute(()->{
            try {String photo=PhotoStore.normalize(c,uri);p.edit().putString("photo",photo).putString("state","done").commit();}
            catch(Exception|OutOfMemoryError e){p.edit().putString("state","error").commit();}
            finally {runningId="";}
        });
    }
}
