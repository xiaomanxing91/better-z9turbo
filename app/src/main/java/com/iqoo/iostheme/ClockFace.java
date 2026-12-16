package com.iqoo.iostheme;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.method.SingleLineTransformationMethod;
import android.text.method.TransformationMethod;
import android.text.style.ReplacementSpan;
import android.view.View;
import android.widget.TextView;

/** Format only the rendered glyphs. OriginOS still sees the unmodified time. */
final class ClockFace implements TransformationMethod {
    private static final int INSET = 0x1f00a035;
    private final TransformationMethod previous;

    private ClockFace(TransformationMethod previous) { this.previous = previous; }

    static void install(TextView clock) {
        TransformationMethod old = clock.getTransformationMethod();
        if (old == null || old instanceof SingleLineTransformationMethod)
            clock.setTransformationMethod(new ClockFace(old));
    }

    static void matchTransition(TextView source, TextView target) {
        target.setPaddingRelative(source.getPaddingStart(), target.getPaddingTop(),
                source.getPaddingEnd(), target.getPaddingBottom());
        target.setCompoundDrawablePadding(source.getCompoundDrawablePadding());
        target.setFontFeatureSettings(source.getFontFeatureSettings());
        target.setLetterSpacing(source.getLetterSpacing());
        target.setTextScaleX(source.getTextScaleX());
        target.setIncludeFontPadding(source.getIncludeFontPadding());
        if (source.getTransformationMethod() instanceof ClockFace) install(target);
        Drawable indicator = source.getCompoundDrawablesRelative()[2];
        setIndicator(target, indicator instanceof StatusGlyph.Indicator d ? d.glyph : null);
    }

    static void compact(TextView clock) {
        clock.setTextSize(16.5f);
        clock.setIncludeFontPadding(false);
        clock.setSingleLine(true);
        // Keep the status drawable in the same measured line. Repeated font
        // changes must not accumulate the inset or leave a stale moon size.
        int start = clock.getPaddingStart();
        if (clock.getTag(INSET) instanceof int[] previous && start == previous[1]) start = previous[0];
        int padded = start + Math.round(5f * clock.getResources().getDisplayMetrics().density);
        clock.setTag(INSET, new int[]{start, padded});
        clock.setPaddingRelative(padded, clock.getPaddingTop(), clock.getPaddingEnd(), clock.getPaddingBottom());
        if (clock.getCompoundDrawablesRelative()[2] instanceof StatusGlyph.Indicator indicator)
            setIndicator(clock, indicator.glyph);
    }

    static boolean setIndicator(TextView clock, StatusGlyph glyph) {
        Drawable[] icons = clock.getCompoundDrawablesRelative();
        if (!(icons[2] == null || icons[2] instanceof StatusGlyph.Indicator)) return false;
        if (icons[2] instanceof StatusGlyph.Indicator current) {
            if (current.glyph == glyph && current.getBounds().height() == Math.round(clock.getTextSize() * .72f)) return true;
        } else {
            if (glyph == null) return true;
        }
        clock.setCompoundDrawablesRelative(icons[0], icons[1], glyph == null ? null : new StatusGlyph.Indicator(clock, glyph), icons[3]);
        return true;
    }

    @Override public CharSequence getTransformation(CharSequence source, View view) {
        CharSequence value = previous == null ? source : previous.getTransformation(source, view);
        if (value == null || value.length() != 5 || value.charAt(2) != ':') return value;
        for (int i = 0; i < 5; i++) {
            if (i != 2 && (value.charAt(i) < '0' || value.charAt(i) > '9')) return value;
        }
        if (value instanceof Spanned s && s.getSpans(0, 5, ReplacementSpan.class).length > 0) return value;
        SpannableString face = new SpannableString(value);
        face.setSpan(new Digits(), 0, 5, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return face;
    }

    @Override public void onFocusChanged(View view, CharSequence text, boolean focused, int dir, Rect rect) {
        if (previous != null) previous.onFocusChanged(view, text, focused, dir, rect);
    }

    private static final class Digits extends ReplacementSpan {
        private final Rect ink = new Rect();
        private final float[] offsets = new float[5];

        @Override public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
            if (fm != null) paint.getFontMetricsInt(fm);
            if (end - start != 5) return Math.round(paint.measureText(text, start, end));
            float em = paint.getTextSize() * paint.getTextScaleX();
            float digit = paint.measureText("0");
            int width = Math.round(4 * digit + paint.measureText(":") - .04f * em);
            // Anchor the colon and both inner digits. Set the gap between visible
            // edges, so a narrow 1 cannot make only one side look farther apart.
            float middle = width * .5f;
            float inner = digit * .5f + .1f * em;
            float gap = .09f * em;
            float left = 0, right = 0;
            String time = text.subSequence(start, end).toString();
            for (int i = 1; i <= 3; ++i) {
                paint.getTextBounds(time, i, i + 1, ink);
                offsets[i] = middle + (i - 2) * inner - ink.exactCenterX();
                if (i == 1) left = offsets[i] + ink.left;
                if (i == 3) right = offsets[i] + ink.right;
            }
            paint.getTextBounds(time, 0, 1, ink);
            offsets[0] = Math.max(-ink.left, left - gap - ink.right);
            paint.getTextBounds(time, 4, 5, ink);
            offsets[4] = Math.min(width - ink.right, right + gap - ink.left);
            return width;
        }

        @Override public void draw(Canvas canvas, CharSequence text, int start, int end, float x,
                                   int top, int y, int bottom, Paint paint) {
            if (end - start != 5) {
                canvas.drawText(text, start, end, x, y, paint);
                return;
            }
            for (int i = 0; i < 5; i++)
                canvas.drawText(text, start + i, start + i + 1, x + offsets[i], y, paint);
        }
    }
}
