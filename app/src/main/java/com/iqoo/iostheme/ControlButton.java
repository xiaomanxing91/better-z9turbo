package com.iqoo.iostheme;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Local control-centre chrome. Its parent owns placement and input. */
final class ControlButton extends View {
    private ControlSymbol symbol;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private PanelSurface surface;
    private ControlCenter.ConnectionCard group;
    private int glyphAlpha = 255;

    ControlButton(Context context, ControlSymbol symbol) {
        super(context);
        this.symbol = symbol;
        if (android.os.Build.VERSION.SDK_INT >= 29) setForceDarkAllowed(false);
    }

    void setGroup(ControlCenter.ConnectionCard owner) { group = owner; invalidate(); }

    void bindSurface(ControlCenter.ConnectionCard owner) {
        if (surface == null) surface = new PanelSurface();
        surface.bind(owner, this);
        invalidate();
    }

    @Override protected void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        if (surface != null) surface.readMaterial();
        invalidate();
    }

    void setSymbol(ControlSymbol value) {
        if (symbol != value) { symbol = value; invalidate(); }
    }

    void setDimmed(boolean value) { setHighlight(value ? 0f : 1f); }

    void setHighlight(float value) {
        int alpha = 89 + Math.round(166 * PageMotion.clamp(value));
        if (glyphAlpha != alpha) { glyphAlpha = alpha; invalidate(); }
    }

    @Override protected void onDraw(Canvas c) {
        float cx = getWidth() * .5f, cy = getHeight() * .5f;
        float side = Math.min(getWidth(), getHeight());
        if (surface != null) surface.draw(c, paint, getWidth(), getHeight(), side * .5f);
        if (group != null) group.drawOff(c, cx, cy, side);
        float ratio = switch (symbol) {
            case ADD -> .55f;
            case POWER -> .48f;
            case HEART, MUSIC -> .48f;
            case ANTENNA -> .52f;
            case PLAY, PAUSE, PREVIOUS, NEXT -> .43f;
            default -> .55f;
        };
        symbol.paint(c, paint, path, cx, cy, side * ratio,
                (glyphAlpha << 24) | 0x00ffffff, false);
    }
}
