package vn.nhom9.quiz.ui;

/** Timing curves matching the reference application's GSAP motion vocabulary. */
public final class MotionEasing {
    private MotionEasing() {}
    public static double clamp(double value) { return Math.max(0, Math.min(1, value)); }
    public static double expoOut(double progress) {
        double t = clamp(progress);
        return t == 1 ? 1 : 1 - Math.pow(2, -10 * t);
    }
    public static double power3Out(double progress) { return 1 - Math.pow(1 - clamp(progress), 4); }
    public static double power4Out(double progress) { return 1 - Math.pow(1 - clamp(progress), 5); }
    public static double power2In(double progress) { return Math.pow(clamp(progress), 3); }
    public static double backOut(double progress, double strength) {
        double t = clamp(progress) - 1;
        return 1 + (strength + 1) * t * t * t + strength * t * t;
    }
}
