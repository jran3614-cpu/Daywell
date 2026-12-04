package com.example.bmi;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.security.KeyPairGeneratorSpec;
import android.util.Base64;
import java.math.BigInteger;
import java.net.URI;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.util.Calendar;
import javax.crypto.Cipher;
import javax.security.auth.x500.X500Principal;

/** Backend access token only. Provider credentials never belong on the phone. */
final class RecognitionConfig {
    private static final String ALIAS="daywell_backend_access_v1";
    final String endpoint,token;
    final boolean personal,paid;
    final long expires;
    RecognitionConfig(String endpoint,String token){this(endpoint,token,false,false,0);}
    RecognitionConfig(String endpoint,String token,boolean personal,boolean paid,long expires){this.endpoint=endpoint;this.token=token;this.personal=personal;this.paid=paid;this.expires=expires;}
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("recognition_config",0);}
    static String endpoint(Context c){return prefs(c).getString("endpoint","");}
    static String validateEndpoint(String raw) throws Exception {
        URI uri=new URI(raw.trim());
        String scheme=uri.getScheme(),host=uri.getHost();
        boolean local=BuildConfig.DEBUG && "http".equals(scheme) && "10.0.2.2".equals(host) && Build.VERSION.SDK_INT>=24;
        if(!("https".equals(scheme) || local) || host==null || host.isEmpty() || uri.getUserInfo()!=null || uri.getQuery()!=null || uri.getFragment()!=null
                || !(uri.getPath().isEmpty() || "/".equals(uri.getPath())) || uri.getPort()==0 || uri.getPort()>65535 || raw.length()>300)throw new IllegalArgumentException();
        return new URI(scheme,null,host,uri.getPort(),null,null,null).toASCIIString();
    }
    static RecognitionConfig load(Context c) throws Exception {
        String endpoint=validateEndpoint(endpoint(c)),encrypted=prefs(c).getString("token","");
        if(encrypted.isEmpty())throw new IllegalArgumentException();
        KeyStore keyStore=KeyStore.getInstance("AndroidKeyStore");keyStore.load(null);
        Cipher cipher=Cipher.getInstance("RSA/ECB/PKCS1Padding");cipher.init(Cipher.DECRYPT_MODE,keyStore.getKey(ALIAS,null));
        return new RecognitionConfig(endpoint,new String(cipher.doFinal(Base64.decode(encrypted,Base64.NO_WRAP)),"UTF-8"));
    }
    @SuppressWarnings("deprecation")
    static void save(Context c,String raw,String token) throws Exception {
        String endpoint=validateEndpoint(raw);
        if(token.isEmpty()) {
            // Never reuse a credential after changing the destination host.
            if(!endpoint.equals(endpoint(c)))throw new IllegalArgumentException();
            load(c);return;
        }
        if(!token.matches("[A-Za-z0-9_-]{32,128}"))throw new IllegalArgumentException();
        KeyStore keyStore=KeyStore.getInstance("AndroidKeyStore");keyStore.load(null);
        if(!keyStore.containsAlias(ALIAS)) {
            Calendar start=Calendar.getInstance(),end=Calendar.getInstance();end.add(Calendar.YEAR,20);
            KeyPairGenerator generator=KeyPairGenerator.getInstance("RSA","AndroidKeyStore");
            generator.initialize(new KeyPairGeneratorSpec.Builder(c).setAlias(ALIAS).setKeySize(2048)
                    .setSubject(new X500Principal("CN=Daywell backend access")).setSerialNumber(BigInteger.ONE)
                    .setStartDate(start.getTime()).setEndDate(end.getTime()).build());generator.generateKeyPair();
        }
        Cipher cipher=Cipher.getInstance("RSA/ECB/PKCS1Padding");cipher.init(Cipher.ENCRYPT_MODE,keyStore.getCertificate(ALIAS).getPublicKey());
        String encrypted=Base64.encodeToString(cipher.doFinal(token.getBytes("UTF-8")),Base64.NO_WRAP);
        if(!prefs(c).edit().putString("endpoint",endpoint).putString("token",encrypted).commit())throw new IllegalStateException();
    }
    static void clear(Context c){prefs(c).edit().clear().commit();}
}
