package com.example.bmi;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.KeyPairGeneratorSpec;
import android.util.Base64;
import java.math.BigInteger;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.util.Calendar;
import javax.crypto.Cipher;
import javax.security.auth.x500.X500Principal;

/** The user's own credential only; never bundled, logged, backed up or sent to our gateway. */
final class PersonalKey {
    private static final String ALIAS="daywell_personal_bailian_v1";
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("personal_bailian",0);}
    static boolean configured(Context c){return !prefs(c).getString("key","").isEmpty();}
    static String host(String workspace) {
        if(workspace.isEmpty())return "dashscope.aliyuncs.com";
        if(!workspace.matches("[A-Za-z0-9-]{1,64}") || workspace.startsWith("-") || workspace.endsWith("-"))throw new IllegalArgumentException();
        return workspace.toLowerCase(java.util.Locale.ROOT)+".cn-beijing.maas.aliyuncs.com";
    }
    static RecognitionConfig load(Context c)throws Exception {
        SharedPreferences p=prefs(c);boolean paid=p.getBoolean("paid",false);
        if(!configured(c))throw new IllegalArgumentException();
        if(!paid && (!p.getBoolean("freeConfirmed",false) || System.currentTimeMillis()>=p.getLong("expires",0) || p.getBoolean("halted",false)))throw new IllegalStateException();
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);Cipher cipher=Cipher.getInstance("RSA/ECB/PKCS1Padding");cipher.init(Cipher.DECRYPT_MODE,ks.getKey(ALIAS,null));
        String key=new String(cipher.doFinal(Base64.decode(p.getString("key",""),Base64.NO_WRAP)),"UTF-8");
        return new RecognitionConfig("https://"+host(p.getString("workspace","")),key,true,paid,p.getLong("expires",0));
    }
    @SuppressWarnings("deprecation")
    static void save(Context c,String workspace,String key,boolean paid,boolean freeConfirmed,long expires)throws Exception {
        host(workspace);SharedPreferences p=prefs(c);
        if(!paid && (!freeConfirmed || expires<=System.currentTimeMillis()))throw new IllegalArgumentException();
        String encrypted=p.getString("key","");
        if(key.isEmpty()) {if(encrypted.isEmpty() || !workspace.equals(p.getString("workspace","")))throw new IllegalArgumentException();}
        else {
            if(!key.matches("sk-[A-Za-z0-9_-]{16,150}"))throw new IllegalArgumentException();
            KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
            if(!ks.containsAlias(ALIAS)) {
                Calendar start=Calendar.getInstance(),end=Calendar.getInstance();end.add(Calendar.YEAR,20);
                KeyPairGenerator g=KeyPairGenerator.getInstance("RSA","AndroidKeyStore");
                g.initialize(new KeyPairGeneratorSpec.Builder(c).setAlias(ALIAS).setKeySize(2048).setSubject(new X500Principal("CN=Daywell personal credential"))
                        .setSerialNumber(BigInteger.ONE).setStartDate(start.getTime()).setEndDate(end.getTime()).build());g.generateKeyPair();
            }
            Cipher cipher=Cipher.getInstance("RSA/ECB/PKCS1Padding");cipher.init(Cipher.ENCRYPT_MODE,ks.getCertificate(ALIAS).getPublicKey());
            encrypted=Base64.encodeToString(cipher.doFinal(key.getBytes("UTF-8")),Base64.NO_WRAP);
        }
        SharedPreferences.Editor edit=p.edit().putString("key",encrypted).putString("workspace",workspace).putBoolean("paid",paid)
                .putBoolean("freeConfirmed",freeConfirmed).putLong("expires",expires);
        // Saving the same free account must not silently lift an exhausted-quota stop.
        // Clear the credential explicitly before reconfiguring an exhausted free account.
        if(!edit.commit())throw new IllegalStateException();
    }
    static void clear(Context c)throws Exception {prefs(c).edit().clear().commit();KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);if(ks.containsAlias(ALIAS))ks.deleteEntry(ALIAS);}
    private PersonalKey() { }
}
