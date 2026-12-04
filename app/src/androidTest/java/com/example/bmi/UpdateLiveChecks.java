package com.example.bmi;
import android.content.*;
import java.io.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/** Explicit public release smoke check; opens the system installer, never confirms it or calls a model. */
final class UpdateLiveChecks {
    static String run(android.app.Instrumentation ins,Context c)throws Exception {
        if(!c.getPackageName().endsWith(".verification"))throw new AssertionError("isolated package");
        HttpsURLConnection manifest=AppUpdates.open(AppUpdates.MANIFEST);AppUpdates.Release r;
        try(InputStream in=manifest.getInputStream()){r=new AppUpdates.Release(new JSONObject(new String(BailianClient.read(in,16384),"UTF-8")));}finally{manifest.disconnect();}
        File file=AppUpdates.apk(c);file.getParentFile().mkdirs();HttpsURLConnection apk=AppUpdates.open(r.url);
        try(InputStream in=apk.getInputStream();OutputStream out=new FileOutputStream(file)){byte[] b=new byte[8192];int n;long total=0;while((n=in.read(b))!=-1){total+=n;if(total>r.size)throw new IOException();out.write(b,0,n);}}finally{apk.disconnect();}
        Context installed=c.createPackageContext("com.example.bmi",0);AppUpdates.verify(installed,file,r);
        android.net.Uri uri=android.net.Uri.parse("content://"+c.getPackageName()+".updates/update.apk");
        Intent intent=new Intent(Intent.ACTION_INSTALL_PACKAGE).setData(uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(ClipData.newRawUri("Daywell verified test update",uri));
        android.app.Activity screen=ins.startActivitySync(new Intent(c,UpdateActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        ins.waitForIdleSync();ins.runOnMainSync(()->screen.startActivity(intent));android.os.SystemClock.sleep(1500);
        return "PASS: public GitHub manifest and APK downloaded on emulator; size, hash, package, newer version and installed certificate verified\n";
    }
}
