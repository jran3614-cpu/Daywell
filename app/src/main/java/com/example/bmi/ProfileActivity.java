package com.example.bmi;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.*;
import org.json.JSONObject;
import java.util.Locale;

public final class ProfileActivity extends LocalizedActivity {
    private EditText height,weight,age,steps;
    private Spinner sex,activity,goal;
    private TextView choiceError;
    private boolean saved;
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);page(R.string.profile_title);
        LinearLayout intro=Ui.card(content,false);Ui.text(intro,R.string.profile_intro,15);
        LinearLayout fields=Ui.card(content,false);Models.Profile p=store.profile();JSONObject draft=new JSONObject();
        try {draft=new JSONObject(getPreferences(MODE_PRIVATE).getString("draft","{}"));}catch(Exception ignored) { }
        height=Ui.field(fields,R.string.height,true,draft.optString("height",p==null?"":raw(p.height)),101);
        weight=Ui.field(fields,R.string.weight,true,draft.optString("weight",p==null?"":raw(p.weight)),102);
        age=Ui.field(fields,R.string.age,true,draft.optString("age",p==null?"":String.valueOf(p.age)),103);
        sex=Ui.spinner(fields,R.string.sex,R.array.sex_options,draft.optInt("sex",p==null?0:p.sex),104);
        Ui.text(fields,R.string.sex_note,13);
        activity=Ui.spinner(fields,R.string.activity,R.array.activity_options,draft.optInt("activity",p==null?0:p.activity),105);
        goal=Ui.spinner(fields,R.string.goal,R.array.goal_options,draft.optInt("goal",p==null?0:p.goal),106);
        choiceError=Ui.text(fields,"",14,R.color.warning,false);choiceError.setVisibility(View.GONE);
        LinearLayout targets=Ui.card(content,false);Ui.title(targets,R.string.plan_title);Ui.text(targets,R.string.auto_plan_note,14);
        steps=Ui.field(targets,R.string.step_target,true,draft.optString("steps",p==null || p.stepTarget==0?"":String.valueOf(p.stepTarget)),107);
        Ui.text(targets,R.string.step_override_hint,13);
        Ui.button(content,R.string.save_profile,true,v->save());
        TextWatcher watcher=new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){persist();}public void afterTextChanged(Editable e){}};
        for(EditText e:new EditText[]{height,weight,age,steps})e.addTextChangedListener(watcher);
        AdapterView.OnItemSelectedListener listener=new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> a){}public void onItemSelected(AdapterView<?> a,View v,int n,long id){persist();}};
        sex.setOnItemSelectedListener(listener);activity.setOnItemSelectedListener(listener);goal.setOnItemSelectedListener(listener);
    }
    static String raw(double n){return String.format(Locale.ROOT,"%.2f",n).replaceAll("0+$","").replaceAll("\\.$","");}
    private void persist() {
        if(saved || steps==null)return;
        try {JSONObject j=new JSONObject().put("height",height.getText()).put("weight",weight.getText()).put("age",age.getText())
                .put("sex",sex.getSelectedItemPosition()).put("activity",activity.getSelectedItemPosition()).put("goal",goal.getSelectedItemPosition()).put("steps",steps.getText());
            getPreferences(MODE_PRIVATE).edit().putString("draft",j.toString()).commit();
        }catch(Exception ignored) { }
    }
    private double read(EditText e,double min,double max,int error) {
        try {return HealthMath.number(e.getText().toString(),min,max);}catch(Exception ex){e.setError(getString(error));e.requestFocus();throw new IllegalArgumentException();}
    }
    private void save() {
        try {
            Models.Profile p=new Models.Profile();p.height=read(height,50,250,R.string.range_height);p.weight=read(weight,10,400,R.string.range_weight);
            double years=read(age,18,120,R.string.range_age);if(years!=(int)years){age.setError(getString(R.string.range_age));return;}p.age=(int)years;
            p.sex=sex.getSelectedItemPosition();p.activity=activity.getSelectedItemPosition();p.goal=goal.getSelectedItemPosition();
            if(p.sex==0 || p.activity==0 || p.goal==0){choiceError.setText(R.string.required);choiceError.setVisibility(View.VISIBLE);return;}
            if(!steps.getText().toString().trim().isEmpty()){double n=read(steps,1,100000,R.string.range_steps);if(n!=(int)n){steps.setError(getString(R.string.range_steps));return;}p.stepTarget=(int)n;}
            store.saveProfile(p);saved=true;getPreferences(MODE_PRIVATE).edit().remove("draft").commit();finish();
        }catch(IllegalArgumentException ignored){}catch(Exception e){message(R.string.save_failed);}
    }
    @Override protected void beforeLanguageChange(){persist();}
    @Override protected void onPause(){persist();super.onPause();}
    @Override protected void onSaveInstanceState(Bundle out){persist();super.onSaveInstanceState(out);}
}
