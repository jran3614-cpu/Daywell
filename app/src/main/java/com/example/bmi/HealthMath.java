package com.example.bmi;

/** Pure calculations. Policy approval is separate from mathematical correctness. */
public final class HealthMath {
    private HealthMath() { }
    public static boolean finite(double x) { return !Double.isNaN(x) && !Double.isInfinite(x); }
    public static double number(String text, double min, double max) {
        double value = Double.parseDouble(text.trim());
        if (!finite(value) || value < min || value > max) throw new IllegalArgumentException("range");
        return value;
    }
    public static double bmi(double kg, double cm) {
        if (!finite(kg) || !finite(cm) || kg <= 0 || cm <= 0) throw new IllegalArgumentException("body");
        return kg / ((cm / 100) * (cm / 100));
    }
    public static double resting(double kg, double cm, int age, int sex) {
        if (age < 18 || (sex != 1 && sex != 2)) throw new IllegalArgumentException("adult parameter");
        bmi(kg, cm);
        return 10 * kg + 6.25 * cm - 5 * age + (sex == 1 ? 5 : -161);
    }
    public static int bmiCategory(double bmi) {
        if (!finite(bmi) || bmi <= 0) throw new IllegalArgumentException("bmi");
        return bmi < 18.5 ? 0 : bmi < 24 ? 1 : bmi < 28 ? 2 : 3;
    }
    public static double calories(double per100, double grams, double eatenPercent) {
        if (!finite(per100) || !finite(grams) || !finite(eatenPercent) || per100 < 0 || per100 > 1000
                || grams <= 0 || grams > 10000 || eatenPercent <= 0 || eatenPercent > 100)
            throw new IllegalArgumentException("portion");
        return per100 * grams * eatenPercent / 10000;
    }
}
