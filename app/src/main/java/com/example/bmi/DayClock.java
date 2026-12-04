package com.example.bmi;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public final class DayClock {
    private DayClock() { }
    public static String day() { return day(System.currentTimeMillis(), zone()); }
    public static String zone() { return TimeZone.getDefault().getID(); }
    public static String day(long millis, String zone) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        f.setTimeZone(TimeZone.getTimeZone(zone));
        return f.format(new Date(millis));
    }
}
