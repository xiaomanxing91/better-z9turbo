package com.iqoo.iostheme;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.TextView;

/** A page in the shade. The live media widget retains its original parent and listeners. */
final class MusicCard extends FrameLayout {
    private final View widget;
    private final PanelSurface surface = new PanelSurface();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextView title, artist;
    private final Part cover, output, prev, play, next;
    private final Runnable refresh = this::sync;

    MusicCard(View widget, ControlCenter.ConnectionCard card) {
        super(widget.getContext());
        this.widget = widget;
        setClickable(true);
        if (android.os.Build.VERSION.SDK_INT >= 29) setForceDarkAllowed(false);
        surface.bind(card,this);
        surface.attachEffect(this);
        title = label(20,true);
        artist = label(15,false);
        cover = new Part("siv_cover_img", "专辑封面");
        cover.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline out) {
                out.setRoundRect(0,0,view.getWidth(),view.getHeight(),view.getWidth()*.09f);
            }
        });
        cover.setClipToOutline(true);
        output = new Part("iv_right_icon", "媒体输出");
        prev = new Part("ib_prev_song", "上一首");
        play = new Part("ib_play_pause", "播放或暂停");
        next = new Part("ib_next_song", "下一首");
    }

    private TextView label(int size, boolean bold) {
        TextView text = new TextView(getContext());
        text.setTextSize(size);
        text.setTextColor(bold ? Color.WHITE : 0xcfffffff);
        text.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        text.setSingleLine();
        text.setEllipsize(TextUtils.TruncateAt.END);
        if (bold) text.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        addView(text);
        return text;
    }

    private void updateLabel(TextView label, String id, String fallback) {
        View source = NativeMedia.find(widget,id);
        CharSequence text = source instanceof TextView t && t.getVisibility()==VISIBLE
                && !TextUtils.isEmpty(t.getText()) ? t.getText() : fallback;
        if (!TextUtils.equals(label.getText(),text)) label.setText(text);
    }

    private void sync() {
        removeCallbacks(refresh);
        if (!isAttachedToWindow() || !isShown() || getWindowVisibility()!=VISIBLE) return;
        updateLabel(title,"tv_music_name","未在播放");
        updateLabel(artist,"tv_music_author","");
        cover.sync(); output.sync(); prev.sync(); play.sync(); next.sync();
        postDelayed(refresh,300);
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (visible) sync(); else removeCallbacks(refresh);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(refresh);
        super.onDetachedFromWindow();
    }

    private static void place(View v, int x, int y, int w, int h) {
        v.measure(MeasureSpec.makeMeasureSpec(w,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(h,MeasureSpec.EXACTLY));
        v.layout(x,y,x+w,y+h);
    }

    @Override protected void onLayout(boolean changed,int l,int t,int r,int b) {
        super.onLayout(changed,l,t,r,b);
        int w = r-l, h = b-t, margin = w/12, side = Math.min(w-2*margin,h*54/100);
        int top = margin+side, button = Math.min(w/5,h/7);
        place(cover,(w-side)/2,margin,side,side);
        int titleY = top+h/50;
        int titleH = h/13;
        place(title,margin,titleY,w-2*margin-button,titleH);
        int artistY = top+h/11;
        int artistH = h/16;
        place(artist,margin,artistY,w-2*margin-button,artistH);
        // With no author line, center the output glyph on the title baseline.
        // A populated author keeps the two-line media layout unchanged.
        int outputCenterY = TextUtils.isEmpty(artist.getText())
                ? titleY + titleH/2
                : top+h/12;
        place(output,w-margin-button,outputCenterY-button/2,button,button);
        int y = h-margin-button;
        place(prev,w/5-button/2,y,button,button);
        place(play,w/2-button/2,y,button,button);
        place(next,w*4/5-button/2,y,button,button);
        surface.resize(w*.14f);
    }

    @Override protected void dispatchDraw(Canvas c) {
        surface.draw(c,paint,getWidth(),getHeight(),getWidth()*.14f);
        super.dispatchDraw(c);
    }

    private final class Part extends View {
        final String id;
        View source;
        Part(String id, String description) {
            super(MusicCard.this.getContext());
            this.id = id;
            setContentDescription(description);
            setOnClickListener(v -> {
                sync();
                if (source != null && source.isEnabled() && source.hasOnClickListeners()) {
                    source.performClick();
                    MusicCard.this.postOnAnimation(refresh);
                }
            });
            MusicCard.this.addView(this);
        }

        void sync() {
            source = NativeMedia.find(widget,id);
            if (source != null && source.getVisibility()!=VISIBLE) source = null;
            setEnabled(source!=null && source.isEnabled() && source.hasOnClickListeners());
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            if (source==null || source.getWidth()<=0 || source.getHeight()<=0) return;
            float scale = Math.min(getWidth()/(float)source.getWidth(),getHeight()/(float)source.getHeight());
            if (this==output) scale *= .56f;
            int save = canvas.save();
            try {
                canvas.translate((getWidth()-scale*source.getWidth())*.5f,(getHeight()-scale*source.getHeight())*.5f);
                canvas.scale(scale,scale);
                source.draw(canvas);
            } finally { canvas.restoreToCount(save); }
        }
    }
}
