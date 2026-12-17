package com.iqoo.iostheme;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** Control-center glyphs; never draws a tile background or changes its state. */
enum ControlSymbol {
    WIFI, AIRPLANE, CELLULAR, BLUETOOTH, SHARE, HOTSPOT, LOCATION, ROTATE,
    VIBRATE, BELL, FLASHLIGHT, RECORD, CALCULATOR, SCANNER, CAMERA, DARK, BATTERY,
    PLAY, PAUSE, PREVIOUS, NEXT, AIRPLAY, SUN, SPEAKER, MUTE, TIMER, ADD, EDIT,
    POWER, HEART, MUSIC, ANTENNA, MORE, MOON, VPN, CAST, PERFORMANCE, NFC,
    SCREENSHOT, LOCK, AUTO_LIGHT, EYE, TEMPERATURE, PC, MIC, CAMERA_PRIVACY,
    VOICE, SWAP, ECO, BYPASS, LANDSCAPE, SPLIT, RIDE, MOTION, FRAMES, VIDEO,
    HDR, SMART_LIGHT, SEARCH, CONNECTIONS, MINI, GAME, MONSTER;

    static ControlSymbol forSpec(String spec) {
        if (spec == null) return null;
        return switch (spec) {
            case "music" -> MUSIC;
            case "brightness", "light_seek_bar" -> SUN;
            case "volume", "volume_seek_bar" -> SPEAKER;
            case "connect_group" -> CONNECTIONS;
            case "wifi" -> WIFI;
            case "offline", "airplane" -> AIRPLANE;
            case "cellular" -> CELLULAR;
            case "bluetooth" -> BLUETOOTH;
            case "vivo_share" -> SHARE;
            case "hotspot" -> HOTSPOT;
            case "location", "gps", "location_mode" -> LOCATION;
            case "dnd_group", "dnd", "zen" -> MOON;
            case "vpn" -> VPN;
            case "wireless", "cast" -> CAST;
            case "performance_mode" -> PERFORMANCE;
            case "monster_mode" -> MONSTER;
            case "game_mode" -> GAME;
            case "mini_screen" -> MINI;
            case "nfc" -> NFC;
            case "screenshot" -> SCREENSHOT;
            case "screen_lock" -> LOCK;
            case "auto_brightness" -> AUTO_LIGHT;
            case "eye_mode" -> EYE;
            case "auto_color_temp" -> TEMPERATURE;
            case "connect_computer" -> PC;
            case "mictoggle" -> MIC;
            case "cameratoggle" -> CAMERA_PRIVACY;
            case "record" -> VOICE;
            case "data_switch" -> SWAP;
            case "sps_mode" -> ECO;
            case "direct_charge" -> BYPASS;
            case "multi_screen" -> LANDSCAPE;
            case "split_screen", "multi_window" -> SPLIT;
            case "motor_mode" -> RIDE;
            case "carsickness" -> MOTION;
            case "double_frame_rate" -> FRAMES;
            case "video_super" -> VIDEO;
            case "hdr" -> HDR;
            case "smart_light" -> SMART_LIGHT;
            case "global_search" -> SEARCH;
            case "portrait_mode" -> ROTATE;
            case "vibrate_mode" -> VIBRATE;
            case "silent_mode" -> BELL;
            case "flashlight" -> FLASHLIGHT;
            case "screen_record" -> RECORD;
            case "calculator" -> CALCULATOR;
            case "scanner" -> SCANNER;
            case "camera" -> CAMERA;
            case "night_mode" -> DARK;
            case "lower_power_mode" -> BATTERY;
            case "timer" -> TIMER;
            default -> null;
        };
    }

    void paint(Canvas c, Paint p, Path path, float cx, float cy, float size, int color, boolean active) {
        StatusGlyph shared = switch (this) {
            case AIRPLANE -> StatusGlyph.AIRPLANE;
            case BLUETOOTH -> StatusGlyph.BLUETOOTH;
            case LOCATION -> StatusGlyph.LOCATION;
            case MOON -> StatusGlyph.MOON;
            case VPN -> StatusGlyph.VPN;
            case CAST -> StatusGlyph.CAST;
            case PERFORMANCE -> StatusGlyph.PERFORMANCE;
            case VIBRATE -> StatusGlyph.VIBRATE;
            case HOTSPOT -> StatusGlyph.HOTSPOT;
            case RECORD -> StatusGlyph.RECORD;
            case ROTATE -> StatusGlyph.ROTATE;
            case BELL -> active ? StatusGlyph.SILENT : null;
            default -> null;
        };
        if (shared != null) {
            shared.paint(c, p, path, cx, cy, size, color);
            p.setStyle(Paint.Style.FILL);
            return;
        }
        int save = c.save();
        Path.FillType fill = path.getFillType();
        try {
            c.translate(cx - size / 2, cy - size / 2);
            c.scale(size / 24, size / 24);
            p.setColor(color);
            p.setStyle(Paint.Style.FILL);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeCap(Paint.Cap.ROUND);
            path.reset();
            path.setFillType(Path.FillType.EVEN_ODD);

            switch (this) {
                case CONNECTIONS -> {
                    for(int i=0;i<4;i++) c.drawCircle(6.6f+10.8f*(i%2),6.6f+10.8f*(i/2),4.5f,p);
                }
                case NFC -> {
                    stroke(p,2.1f);
                    for(int i=0;i<4;i++) c.drawArc(-14-i*4,-1-i*3,9+i*4,25+i*3,-28,56,false,p);
                }
                case SCREENSHOT -> {
                    stroke(p,2.2f);
                    for(int i=0;i<4;i++) {
                        path.moveTo(3,8); path.lineTo(3,5); path.quadTo(3,3,5,3); path.lineTo(8,3);
                        c.drawPath(path,p); path.rewind(); c.rotate(90,12,12);
                    }
                    c.drawRoundRect(7,8,17,16,1,1,p);
                }
                case LOCK -> {
                    c.drawRoundRect(6.8f,2,17.2f,15,5,5,stroke(p,2.5f));
                    p.setStyle(Paint.Style.FILL);
                    path.addRoundRect(4,9,20,22,3,3,Path.Direction.CW);
                    path.addRoundRect(11,13,13,18,1,1,Path.Direction.CW);
                }
                case AUTO_LIGHT, SMART_LIGHT -> {
                    stroke(p,1.7f);
                    for(int i=0;i<8;i++){c.drawLine(12,1.2f,12,3.6f,p);c.rotate(45,12,12);}
                    c.drawCircle(12,12,6.1f,p);
                    if(this==AUTO_LIGHT) {
                        path.moveTo(9.7f,14.5f);path.lineTo(12,9);path.lineTo(14.3f,14.5f);
                        c.drawLine(10.6f,13,13.4f,13,p);
                    } else c.drawArc(6,6,18,18,90,180,true,fill(p));
                }
                case EYE -> {
                    path.moveTo(1,12);path.cubicTo(7,2,17,2,23,12);path.cubicTo(17,22,7,22,1,12);
                    path.addCircle(12,12,5,Path.Direction.CW);path.addCircle(12,12,3,Path.Direction.CW);
                }
                case TEMPERATURE -> {
                    stroke(p,2); path.moveTo(7,13);path.lineTo(7,5);path.cubicTo(7,1,13,1,13,5);path.lineTo(13,13);
                    path.arcTo(5,12,15,22,-53,286,false);c.drawLine(10,9,10,17,p);
                    c.drawCircle(10,17,1.5f,p);c.drawCircle(18.7f,5,2,p);
                }
                case PC, LANDSCAPE, SPLIT, MINI -> {
                    stroke(p,2);
                    if (this==LANDSCAPE) {
                        path.moveTo(11,17);path.lineTo(3,17);path.lineTo(3,4);path.lineTo(21,4);path.lineTo(21,7);
                        c.drawRoundRect(14,10,22,22,1.5f,1.5f,p);
                    } else {
                        c.drawRoundRect(2,4,22,this==PC?17:20,2,2,p);
                        if(this==SPLIT)c.drawLine(12,5,12,19,p);
                        if(this==MINI)c.drawRoundRect(11,11,19,17,1,1,fill(p));
                        if(this==PC){c.drawLine(12,17,12,21,p);c.drawLine(7,21,17,21,p);}
                    }
                }
                case MIC -> {
                    c.drawRoundRect(8,1,16,15,4,4,p);
                    c.drawArc(5,4,19,18,0,180,false,stroke(p,2));
                    c.drawLine(12,18,12,22,p);c.drawLine(9,22,15,22,p);
                }
                case CAMERA_PRIVACY -> {
                    c.drawRoundRect(1,5,15,19,3,3,p);
                    path.moveTo(17,9);path.lineTo(23,5);path.lineTo(23,19);path.lineTo(17,15);path.close();
                }
                case VOICE -> {
                    stroke(p,2.5f);
                    for(int i=-2;i<=2;i++) {
                        int h=i==0?10:Math.abs(i)==2?2:i<0?5:7;
                        c.drawLine(12+4.5f*i,12-h,12+4.5f*i,12+h,p);
                    }
                }
                case SWAP -> {
                    stroke(p,2.4f);
                    for(int i=0;i<2;i++) {
                        c.drawLine(3,7,20,7,p);c.drawLine(16,3,20,7,p);c.drawLine(16,11,20,7,p);
                        c.rotate(180,12,12);
                    }
                }
                case ECO -> {
                    path.moveTo(2,22);path.quadTo(4,15,15,9);path.quadTo(10,10,4,15);
                    path.cubicTo(3,4,14,6,21,1);path.cubicTo(23,15,16,22,7,19);path.lineTo(4,23);path.close();
                }
                case BYPASS -> {
                    c.drawLine(6,7,6,2,stroke(p,2.2f));c.drawLine(11,7,11,2,p);
                    c.drawLine(8.5f,14,8.5f,22,p);c.drawRoundRect(2.5f,7,14.5f,15,3,3,fill(p));
                    path.moveTo(22,5);path.lineTo(16,14);path.lineTo(19,14);path.lineTo(16,21);
                    path.lineTo(23,11);path.lineTo(20,11);path.close();
                }
                case GAME -> {
                    path.moveTo(12,6);path.cubicTo(3,3,2,9,1,17);path.quadTo(1,23,8,16);
                    path.lineTo(16,16);path.quadTo(23,23,23,17);path.cubicTo(22,9,21,3,12,6);
                    path.addCircle(16,12,1.2f,Path.Direction.CW);path.addCircle(19,9,1.2f,Path.Direction.CW);
                    path.moveTo(4,10);path.lineTo(6,10);path.lineTo(6,8);path.lineTo(8,8);path.lineTo(8,10);
                    path.lineTo(10,10);path.lineTo(10,12);path.lineTo(8,12);path.lineTo(8,14);path.lineTo(6,14);
                    path.lineTo(6,12);path.lineTo(4,12);path.close();
                }
                case MONSTER -> {
                    stroke(p,3);path.moveTo(3,19);path.lineTo(6,5);path.lineTo(12,15);path.lineTo(18,5);path.lineTo(21,19);
                }
                case RIDE -> {
                    stroke(p,1.9f);c.drawCircle(5,16,3.6f,p);c.drawCircle(19,16,3.6f,p);
                    path.moveTo(5,16);path.lineTo(10,9);path.lineTo(16,9);path.lineTo(12,16);path.close();
                    path.moveTo(19,16);path.lineTo(15,5);path.lineTo(12,5);c.drawLine(3,9,9,9,p);
                }
                case MOTION -> {
                    for(int i=0;i<3;i++) {
                        c.drawCircle(3,5+7*i,1.7f,p);c.drawCircle(21,5+7*i,1.7f,p);
                        c.drawCircle(12,4+8*i,1.15f,p);
                    }
                    c.drawCircle(12,12,4,stroke(p,1.8f));
                }
                case FRAMES -> {
                    stroke(p,2);c.drawRoundRect(7,3,22,16,2,2,p);
                    path.moveTo(3,8);path.lineTo(3,18);path.quadTo(3,21,6,21);path.lineTo(17,21);
                }
                case VIDEO -> {
                    c.drawRoundRect(1.5f,4,22.5f,20,3,3,stroke(p,2));fill(p);triangle(path,9,17,7,17);
                }
                case HDR -> {
                    stroke(p,1.7f);c.drawLine(1,7,1,17,p);c.drawLine(6,7,6,17,p);c.drawLine(1,12,6,12,p);
                    path.moveTo(9,7);path.lineTo(9,17);path.cubicTo(17,18,17,6,9,7);
                    path.moveTo(18,17);path.lineTo(18,7);path.cubicTo(24,6,24,13,18,12);path.lineTo(23,17);
                }
                case SEARCH -> {
                    c.drawCircle(10,10,7.5f,stroke(p,2.6f));c.drawLine(15.5f,15.5f,22,22,p);
                }
                case WIFI -> {
                    stroke(p, 3.2f);
                    c.drawArc(-1.6f, 4.6f, 25.6f, 31.8f, 226, 88, false, p);
                    c.drawArc(3.9f, 10.1f, 20.1f, 26.3f, 228, 84, false, p);
                    p.setStyle(Paint.Style.FILL);
                    path.moveTo(8.85f, 17.15f);
                    path.quadTo(12, 14, 15.15f, 17.15f);
                    path.lineTo(12.6f, 20.05f); path.quadTo(12, 20.8f, 11.4f, 20.05f); path.close();
                }
                case POWER -> {
                    stroke(p, 3.05f);
                    path.arcTo(2.65f, 3.35f, 21.35f, 22.05f, -47, 274, true);
                    path.moveTo(12, 1.95f); path.lineTo(12, 11.25f);
                }
                case HEART -> {
                    path.moveTo(11.15f, 21.95f);
                    path.cubicTo(7, 19.1f, .8f, 14.1f, .8f, 8.8f);
                    path.cubicTo(.8f, 1.5f, 8.25f, -.55f, 12, 4.9f);
                    path.cubicTo(15.75f, -.55f, 23.2f, 1.5f, 23.2f, 8.8f);
                    path.cubicTo(23.2f, 14.1f, 17, 19.1f, 12.85f, 21.95f);
                    path.quadTo(12, 22.5f, 11.15f, 21.95f); path.close();
                }
                case MUSIC -> {
                    path.moveTo(7.3f, 4.4f); path.quadTo(7.3f, 3.2f, 8.5f, 3);
                    path.lineTo(19.6f, .85f); path.quadTo(21, .6f, 21, 2);
                    path.lineTo(21, 17.25f);
                    path.cubicTo(21, 21.6f, 13.7f, 22.1f, 13.7f, 18.2f);
                    path.cubicTo(13.7f, 15.5f, 16.3f, 15.25f, 19, 14.65f);
                    path.lineTo(19, 6.6f); path.lineTo(9.3f, 8.5f); path.lineTo(9.3f, 19.55f);
                    path.cubicTo(9.3f, 23.9f, 2, 24.4f, 2, 20.5f);
                    path.cubicTo(2, 17.8f, 4.6f, 17.55f, 7.3f, 16.95f); path.close();
                }
                case ANTENNA -> {
                    stroke(p, 2.15f);
                    path.moveTo(12, 10); path.lineTo(12, 21);
                    path.addCircle(12, 10, .98f, Path.Direction.CW);
                    for (float r = 6.3f; r < 11; r += 4.15f) {
                        path.arcTo(12-r, 10-r, 12+r, 10+r, -34, 68, true);
                        path.arcTo(12-r, 10-r, 12+r, 10+r, 146, 68, true);
                    }
                }
                case MORE -> {
                    for (int x = 4; x <= 20; x += 8) c.drawCircle(x, 12, 2.1f, p);
                }
                case CELLULAR -> {
                    for (int i = 0; i < 4; i++) {
                        p.setAlpha(i == 3 ? (color >>> 24) * 2 / 3 : color >>> 24);
                        float x = 1.6f + 5.45f * i;
                        c.drawRoundRect(x, 15.9f - i * 3.9f, x + 4.3f, 20.4f, 1.35f, 1.35f, p);
                    }
                }
                case SHARE, AIRPLAY -> {
                    stroke(p, 1.65f);
                    float y = this == SHARE ? 11.5f : 10.6f;
                    for (int i = 0; i < 3; i++) {
                        float r = 10 - i * 3.1f;
                        c.drawArc(12 - r, y - r, 12 + r, y + r, 137, 266, false, p);
                    }
                    p.setStyle(Paint.Style.FILL);
                    if (this == AIRPLAY) {
                        path.moveTo(11.35f, 12.7f); path.quadTo(12, 12, 12.65f, 12.7f);
                        path.lineTo(19.6f, 21.4f); path.quadTo(20.1f, 22.2f, 19.2f, 22.2f);
                        path.lineTo(4.8f, 22.2f); path.quadTo(3.9f, 22.2f, 4.4f, 21.4f); path.close();
                    } else c.drawCircle(12, y, 1.8f, p);
                }
                case BELL -> {
                    path.moveTo(3.1f, 18.3f);
                    path.cubicTo(1.5f, 16.9f, 6f, 16.3f, 6f, 9.5f);
                    path.cubicTo(6f, 5.8f, 7.8f, 3.8f, 9.7f, 3.3f);
                    path.cubicTo(10.4f, .6f, 13.6f, .6f, 14.3f, 3.3f);
                    path.cubicTo(16.2f, 3.8f, 18f, 5.8f, 18f, 9.5f);
                    path.cubicTo(18f, 16.3f, 22.5f, 16.9f, 20.9f, 18.3f);
                    path.quadTo(20.5f, 18.75f, 19.6f, 18.75f);
                    path.lineTo(4.4f, 18.75f); path.quadTo(3.5f, 18.75f, 3.1f, 18.3f); path.close();
                    path.moveTo(9, 20.25f); path.lineTo(15, 20.25f);
                    path.cubicTo(14.45f, 23.9f, 9.55f, 23.9f, 9, 20.25f); path.close();
                }
                case FLASHLIGHT -> {
                    path.addRoundRect(7.2f, 1.2f, 16.8f, 3.65f, 1.2f, 1.2f, Path.Direction.CW);
                    path.moveTo(7.2f, 4.9f); path.lineTo(16.8f, 4.9f);
                    path.quadTo(16.8f, 6.35f, 15.9f, 7.5f); path.quadTo(14.95f, 8.65f, 14.95f, 10.2f);
                    path.lineTo(14.95f, 21.25f); path.quadTo(14.95f, 23f, 13.2f, 23f);
                    path.lineTo(10.8f, 23f); path.quadTo(9.05f, 23f, 9.05f, 21.25f);
                    path.lineTo(9.05f, 10.2f); path.quadTo(9.05f, 8.65f, 8.1f, 7.5f);
                    path.quadTo(7.2f, 6.35f, 7.2f, 4.9f); path.close();
                    path.addRoundRect(10.65f, 9.2f, 13.35f, 14.9f, 1.3f, 1.3f, Path.Direction.CW);
                    c.drawCircle(12, active ? 10.6f : 13.45f, .9f, p);
                }
                case CALCULATOR -> {
                    path.addRoundRect(3.6f, .6f, 20.4f, 23.4f, 3.2f, 3.2f, Path.Direction.CW);
                    path.addRoundRect(5.9f, 2.75f, 18.1f, 8.25f, 1.1f, 1.1f, Path.Direction.CW);
                    for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++)
                        path.addCircle(7.65f + x * 4.35f, 11.3f + y * 4.05f, 1.52f, Path.Direction.CW);
                }
                case SCANNER -> {
                    p.setAlpha((color >>> 24) * 3 / 5);
                    stroke(p, 2.85f);
                    for (int i = 0; i < 4; i++) {
                        int turn = c.save(); c.rotate(i * 90, 12, 12);
                        path.moveTo(1.6f, 6.8f); path.lineTo(1.6f, 4.5f);
                        path.quadTo(1.6f, 1.6f, 4.5f, 1.6f); path.lineTo(6.8f, 1.6f);
                        c.drawPath(path, p); path.reset(); c.restoreToCount(turn);
                    }
                    p.setColor(color); p.setStyle(Paint.Style.FILL);
                    finder(path, 6.85f, 6.85f); finder(path, 12.6f, 6.85f); finder(path, 6.85f, 12.6f);
                    path.addRect(12.65f, 12.7f, 14.2f, 14.25f, Path.Direction.CW);
                    path.addRect(14.2f, 14.25f, 15.75f, 15.8f, Path.Direction.CW);
                    path.addRect(15.75f, 15.8f, 17.2f, 17.3f, Path.Direction.CW);
                    path.addRect(15.75f, 12.7f, 17.2f, 14.25f, Path.Direction.CW);
                }
                case CAMERA -> {
                    path.moveTo(3.65f, 5.7f); path.lineTo(6.1f, 5.7f);
                    path.quadTo(7.25f, 5.7f, 8, 4.6f); path.quadTo(8.8f, 3.5f, 10.1f, 3.5f);
                    path.lineTo(13.9f, 3.5f); path.quadTo(15.2f, 3.5f, 16, 4.6f);
                    path.quadTo(16.75f, 5.7f, 17.9f, 5.7f); path.lineTo(20.35f, 5.7f);
                    path.quadTo(23.3f, 5.7f, 23.3f, 8.65f); path.lineTo(23.3f, 17.55f);
                    path.quadTo(23.3f, 20.5f, 20.35f, 20.5f); path.lineTo(3.65f, 20.5f);
                    path.quadTo(.7f, 20.5f, .7f, 17.55f); path.lineTo(.7f, 8.65f);
                    path.quadTo(.7f, 5.7f, 3.65f, 5.7f); path.close();
                    path.addCircle(12, 12.9f, 4.95f, Path.Direction.CW);
                    path.addCircle(12, 12.9f, 2.9f, Path.Direction.CW);
                    path.addCircle(19.15f, 9.1f, 1.1f, Path.Direction.CW);
                }
                case DARK -> {
                    c.drawCircle(12, 12, 10.35f, stroke(p, 2.5f));
                    p.setStyle(Paint.Style.FILL);
                    path.addArc(1.8f, 1.8f, 22.2f, 22.2f, 90, 180);
                    path.close();
                    path.addArc(7.55f, 7.55f, 16.45f, 16.45f, 90, 180);
                    path.close();
                    path.addArc(7.55f, 7.55f, 16.45f, 16.45f, -90, 180);
                    path.close();
                }
                case BATTERY -> {
                    p.setAlpha((color >>> 24) * 3 / 5);
                    c.drawRoundRect(1.45f, 7.15f, 20.55f, 16.85f, 2.48f, 2.48f, stroke(p, 1.85f));
                    p.setStyle(Paint.Style.FILL);
                    c.drawRoundRect(22.15f, 9.65f, 23.5f, 14.35f, .65f, .65f, p);
                    p.setColor(color);
                    c.drawRoundRect(3.75f, 9.4f, active ? 18.25f : 7.5f, 14.6f, 1.12f, 1.12f, p);
                }
                case PLAY -> triangle(path, 5.2f, 22.4f, 1.6f, 22.4f);
                case PREVIOUS, NEXT -> {
                    if (this == PREVIOUS) c.scale(-1, 1, 12, 12);
                    triangle(path, 1.2f, 12.7f, 5.2f, 18.8f);
                    triangle(path, 12.15f, 23.65f, 5.2f, 18.8f);
                }
                case PAUSE -> {
                    c.drawRoundRect(5, 2.55f, 9.85f, 21.45f, 1.25f, 1.25f, p);
                    c.drawRoundRect(14.15f, 2.55f, 19, 21.45f, 1.25f, 1.25f, p);
                }
                case SUN -> {
                    c.drawCircle(12, 12, 5.05f, p);
                    stroke(p, 2.1f);
                    for (int i = 0; i < 8; i++) {
                        c.drawLine(12, 1.35f, 12, 3.6f, p);
                        c.rotate(45, 12, 12);
                    }
                }
                case SPEAKER, MUTE -> {
                    path.moveTo(2.2f, 7.9f); path.lineTo(6.05f, 7.9f); path.lineTo(11.05f, 3.5f);
                    path.quadTo(12.65f, 2.1f, 12.65f, 4.25f); path.lineTo(12.65f, 19.75f);
                    path.quadTo(12.65f, 21.9f, 11.05f, 20.5f); path.lineTo(6.05f, 16.1f);
                    path.lineTo(2.2f, 16.1f); path.quadTo(.55f, 16.1f, .55f, 14.45f);
                    path.lineTo(.55f, 9.55f); path.quadTo(.55f, 7.9f, 2.2f, 7.9f); path.close();
                    c.drawPath(path, p); path.reset();
                    stroke(p, 2);
                    if (this == MUTE) {
                        c.drawLine(16.55f, 8.8f, 22.95f, 15.2f, p);
                        c.drawLine(16.55f, 15.2f, 22.95f, 8.8f, p);
                    } else {
                        c.drawArc(10.2f, 7.2f, 19.8f, 16.8f, -47, 94, false, p);
                        p.setAlpha((color >>> 24) * 3 / 5);
                        c.drawArc(6.9f, 3.9f, 23.1f, 20.1f, -46, 92, false, p);
                    }
                }
                case TIMER -> {
                    p.setAlpha((color >>> 24) * 3 / 5);
                    c.drawArc(1.9f, 1.9f, 22.1f, 22.1f, -90, 310, false, stroke(p, 2.3f));
                    c.drawLine(12, 1.95f, 12, 6.1f, p);
                    p.setColor(color); p.setStyle(Paint.Style.FILL);
                    path.moveTo(6.65f, 6.6f); path.quadTo(7.15f, 6.1f, 7.85f, 6.8f);
                    path.lineTo(13.65f, 10.75f); path.cubicTo(15.75f, 12.3f, 13.1f, 15.3f, 11.35f, 13.25f);
                    path.lineTo(7.1f, 7.65f); path.quadTo(6.45f, 6.9f, 6.65f, 6.6f); path.close();
                }
                case ADD -> {
                    // Keep both arms in a single filled contour for vendor contrast filters.
                    path.moveTo(10.2f, 10.2f); path.lineTo(10.2f, 5);
                    path.cubicTo(10.2f, 2.6f, 13.8f, 2.6f, 13.8f, 5);
                    path.lineTo(13.8f, 10.2f); path.lineTo(19, 10.2f);
                    path.cubicTo(21.4f, 10.2f, 21.4f, 13.8f, 19, 13.8f);
                    path.lineTo(13.8f, 13.8f); path.lineTo(13.8f, 19);
                    path.cubicTo(13.8f, 21.4f, 10.2f, 21.4f, 10.2f, 19);
                    path.lineTo(10.2f, 13.8f); path.lineTo(5, 13.8f);
                    path.cubicTo(2.6f, 13.8f, 2.6f, 10.2f, 5, 10.2f); path.close();
                }
                case EDIT -> {
                    path.moveTo(4, 16.3f); path.lineTo(15.9f, 4.4f); path.lineTo(19.55f, 8.05f);
                    path.lineTo(7.65f, 19.95f); path.lineTo(3.1f, 20.85f); path.close();
                    path.moveTo(17, 3.3f); path.lineTo(18.1f, 2.2f); path.quadTo(19, 1.3f, 20, 2.3f);
                    path.lineTo(21.65f, 3.95f); path.quadTo(22.65f, 4.95f, 21.75f, 5.85f);
                    path.lineTo(20.65f, 6.95f); path.close();
                }
                default -> { }
            }
            if (!path.isEmpty()) c.drawPath(path, p);
        } finally {
            path.reset();
            path.setFillType(fill);
            p.setColor(color);
            p.setStyle(Paint.Style.FILL);
            c.restoreToCount(save);
        }
    }

    private static Paint fill(Paint p) {
        p.setStyle(Paint.Style.FILL);
        return p;
    }

    private static Paint stroke(Paint p, float width) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        return p;
    }

    private static void finder(Path path, float left, float top) {
        path.addRoundRect(left, top, left + 4.55f, top + 4.55f, .5f, .5f, Path.Direction.CW);
        path.addRect(left + .85f, top + .85f, left + 3.7f, top + 3.7f, Path.Direction.CW);
        path.addRect(left + 1.55f, top + 1.55f, left + 3f, top + 3f, Path.Direction.CW);
    }

    private static void triangle(Path path, float left, float right, float top, float bottom) {
        float mid = (top + bottom) / 2;
        float curve = (bottom - top) * .095f;
        path.moveTo(left, top + curve);
        path.quadTo(left, top, left + curve, top + curve * .5f);
        path.lineTo(right - curve * .55f, mid - curve * .52f);
        path.quadTo(right + curve * .55f, mid, right - curve * .55f, mid + curve * .52f);
        path.lineTo(left + curve, bottom - curve * .5f);
        path.quadTo(left, bottom, left, bottom - curve);
        path.close();
    }
}
