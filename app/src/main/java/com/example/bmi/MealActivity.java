package com.example.bmi;

import android.app.AlertDialog;
import android.content.*;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class MealActivity extends LocalizedActivity {
    private JSONObject draft;
    private final List<Row> rows=new ArrayList<>();
    private Spinner category;
    private ImageView preview;
    private TextView photoStatus,mealSummary;
    private AlertDialog quickEditor;
    private String quickRowId="";
    private boolean ready,finished,committing;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable poll=new Runnable(){public void run(){consumePhotoJob();consumeRecognitionJob();handler.postDelayed(this,500);}};
    private SharedPreferences drafts(){return getSharedPreferences("drafts",MODE_PRIVATE);}
    private String id(){return draft.optString("id");}
    private String photo(){return draft.optString("photo");}
    private final class Row {
        JSONObject data;EditText name,grams,percent,energy,notes,reference;
        LinearLayout details;TextView title,summary;Button toggle;
        Row(JSONObject data){this.data=data;}
        void expand(boolean expanded) {
            details.setVisibility(expanded?View.VISIBLE:View.GONE);
            toggle.setText(expanded?R.string.hide_food_details:R.string.edit_food_details);
            try{data.put("expanded",expanded);}catch(JSONException ignored){}
        }
        void refresh() {
            String label=name.getText().toString().trim();
            title.setText(label.isEmpty()?getString(R.string.food_name):label);
            try {
                double weight=HealthMath.number(grams.getText().toString(),0,10000);
                double per100=HealthMath.number(energy.getText().toString(),0,1000);
                if(weight==0)throw new IllegalArgumentException();
                String text=getString(R.string.dish_estimate,ProfileActivity.raw(weight),ProfileActivity.raw(weight*per100/100));
                try {
                    double eaten=HealthMath.number(percent.getText().toString(),0,100);
                    if(eaten==0)throw new IllegalArgumentException();
                    text+="\n"+getString(R.string.dish_eaten,ProfileActivity.raw(eaten),ProfileActivity.raw(weight*per100*eaten/10000));
                }catch(IllegalArgumentException error){text+="\n"+getString(R.string.choose_eaten_amount);}
                summary.setText(text);
            }catch(IllegalArgumentException error){summary.setText(R.string.dish_missing_estimate);}
        }
        JSONObject capture() throws JSONException {
            if("model".equals(data.optString("source")) && (!name.getText().toString().equals(data.optString("name"))
                    || !grams.getText().toString().equals(data.optString("gramsText")) || !energy.getText().toString().equals(data.optString("energyText"))
                    || !notes.getText().toString().equals(data.optString("notes")) || !reference.getText().toString().equals(data.optString("reference"))))data.put("source","model_edited");
            data.put("name",name.getText().toString()).put("gramsText",grams.getText().toString()).put("percentText",percent.getText().toString())
                    .put("energyText",energy.getText().toString()).put("notes",notes.getText().toString()).put("reference",reference.getText().toString());return data;
        }
    }
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);page(R.string.meal_title);
        try {
            String cached=drafts().getString("meal","");
            if(!cached.isEmpty())draft=new JSONObject(cached);
            else {
                Models.Meal meal=null;String edit=getIntent().getStringExtra("mealId");if(edit!=null)meal=store.meal(edit);
                if(meal==null) {
                    meal=new Models.Meal();int hour=java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
                    meal.category=hour<10?0:hour<15?1:hour<21?2:3;
                    String copy=getIntent().getStringExtra("copyMealId");Models.Meal previous=copy==null?null:store.meal(copy);
                    if(previous!=null)for(Models.Item item:previous.items){Models.Item cloned=Models.Item.from(item.json());cloned.id=UUID.randomUUID().toString();meal.items.add(cloned);}
                }
                draft=new JSONObject().put("id",meal.id).put("day",meal.day).put("zone",meal.zone).put("time",meal.time).put("category",meal.category).put("photo",meal.photo).put("camera","");
                JSONArray items=new JSONArray();for(Models.Item item:meal.items){JSONObject entry=itemDraft(item);if(getIntent().hasExtra("copyMealId"))entry.put("percentText","");items.put(entry);}
                if(items.length()==0)items.put(blank());draft.put("items",items).put("reused",getIntent().hasExtra("copyMealId"));
                drafts().edit().putString("meal",draft.toString()).commit();
            }
        }catch(JSONException e){message(R.string.save_failed);finish();return;}
        render();
        Bundle editor=b==null?null:b.getBundle("quickEditor");
        if(editor!=null)for(Row row:rows)if(row.data.optString("id").equals(editor.getString("row"))){quickEdit(row,editor);break;}
        if(b==null && getIntent().hasExtra("mode")) {
            int mode=getIntent().getIntExtra("mode",2);getIntent().removeExtra("mode");
            if(mode==0)camera();else if(mode==1)choosePhoto();
        }
    }
    private JSONObject blank() throws JSONException {return new JSONObject().put("id",UUID.randomUUID().toString()).put("percentText","100").put("source","user");}
    private JSONObject itemDraft(Models.Item i) throws JSONException {
        return i.json().put("gramsText",ProfileActivity.raw(i.grams)).put("percentText",ProfileActivity.raw(i.percent)).put("energyText",ProfileActivity.raw(i.per100));
    }
    private void render() {
        ready=false;rows.clear();content.removeAllViews();
        LinearLayout intro=Ui.card(content,false);
        category=Ui.spinner(intro,R.string.meal_category,R.array.meal_categories,draft.optInt("category"),201);
        LinearLayout photos=Ui.card(content,false);
        preview=new ImageView(this);preview.setContentDescription(getString(R.string.photo_preview));preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        photos.addView(preview,new LinearLayout.LayoutParams(-1,Ui.dp(this,180)));preview.setVisibility(photo().isEmpty()?View.GONE:View.VISIBLE);
        photoStatus=Ui.text(photos,R.string.photo_local,13);
        LinearLayout photoButtons=new LinearLayout(this);photoButtons.setOrientation(LinearLayout.HORIZONTAL);photos.addView(photoButtons);
        Button camera=Ui.button(photoButtons,R.string.take_photo,false,v->camera());Button gallery=Ui.button(photoButtons,R.string.select_photo,false,v->choosePhoto());
        Ui.pair(camera,gallery);
        if(!photo().isEmpty()) {
            Ui.button(photos,R.string.recognize,true,v->recognize(false));
            SharedPreferences previous=RecognitionJobs.prefs(this);
            // Direct personal-key calls have no server-side idempotency: never offer an automatic recovery call.
        }
        if("test".equals(draft.optString("recognitionMode")))Ui.text(photos,R.string.recognition_test_service,14);
        if(!draft.optString("appliedRecognition").isEmpty())Ui.text(photos,R.string.recognition_candidates,14);
        if(!draft.optString("inputUri").isEmpty())Ui.button(photos,R.string.retry_photo,false,v->processPhoto(Uri.parse(draft.optString("inputUri"))));
        else if(!draft.optString("camera").isEmpty())Ui.button(photos,R.string.retry_photo,false,v->processPhoto(PhotoStore.uri(this,draft.optString("camera"))));
        if(!draft.optString("appliedRecognition").isEmpty() || draft.optBoolean("reused")) {
            photos.setVisibility(View.GONE);
            Ui.button(intro,R.string.photo_options,false,v->photos.setVisibility(photos.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));
        }
        JSONArray items=draft.optJSONArray("items");if(items==null)items=new JSONArray();
        LinearLayout portions=Ui.card(content,false);
        portions.setId(R.id.meal_portion_choices);
        Ui.title(portions,R.string.meal_portion_title);Ui.text(portions,R.string.meal_portion_help,13);
        LinearLayout choices=new LinearLayout(this);choices.setOrientation(LinearLayout.HORIZONTAL);portions.addView(choices);
        Button all=Ui.button(choices,R.string.meal_eat_all,false,v->applyMealPercent("100"));
        Button half=Ui.button(choices,R.string.meal_eat_half,false,v->applyMealPercent("50"));
        Ui.pair(all,half);
        mealSummary=Ui.text(portions,R.string.choose_eaten_amount,14);
        for(int n=0;n<items.length();n++)addRow(items.optJSONObject(n),n);
        refreshMealSummary();
        Ui.button(content,R.string.add_food,false,v->{persist();try{JSONArray a=draft.getJSONArray("items");if(a.length()>=30){message(R.string.food_limit);return;}a.put(blank());drafts().edit().putString("meal",draft.toString()).commit();render();}catch(JSONException e){message(R.string.save_failed);}});
        Ui.button(content,R.string.confirm_meal,true,v->confirmMeal());
        Ui.button(content,R.string.discard_draft,false,v->new AlertDialog.Builder(this).setMessage(R.string.discard_message).setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.confirm,(d,n)->discard()).show());
        if(store.meal(id())!=null)Ui.button(content,R.string.delete_meal,false,v->new AlertDialog.Builder(this).setMessage(R.string.delete_message).setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.confirm,(d,n)->{Models.Meal old=store.meal(id());store.deleteMeal(id());discard();if(old!=null)PhotoStore.deleteUnused(this,old.photo);}).show());
        ready=true;category.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int n,long id){persist();}});
        loadPreview();setBusy(isBusy());
    }
    private void addRow(JSONObject data,int index) {
        if(data==null)return;Row row=new Row(data);LinearLayout card=Ui.card(content,false);int base=1000+index*10;
        row.title=Ui.text(card,"",19,R.color.text,true);row.summary=Ui.text(card,"",14,R.color.text,false);
        Ui.text(card,"model".equals(data.optString("source"))?R.string.source_model:"model_edited".equals(data.optString("source"))?R.string.source_model_edited:R.string.source_user,13);
        LinearLayout edits=new LinearLayout(this);edits.setOrientation(LinearLayout.HORIZONTAL);card.addView(edits);
        Button quick=Ui.button(edits,R.string.quick_edit,false,v->quickEdit(row));
        row.toggle=Ui.button(edits,R.string.edit_food_details,false,v->{row.expand(row.details.getVisibility()!=View.VISIBLE);persist();});
        Ui.pair(quick,row.toggle);
        row.details=new LinearLayout(this);row.details.setOrientation(LinearLayout.VERTICAL);card.addView(row.details);
        row.name=Ui.field(row.details,R.string.food_name,false,data.optString("name"),base);
        row.grams=Ui.field(row.details,R.string.grams,true,data.optString("gramsText"),base+1);
        row.percent=Ui.field(row.details,R.string.percent,true,data.optString("percentText","100"),base+2);
        row.energy=Ui.field(row.details,R.string.per100,true,data.optString("energyText"),base+3);
        if(!data.optString("origin").isEmpty())Ui.text(row.details,data.optString("origin"),12,R.color.muted,false);
        row.reference=Ui.field(row.details,R.string.nutrition_reference,false,"manual-v1".equals(data.optString("reference"))?"":data.optString("reference"),base+4);
        row.notes=Ui.field(row.details,R.string.notes,false,data.optString("notes"),base+5);
        Ui.button(row.details,R.string.remove_food,false,v->{persist();try{JSONArray a=draft.getJSONArray("items"),next=new JSONArray();for(int i=0;i<a.length();i++)if(i!=index)next.put(a.get(i));if(next.length()==0)next.put(blank());draft.put("items",next);drafts().edit().putString("meal",draft.toString()).commit();render();}catch(JSONException ignored){}});
        row.expand(data.optBoolean("expanded",data.optString("name").isEmpty()));row.refresh();
        rows.add(row);
        for(EditText e:new EditText[]{row.name,row.grams,row.percent,row.energy,row.reference,row.notes}){
            e.setSaveEnabled(false);e.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}
                public void onTextChanged(CharSequence s,int a,int b,int c){e.setError(null);row.refresh();refreshMealSummary();persist();}public void afterTextChanged(Editable value){}});
        }
    }
    private void quickEdit(Row row) {
        quickEdit(row,null);
    }
    private void quickEdit(Row row,Bundle saved) {
        if(isBusy() || (quickEditor!=null && quickEditor.isShowing()))return;
        quickRowId=row.data.optString("id");
        quickEditor=MealQuickEdit.show(this,row.name.getText().toString(),saved==null?row.grams.getText().toString():saved.getString("grams"),
                saved==null?row.energy.getText().toString():saved.getString("energy"),saved==null?row.percent.getText().toString():saved.getString("percent"),(grams,energy,percent)->{
            row.grams.setText(grams);row.energy.setText(energy);row.percent.setText(percent);persist();row.refresh();refreshMealSummary();
        });
    }
    private void applyMealPercent(String percent) {
        if(isBusy())return;
        for(Row row:rows)row.percent.setText(percent);
        persist();refreshMealSummary();
    }
    private void refreshMealSummary() {
        if(mealSummary==null)return;
        double total=0;boolean missing=false,unselected=false;
        for(Row row:rows) {
            try {
                double grams=HealthMath.number(row.grams.getText().toString(),0,10000);
                double energy=HealthMath.number(row.energy.getText().toString(),0,1000);
                if(grams==0 || row.name.getText().toString().trim().isEmpty())throw new IllegalArgumentException();
                try {
                    double percent=HealthMath.number(row.percent.getText().toString(),0,100);
                    if(percent==0)throw new IllegalArgumentException();
                    total+=grams*energy*percent/10000;
                }catch(IllegalArgumentException error){unselected=true;}
            }catch(IllegalArgumentException error){missing=true;}
        }
        if(missing)mealSummary.setText(R.string.meal_missing_estimate);
        else if(unselected || rows.isEmpty())mealSummary.setText(R.string.choose_eaten_amount);
        else mealSummary.setText(getString(R.string.meal_estimated_total,ProfileActivity.raw(total)));
    }
    private void showFieldError(EditText field,int message) {
        for(Row row:rows)if(field==row.name || field==row.grams || field==row.percent || field==row.energy)row.expand(true);
        field.setError(getString(message));field.requestFocus();
        field.post(()->field.requestRectangleOnScreen(new android.graphics.Rect(0,0,field.getWidth(),field.getHeight()),false));
        persist();
    }
    private void persist() {
        if(!ready || finished || draft==null)return;
        try {JSONArray a=new JSONArray();for(Row row:rows)a.put(row.capture());draft.put("items",a).put("category",category.getSelectedItemPosition());drafts().edit().putString("meal",draft.toString()).commit();}
        catch(JSONException ignored) { }
    }
    private double number(EditText e,double min,double max,int error,boolean excludeZero) {
        try {double n=HealthMath.number(e.getText().toString(),min,max);if(excludeZero && n==0)throw new IllegalArgumentException();return n;}
        catch(Exception ex){showFieldError(e,error);throw new IllegalArgumentException();}
    }
    private void confirmMeal() {
        if(committing || isBusy())return;persist();
        try {
            Models.Meal meal=new Models.Meal();meal.id=id();meal.day=draft.getString("day");meal.zone=draft.getString("zone");meal.time=draft.getLong("time");meal.category=category.getSelectedItemPosition();meal.photo=photo();
            for(Row row:rows) {
                Models.Item item=new Models.Item();item.id=row.data.getString("id");item.name=row.name.getText().toString().trim();
                if(item.name.isEmpty() || item.name.length()>100){showFieldError(row.name,R.string.error_food_name);return;}
                item.grams=number(row.grams,0,10000,R.string.error_grams,true);item.percent=number(row.percent,0,100,R.string.error_percent,true);item.per100=number(row.energy,0,1000,R.string.error_energy,false);
                item.notes=row.notes.getText().toString().trim();item.reference=row.reference.getText().toString().trim();if(item.reference.isEmpty())item.reference="manual-v1";
                item.source=row.data.optString("source","user");item.origin=row.data.optString("origin");meal.items.add(item);
            }
            Models.Meal old=store.meal(meal.id);committing=true;store.saveMeal(meal);finished=true;drafts().edit().remove("meal").commit();
            RecognitionJobs.prefs(this).edit().clear().commit();releaseInput();PhotoStore.deleteUnused(this,draft.optString("camera"));if(old!=null && !old.photo.equals(meal.photo))PhotoStore.deleteUnused(this,old.photo);finish();
        }catch(IllegalArgumentException ignored){committing=false;}catch(Exception e){committing=false;message(R.string.save_failed);}
    }
    private void discard() {
        if(isBusy())return;finished=true;drafts().edit().remove("meal").commit();RecognitionJobs.prefs(this).edit().clear().commit();releaseInput();PhotoStore.deleteUnused(this,photo());PhotoStore.deleteUnused(this,draft.optString("camera"));finish();
    }
    private void camera() {
        if(isBusy())return;persist();
        try {
            String previous=draft.optString("camera");String name=PhotoStore.create(this);draft.put("camera",name);persist();PhotoStore.deleteUnused(this,previous);
            Uri uri=PhotoStore.uri(this,name);Intent i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT,uri)
                    .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.setClipData(ClipData.newRawUri("meal",uri));
            startActivityForResult(i,51);
        }catch(Exception e){clearCamera();message(R.string.camera_missing);}
    }
    private void choosePhoto() {
        if(isBusy())return;persist();
        Intent i=Build.VERSION.SDK_INT>=33?new Intent(MediaStore.ACTION_PICK_IMAGES):new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivityForResult(i,52);}catch(ActivityNotFoundException e){message(R.string.photo_error);}
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==51){String raw=draft.optString("camera");if(raw.isEmpty())return;revokeUriPermission(PhotoStore.uri(this,raw),Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if(result==RESULT_OK)processPhoto(PhotoStore.uri(this,raw));else{clearCamera();render();}}
        if(request==52 && result==RESULT_OK && data!=null && data.getData()!=null){
            try{getContentResolver().takePersistableUriPermission(data.getData(),Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException ignored) { }
            processPhoto(data.getData());
        }
    }
    private void clearCamera(){String name=draft.optString("camera");try{draft.put("camera","");persist();}catch(JSONException ignored){}PhotoStore.deleteUnused(this,name);}
    private void processPhoto(Uri uri){
        if(!uri.toString().equals(draft.optString("inputUri")))releaseInput();
        try{draft.put("inputUri",uri.toString());}catch(JSONException ignored){}
        persist();PhotoJobs.start(this,id(),uri);setBusy(true);
    }
    private void releaseInput(){
        String uri=draft.optString("inputUri");if(uri.isEmpty())return;
        try{getContentResolver().releasePersistableUriPermission(Uri.parse(uri),Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException ignored) { }
    }
    private boolean isPhotoRunning(){return draft!=null && id().equals(PhotoJobs.runningId);}
    private boolean isRecognitionRunning(){return draft!=null && id().equals(RecognitionJobs.runningId);}
    private boolean isBusy(){return isPhotoRunning() || isRecognitionRunning();}
    private void setBusy(boolean busy){disableChildren(content,busy);if(photoStatus!=null)photoStatus.setText(isRecognitionRunning()?R.string.recognition_running:busy?R.string.photo_processing:R.string.photo_local);}
    private void disableChildren(View view,boolean disabled){if(view instanceof EditText || view instanceof Button || view instanceof Spinner)view.setEnabled(!disabled);if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++)disableChildren(group.getChildAt(i),disabled);}}
    private void consumePhotoJob() {
        if(draft==null || finished || isPhotoRunning())return;SharedPreferences p=getSharedPreferences("photo_job",MODE_PRIVATE);
        if(!id().equals(p.getString("id","")))return;String state=p.getString("state","");
        if("running".equals(state) && isPhotoRunning())return;
        persist();
        if("done".equals(state)) {
            String old=photo(),raw=draft.optString("camera");releaseInput();try{draft.put("photo",p.getString("photo","")).put("camera","").put("inputUri","");persist();}catch(JSONException ignored){}
            // Capture the raw reference before clearing it so only this operation's file is removed.
            p.edit().clear().commit();RecognitionJobs.prefs(this).edit().clear().commit();PhotoStore.deleteUnused(this,old);PhotoStore.deleteUnused(this,raw);render();
        }else if("error".equals(state) || "running".equals(state)) {p.edit().clear().commit();render();message(R.string.photo_error);}
    }
    private void recognize(boolean reuse) {
        if(isBusy())return;persist();
        final RecognitionConfig config;
        try{config=PersonalKey.load(this);}catch(Exception e){message(R.string.byok_not_ready);return;}
        if(reuse && !config.endpoint.equals(RecognitionJobs.prefs(this).getString("endpoint",""))){message(R.string.recognition_config_error);return;}
        new AlertDialog.Builder(this).setTitle(R.string.recognize).setMessage(getString(config.paid?R.string.byok_upload_paid:R.string.byok_upload_free,config.endpoint))
                .setNegativeButton(R.string.cancel,null).setPositiveButton(reuse?R.string.recognition_recover:R.string.recognize,(dialog,which)->{
                    if(!isBusy() && RecognitionJobs.start(this,id(),photo(),AppLocale.language(this).startsWith("ja")?"ja":AppLocale.language(this).startsWith("en")?"en":"zh-CN",config,reuse))setBusy(true);
                }).show();
    }
    private void consumeRecognitionJob() {
        if(draft==null || finished || isRecognitionRunning())return;
        SharedPreferences p=RecognitionJobs.prefs(this);
        if(!id().equals(p.getString("id","")) || !photo().equals(p.getString("photo","")))return;
        String state=p.getString("state","");
        if("done".equals(state)) {
            persist();int notice=R.string.recognition_candidates;
            try {
                JSONObject response=new JSONObject(p.getString("response",""));RecognitionClient.validate(response,p.getString("requestId",""));
                JSONObject updated=new JSONObject(draft.toString());RecognitionDraft.merge(updated,response);
                if(!drafts().edit().putString("meal",updated.toString()).commit())throw new JSONException("SAVE_FAILED");
                draft=updated;
                p.edit().putString("state","consumed").remove("response").commit();
                String status=response.getString("status");if("no_food".equals(status))notice=R.string.recognition_no_food;
                else if("unrecognized".equals(status))notice=R.string.recognition_unrecognized;
                else if("partial".equals(status))notice=R.string.recognition_partial;
                if("test".equals(response.getString("mode")))notice=R.string.recognition_test_service;
            }catch(Exception error){notice=error instanceof JSONException && "CLIENT_LIMIT".equals(error.getMessage())?R.string.food_limit:R.string.recognition_invalid;p.edit().putString("state","handled").remove("response").commit();}
            render();message(notice);
            if(!draft.optString("appliedRecognition").isEmpty()) {
                View portions=findViewById(R.id.meal_portion_choices);
                portions.post(()->{if(!isDestroyed())((ScrollView)findViewById(R.id.pageScroll)).smoothScrollTo(0,portions.getTop());});
            }
        }else if("error".equals(state) || "running".equals(state)) {
            String code="running".equals(state)?"INTERRUPTED":p.getString("error","UPSTREAM_FAILURE");
            p.edit().putString("state","handled").commit();render();message(RecognitionClient.errorText(code));
        }
    }
    private void loadPreview() {
        if(photo().isEmpty())return;String name=photo();Context context=getApplicationContext();
        PhotoJobs.IO.execute(()->{Bitmap image=null;try{image=PhotoStore.decode(context,name,900);}catch(Exception|OutOfMemoryError ignored){}
            Bitmap result=image;handler.post(()->{if(isDestroyed() || finished || !name.equals(photo())){if(result!=null)result.recycle();return;}if(result!=null)preview.setImageBitmap(result);else photoStatus.setText(R.string.photo_error);});
        });
    }
    @Override protected void beforeLanguageChange(){persist();}
    @Override protected void onResume(){super.onResume();handler.post(poll);}
    @Override protected void onPause(){handler.removeCallbacks(poll);persist();super.onPause();}
    @Override protected void onSaveInstanceState(Bundle out){
        persist();
        if(quickEditor!=null && quickEditor.isShowing()) {
            Bundle editor=new Bundle();editor.putString("row",quickRowId);
            editor.putString("grams",((EditText)quickEditor.findViewById(R.id.quick_grams)).getText().toString());
            editor.putString("energy",((EditText)quickEditor.findViewById(R.id.quick_energy)).getText().toString());
            editor.putString("percent",((EditText)quickEditor.findViewById(R.id.quick_percent)).getText().toString());out.putBundle("quickEditor",editor);
        }
        super.onSaveInstanceState(out);
    }
    @Override protected void onDestroy(){handler.removeCallbacks(poll);if(quickEditor!=null)quickEditor.dismiss();super.onDestroy();}
}
