package com.example.bmi;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/** Changes only the draft fields after validation; it never writes a meal record. */
final class MealQuickEdit {
    interface Apply { void values(String grams,String energy,String percent); }
    private MealQuickEdit() { }
    static AlertDialog show(Activity activity,String name,String weight,String calories,String eaten,Apply apply) {
        ScrollView scroll=new ScrollView(activity);LinearLayout form=new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);int pad=Ui.dp(activity,20);form.setPadding(pad,pad,pad,pad);scroll.addView(form);
        Ui.text(form,R.string.quick_edit_help,13);
        EditText grams=Ui.field(form,R.string.grams,true,weight,R.id.quick_grams);
        EditText energy=Ui.field(form,R.string.per100,true,calories,R.id.quick_energy);
        EditText percent=Ui.field(form,R.string.percent,true,eaten,R.id.quick_percent);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle(name.isEmpty()?activity.getString(R.string.quick_edit):name)
                .setView(scroll).setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.apply_to_draft,null).create();
        dialog.setOnShowListener(ignored->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!valid(grams,10000,false,R.string.error_grams))return;
            if(!valid(energy,1000,true,R.string.error_energy))return;
            if(!valid(percent,100,false,R.string.error_percent))return;
            apply.values(grams.getText().toString(),energy.getText().toString(),percent.getText().toString());dialog.dismiss();
        }));
        dialog.show();return dialog;
    }
    private static boolean valid(EditText field,double max,boolean zeroAllowed,int error) {
        try {double n=HealthMath.number(field.getText().toString(),0,max);if(!zeroAllowed && n==0)throw new IllegalArgumentException();field.setError(null);return true;}
        catch(IllegalArgumentException e){field.setError(field.getContext().getString(error));field.requestFocus();return false;}
    }
}
