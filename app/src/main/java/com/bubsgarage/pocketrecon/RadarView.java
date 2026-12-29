package com.bubsgarage.pocketrecon;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.function.Consumer;

/** The radar on screen: turns the sweep, slides blips to their new places, and says what was tapped. */
final class RadarView extends View {
    private static final long TURN = 4000;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private final HashMap<String, Double> shown = new HashMap<>();     // where each blip is drawn right now
    private HrlTheme theme;
    private List<RadarDraw.Blip> blips = new ArrayList<>();
    private String[] rings = {};
    private boolean compass, sweeping;
    /** Keys under the finger, nearest first. */
    Consumer<List<String>> onPick;

    RadarView(Context c, Typeface face) {
        super(c);
        dp = getResources().getDisplayMetrics().density;
        paint.setTypeface(face);
        setBackgroundColor(Color.BLACK);
    }

    void show(HrlTheme t, List<RadarDraw.Blip> b, String[] ringLabels, boolean realDirections, boolean running) {
        theme = t;
        if (compass != realDirections) shown.clear();
        blips = b;
        rings = ringLabels;
        compass = realDirections;
        sweeping = running;
        HashMap<String, Double> keep = new HashMap<>();
        for (RadarDraw.Blip x : b) {
            Double was = shown.get(x.key);
            keep.put(x.key, was == null ? Double.valueOf(x.r) : was);
        }
        shown.clear();
        shown.putAll(keep);
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        int size = Math.min(MeasureSpec.getSize(w), Math.round(520 * dp));     // tablets: big enough is enough
        setMeasuredDimension(size, size);
    }

    @Override
    protected void onDraw(Canvas g) {
        if (theme == null) return;
        // respects "remove animations" in Android's settings
        boolean move = sweeping && ValueAnimator.areAnimatorsEnabled();
        long now = SystemClock.uptimeMillis();
        for (RadarDraw.Blip b : blips) {
            double was = shown.containsKey(b.key) ? shown.get(b.key) : b.r, target = b.target;
            b.r = move ? was + (target - was) * .12 : target;
            shown.put(b.key, b.r);
        }
        RadarDraw.draw(g, paint, theme, getWidth(), dp, blips, rings, compass,
                move ? (now % TURN) * 360.0 / TURN : -1, move ? now : 0);
        if (move) postInvalidateDelayed(33);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (e.getAction() != MotionEvent.ACTION_UP) return super.onTouchEvent(e);
        performClick();
        float c = getWidth() / 2f, edge = RadarDraw.edge(getWidth(), dp), reach = 24 * dp;
        List<RadarDraw.Blip> hit = new ArrayList<>();
        for (RadarDraw.Blip b : blips) if (far(b, e, c, edge) <= reach) hit.add(b);
        hit.sort((a, b) -> Double.compare(far(a, e, c, edge), far(b, e, c, edge)));
        List<String> keys = new ArrayList<>();
        for (RadarDraw.Blip b : hit) if (!keys.contains(b.device)) keys.add(b.device);
        if (onPick != null) onPick.accept(keys);
        return true;
    }

    private static double far(RadarDraw.Blip b, MotionEvent e, float c, float edge) {
        return Math.hypot(b.x(c, edge) - e.getX(), b.y(c, edge) - e.getY());
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
