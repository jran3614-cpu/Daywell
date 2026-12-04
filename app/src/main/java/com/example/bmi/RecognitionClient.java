package com.example.bmi;

import android.util.Base64;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.HashSet;
import java.util.UUID;
import javax.net.ssl.SSLException;

final class RecognitionClient {
    static final int MAX_IMAGE=4*1024*1024,MAX_RESPONSE=128*1024;
    static final class Failure extends Exception {
        final String code;
        Failure(String code){this.code=code;}
    }
    static JSONObject status(RecognitionConfig config) throws Failure {return request(config,"/v1/status",null);}
    static JSONObject recognize(RecognitionConfig config,String requestId,File photo,String language) throws Failure {
        if(config.personal)return BailianClient.recognize(config,requestId,photo,language);
        try {
            byte[] bytes;try(InputStream in=new FileInputStream(photo)){bytes=read(in,MAX_IMAGE);}
            JSONObject body=new JSONObject().put("requestId",requestId).put("imageType","image/jpeg")
                    .put("image",Base64.encodeToString(bytes,Base64.NO_WRAP)).put("language",language);
            JSONObject response=request(config,"/v1/recognize",body.toString().getBytes("UTF-8"));
            validate(response,requestId);return response;
        }catch(Failure e){throw e;}catch(Exception e){throw new Failure("PHOTO_ERROR");}
    }
    private static byte[] read(InputStream in,int limit) throws IOException,Failure {
        if(in==null)throw new Failure("INVALID_RESPONSE");
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int n;
        while((n=in.read(buffer))!=-1){if(out.size()+n>limit)throw new Failure(limit==MAX_IMAGE?"IMAGE_TOO_LARGE":"INVALID_RESPONSE");out.write(buffer,0,n);}return out.toByteArray();
    }
    private static JSONObject request(RecognitionConfig config,String path,byte[] body) throws Failure {
        HttpURLConnection connection=null;
        try {
            String root=RecognitionConfig.validateEndpoint(config.endpoint);
            connection=(HttpURLConnection)new URL(root+path).openConnection();
            connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(10000);connection.setReadTimeout(70000);connection.setUseCaches(false);
            connection.setRequestProperty("Authorization","Bearer "+config.token);connection.setRequestProperty("Accept","application/json");
            if(body!=null){connection.setRequestMethod("POST");connection.setRequestProperty("Content-Type","application/json; charset=utf-8");connection.setDoOutput(true);connection.setFixedLengthStreamingMode(body.length);
                try(OutputStream out=connection.getOutputStream()){out.write(body);}}
            int code=connection.getResponseCode();
            if(code>=300 && code<400)throw new Failure("REDIRECT_BLOCKED");
            String contentType=connection.getContentType();
            if(contentType==null || !contentType.toLowerCase(java.util.Locale.ROOT).startsWith("application/json"))throw new Failure("INVALID_RESPONSE");
            JSONObject value;
            try(InputStream in=code>=400?connection.getErrorStream():connection.getInputStream()){value=new JSONObject(new String(read(in,MAX_RESPONSE),"UTF-8"));}
            if(code!=200){JSONObject error=value.optJSONObject("error");String key=error==null?"":error.optString("code");
                if(!key.matches("[A-Z_]{1,40}"))key=code==401?"AUTH_REQUIRED":code==429?"RATE_LIMITED":code>=500?"UPSTREAM_UNAVAILABLE":"INVALID_RESPONSE";
                throw new Failure(key);}
            return value;
        }catch(Failure e){throw e;}catch(SocketTimeoutException e){throw new Failure("TIMEOUT");}
        catch(SSLException e){throw new Failure("TLS_ERROR");}catch(UnknownHostException|ConnectException e){throw new Failure("OFFLINE");}
        catch(IOException e){throw new Failure("OFFLINE");}catch(Exception e){throw new Failure("INVALID_RESPONSE");}
        finally{if(connection!=null)connection.disconnect();}
    }
    static String string(JSONObject obj,String key,int max,boolean empty) throws JSONException {
        Object raw=obj.get(key);if(!(raw instanceof String))throw new JSONException(key);String value=(String)raw;
        if(value.length()>max || (!empty && value.trim().isEmpty()))throw new JSONException(key);return value;
    }
    private static void number(JSONObject obj,String key,double max,boolean zero) throws JSONException {
        Object n=obj.get(key);if(n==JSONObject.NULL)return;
        if(!(n instanceof Number))throw new JSONException(key);double value=((Number)n).doubleValue();
        if(Double.isNaN(value) || Double.isInfinite(value) || value<0 || value>max || (!zero && value==0))throw new JSONException(key);
    }
    static void validate(JSONObject response,String requestId) throws Failure {
        try {
            if(!requestId.equals(string(response,"requestId",36,false)))throw new JSONException("requestId");
            String mode=string(response,"mode",20,false);
            if(!mode.equals("development") && !mode.equals("production") && !(mode.equals("test") && BuildConfig.DEBUG))throw new JSONException("mode");
            String status=string(response,"status",20,false);
            if(!status.equals("ok") && !status.equals("partial") && !status.equals("no_food") && !status.equals("unrecognized"))throw new JSONException("status");
            JSONArray foods=response.getJSONArray("foods");
            if(foods.length()>20 || (foods.length()>0)!=(status.equals("ok") || status.equals("partial")))throw new JSONException("count");
            HashSet<String> ids=new HashSet<>();
            for(int i=0;i<foods.length();i++) {
                JSONObject food=foods.getJSONObject(i);String id=string(food,"id",36,false);
                if(!UUID.fromString(id).toString().equals(id) || !ids.add(id))throw new JSONException("id");
                string(food,"name",100,false);string(food,"notes",400,true);string(food,"nutritionSourceDescription",300,false);
                if(!"g".equals(food.get("portionUnit")) || !"model".equals(food.get("nutritionSourceType")) || !Boolean.TRUE.equals(food.get("requiresConfirmation")))throw new JSONException("source");
                number(food,"portionGrams",10000,false);number(food,"kcalPer100g",1000,true);
            }
        }catch(Exception e){throw new Failure("INVALID_RESPONSE");}
    }
    static JSONArray candidates(JSONObject response) throws JSONException {
        JSONArray result=new JSONArray(),foods=response.getJSONArray("foods");
        for(int i=0;i<foods.length();i++) {
            JSONObject f=foods.getJSONObject(i);String reference=f.getString("nutritionSourceDescription");
            result.put(new JSONObject().put("id",f.getString("id")).put("name",f.getString("name"))
                    .put("gramsText",f.isNull("portionGrams")?"":ProfileActivity.raw(f.getDouble("portionGrams")))
                    .put("energyText",f.isNull("kcalPer100g")?"":ProfileActivity.raw(f.getDouble("kcalPer100g")))
                    .put("percentText","").put("notes",f.getString("notes")).put("reference",reference).put("origin",reference).put("source","model"));
        }return result;
    }
    static int errorText(String code) {
        switch(code) {
            case "NOT_CONFIGURED":return R.string.recognition_unconfigured;
            case "AUTH_REQUIRED":case "PROVIDER_AUTH":return R.string.recognition_auth;
            case "QUOTA_EXHAUSTED":return R.string.recognition_quota;
            case "QUOTA_EXPIRED":return R.string.recognition_expired;
            case "DAILY_LIMIT":return R.string.recognition_daily_limit;
            case "BUSY":case "RATE_LIMITED":case "PROVIDER_RATE_LIMITED":case "IN_PROGRESS":return R.string.recognition_rate;
            case "TIMEOUT":case "UPSTREAM_TIMEOUT":case "OUTCOME_UNKNOWN":case "INTERRUPTED":return R.string.recognition_timeout;
            case "OFFLINE":case "UPSTREAM_UNAVAILABLE":return R.string.recognition_offline;
            case "TLS_ERROR":case "REDIRECT_BLOCKED":return R.string.recognition_tls;
            case "INVALID_RESPONSE":case "INVALID_MODEL_RESPONSE":case "REQUEST_CONFLICT":case "RESULT_EXPIRED":return R.string.recognition_invalid;
            case "IMAGE_TOO_LARGE":case "PHOTO_ERROR":return R.string.photo_error;
            default:return R.string.recognition_failure;
        }
    }
}
