package com.bubsgarage.pocketrecon;

/** Off-phone tests for RadarMath. From the project folder:
 *  javac -d build/t app/src/main/java/com/bubsgarage/pocketrecon/RadarMath.java tools/RadarTest.java && java -cp build/t com.bubsgarage.pocketrecon.RadarTest */
public class RadarTest {
    public static void main(String[] a) {
        ok(RadarMath.signalRadius(-20) < .08 && RadarMath.signalRadius(-120) > .94, "ends");
        for (int r = -110; r < -20; r++) ok(RadarMath.signalRadius(r) >= RadarMath.signalRadius(r + 1), "stronger is closer");
        // devices spread evenly round the circle, even when their addresses are in a row
        int[] n = new int[8];
        for (int i = 0; i < 8000; i++) {
            String k = String.format("B:AA:BB:CC:00:%02X:%02X", i >> 8, i & 255);
            double d = RadarMath.spotDegrees(k);
            ok(d >= 0 && d < 360 && d == RadarMath.spotDegrees(k), "spot");
            n[(int) (d / 45)]++;
        }
        for (int x : n) ok(x > 800 && x < 1200, "spread " + java.util.Arrays.toString(n));
        near(RadarMath.bearing(33, -117, 34, -117), 0);
        near(RadarMath.bearing(33, -117, 32, -117), 180);
        near(RadarMath.bearing(0, 0, 0, 1), 90);
        near(RadarMath.bearing(0, 0, 0, -1), 270);
        ok(RadarMath.range(0) == 100 && RadarMath.range(101) == 200 && RadarMath.range(9e9) == 100_000, "range");
        near(RadarMath.glow(10, 10), 1);
        near(RadarMath.glow(5, 350), 1 - 15 / 180.0);
        near(RadarMath.glow(10, 20), 0);
        near(RadarMath.fade(0, 10, 100), 1);
        near(RadarMath.fade(100, 10, 100), .3);
        System.out.println("radar ok");
    }

    private static void near(double a, double b) {
        ok(Math.abs(a - b) < 1e-6, a + " should be " + b);
    }

    private static void ok(boolean b, String what) {
        if (!b) throw new AssertionError(what);
    }
}
