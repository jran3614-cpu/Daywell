package com.example.bmi;

import android.content.Context;
import android.graphics.*;
import android.media.ExifInterface;
import android.net.Uri;
import org.json.JSONObject;
import java.io.*;
import java.util.UUID;

public final class PhotoStore {
    private PhotoStore() { }
    public static File file(Context c,String name) throws FileNotFoundException {
        if(name==null || !name.matches("[0-9a-fA-F-]{36}\\.jpg"))throw new FileNotFoundException("Invalid photo reference");
        File dir=new File(c.getFilesDir(),"photos");if(!dir.exists() && !dir.mkdirs())throw new FileNotFoundException("Photo directory unavailable");
        return new File(dir,name);
    }
    public static String create(Context c) throws IOException {
        String name=UUID.randomUUID()+".jpg";if(!file(c,name).createNewFile())throw new IOException("Photo unavailable");return name;
    }
    public static Uri uri(Context c,String name){return Uri.parse("content://"+c.getPackageName()+".photos/photo/"+name);}
    public static Bitmap decode(Context c,String name,int max) throws IOException {
        File f=file(c,name);BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;BitmapFactory.decodeFile(f.getPath(),opts);
        if(opts.outWidth<=0 || opts.outHeight<=0 || opts.outWidth>40000 || opts.outHeight>40000)throw new IOException("Invalid image");
        opts.inSampleSize=1;while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>max)opts.inSampleSize*=2;
        opts.inJustDecodeBounds=false;Bitmap b=BitmapFactory.decodeFile(f.getPath(),opts);if(b==null)throw new IOException("Invalid image");return b;
    }
    public static String normalize(Context c,Uri source) throws IOException {
        String raw=create(c),result=null;Bitmap bitmap=null,oriented=null;
        try {
            try(InputStream in=c.getContentResolver().openInputStream(source);OutputStream out=new FileOutputStream(file(c,raw))) {
                if(in==null)throw new IOException("No input");byte[] buffer=new byte[8192];int n;long size=0;
                while((n=in.read(buffer))!=-1){size+=n;if(size>20L*1024*1024)throw new IOException("Image too large");out.write(buffer,0,n);}
            }
            bitmap=decode(c,raw,1600);Matrix m=new Matrix();
            int orientation=ExifInterface.ORIENTATION_NORMAL;
            try {orientation=new ExifInterface(file(c,raw).getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);}
            catch(IOException ignored) { /* PNG and other formats may have no readable EXIF on API 21. */ }
            switch(orientation) {
                case 2:m.setScale(-1,1);break;
                case 3:m.setRotate(180);break;
                case 4:m.setScale(1,-1);break;
                case 5:m.setRotate(90);m.postScale(-1,1);break;
                case 6:m.setRotate(90);break;
                case 7:m.setRotate(-90);m.postScale(-1,1);break;
                case 8:m.setRotate(-90);break;
                default:break;
            }
            oriented=Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),m,true);result=create(c);
            try(OutputStream out=new FileOutputStream(file(c,result))){if(!oriented.compress(Bitmap.CompressFormat.JPEG,85,out))throw new IOException("Encode failed");}
            // Fresh JPEG encoding removes location and other original EXIF metadata.
            return result;
        }catch(IOException|RuntimeException e){if(result!=null)file(c,result).delete();throw e;}
        finally {file(c,raw).delete();if(oriented!=null && oriented!=bitmap)oriented.recycle();if(bitmap!=null)bitmap.recycle();}
    }
    public static void deleteUnused(Context c,String name) {
        if(name==null || name.isEmpty() || AppStore.get(c).photoUsed(name))return;
        try {JSONObject draft=new JSONObject(c.getSharedPreferences("drafts",Context.MODE_PRIVATE).getString("meal","{}"));
            if(name.equals(draft.optString("photo")) || name.equals(draft.optString("camera")))return;
            file(c,name).delete();
        }catch(Exception ignored) { }
    }
}
