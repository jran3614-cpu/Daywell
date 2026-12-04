package com.example.bmi;

/** Sensor totals are never treated as today's total. Only attributable deltas are accepted. */
public final class StepAccumulator {
    public static final class State {
        public boolean valid;
        public long value, elapsed, wall, boot;
        public String day = "", zone = "";
    }
    public static final class Result {
        public long delta;
        public boolean incomplete;
    }
    public static Result accept(State s, long value, long elapsed, long wall, long boot, String day, String zone) {
        Result r = new Result();
        if (value < 0 || elapsed < 0) { r.incomplete = true; return r; }
        if (s.valid) {
            long delta = value - s.value, dt = elapsed - s.elapsed;
            boolean sameBoot = boot == s.boot;
            boolean continuous = dt >= 0 && Math.abs((wall - s.wall) - dt) < 120000;
            boolean attributable = day.equals(s.day) && zone.equals(s.zone);
            // Upper plausibility bound (four steps/second plus batching tolerance), not a target.
            if (sameBoot && continuous && attributable && delta >= 0 && delta <= dt / 250 + 20) r.delta = delta;
            else r.incomplete = true;
        } else r.incomplete = true;
        s.valid = true; s.value = value; s.elapsed = elapsed; s.wall = wall;
        s.boot = boot; s.day = day; s.zone = zone;
        return r;
    }
}
