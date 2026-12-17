package com.iqoo.iostheme;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.widget.TextView;

import java.lang.ref.WeakReference;

/** Monochrome shapes in a 20-unit square. Only match known, unambiguous resources. */
enum StatusGlyph {
    AIRPLANE, MOON, ALARM, SILENT, BLUETOOTH, LOCATION, SLEEP, WORK, PERSON,
    READ, STUDY, SPORT, MEDITATE, VIBRATE, HEADPHONES, HEADSET, HOTSPOT,
    VPN, CAST, ROTATE, DATA_SAVER, RECORD, PERFORMANCE, SIM_OFF, USB, ETHERNET, TTY;

    static StatusGlyph forSlot(String slot) {
        if (slot == null) return null;
        return switch (slot) {
            case "location", "gps" -> LOCATION;
            case "zen", "dnd" -> MOON;
            case "alarm_clock", "alarm" -> ALARM;
            case "bluetooth" -> BLUETOOTH;
            case "airplane" -> AIRPLANE;
            case "hotspot" -> HOTSPOT;
            case "vpn" -> VPN;
            case "cast" -> CAST;
            case "rotate", "rotation_lock" -> ROTATE;
            case "data_saver" -> DATA_SAVER;
            case "screen_record" -> RECORD;
            case "headset" -> HEADPHONES;
            case "ethernet" -> ETHERNET;
            case "managed_profile" -> WORK;
            case "tty" -> TTY;
            default -> null;
        };
    }

    static StatusGlyph forResource(String name) {
        return switch (name) {
            case "vivo_stat_sys_airplane_mode", "stat_sys_airplane_mode" -> AIRPLANE;
            case "vivo_zen_important_white", "stat_sys_dnd" -> MOON;
            case "vivo_zen_sleep" -> SLEEP;
            case "vivo_zen_person" -> PERSON;
            case "vivo_zen_work", "vivo_stat_sys_managed_profile_status" -> WORK;
            case "vivo_zen_read" -> READ;
            case "vivo_zen_study" -> STUDY;
            case "vivo_zen_sport" -> SPORT;
            case "vivo_zen_meditation" -> MEDITATE;
            case "vivo_ringer_vibrate_white", "stat_sys_ringer_vibrate" -> VIBRATE;
            case "vivo_headset_with_mic_white", "stat_sys_headset_mic" -> HEADSET;
            case "vivo_headset_without_mic_white", "stat_sys_headset" -> HEADPHONES;
            case "stat_sys_hotspot", "vivo_stat_sys_hotspot", "vivo_wifi_hotspot_white", "vivo_wifi_hotspot" -> HOTSPOT;
            case "vivo_vpn_white", "vivo_stat_sys_vpn_ic", "vivo_stat_sys_branded_vpn",
                    "stat_sys_vpn_ic", "stat_sys_branded_vpn" -> VPN;
            case "stat_sys_cast", "stat_sys_connected_display" -> CAST;
            case "stat_sys_rotate_portrait", "stat_sys_rotate_landscape" -> ROTATE;
            case "stat_sys_data_saver", "vivo_ic_data_saver" -> DATA_SAVER;
            case "stat_sys_screen_record" -> RECORD;
            case "vivo_performance_mode_white" -> PERFORMANCE;
            case "vivo_stat_sys_no_sim", "vivo_signal_sim_off" -> SIM_OFF;
            case "vivo_stat_notify_sdcard_usb_normal", "vivo_stat_notify_sdcard_usb_white" -> USB;
            case "stat_sys_ethernet_fully" -> ETHERNET;
            case "stat_sys_tty_mode", "vivo_stat_sys_tty_mode" -> TTY;
            case "vivo_alarm_white", "stat_sys_alarm" -> ALARM;
            case "vivo_ringer_silent_white", "stat_sys_ringer_silent" -> SILENT;
            case "vivo_bluetooth_white", "vivo_bluetooth_connected_white",
                    "vivo_bluetooth_connected_dark", "stat_sys_data_bluetooth_connected" -> BLUETOOTH;
            case "stat_sys_location", "stat_sys_gps_on", "stat_sys_gps_acquiring",
                    "vivo_stat_sys_location", "vivo_location_white", "vivo_gps_white" -> LOCATION;
            default -> null;
        };
    }

    void paint(Canvas canvas, Paint p, Path path, float x, float y, float size, int color) {
        int save = canvas.save();
        try {
            canvas.translate(x - size / 2, y - size / 2);
            canvas.scale(size / 20, size / 20);
            p.setColor(color);
            p.setStyle(Paint.Style.FILL);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            path.rewind();
            switch (this) {
                case SLEEP -> {
                    canvas.drawRoundRect(.6f, 4.3f, 2.6f, 17.6f, 1, 1, p);
                    canvas.drawRoundRect(17.4f, 10, 19.4f, 17.6f, 1, 1, p);
                    canvas.drawRoundRect(1, 11.2f, 19.4f, 15.1f, 1, 1, p);
                    canvas.drawCircle(5.6f, 8.2f, 2.1f, p);
                    path.moveTo(9,10.3f); path.lineTo(9,6.5f); path.quadTo(9,5.5f,10,5.5f);
                    path.lineTo(15,5.5f); path.quadTo(19.4f,5.5f,19.4f,10.3f); path.close();
                }
                case WORK -> {
                    canvas.drawRoundRect(6.4f, 2.6f, 13.6f, 7, 1.6f, 1.6f, line(p,1.9f));
                    p.setStyle(Paint.Style.FILL);
                    canvas.drawRoundRect(1, 5, 19, 10, 1.6f, 1.6f, p);
                    canvas.drawRoundRect(1, 11.2f, 19, 17.8f, 1.6f, 1.6f, p);
                    canvas.drawRoundRect(8.5f, 9, 11.5f, 13, 1, 1, p);
                }
                case PERSON -> {
                    canvas.drawCircle(10,5.5f,4,p);
                    path.moveTo(2,17); path.cubicTo(2,9,18,9,18,17);
                    path.quadTo(18,19,10,19); path.quadTo(2,19,2,17);
                }
                case READ -> {
                    for (int i=0; i<2; i++) {
                        int mirror = canvas.save();
                        if (i==1) canvas.scale(-1,1,10,10);
                        path.moveTo(1,3.5f); path.quadTo(5,2,9.3f,4.6f); path.lineTo(9.3f,18);
                        path.quadTo(5,15.6f,1,17); path.close();
                        canvas.drawPath(path,p); path.rewind(); canvas.restoreToCount(mirror);
                    }
                }
                case STUDY -> {
                    path.moveTo(.3f,7); path.lineTo(10,2.6f); path.lineTo(19.7f,7); path.lineTo(10,11.5f); path.close();
                    path.moveTo(4,10.3f); path.lineTo(10,13.1f); path.lineTo(16,10.3f);
                    path.lineTo(16,15); path.quadTo(10,19.2f,4,15); path.close();
                    canvas.drawRoundRect(17.7f,7,19.2f,15,.7f,.7f,p);
                }
                case SPORT -> {
                    canvas.rotate(-38,10,10);
                    canvas.drawRoundRect(1,8.6f,19,11.4f,1,1,p);
                    for (int left : new int[]{3,14}) canvas.drawRoundRect(left,4,left+3,16,1,1,p);
                }
                case MEDITATE -> {
                    for (int i=0; i<3; i++) {
                        int rotation = canvas.save();
                        canvas.rotate((i-1)*53,10,16);
                        path.moveTo(10,16); path.quadTo(4.5f,10,10,i==1 ? 1 : 5);
                        path.quadTo(15.5f,10,10,16); canvas.drawPath(path,p); path.rewind();
                        canvas.restoreToCount(rotation);
                    }
                    canvas.drawRoundRect(5,17,15,18.6f,.8f,.8f,p);
                }
                case VIBRATE -> {
                    canvas.drawRoundRect(5.2f,2.2f,14.8f,17.8f,2.2f,2.2f,line(p,1.9f));
                    canvas.drawLine(8.8f,15,11.2f,15,line(p,1.35f));
                    canvas.drawLine(1,6,1,14,line(p,1.8f));
                    canvas.drawLine(19,6,19,14,p);
                }
                case HEADSET, HEADPHONES -> {
                    canvas.drawArc(2,2,18,18,180,180,false,line(p,2.1f));
                    if (this == HEADSET) {
                        canvas.drawArc(8,11,18,18.5f,0,90,false,line(p,1.5f));
                        canvas.drawLine(10,18.5f,13,18.5f,line(p,2.1f));
                    }
                    p.setStyle(Paint.Style.FILL);
                    canvas.drawRoundRect(1,9,6.4f,17.5f,2,2,p);
                    canvas.drawRoundRect(13.6f,9,19,17.5f,2,2,p);
                }
                case HOTSPOT -> {
                    canvas.rotate(-40,10,10);
                    canvas.drawRoundRect(.8f,6.5f,8.6f,13.5f,3.5f,3.5f,line(p,1.8f));
                    canvas.drawRoundRect(11.4f,6.5f,19.2f,13.5f,3.5f,3.5f,p);
                    canvas.drawLine(5.5f,10,14.5f,10,p);
                }
                case VPN -> {
                    canvas.drawRoundRect(.8f,3.6f,19.2f,16.4f,3,3,line(p,1.45f));
                    line(p,1.35f);
                    path.moveTo(2.7f,7); path.lineTo(4.4f,13); path.lineTo(6.1f,7);
                    path.moveTo(8,13); path.lineTo(8,7); path.lineTo(9.6f,7);
                    path.cubicTo(12.2f,7,12.2f,10.5f,9.6f,10.5f); path.lineTo(8,10.5f);
                    path.moveTo(13.4f,13); path.lineTo(13.4f,7); path.lineTo(17,13); path.lineTo(17,7);
                }
                case CAST -> {
                    canvas.drawRoundRect(1,7,14,17.5f,2,2,line(p,1.8f));
                    path.moveTo(6,4.2f); path.quadTo(6,2.4f,8,2.4f); path.lineTo(17,2.4f);
                    path.quadTo(19,2.4f,19,4.4f); path.lineTo(19,11); path.quadTo(19,13,17,13);
                }
                case ROTATE -> {
                    canvas.drawArc(1.4f,1.4f,18.6f,18.6f,-40,298,false,line(p,1.75f));
                    canvas.drawRoundRect(7.6f,5.5f,12.4f,11,2.4f,2.4f,p);
                    p.setStyle(Paint.Style.FILL);
                    canvas.drawRoundRect(5.9f,9,14.1f,15,1.5f,1.5f,p);
                    path.moveTo(8,0); path.lineTo(13.2f,1.6f); path.lineTo(8,4.5f); path.close();
                }
                case DATA_SAVER -> {
                    canvas.drawArc(1.6f,1.6f,18.4f,18.4f,-42,305,false,line(p,2.1f));
                    canvas.drawLine(10,6,10,14,p); canvas.drawLine(6,10,14,10,p);
                }
                case RECORD -> {
                    canvas.drawCircle(10,10,8.4f,line(p,2));
                    p.setStyle(Paint.Style.FILL); canvas.drawCircle(10,10,5,p);
                }
                case PERFORMANCE -> {
                    path.moveTo(12,0); path.lineTo(2,11); path.lineTo(9,11); path.lineTo(7,20);
                    path.lineTo(18,8); path.lineTo(11,8); path.close();
                }
                case SIM_OFF -> {
                    line(p,1.8f);
                    path.moveTo(3,5); path.lineTo(3,18); path.lineTo(15,18);
                    path.moveTo(6,2); path.lineTo(12,2); path.lineTo(17,7); path.lineTo(17,13);
                    path.moveTo(1,1); path.lineTo(19,19);
                }
                case USB -> {
                    canvas.drawCircle(10,17,2.6f,p); canvas.drawCircle(4.5f,8,2,p);
                    canvas.drawRect(13.4f,4,17.6f,8,p);
                    path.moveTo(7,5); path.lineTo(10,.3f); path.lineTo(13,5); path.close();
                    canvas.drawPath(path,p); path.rewind(); line(p,1.8f);
                    path.moveTo(10,4); path.lineTo(10,17); path.moveTo(4.5f,8); path.lineTo(4.5f,11);
                    path.lineTo(10,14); path.moveTo(15.5f,7); path.lineTo(15.5f,9); path.lineTo(10,12);
                }
                case ETHERNET -> {
                    line(p,2.1f); path.moveTo(6,5); path.lineTo(1,10); path.lineTo(6,15);
                    path.moveTo(14,5); path.lineTo(19,10); path.lineTo(14,15);
                    path.moveTo(12,3); path.lineTo(8,17);
                }
                case TTY -> {
                    canvas.drawRoundRect(1,4,19,16,2,2,line(p,1.6f));
                    p.setStyle(Paint.Style.FILL);
                    for (int i=4; i<=16; i+=3) for (int j=7; j<=10; j+=3) canvas.drawCircle(i,j,.94f,p);
                    canvas.drawRoundRect(5.5f,12.3f,14.5f,14,.8f,.8f,p);
                }
                case AIRPLANE -> {
                    path.moveTo(1, 5.7f); path.lineTo(2.7f, 5.7f); path.lineTo(5, 8.3f);
                    path.lineTo(8.5f, 8.3f); path.lineTo(5.5f, .8f); path.lineTo(8, .8f);
                    path.lineTo(13.4f, 8.3f); path.lineTo(17, 8.3f);
                    path.cubicTo(20.9f, 8.4f, 20.9f, 11.6f, 17, 11.7f);
                    path.lineTo(13.4f, 11.7f); path.lineTo(8, 19.2f); path.lineTo(5.5f, 19.2f);
                    path.lineTo(8.5f, 11.7f); path.lineTo(5, 11.7f); path.lineTo(2.7f, 14.3f);
                    path.lineTo(1, 14.3f); path.lineTo(2.1f, 10); path.close();
                }
                case LOCATION -> {
                    path.moveTo(1, 9); path.lineTo(18.1f, 1);
                    path.quadTo(19.5f, .4f, 19, 1.9f); path.lineTo(11, 19);
                    path.quadTo(10.1f, 20, 9.9f, 18.4f); path.lineTo(9.2f, 10.8f);
                    path.lineTo(1.6f, 10.1f); path.quadTo(0, 9.9f, 1, 9);
                }
                case MOON -> {
                    path.moveTo(8.6f, 1.1f);
                    path.cubicTo(5.7f, 8.1f, 11.9f, 14.3f, 18.9f, 11.4f);
                    path.cubicTo(17.5f, 20.6f, 4.7f, 22, 1.6f, 13.1f);
                    path.cubicTo(-.3f, 7.5f, 3.1f, 2, 8.6f, 1.1f);
                }
                case ALARM -> {
                    path.addCircle(10, 10.8f, 7.7f, Path.Direction.CW);
                    Path hands = new Path();
                    hands.addRoundRect(9.2f, 5.3f, 10.8f, 11.6f, .8f, .8f, Path.Direction.CW);
                    hands.addRoundRect(9.2f, 10, 14.1f, 11.6f, .8f, .8f, Path.Direction.CW);
                    path.op(hands, Path.Op.DIFFERENCE);
                    canvas.drawPath(path, p);
                    path.rewind();
                    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2.15f);
                    path.moveTo(1.8f, 5); path.lineTo(5.1f, 2);
                    path.moveTo(18.2f, 5); path.lineTo(14.9f, 2);
                    path.moveTo(6, 16.6f); path.lineTo(4.6f, 18.5f);
                    path.moveTo(14, 16.6f); path.lineTo(15.4f, 18.5f);
                }
                case SILENT -> {
                    path.moveTo(3, 15); path.cubicTo(6, 11, 2, 4, 9, 3);
                    path.quadTo(10, .3f, 11, 3); path.cubicTo(18, 4, 14, 11, 17, 15);
                    path.close(); path.addCircle(10, 16.7f, 1.9f, Path.Direction.CW);
                    Path gap = new Path(); gap.moveTo(1, 4); gap.lineTo(16, 19);
                    gap.lineTo(19, 16); gap.lineTo(4, 1); gap.close();
                    path.op(gap, Path.Op.DIFFERENCE);
                    canvas.drawLine(2, 2, 18, 18, line(p, 1.9f));
                    p.setStyle(Paint.Style.FILL);
                }
                case BLUETOOTH -> {
                    line(p, 1.85f);
                    path.moveTo(4.8f, 5.3f); path.lineTo(15, 14.5f); path.lineTo(10, 19);
                    path.lineTo(10, 1); path.lineTo(15, 5.5f); path.lineTo(4.8f, 14.7f);
                }
            }
            canvas.drawPath(path, p);
        } finally { canvas.restoreToCount(save); }
    }

    private static Paint line(Paint paint, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        return paint;
    }

    static final class Indicator extends Drawable {
        final StatusGlyph glyph;
        final WeakReference<TextView> clock;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path = new Path();
        private int alpha = 255;

        static int sizePx(TextView owner) {
            // Both the live clock and its shade transition copy use the same icon box.
            return Math.round(14f * owner.getResources().getDisplayMetrics().density);
        }

        Indicator(TextView owner, StatusGlyph glyph) {
            this.glyph = glyph;
            clock = new WeakReference<>(owner);
            int size = sizePx(owner);
            setBounds(0, 0, Math.round(size * 1.25f), size);
        }

        @Override public void draw(Canvas c) {
            TextView owner = clock.get();
            if (owner == null) return;
            int color = owner.getCurrentTextColor();
            glyph.paint(c, paint, path, getBounds().right - getBounds().height() / 2f,
                    getBounds().exactCenterY(), getBounds().height(), (color & 0xffffff) | ((color >>> 24) * alpha / 255 << 24));
        }
        @Override public void setAlpha(int a) { alpha = a; invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter f) { paint.setColorFilter(f); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
