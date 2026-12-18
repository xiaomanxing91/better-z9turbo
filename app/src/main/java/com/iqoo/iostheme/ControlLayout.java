package com.iqoo.iostheme;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/** Shared by the editor and SystemUI. No resources or Android objects in saved layouts. */
final class ControlLayout {
    static final int ROWS = 8;
    static final Map<String,String> names = new LinkedHashMap<>();
    static {
        String[] ids = {"music","brightness","volume","wifi","cellular","offline","bluetooth","portrait_mode",
                "lower_power_mode","flashlight","calculator","screen_record","camera","night_mode","location",
                "vivo_share","hotspot","vibrate_mode","silent_mode","scanner","timer"};
        String[] labels = {"音乐","亮度","音量","无线局域网","蜂窝数据","飞行模式","蓝牙","旋转锁定","省电模式","手电筒",
                "计算器","屏幕录制","相机","深色模式","定位","互传","个人热点","振动","静音","扫一扫","计时器"};
        for (int i=0; i<ids.length; i++) names.put(ids[i],labels[i]);
    }
    static {
        String[] more = {"connect_group:连接方块", "nfc:NFC", "screenshot:截屏", "screen_lock:锁屏",
                "auto_brightness:自动亮度", "eye_mode:护眼模式", "auto_color_temp:自动色温", "dnd_group:勿扰",
                "performance_mode:性能模式", "monster_mode:Monster 模式", "game_mode:游戏模式",
                "split_screen:分屏", "mini_screen:小屏模式", "multi_screen:多屏协同", "wireless:无线投屏",
                "connect_computer:连接电脑", "mictoggle:麦克风访问", "cameratoggle:相机访问",
                "record:录音", "data_switch:切换数据卡", "sps_mode:超级省电", "direct_charge:直驱供电",
                "carsickness:晕车缓解", "double_frame_rate:插帧", "video_super:视频增强", "hdr:HDR",
                "smart_light:智慧亮度", "motor_mode:骑行模式", "global_search:全局搜索"};
        for (String item:more) { String[] pair=item.split(":",2); names.put(pair[0],pair[1]); }
    }
    static final String PRESET = "1;music,0,4;wifi,8,2;cellular,10,2;offline,12,2;bluetooth,14,2;brightness,16,1;"
            + "portrait_mode,17,1;lower_power_mode,18,1;volume,19,1;flashlight,21,1;calculator,22,1;"
            + "location,24,1;screen_record,25,1;night_mode,26,1;camera,27,1";
    static ControlLayout connections() {
        ControlLayout layout = new ControlLayout();
        layout.items.addAll(java.util.List.of(new Slot("offline",0,4), new Slot("wifi",4,2,true),
                new Slot("vivo_share",6,2,true), new Slot("cellular",12,2,true), new Slot("bluetooth",14,2,true),
                new Slot("hotspot",20,4), new Slot("vpn",24,4)));
        return layout;
    }
    record Slot(String id, int cell, int w, boolean square) {
        Slot(String id, int cell, int w) { this(id,cell,w,false); }
        int x() { return cell % 4; }
        int y() { return cell / 4; }
        boolean connection() { return id.equals("connect_group"); }
        boolean available(boolean hasSource, boolean connectionReady) {
            return connection() ? connectionReady : hasSource || id.equals("vpn");
        }
        boolean slider() { return id.equals("brightness") || id.equals("volume"); }
        int h() { return square || connection() || slider() || id.equals("music") ? 2 : 1; }
        boolean valid() {
            return names.containsKey(id) && cell >= 0 && cell < ROWS*4 && x()+w <= 4 && y()+h() <= ROWS
                    && (connection() ? w==2 : slider() ? w==1 : id.equals("music") ? w==2 || w==4 : w==1 || w==2);
        }
        boolean hits(Slot other) {
            return x()<other.x()+other.w && other.x()<x()+w && y()<other.y()+other.h() && other.y()<y()+h();
        }
    }
    final ArrayList<Slot> items = new ArrayList<>();
    private boolean fits(Slot s) {
        if (!s.valid()) return false;
        for (Slot old:items) if (old.id.equals(s.id) || old.hits(s)) return false;
        return true;
    }
    Slot find(String id) {
        for (Slot s:items) if (s.id.equals(id)) return s;
        return null;
    }
    boolean add(String id, int width) {
        for (int i=0;i<ROWS*4;i++) {
            Slot s = new Slot(id,i,width);
            if (fits(s)) return items.add(s);
        }
        return false;
    }
    ControlLayout move(Slot old, int target, int width) {
        Slot next = new Slot(old.id,target,width);
        if (!next.valid() || !items.contains(old)) return null;
        ControlLayout copy = new ControlLayout();
        copy.items.add(next);
        ArrayList<Slot> displaced = new ArrayList<>();
        for (Slot s:items) if (!s.equals(old)) {
            if (next.hits(s)) displaced.add(s); else copy.items.add(s);
        }
        displaced.sort((a,b)->b.h()*b.w-a.h()*a.w);
        for (Slot s:displaced) {
            Slot swap = new Slot(s.id,old.cell,s.w);
            if (copy.fits(swap)) copy.items.add(swap);
            else if (!copy.add(s.id,s.w)) return null;
        }
        return copy;
    }
    String encode() {
        StringBuilder out = new StringBuilder("1");
        for (Slot s:items) out.append(';').append(s.id).append(',').append(s.cell).append(',').append(s.w);
        return out.toString();
    }
    static ControlLayout parse(String raw) {
        if (raw==null || raw.length()>1024 || !raw.startsWith("1;")) return null;
        ControlLayout result = new ControlLayout();
        try {
            for (String part:raw.substring(2).split(";",-1)) {
                String[] f=part.split(",",-1);
                if (f.length!=3) return null;
                Slot s=new Slot(f[0],Integer.parseInt(f[1]),Integer.parseInt(f[2]));
                if (!result.fits(s)) return null;
                result.items.add(s);
            }
        } catch (NumberFormatException invalid) { return null; }
        return result;
    }
}
