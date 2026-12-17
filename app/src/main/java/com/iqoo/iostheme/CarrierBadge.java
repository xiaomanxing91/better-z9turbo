package com.iqoo.iostheme;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.view.Gravity;

/** Reserve real text layout space for the SIM tag. */
final class CarrierBadge extends Drawable {
    private final TextView carrier;
    private final int originalMax;
    private final int originalGravity;
    private final TextUtils.TruncateAt originalEllipsize;
    private final LinearLayout row;
    private final ImageView badge;
    private final int gap, width, height, leading;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;
    private final String label;

    static CarrierBadge bind(View root, CarrierBadge old, int index, String name, int limit) {
        if (old == null && name.isEmpty()) return null;
        View v = MainHook.find(root, "carrier_" + index);
        if (old != null && (old.carrier != v || old.row != v.getParent()
                || old.badge.getParent() != old.row || !old.label.equals(name))) {
            old.remove();
            old = null;
        }
        if (name.isEmpty() || !(v instanceof TextView text) || !(v.getParent() instanceof LinearLayout row)) return null;
        CarrierBadge next = old == null ? new CarrierBadge(row, text, name) : old;
        next.update(limit);
        return next;
    }

    private CarrierBadge(LinearLayout parent, TextView text, String name) {
        carrier = text;
        label = name;
        row = parent;
        originalMax = text.getMaxWidth();
        originalGravity = text.getGravity();
        originalEllipsize = text.getEllipsize();
        d = text.getResources().getDisplayMetrics().density;
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(9.5f*d);
        p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        p.setStrokeWidth(Math.max(1f,.8f*d));
        width = Math.round(p.measureText(label)+6*d);
        height = Math.round(13*d);
        setBounds(0,0,width,height);
        leading = Math.round(4*d);
        gap = Math.round(2*d);
        badge = new ImageView(text.getContext());
        badge.setImageDrawable(this);
        badge.setContentDescription(name);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width,height);
        params.gravity = Gravity.CENTER_VERTICAL;
        params.leftMargin = leading;
        params.rightMargin = gap;
        row.addView(badge,row.indexOfChild(text),params);
        // A single-line, horizontally scrolling TextView can use a virtual
        // line thousands of pixels wide. Keep the line in the measured slot.
        carrier.setHorizontallyScrolling(false);
        carrier.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        carrier.setEllipsize(TextUtils.TruncateAt.END);
    }

    private void update(int limit) {
        int left = badge.isLaidOut() ? badge.getLeft() : carrier.getLeft()+leading;
        if (limit > left + width + gap) {
            int available = SimLabels.carrierWidth(limit,left,width,gap,originalMax);
            if (available != carrier.getMaxWidth()) carrier.setMaxWidth(available);
        }
        int visibility = carrier.getVisibility();
        if (badge.getVisibility()!=visibility) badge.setVisibility(visibility);
        if (p.getColor() != carrier.getCurrentTextColor()) badge.invalidate();
    }

    private void remove() {
        if (badge.getParent() == row) row.removeView(badge);
        carrier.setGravity(originalGravity);
        carrier.setHorizontallyScrolling(true);
        carrier.setEllipsize(originalEllipsize);
        carrier.setMaxWidth(originalMax >= 0 ? originalMax : Integer.MAX_VALUE);
    }

    @Override public int getIntrinsicWidth() { return width; }
    @Override public int getIntrinsicHeight() { return height; }
    @Override public void draw(Canvas canvas) {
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
