package com.example.bmi;

/** Owner-approved conservative policy, confirmed 2026-10-04. Not a clinical prescription. */
public final class PlanPolicy {
    public static final boolean STANDARDS_APPROVED = true;
    public static final String FORMULA_VERSION = "mifflin-st-jeor-1990/policy-2026-10-04-v1";
    private static final double[] FACTORS = {0, 1.4, 1.6, 1.8, 2.0};
    private static final int[] STEPS = {0, 4000, 6000, 8000, 10000};
    public static double factor(int activity) {
        if(activity<1 || activity>4)throw new IllegalArgumentException("activity");
        return FACTORS[activity];
    }
    public static double expenditure(double ree,int activity) {return ree*factor(activity);}
    public static double target(double weight,double height,int age,int sex,int activity,int goal) {
        if(goal!=1 && goal!=2)throw new IllegalArgumentException("goal");
        double bmi=HealthMath.bmi(weight,height),ree=HealthMath.resting(weight,height,age,sex);
        if(bmi<18.5 || ree<=0)return 0;
        double tdee=expenditure(ree,activity);
        double deficit=goal==2 && bmi>=24 ? Math.min(300,tdee*0.1):0;
        return Math.max(tdee-deficit,Math.max(sex==1?1500:1200,ree));
    }
    public static int steps(int activity,int override) {factor(activity);return override>0?override:STEPS[activity];}
    private PlanPolicy() { }
}
