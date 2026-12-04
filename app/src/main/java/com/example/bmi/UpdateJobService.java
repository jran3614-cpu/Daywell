package com.example.bmi;
import android.app.job.*;
public final class UpdateJobService extends JobService {
    @Override public boolean onStartJob(JobParameters p){AppUpdates.IO.execute(()->{try{if(AppUpdates.prefs(this).getBoolean("auto",true))AppUpdates.check(this,false);}catch(Exception ignored){}finally{jobFinished(p,false);}});return true;}
    @Override public boolean onStopJob(JobParameters p){return false;}
}
