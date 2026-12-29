package com.bubsgarage.pocketrecon;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import java.util.List;

/** Draws the radar: rings, sweep and blips. RadarView animates it. */
final class RadarDraw {
    static final int WIFI = 0, BLE = 1, TRACKER = 2, DRONE = 3, PILOT = 4;

    static final class Blip {
        String key;               // this blip
        String device;            // the device it belongs to (a drone and its pilot share one)
        int kind;
        double deg, r;            // 0 = up, clockwise; 0 = centre, 1 = edge
        double target;            // where r is heading; RadarView slides it there
        double fade = 1;          // 1 = heard just now
        boolean alert;            // following you, or a drone emergency
        boolean mine;             // one of My devices: drawn hollow

        float x(float c, float edge) {
            return c + (float) (Math.sin(Math.toRadians(deg)) * r) * edge;
        }

        float y(float c, float edge) {
            return c - (float) (Math.cos(Math.toRadians(deg)) * r) * edge;
        }
    }

    private static final Path PATH = new Path();
    private static final RectF BOX = new RectF();

    private RadarDraw() {
    }

    static int color(HrlTheme t, int kind) {
        return t.color(kind == WIFI ? HrlTheme.HOT : kind == BLE ? HrlTheme.STN : kind == TRACKER ? HrlTheme.ALERT : HrlTheme.SUB);
    }

    private static int alpha(int color, double a) {
        return (color & 0xFFFFFF) | (int) Math.round(255 * Math.max(0, Math.min(1, a))) << 24;
    }

    /** The outer ring's radius in a square of this size. */
    static float edge(float size, float dp) {
        return size / 2 - 16 * dp;
    }

    /**
     * rings: labels from the inside out. compass: the directions are real, so mark them.
     * sweep: degrees, or -1 for no sweep. millis: any running clock, for the pulse.
     */
    static void draw(Canvas g, Paint p, HrlTheme t, float size, float dp, List<Blip> blips, String[] rings,
                     boolean compass, double sweep, long millis) {
        float c = size / 2, edge = edge(size, dp);
        int line = t.color(HrlTheme.FRAME);
        p.setStyle(Paint.Style.FILL);
        p.setColor(alpha(line, .10));
        g.drawCircle(c, c, edge, p);

        if (sweep >= 0) {
            BOX.set(c - edge, c - edge, c + edge, c + edge);
            // wedges stacked on top of each other, so it brightens smoothly toward the leading edge with no seams
            p.setColor(alpha(t.color(HrlTheme.HOT), .024));
            for (int i = 1; i <= 16; i++) {
                PATH.reset();
                PATH.moveTo(c, c);
                PATH.arcTo(BOX, (float) (sweep - 90 - 4 * i), 4f * i);
                PATH.close();
                g.drawPath(PATH, p);
            }
        }

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp);
        for (int i = 1; i <= rings.length; i++) {
            p.setColor(alpha(line, i == rings.length ? 1 : .55));
            g.drawCircle(c, c, edge * i / rings.length, p);
        }
        p.setColor(alpha(line, .35));
        g.drawLine(c, c - edge, c, c + edge, p);
        g.drawLine(c - edge, c, c + edge, c, p);
        for (int d = 0; d < 360; d += 10) {                                      // tick marks around the rim
            double a = Math.toRadians(d);
            float s = (float) Math.sin(a), k = (float) -Math.cos(a), in = edge - (d % 30 == 0 ? 7 : 4) * dp;
            p.setColor(alpha(line, .9));
            g.drawLine(c + s * in, c + k * in, c + s * edge, c + k * edge, p);
        }
        if (sweep >= 0) {
            double a = Math.toRadians(sweep);
            p.setColor(t.color(HrlTheme.HOT));
            p.setStrokeWidth(2 * dp);
            g.drawLine(c, c, c + (float) Math.sin(a) * edge, c - (float) Math.cos(a) * edge, p);
        }

        // quiet ones first, so what's live and what's alarming ends up on top
        for (int pass = 0; pass < 2; pass++) {
            for (Blip b : blips) if (b.alert == (pass == 1)) blip(g, p, t, b, c, edge, dp, sweep, millis);
        }

        p.setStyle(Paint.Style.FILL);
        p.setColor(t.color(HrlTheme.HOT));
        g.drawCircle(c, c, 4 * dp, p);

        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(10 * dp);
        for (int i = 0; i < rings.length; i++) {
            float y = c + edge * (i + 1) / rings.length - 5 * dp, w = p.measureText(rings[i]);
            p.setColor(0xC0000000);
            g.drawRect(c - w / 2 - 3 * dp, y - 10 * dp, c + w / 2 + 3 * dp, y + 3 * dp, p);
            p.setColor(t.color(HrlTheme.SUB));
            g.drawText(rings[i], c, y, p);
        }
        if (!compass) return;
        p.setTextSize(12 * dp);
        p.setColor(t.color(HrlTheme.HOT));
        g.drawText("N", c, c - edge - 4 * dp, p);
        g.drawText("S", c, c + edge + 13 * dp, p);
        g.drawText("E", c + edge + 8 * dp, c + 4 * dp, p);
        g.drawText("W", c - edge - 8 * dp, c + 4 * dp, p);
    }

    private static void blip(Canvas g, Paint p, HrlTheme t, Blip b, float c, float edge, float dp, double sweep, long millis) {
        float x = b.x(c, edge), y = b.y(c, edge);
        double glow = sweep < 0 ? .5 : RadarMath.glow(sweep, b.deg);
        int col = b.alert ? t.color(HrlTheme.ALERT) : color(t, b.kind);
        double a = b.alert ? 1 : b.fade * (.42 + .58 * glow);
        float s = (4.5f + (float) (1.5 * glow)) * dp;
        p.setStyle(Paint.Style.FILL);
        if (glow > 0) {
            p.setColor(alpha(col, .28 * glow * b.fade));
            g.drawCircle(x, y, s * 2.3f, p);
        }
        if (b.alert) {
            float beat = (millis % 1400) / 1400f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2 * dp);
            p.setColor(alpha(col, 1 - beat));
            g.drawCircle(x, y, (7 + 13 * beat) * dp, p);
        }
        p.setStyle(b.mine ? Paint.Style.STROKE : Paint.Style.FILL);
        p.setStrokeWidth(1.6f * dp);
        p.setColor(alpha(col, a));
        // each kind has its own shape too, so nobody has to tell them apart by colour
        switch (b.kind) {
            case WIFI:
                g.drawRect(x - s * .85f, y - s * .85f, x + s * .85f, y + s * .85f, p);
                break;
            case TRACKER:
                poly(g, p, x, y - s * 1.3f, x + s * 1.2f, y + s * .9f, x - s * 1.2f, y + s * .9f);
                break;
            case DRONE:
                poly(g, p, x, y - s * 1.4f, x + s * 1.4f, y, x, y + s * 1.4f, x - s * 1.4f, y);
                break;
            case PILOT:
                p.setStyle(Paint.Style.STROKE);
                g.drawLine(x - s, y - s, x + s, y + s, p);
                g.drawLine(x - s, y + s, x + s, y - s, p);
                break;
            default:
                g.drawCircle(x, y, s, p);
                break;
        }
    }

    private static void poly(Canvas g, Paint p, float... xy) {
        PATH.reset();
        PATH.moveTo(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) PATH.lineTo(xy[i], xy[i + 1]);
        PATH.close();
        g.drawPath(PATH, p);
    }
}
