package com.example.bmi;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class Models {
    private Models() { }
    public static final class Profile {
        public int version, age, sex, activity, goal;
        public double height, weight, target;
        public int stepTarget;
        public long updated;
    }
    public static final class Item {
        public String id = UUID.randomUUID().toString(), name = "", notes = "";
        public String source = "user", reference = "manual-v1", origin = "";
        public double grams, percent = 100, per100;
        public double kcal() { return HealthMath.calories(per100, grams, percent); }
        public JSONObject json() throws JSONException {
            return new JSONObject().put("id", id).put("name", name).put("notes", notes)
                    .put("source", source).put("reference", reference).put("grams", grams)
                    .put("percent", percent).put("per100", per100).put("origin", origin);
        }
        public static Item from(JSONObject j) throws JSONException {
            Item i = new Item();
            i.id = j.getString("id"); i.name = j.getString("name"); i.notes = j.optString("notes");
            i.source = j.getString("source"); i.reference = j.getString("reference");
            i.origin = j.optString("origin");
            i.grams = j.getDouble("grams"); i.percent = j.getDouble("percent"); i.per100 = j.getDouble("per100");
            return i;
        }
    }
    public static final class Meal {
        public String id = UUID.randomUUID().toString(), day = DayClock.day(), zone = DayClock.zone(), photo = "";
        public int category;
        public long time = System.currentTimeMillis();
        public List<Item> items = new ArrayList<>();
        public double total() { double n = 0; for (Item i : items) n += i.kcal(); return n; }
        public String itemsJson() throws JSONException {
            JSONArray a = new JSONArray(); for (Item i : items) a.put(i.json()); return a.toString();
        }
    }
}
