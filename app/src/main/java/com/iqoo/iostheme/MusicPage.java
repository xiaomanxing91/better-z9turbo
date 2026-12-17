package com.iqoo.iostheme;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.List;
import java.util.Objects;

import de.robv.android.xposed.XposedHelpers;

/** Inline expanded player. The system's media session owns transport and playback state. */
final class MusicPage extends ViewGroup {
    private static final int TRACK_MAX = 1000;
    private static final long TOGGLE = PlaybackState.ACTION_PLAY_PAUSE;
    private static final String EFFECT = "com.vivo.systemuiplugin.systemui.qs.ui.VivoEffectFrameLayout";
    private final ImageView cover;
    private final TextView title, artist, elapsed, remaining;
    private final ControlButton placeholder, previous, toggle, next, speaker;
    private final SeekBar seek, volume;
    private final AudioManager audio;
    private final MediaSessionManager sessions;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::updateProgress;
    private final MediaSessionManager.OnActiveSessionsChangedListener listener = this::choose;
    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState state) { render(); }
        @Override public void onMetadataChanged(MediaMetadata metadata) { render(); }
        @Override public void onAudioInfoChanged(MediaController.PlaybackInfo info) { render(); }
        @Override public void onSessionDestroyed() { refreshSessions(); }
    };
    private View source, material;
    private MediaController controller;
    private MediaMetadata metadata;
    private long duration;
    private boolean active, watching, seeking, adjustingVolume;
    private int coverSide, pad, row, spacing, details, timeline, end;

    MusicPage(Context context) {
        super(context);
        setVisibility(GONE);
        setClickable(true); // Blank space inside the card does not behave like the panel backdrop.
        setBackground(rounded(0x80222227, 30));
        cover = new ImageView(context);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.setBackground(rounded(0x36ffffff, 18));
        cover.setClipToOutline(true);
        cover.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        placeholder = new ControlButton(context, ControlSymbol.MUSIC);
        placeholder.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        title = text(21, Color.WHITE);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        artist = text(15, 0xbfffffff);
        elapsed = text(12, 0xbfffffff);
        remaining = text(12, 0xbfffffff);
        remaining.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        seek = slider("播放进度", TRACK_MAX);
        volume = slider("媒体音量", 1);
        previous = button(ControlSymbol.PREVIOUS, "上一首", v -> transport(-1));
        toggle = button(ControlSymbol.PLAY, "播放", v -> transport(0));
        next = button(ControlSymbol.NEXT, "下一首", v -> transport(1));
        speaker = new ControlButton(context, ControlSymbol.SPEAKER);
        speaker.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        for (View v : new View[]{cover, placeholder, title, artist, seek, elapsed, remaining, previous,
                toggle, next, speaker, volume}) addView(v);
        audio = context.getSystemService(AudioManager.class);
        sessions = context.getSystemService(MediaSessionManager.class);
        seek.setOnSeekBarChangeListener(new SliderListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) { seeking = true; }
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                if (seeking) showTimes(position(progress));
                else seekTo(progress); // Accessibility and keyboard actions do not start a drag.
            }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                if (seeking) seekTo(bar.getProgress());
                seeking = false;
            }
        });
        volume.setOnSeekBarChangeListener(new SliderListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) { adjustingVolume = true; }
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!active || !fromUser) return;
                try {
                    MediaController.PlaybackInfo info = playbackInfo();
                    if (remote(info)) {
                        if (info.getVolumeControl() == android.media.VolumeProvider.VOLUME_CONTROL_ABSOLUTE)
                            controller.setVolumeTo(progress, 0);
                    } else if (audio != null && !audio.isVolumeFixed()) {
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC,
                                audio.getStreamMinVolume(AudioManager.STREAM_MUSIC) + progress, 0);
                    }
                } catch (RuntimeException ignored) { /* Output changed while dragging. */ }
            }
            @Override public void onStopTrackingTouch(SeekBar bar) { adjustingVolume = false; }
        });
    }

    boolean hitsSliders(float x, float y) {
        return ControlPages.hit(seek, x, y, false) || ControlPages.hit(volume, x, y, false);
    }

    boolean hitsPlayback(float x, float y) {
        for (View v : new View[]{previous, toggle, next, seek})
            if (ControlPages.hit(v, x, y, false)) return true;
        return false;
    }

    private boolean compactCard;

    void compact() {
        compactCard = true;
        for (View v : new View[]{artist, elapsed, remaining, volume, speaker}) v.setVisibility(GONE);
    }

    void show(View compact) {
        source = compact;
        if (material == null && compact != null) attachNativeMaterial(compact);
        active = true;
        setVisibility(VISIBLE);
        startWatching();
    }

    void hide() {
        active = false;
        seeking = adjustingVolume = false;
        stopWatching();
        source = null;
        metadata = null;
        cover.setImageDrawable(null);
        setVisibility(GONE);
    }

    private void attachNativeMaterial(View compact) {
        // Build another OriginOS effect host with the same material settings. The widget
        // stays in its original parent, where its lifecycle and event handling belong.
        try {
            Class<?> effect = XposedHelpers.findClass(EFFECT, compact.getClass().getClassLoader());
            if (!effect.isInstance(compact)) return;
            Object helper = XposedHelpers.callMethod(compact, "getMEffectHelper");
            Object light = XposedHelpers.getObjectField(helper, "mMaterialParamsLight");
            Object dark = XposedHelpers.getObjectField(helper, "mMaterialParamsDark");
            Object current = XposedHelpers.getObjectField(helper, "mMaterialParams");
            View surface = (View) XposedHelpers.newInstance(effect, compact.getContext());
            if (light != null && dark != null) XposedHelpers.callMethod(surface, "setLightAndDarkMaterialParam", light, dark);
            else if (current != null) XposedHelpers.callMethod(surface, "setMaterialParam", current);
            XposedHelpers.callMethod(surface, "setCustomRadius", (float) dp(30), (float) dp(30));
            XposedHelpers.callMethod(surface, "refreshBlur", true);
            Drawable background = compact.getBackground();
            if (background != null && background.getConstantState() != null)
                surface.setBackground(background.getConstantState().newDrawable(compact.getResources()).mutate());
            surface.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(surface, 0);
            material = surface;
            if (Boolean.TRUE.equals(XposedHelpers.callMethod(surface, "supportBlur"))) setBackground(null);
        } catch (RuntimeException | LinkageError ignored) { /* Keep a legible tint over the native panel blur. */ }
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); if (active) startWatching(); }
    @Override protected void onDetachedFromWindow() { stopWatching(); super.onDetachedFromWindow(); }

    private void startWatching() {
        if (!isAttachedToWindow()) return;
        if (!watching && sessions != null) try {
            sessions.addOnActiveSessionsChangedListener(listener, null, handler);
            watching = true;
        } catch (RuntimeException ignored) { /* Try a one-time session read even if callbacks are unavailable. */ }
        refreshSessions();
    }

    private void stopWatching() {
        handler.removeCallbacks(tick);
        if (watching) {
            watching = false;
            try { sessions.removeOnActiveSessionsChangedListener(listener); }
            catch (RuntimeException ignored) { }
        }
        use(null);
    }

    private void refreshSessions() {
        if (!active || !isAttachedToWindow()) return;
        try { choose(sessions == null ? List.of() : sessions.getActiveSessions(null)); }
        catch (RuntimeException ignored) { choose(List.of()); }
    }

    private void choose(List<MediaController> list) {
        if (!active || !isAttachedToWindow()) return;
        MediaController best = null;
        int priority = -1;
        for (MediaController candidate : list) {
            PlaybackState state = candidate.getPlaybackState();
            if (state == null && candidate.getMetadata() == null) continue;
            int score = isPlaying(state) ? 2 : state != null && state.getState() == PlaybackState.STATE_PAUSED ? 1 : 0;
            if (score > priority) { best = candidate; priority = score; }
        }
        use(best);
        render();
    }

    private void use(MediaController selected) {
        if (controller != null && selected != null && controller.getSessionToken().equals(selected.getSessionToken())) return;
        if (controller != null) controller.unregisterCallback(callback);
        controller = selected;
        seeking = false;
        if (controller != null) controller.registerCallback(callback, handler);
    }

    private void render() {
        if (!active || !isAttachedToWindow()) return;
        PlaybackState state = controller == null ? null : controller.getPlaybackState();
        MediaMetadata fresh = controller == null ? null : controller.getMetadata();
        if (fresh != metadata || fresh == null) {
            metadata = fresh;
            CharSequence name = fresh == null ? label("tv_music_name") : fresh.getDescription().getTitle();
            CharSequence by = fresh == null ? label("tv_music_author") : fresh.getDescription().getSubtitle();
            text(title, TextUtils.isEmpty(name) ? "未在播放" : name);
            text(artist, TextUtils.isEmpty(by) ? "" : by);
            Bitmap art = fresh == null ? null : fresh.getDescription().getIconBitmap();
            if (art != null) cover.setImageBitmap(art);
            else cover.setImageDrawable(null);
            placeholder.setVisibility(art == null ? VISIBLE : INVISIBLE);
            duration = fresh == null ? 0 : fresh.getLong(MediaMetadata.METADATA_KEY_DURATION);
        }
        boolean playing = isPlaying(state) || state == null && compactPlaying();
        toggle.setSymbol(playing ? ControlSymbol.PAUSE : ControlSymbol.PLAY);
        toggle.setContentDescription(playing ? "暂停" : "播放");
        enable(previous, supported(state, PlaybackState.ACTION_SKIP_TO_PREVIOUS) || state == null && nativeEnabled("ib_prev_song"));
        enable(next, supported(state, PlaybackState.ACTION_SKIP_TO_NEXT) || state == null && nativeEnabled("ib_next_song"));
        enable(toggle, supported(state, (playing ? PlaybackState.ACTION_PAUSE : PlaybackState.ACTION_PLAY) | TOGGLE)
                || state == null && nativeEnabled("ib_play_pause"));
        seek.setEnabled(duration > 0 && supported(state, PlaybackState.ACTION_SEEK_TO));
        updateProgress();
    }

    private void updateProgress() {
        handler.removeCallbacks(tick);
        if (!active || !isAttachedToWindow()) return;
        PlaybackState current = controller == null ? null : controller.getPlaybackState();
        if (!seeking) {
            long position = current == null ? 0 : current.getPosition();
            if (current != null && isPlaying(current) && current.getLastPositionUpdateTime() > 0 && position >= 0)
                position += (long) ((SystemClock.elapsedRealtime() - current.getLastPositionUpdateTime()) * current.getPlaybackSpeed());
            position = Math.max(0, Math.min(duration, position));
            seek.setProgress(duration > 0 ? (int) (position * (double) TRACK_MAX / duration) : 0);
            showTimes(position);
        }
        if (!adjustingVolume) readVolume();
        handler.postDelayed(tick, 650);
    }

    private void readVolume() {
        try {
            MediaController.PlaybackInfo info = playbackInfo();
            boolean remote = remote(info);
            int min = remote || audio == null ? 0 : audio.getStreamMinVolume(AudioManager.STREAM_MUSIC);
            int max = remote ? info.getMaxVolume() : audio == null ? 0 : audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int level = remote ? info.getCurrentVolume() : audio == null ? 0 : audio.getStreamVolume(AudioManager.STREAM_MUSIC);
            boolean canSet = remote ? info.getVolumeControl() == android.media.VolumeProvider.VOLUME_CONTROL_ABSOLUTE
                    : audio != null && !audio.isVolumeFixed();
            volume.setEnabled(canSet && max > min);
            volume.setMax(Math.max(1, max - min));
            volume.setProgress(level - min);
            speaker.setSymbol(level > min ? ControlSymbol.SPEAKER : ControlSymbol.MUTE);
        } catch (RuntimeException ignored) { volume.setEnabled(false); }
    }

    private MediaController.PlaybackInfo playbackInfo() { return controller == null ? null : controller.getPlaybackInfo(); }

    private static boolean remote(MediaController.PlaybackInfo info) {
        return info != null && info.getPlaybackType() == MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE;
    }

    private long position(int progress) { return (long) (duration * (progress / (double) TRACK_MAX)); }

    private void seekTo(int progress) {
        if (!active || controller == null || !seek.isEnabled()) return;
        try { controller.getTransportControls().seekTo(position(progress)); }
        catch (RuntimeException ignored) { /* The session ended before UP. */ }
    }

    private void transport(int direction) {
        if (!active) return;
        try {
            PlaybackState state = controller == null ? null : controller.getPlaybackState();
            boolean playing = isPlaying(state);
            long action = direction < 0 ? PlaybackState.ACTION_SKIP_TO_PREVIOUS
                    : direction > 0 ? PlaybackState.ACTION_SKIP_TO_NEXT
                    : (playing ? PlaybackState.ACTION_PAUSE : PlaybackState.ACTION_PLAY) | TOGGLE;
            if (supported(state, action)) {
                MediaController.TransportControls controls = controller.getTransportControls();
                if (direction < 0) controls.skipToPrevious();
                else if (direction > 0) controls.skipToNext();
                else if (supported(state, playing ? PlaybackState.ACTION_PAUSE : PlaybackState.ACTION_PLAY)) {
                    if (playing) controls.pause(); else controls.play();
                } else {
                    controller.dispatchMediaButtonEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN,
                            android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
                    controller.dispatchMediaButtonEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP,
                            android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
                }
            } else if (state == null) {
                View nativeButton = find(source, direction < 0 ? "ib_prev_song" : direction > 0 ? "ib_next_song" : "ib_play_pause");
                if (nativeButton != null && nativeButton.isEnabled()) nativeButton.performClick();
            }
        } catch (RuntimeException ignored) { refreshSessions(); }
    }

    private static boolean supported(PlaybackState state, long action) {
        return state != null && (state.getActions() & action) != 0;
    }

    private static boolean isPlaying(PlaybackState state) {
        if (state == null) return false;
        return switch (state.getState()) {
            case PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING, PlaybackState.STATE_FAST_FORWARDING,
                    PlaybackState.STATE_REWINDING, PlaybackState.STATE_SKIPPING_TO_NEXT,
                    PlaybackState.STATE_SKIPPING_TO_PREVIOUS -> true;
            default -> false;
        };
    }

    private boolean compactPlaying() {
        View view = find(source, "ib_play_pause");
        String description = view == null ? "" : Objects.toString(view.getContentDescription(), "");
        return description.contains("暂停") || description.contains("暫停") || description.equalsIgnoreCase("pause");
    }

    private boolean nativeEnabled(String name) {
        View button = find(source, name);
        return button != null && button.isEnabled() && button.isClickable();
    }

    private CharSequence label(String name) {
        return find(source, name) instanceof TextView v && v.getVisibility() == VISIBLE ? v.getText() : null;
    }

    static boolean hitsControl(View root, float x, float y) {
        return ControlPages.hit(find(root, "ib_prev_song"), x, y, false)
                || ControlPages.hit(find(root, "ib_play_pause"), x, y, false)
                || ControlPages.hit(find(root, "ib_next_song"), x, y, false)
                || ControlPages.hit(find(root, "iv_right_icon"), x, y, false);
    }

    private static View find(View root, String name) {
        if (root == null) return null;
        if (root.getId() > 0) try {
            if (name.equals(root.getResources().getResourceEntryName(root.getId()))) return root;
        } catch (RuntimeException ignored) { }
        if (root instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            View found = find(group.getChildAt(i), name);
            if (found != null) return found;
        }
        return null;
    }

    private void showTimes(long position) {
        text(elapsed, duration > 0 ? format(position) : "–:––");
        text(remaining, duration > 0 ? "−" + format(Math.max(0, duration - position)) : "–:––");
    }

    private static String format(long time) {
        long seconds = time / 1000;
        return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }

    private static void text(TextView view, CharSequence text) {
        if (!TextUtils.equals(view.getText(), text)) view.setText(text);
    }

    private TextView text(int size, int color) {
        TextView view = new TextView(getContext());
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setIncludeFontPadding(false);
        return view;
    }

    private ControlButton button(ControlSymbol symbol, String name, OnClickListener listener) {
        ControlButton view = new ControlButton(getContext(), symbol);
        view.setContentDescription(name);
        view.setFocusable(true);
        view.setOnClickListener(listener);
        return view;
    }

    private static void enable(ControlButton view, boolean enabled) {
        view.setEnabled(enabled);
        view.setDimmed(!enabled);
    }

    private SeekBar slider(String description, int max) {
        SeekBar bar = new SeekBar(getContext());
        bar.setContentDescription(description);
        bar.setMax(max);
        bar.setSplitTrack(false);
        bar.setPadding(dp(4), 0, dp(4), 0);
        bar.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        bar.setProgressTintList(ColorStateList.valueOf(Color.WHITE));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(0x43ffffff));
        return bar;
    }

    private GradientDrawable rounded(int color, int corner) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(corner));
        return shape;
    }

    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    @Override protected void onMeasure(int width, int height) {
        int w = MeasureSpec.getSize(width), h = MeasureSpec.getSize(height);
        setMeasuredDimension(w, h);
        if (compactCard) {
            pad = dp(10);
            coverSide = Math.max(0, Math.min(h - 2 * pad, w / 3));
            int rest = Math.max(1, w - coverSide - 3 * pad);
            measure(cover, coverSide, coverSide); measure(placeholder, coverSide, coverSide);
            measure(title, rest, h / 4); measure(seek, rest, h / 5);
            for (View v : new View[]{previous, toggle, next}) measure(v, rest / 3, h / 3);
            if (material != null) measure(material, w, h);
            title.setTextSize(14);
            return;
        }
        pad = dp(22); spacing = dp(12); row = dp(56); details = dp(56); timeline = dp(50); end = dp(42);
        int inner = Math.max(1, w - 2 * pad);
        // Keep all controls reachable on short panels; the cover gives up height first.
        coverSide = Math.max(0, Math.min(inner, h - 2 * pad - spacing * 2 - details - timeline - row - end));
        if (material != null) measure(material, w, h);
        measure(cover, coverSide, coverSide); measure(placeholder, coverSide, coverSide);
        measure(title, inner, dp(30)); measure(artist, inner, dp(24)); measure(seek, inner, dp(29));
        measure(elapsed, inner / 2, dp(18)); measure(remaining, inner - inner / 2, dp(18));
        for (View v : new View[]{previous, toggle, next}) measure(v, inner / 3, row);
        measure(speaker, dp(27), end); measure(volume, inner - dp(30), end);
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        if (compactCard) {
            int y = (getHeight() - coverSide) / 2, x = 2 * pad + coverSide;
            if (material != null) place(material, 0, 0);
            place(cover, pad, y); place(placeholder, pad, y);
            place(title, x, getHeight() / 9);
            int step = previous.getMeasuredWidth();
            place(previous, x, getHeight()/3); place(toggle, x+step, getHeight()/3); place(next, x+2*step, getHeight()/3);
            place(seek, x, getHeight()*3/4);
            return;
        }
        int inner = getWidth() - 2 * pad;
        int fixed = 2 * pad + spacing * 2 + details + timeline + row + end;
        int y = pad + Math.max(0, (getHeight() - coverSide - fixed) / 2);
        if (material != null) place(material, 0, 0);
        place(cover, (getWidth() - coverSide) / 2, y); place(placeholder, cover.getLeft(), y);
        y += coverSide + spacing;
        place(title, pad, y); place(artist, pad, y + dp(30));
        y += details;
        place(seek, pad, y); place(elapsed, pad, y + dp(30)); place(remaining, pad + inner / 2, y + dp(30));
        y += timeline;
        place(previous, pad, y); place(toggle, pad + inner / 3, y); place(next, pad + 2 * (inner / 3), y);
        y += row + spacing;
        place(speaker, pad, y); place(volume, pad + dp(30), y);
    }

    private static void measure(View view, int w, int h) {
        view.measure(MeasureSpec.makeMeasureSpec(Math.max(0, w), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(Math.max(0, h), MeasureSpec.EXACTLY));
    }

    private static void place(View view, int x, int y) {
        view.layout(x, y, x + view.getMeasuredWidth(), y + view.getMeasuredHeight());
    }

    private abstract static class SliderListener implements SeekBar.OnSeekBarChangeListener {
        @Override public void onStartTrackingTouch(SeekBar bar) { }
        @Override public abstract void onProgressChanged(SeekBar bar, int progress, boolean fromUser);
        @Override public void onStopTrackingTouch(SeekBar bar) { }
    }
}
