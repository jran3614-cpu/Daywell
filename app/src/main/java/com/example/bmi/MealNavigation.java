package com.example.bmi;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.Context;
import android.net.Uri;
import org.json.JSONObject;

final class MealNavigation {
    private MealNavigation() { }
    static void remove(Context c,Models.Meal meal) {
        if(meal.id.equals(RecognitionJobs.runningId) || meal.id.equals(PhotoJobs.runningId))return;
        android.content.SharedPreferences recognition=RecognitionJobs.prefs(c);
        if(meal.id.equals(recognition.getString("id","")))recognition.edit().clear().commit();
        AppStore.get(c).deleteMeal(meal.id);
        try {
            android.content.SharedPreferences prefs=c.getSharedPreferences("drafts",0);
            JSONObject draft=new JSONObject(prefs.getString("meal","{}"));
            if(meal.id.equals(draft.optString("id"))) {
                prefs.edit().remove("meal").commit();
                PhotoStore.deleteUnused(c,draft.optString("photo"));PhotoStore.deleteUnused(c,draft.optString("camera"));
                String uri=draft.optString("inputUri");if(!uri.isEmpty())try{c.getContentResolver().releasePersistableUriPermission(Uri.parse(uri),Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException ignored){}
            }
        }catch(Exception ignored){}
        PhotoStore.deleteUnused(c,meal.photo);
    }
    static void edit(Activity activity,String id) {
        String cached=activity.getSharedPreferences("drafts",0).getString("meal","");
        try {
            if(!cached.isEmpty() && !id.equals(new JSONObject(cached).optString("id"))) {
                new AlertDialog.Builder(activity).setMessage(R.string.pending_draft_message).setNegativeButton(R.string.cancel,null)
                        .setPositiveButton(R.string.resume_draft,(d,n)->activity.startActivity(new Intent(activity,MealActivity.class))).show();return;
            }
        }catch(Exception ignored) { }
        activity.startActivity(new Intent(activity,MealActivity.class).putExtra("mealId",id));
    }
}
