package com.example.bmi;

import android.app.AlertDialog;
import android.os.*;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

public final class RecognitionSettingsActivity extends LocalizedActivity {
    private EditText workspace,key,expiry;
    private CheckBox paid,confirmed;
    private TextView status;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);page(R.string.recognition_settings);
        LinearLayout panel=Ui.card(content,false);Ui.text(panel,R.string.byok_note,14);
        workspace=Ui.field(panel,R.string.byok_workspace,false,PersonalKey.prefs(this).getString("workspace",""),301);
        key=Ui.field(panel,R.string.byok_key,false,"",302);key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setSaveEnabled(false);if(Build.VERSION.SDK_INT>=26)key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        confirmed=new CheckBox(this);confirmed.setText(R.string.byok_free_confirm);confirmed.setChecked(PersonalKey.prefs(this).getBoolean("freeConfirmed",false));panel.addView(confirmed);
        long end=PersonalKey.prefs(this).getLong("expires",0);
        expiry=Ui.field(panel,R.string.byok_expiry,false,end==0?"":dateFormat().format(new Date(end)),303);
        paid=new CheckBox(this);paid.setText(R.string.byok_paid);paid.setChecked(PersonalKey.prefs(this).getBoolean("paid",false));panel.addView(paid);
        paid.setSaveEnabled(false);paid.setOnCheckedChangeListener((button,on)->{
            if(on)new AlertDialog.Builder(this).setMessage(R.string.byok_paid_warning).setCancelable(false)
                    .setNegativeButton(R.string.cancel,(d,n)->paid.setChecked(false)).setPositiveButton(R.string.confirm,(d,n)->{}).show();
        });
        Ui.button(panel,R.string.recognition_save,true,v->save());
        Ui.button(panel,R.string.byok_check,false,v->{try{PersonalKey.load(this);status.setText(R.string.byok_local_ok);}catch(Exception e){status.setText(R.string.byok_not_ready);}});
        Ui.button(panel,R.string.recognition_clear,false,v->{
            if(!RecognitionJobs.runningId.isEmpty()){message(R.string.recognition_running);return;}
            try{PersonalKey.clear(this);key.setText("");paid.setChecked(false);status.setText(R.string.recognition_unconfigured);}catch(Exception e){message(R.string.recognition_config_error);}
        });
        status=Ui.text(panel,PersonalKey.configured(this)?R.string.recognition_saved:R.string.recognition_unconfigured,14);
        Ui.text(panel,R.string.byok_future,13);
    }
    static SimpleDateFormat dateFormat(){SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd",Locale.US);f.setLenient(false);f.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));return f;}
    private void save(){
        if(!RecognitionJobs.runningId.isEmpty()){message(R.string.recognition_running);return;}
        try{
            String date=expiry.getText().toString().trim();long end=0;
            if(!paid.isChecked()){if(!date.matches("\\d{4}-\\d{2}-\\d{2}"))throw new IllegalArgumentException();end=dateFormat().parse(date).getTime();}
            PersonalKey.save(this,workspace.getText().toString().trim(),key.getText().toString().trim(),paid.isChecked(),confirmed.isChecked(),end);
            key.setText("");status.setText(R.string.byok_local_ok);
        }catch(Exception e){message(R.string.byok_not_ready);}
    }
}
