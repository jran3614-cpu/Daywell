package com.example.bmi;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
public final class UpdatePackageProvider extends ContentProvider {
    @Override public boolean onCreate(){return true;}
    private File file(Uri u)throws FileNotFoundException{if(!"content".equals(u.getScheme()) || !(getContext().getPackageName()+".updates").equals(u.getAuthority()) || !"/update.apk".equals(u.getEncodedPath()) || u.getQuery()!=null || u.getFragment()!=null)throw new FileNotFoundException();return AppUpdates.apk(getContext());}
    @Override public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{if(!"r".equals(mode))throw new FileNotFoundException();return ParcelFileDescriptor.open(file(u),ParcelFileDescriptor.MODE_READ_ONLY);}
    @Override public String getType(Uri u){try{file(u);return "application/vnd.android.package-archive";}catch(Exception e){throw new IllegalArgumentException();}}
    @Override public Cursor query(Uri u,String[] projection,String selection,String[] args,String order){try{File f=file(u);String[] names=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;MatrixCursor c=new MatrixCursor(names);Object[] values=new Object[names.length];for(int n=0;n<names.length;n++)values[n]=OpenableColumns.DISPLAY_NAME.equals(names[n])?"Daywell.apk":OpenableColumns.SIZE.equals(names[n])?f.length():null;c.addRow(values);return c;}catch(Exception e){throw new IllegalArgumentException();}}
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
