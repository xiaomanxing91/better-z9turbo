package com.iqoo.iostheme;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Local control-centre chrome. Its parent owns placement and input. */
final class ControlButton extends View {
    private final ControlSymbol symbol;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private boolean circle, dimmed;

    ControlButton(Context context, ControlSymbol symbol) {
        super(context);
        this.symbol = symbol;
    }

    void setCircle(boolean value) { circle = value; invalidate(); }

    void setDimmed(boolean value) {
        if (dimmed != value) { dimmed = value; invalidate(); }
    }

    @Override protected void onDraw(Canvas c) {
        float cx = getWidth() * .5f, cy = getHeight() * .5f;
        float side = Math.min(getWidth(), getHeight());
        if (circle) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x465f5f64);
            c.drawCircle(cx, cy, side * .5f, paint);
        }
        symbol.paint(c, paint, path, cx, cy, side * .55f,
                dimmed ? 0x80ffffff : 0xffffffff, false);
    }
}
