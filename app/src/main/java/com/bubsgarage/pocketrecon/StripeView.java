package com.bubsgarage.pocketrecon;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** The HRL speed stripes, recoloured by the theme's LOGO1-LOGO3 tokens. */
public class StripeView extends View {
    private final int[] colors;
    private final Paint p = new Paint();

    public StripeView(Context c, int top, int middle, int bottom) {
        super(c);
        colors = new int[]{top, middle, bottom};
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float band = getHeight() / 5f;   // stripe, gap, stripe, gap, stripe
        for (int i = 0; i < 3; i++) {
            p.setColor(colors[i]);
            float top = i * 2 * band;
            canvas.drawRect(0, top, getWidth(), top + band, p);
        }
    }
}
