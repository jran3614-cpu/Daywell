package com.example.bmi;

import org.json.*;

final class RecognitionDraft {
    private RecognitionDraft() { }
    /** Merge transactionally; keep user-entered rows and never reapply the same completion. */
    static void merge(JSONObject draft,JSONObject response) throws JSONException {
        String requestId=response.getString("requestId");
        if(requestId.equals(draft.optString("appliedRecognition")))return;
        JSONArray previous=draft.getJSONArray("items"),next=new JSONArray(),candidates=RecognitionClient.candidates(response);
        for(int i=0;i<previous.length();i++) {
            JSONObject item=previous.getJSONObject(i);
            boolean blank=true;
            // A meal-wide portion choice alone does not turn an empty placeholder into a food.
            for(String key:new String[]{"name","gramsText","energyText","notes","reference"})if(!item.optString(key).isEmpty())blank=false;
            if(!blank || candidates.length()==0)next.put(item);
        }
        if(next.length()+candidates.length()>30)throw new JSONException("CLIENT_LIMIT");
        for(int i=0;i<candidates.length();i++)next.put(candidates.getJSONObject(i));
        draft.put("items",next).put("appliedRecognition",requestId).put("recognitionMode",response.getString("mode"));
    }
}
