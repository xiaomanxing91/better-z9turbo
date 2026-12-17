package com.iqoo.iostheme;

import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

/** Compact card for saved layouts. Keep the live player in its original host. */
final class NativeMedia extends View {
    private final View source;
    private final android.graphics.Matrix mapping = new android.graphics.Matrix();

    NativeMedia(View source) {
        super(source.getContext());
        this.source = source;
        setContentDescription("音乐");
        setOnClickListener(v -> open(source));
    }

    static boolean open(View source) {
        View button = find(source, "media_parent");
        return (button != null && button.hasOnClickListeners() ? button : source).performClick();
    }

    private static View find(View v, String name) {
        if (v.getId() > 0) try {
            if (name.equals(v.getResources().getResourceEntryName(v.getId()))) return v;
        } catch (android.content.res.Resources.NotFoundException ignored) { }
        if (v instanceof ViewGroup group) for (int i=0; i<group.getChildCount(); i++) {
            View found = find(group.getChildAt(i), name);
            if (found != null) return found;
        }
        return null;
    }

    @Override protected void onDraw(Canvas canvas) {
        if (source.getWidth() <= 0 || source.getHeight() <= 0) return;
        int save = canvas.save();
        try {
            canvas.scale(getWidth()/(float)source.getWidth(), getHeight()/(float)source.getHeight());
            source.draw(canvas);
        } finally { canvas.restoreToCount(save); }
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (getWidth() <= 0 || getHeight() <= 0) return false;
        MotionEvent mapped = MotionEvent.obtain(event);
        mapping.setScale(source.getWidth()/(float)getWidth(), source.getHeight()/(float)getHeight());
        mapped.transform(mapping);
        try { return source.dispatchTouchEvent(mapped); }
        finally { mapped.recycle(); invalidate(); }
    }
}
