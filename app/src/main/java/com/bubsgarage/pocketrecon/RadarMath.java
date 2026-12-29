package com.bubsgarage.pocketrecon;

/** Where things go on the radar. Plain Java so it can be tested off the phone (tools/RadarTest.java). */
final class RadarMath {
    /** The rings on the signal radar, inside out. Same scale as the finder: -30 dBm is strongest, -100 weakest. */
    static final String[] RINGS = {"STRONG", "MEDIUM", "WEAK"};
    private static final double[] RANGES = {100, 200, 500, 1000, 2000, 5000, 10_000, 20_000, 50_000, 100_000};

    private RadarMath() {
    }

    /** 0 = centre (strongest), 1 = edge. Kept off both ends so nothing hides under the middle or the rim. */
    static double signalRadius(int rssi) {
        double f = Math.max(0, Math.min(1, (rssi + 100) / 70.0));
        return .07 + (1 - f) * .88;
    }

    /**
     * A spot around the circle that a device keeps for good. It says nothing about direction: a phone can't tell
     * where a signal comes from.
     */
    static double spotDegrees(String key) {
        int h = key.hashCode();
        h ^= h >>> 16;
        h *= 0x85ebca6b;
        h ^= h >>> 13;
        h *= 0xc2b2ae35;
        h ^= h >>> 16;
        return (h & 0xFFFFFFFFL) * 360.0 / 4294967296.0;
    }

    /** Real direction from the first point to the second, 0 = north, clockwise. */
    static double bearing(double lat1, double lon1, double lat2, double lon2) {
        double a = Math.toRadians(lat1), b = Math.toRadians(lat2), d = Math.toRadians(lon2 - lon1);
        double y = Math.sin(d) * Math.cos(b);
        double x = Math.cos(a) * Math.sin(b) - Math.sin(a) * Math.cos(b) * Math.cos(d);
        return (Math.toDegrees(Math.atan2(y, x)) + 360) % 360;
    }

    /** The outer ring in metres: the first round number that fits everything. */
    static double range(double farthest) {
        for (double r : RANGES) if (farthest <= r) return r;
        return RANGES[RANGES.length - 1];
    }

    /** How brightly the sweep has just lit something: 1 as it passes, fading out over the next half turn. */
    static double glow(double sweepDeg, double blipDeg) {
        double since = ((sweepDeg - blipDeg) % 360 + 360) % 360;
        return Math.max(0, 1 - since / 180);
    }

    /** 1 while it's being heard, down to 0.3 as it goes quiet. quietAfter and goneAfter in ms. */
    static double fade(long age, long quietAfter, long goneAfter) {
        if (age <= quietAfter) return 1;
        return 1 - .7 * Math.min(1, (age - quietAfter) / (double) (goneAfter - quietAfter));
    }
}
