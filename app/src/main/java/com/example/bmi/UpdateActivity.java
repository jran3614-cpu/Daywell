package com.example.bmi;
import android.app.job.JobScheduler;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.widget.*;

public final class UpdateActivity extends LocalizedActivity {
    private TextView status;private Button download;private boolean busy;private AppUpdates.Release release;
    @Override public void onCreate(Bundle state){super.onCreate(state);page(R.string.update_title);
        LinearLayout panel=Ui.card(content,false);Ui.text(panel,getString(R.string.update_current,BuildConfig.VERSION_NAME),18,R.color.text,true);Ui.text(panel,R.string.update_note,14);Ui.text(panel,AppUpdates.MANIFEST,12,R.color.muted,false);
        CheckBox automatic=new CheckBox(this);automatic.setText(R.string.update_auto);automatic.setChecked(AppUpdates.prefs(this).getBoolean("auto",true));panel.addView(automatic);
        automatic.setOnCheckedChangeListener((b,on)->{AppUpdates.prefs(this).edit().putBoolean("auto",on).apply();if(on)AppUpdates.automatic(this);else ((JobScheduler)getSystemService(JOB_SCHEDULER_SERVICE)).cancel(2601);});
        status=Ui.text(panel,R.string.update_idle,14);Ui.button(panel,R.string.update_check,true,v->check());download=Ui.button(panel,R.string.update_download,false,v->download());
        release=AppUpdates.available(this);showRelease();
    }
    private void showRelease(){download.setEnabled(!busy && release!=null);if(release!=null)status.setText(getString(R.string.update_available,release.version)+"\n"+release.notes);}
    private void check(){if(busy)return;busy=true;download.setEnabled(false);status.setText(R.string.update_checking);Context app=getApplicationContext();AppUpdates.IO.execute(()->{
        AppUpdates.Release result=null;boolean ok=true;try{result=AppUpdates.check(app,true);}catch(Exception e){ok=false;}final AppUpdates.Release found=result;final boolean success=ok;
        runOnUiThread(()->{if(isDestroyed())return;busy=false;release=success?found:AppUpdates.available(this);status.setText(success?R.string.update_latest:R.string.update_failed);showRelease();});
    });}
    private void download(){if(busy || release==null)return;busy=true;download.setEnabled(false);status.setText(R.string.update_downloading);Context app=getApplicationContext();AppUpdates.Release selected=release;
        AppUpdates.IO.execute(()->{boolean ok=true;try{try{AppUpdates.verify(app,AppUpdates.apk(app),selected);}catch(Exception e){AppUpdates.download(app,selected);}}catch(Exception e){ok=false;}final boolean success=ok;
            runOnUiThread(()->{if(isDestroyed())return;busy=false;download.setEnabled(true);status.setText(success?R.string.update_ready:R.string.update_failed);if(success)install();});});
    }
    private void install(){
        if(isFinishing() || !hasWindowFocus())return;
        try {
            if(Build.VERSION.SDK_INT>=26 && !getPackageManager().canRequestPackageInstalls()){
                new android.app.AlertDialog.Builder(this).setMessage(R.string.update_permission).setNegativeButton(R.string.cancel,null)
                    .setPositiveButton(R.string.confirm,(d,n)->startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())))).show();return;
            }
            Uri uri=Uri.parse("content://"+getPackageName()+".updates/update.apk");Intent intent=new Intent(Intent.ACTION_INSTALL_PACKAGE).setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);intent.setClipData(ClipData.newRawUri("Daywell update",uri));startActivity(intent);
        }catch(Exception e){message(R.string.update_failed);}
    }
}
