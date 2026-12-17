package com.iqoo.iostheme;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;

/** Reserve real text layout space for the SIM tag. */
final class CarrierBadge extends Drawable {
    private final TextView carrier;
    private final int slot, originalMax, originalGap;
    private final TextUtils.TruncateAt originalEllipsize;
    private final Drawable[] original;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;
    private String label;

    static CarrierBadge of(View group, int index) {
        if (group == null || !(MainHook.find(group, "carrier_" + index) instanceof TextView text)) return null;
        return new CarrierBadge(text, index - 1);
    }

    private CarrierBadge(TextView text, int slot) {
        carrier = text;
        this.slot = slot;
        original = text.getCompoundDrawablesRelative();
        originalGap = text.getCompoundDrawablePadding();
        originalMax = text.getMaxWidth();
        originalEllipsize = text.getEllipsize();
        d = text.getResources().getDisplayMetrics().density;
        setBounds(0,0,Math.round(25*d),Math.round(13*d));
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(9.5f*d);
        p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        p.setStrokeWidth(Math.max(1f,.8f*d));
    }

    void update(boolean portrait, boolean dual, int dataSlot, int limit) {
        boolean visible = portrait && dual && limit >= 70*d;
        String next = !visible ? null : dataSlot == slot ? "数据" : slot == 0 ? "主号" : "副号";
        if (!java.util.Objects.equals(label,next)) {
            label = next;
            carrier.setCompoundDrawablesRelative(visible ? this : original[0],original[1],original[2],original[3]);
            carrier.setCompoundDrawablePadding(visible ? Math.round(3*d) : originalGap);
            carrier.setEllipsize(visible ? TextUtils.TruncateAt.END : originalEllipsize);
            carrier.invalidate();
        }
        int width = visible ? Math.max(1,limit - carrier.getLeft()) : originalMax;
        if (width > 0 && carrier.getMaxWidth() != width) carrier.setMaxWidth(width);
    }

    @Override public void draw(Canvas canvas) {
        if (label == null) return;
        Rect b = getBounds();
        float inset = p.getStrokeWidth()/2;
        p.setColor(carrier.getCurrentTextColor());
        p.setStyle(Paint.Style.STROKE);
        canvas.drawRoundRect(b.left+inset,b.top+inset,b.right-inset,b.bottom-inset,2.5f*d,2.5f*d,p);
        p.setStyle(Paint.Style.FILL);
        canvas.drawText(label,b.exactCenterX(),b.exactCenterY()-(p.ascent()+p.descent())/2,p);
    }
    @Override public void setAlpha(int alpha) { }
    @Override public void setColorFilter(ColorFilter filter) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
