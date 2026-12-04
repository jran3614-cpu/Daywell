package com.example.bmi;
import android.app.Instrumentation;
import android.content.*;
import org.json.*;
import java.io.*;
import java.util.*;

final class UpdateKeyChecks {
    private static int count;
    interface Operation {void run()throws Exception;}
    static void check(boolean ok,String name){count++;if(!ok)throw new AssertionError(name);}
    static void rejects(Operation f,String name)throws Exception{try{f.run();throw new AssertionError(name);}catch(AssertionError e){throw e;}catch(Exception expected){count++;}}
    static String run(Instrumentation instrument,Context c)throws Exception {
        if(!c.getPackageName().endsWith(".verification"))throw new AssertionError("isolated app required");count=0;
        PersonalKey.clear(c);String fake="sk-"+UUID.randomUUID().toString().replace("-","");long future=System.currentTimeMillis()+86400000;
        try {
            rejects(()->PersonalKey.load(c),"missing key");
            rejects(()->PersonalKey.save(c,"",fake,false,false,future),"free consent");
            rejects(()->PersonalKey.save(c,"",fake,false,true,1),"expiry");
            PersonalKey.save(c,"",fake,false,true,future);RecognitionConfig config=PersonalKey.load(c);
            check(config.token.equals(fake) && config.personal && !config.paid,"encrypted roundtrip");
            check(!PersonalKey.prefs(c).getAll().toString().contains(fake),"plaintext absent");
            PersonalKey.save(c,"","",true,false,0);check(PersonalKey.load(c).paid,"explicit paid persistence");
            PersonalKey.save(c,"","",false,true,future);check(!PersonalKey.load(c).paid,"return to free");
            PersonalKey.prefs(c).edit().putBoolean("halted",true).commit();rejects(()->PersonalKey.load(c),"exhaustion stop");
            PersonalKey.save(c,"",fake,false,true,future);rejects(()->PersonalKey.load(c),"saving does not reset exhaustion");
            PersonalKey.save(c,"","",true,false,0);check(PersonalKey.load(c).paid,"paid deliberate override");
            for(String host:new String[]{"http://dashscope.aliyuncs.com","https://dashscope.aliyuncs.com.evil.test","https://evil.test","https://dashscope.aliyuncs.com@evil.test","https://dashscope.aliyuncs.com/path"})
                rejects(()->BailianClient.validateDestination(new RecognitionConfig(host,fake,true,true,0)),"provider destination rejected");
            BailianClient.validateDestination(config);count++;check(PersonalKey.host("123-test").equals("123-test.cn-beijing.maas.aliyuncs.com"),"workspace host");
            rejects(()->PersonalKey.host("x/../../"),"workspace injection");
            JSONObject body=BailianClient.payload(new byte[]{1,2,3},"zh-CN");check(!body.toString().contains(fake) && !body.getBoolean("stream"),"key absent from body");
            String id=UUID.randomUUID().toString();String meal="{\"status\":\"ok\",\"foods\":[{\"name\":\"炒饭\",\"portionGrams\":300,\"kcalPer100g\":180,\"notes\":\"estimated\"}]}";
            JSONObject result=BailianClient.normalize(meal,id);check(result.getJSONArray("foods").length()==1,"prepared dish kept whole");
            check(result.getJSONArray("foods").getJSONObject(0).getBoolean("requiresConfirmation"),"confirmation required");
            check(BailianClient.normalize(meal.replace("300","null"),id).getString("status").equals("partial"),"missing estimate stays partial");
            rejects(()->BailianClient.normalize(meal.replace("300","-1"),id),"negative grams");
            rejects(()->BailianClient.normalize(meal+" trailing",id),"trailing output");
            check(BailianClient.errorCode(403,new JSONObject("{\"code\":\"AllocationQuota.FreeTierOnly\"}")).equals("QUOTA_EXHAUSTED"),"quota error");
            for(String url:new String[]{"http://github.com/x","https://github.com.evil.test/x","https://github.com@evil.test/x","https://github.com:443/x","https://github.com/x#f"})check(!AppUpdates.trusted(url),"untrusted update URL");
            check(AppUpdates.trusted(AppUpdates.MANIFEST),"fixed manifest");check(AppUpdates.trusted("https://release-assets.githubusercontent.com/x?token=temporary"),"asset redirect");
            File fixture=new File(c.getExternalFilesDir(null),"update-fixture.apk");check(fixture.isFile(),"signed fixture present");
            JSONObject metadata=new JSONObject().put("packageName",c.getPackageName()).put("versionCode",10).put("versionName","2.6-fixture").put("minSdk",21)
                .put("size",fixture.length()).put("sha256",AppUpdates.digest(fixture)).put("apkUrl","https://github.com/"+AppUpdates.REPO+"/releases/download/v2.7/Daywell.apk");
            AppUpdates.Release release=new AppUpdates.Release(metadata);AppUpdates.verify(c,fixture,release);count++;
            rejects(()->AppUpdates.verify(c,fixture,new AppUpdates.Release(new JSONObject(metadata.toString()).put("sha256",String.format("%064d",0)))),"hash mismatch");
            rejects(()->AppUpdates.verify(c,fixture,new AppUpdates.Release(new JSONObject(metadata.toString()).put("versionCode",9))),"downgrade");
            rejects(()->AppUpdates.verify(c,fixture,new AppUpdates.Release(new JSONObject(metadata.toString()).put("packageName","wrong.package"))),"wrong package");
            rejects(()->AppUpdates.verify(c,fixture,new AppUpdates.Release(new JSONObject(metadata.toString()).put("minSdk",99))),"incompatible OS");
            rejects(()->new AppUpdates.Release(new JSONObject(metadata.toString()).put("apkUrl","https://github.com/another/repo/releases/download/v1/app.apk")),"wrong repository");
            rejects(()->new AppUpdates.Release(new JSONObject(metadata.toString()).put("size",AppUpdates.MAX_APK+1)),"oversize");
            File wrong=new File(c.getExternalFilesDir(null),"wrong-signer.apk");check(wrong.isFile(),"wrong signer fixture present");
            rejects(()->AppUpdates.verify(c,wrong,new AppUpdates.Release(new JSONObject(metadata.toString()).put("size",wrong.length()).put("sha256",AppUpdates.digest(wrong)))),"wrong signer");
            UriChecks(c);
            return "PASS: "+count+" personal-key and signed-update checks; no provider call\n";
        }finally{PersonalKey.clear(c);new File(c.getExternalFilesDir(null),"update-fixture.apk").delete();new File(c.getExternalFilesDir(null),"wrong-signer.apk").delete();}
    }
    private static void UriChecks(Context c)throws Exception{
        android.net.Uri bad=android.net.Uri.parse("content://"+c.getPackageName()+".updates/../shared_prefs/personal_bailian.xml");
        rejects(()->{try(android.os.ParcelFileDescriptor ignored=c.getContentResolver().openFileDescriptor(bad,"r")){}},"provider path traversal");
        android.net.Uri good=android.net.Uri.parse("content://"+c.getPackageName()+".updates/update.apk");
        rejects(()->{try(android.os.ParcelFileDescriptor ignored=c.getContentResolver().openFileDescriptor(good,"w")){}},"provider write denied");
    }
}
