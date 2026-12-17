package com.iqoo.iostheme;

public final class PanelGeometryCheck {
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
    private static void near(float a, float b, String label) {
        check(Math.abs(a-b) < .01f, label);
    }
    public static void main(String[] args) {
        for (int h : new int[]{40, 56, 70, 84}) {
            for (float dy : new float[]{h*.8f, h, h*1.2f}) {
                float top = h*6.3f;
                var a = HeaderRows.place(true,false,dy,h,top);
                var b = HeaderRows.place(true,true,dy,h,top);
                near(a.anchor(), b.anchor(), "battery moved on SIM change");
                near(a.firstNet(), dy+b.secondNet(), "data row changed");
                near(b.firstNet(), dy+a.secondNet(), "other SIM changed");
                for (var r : new HeaderRows[]{a,b}) {
                    near(r.firstNet()+r.wifi(),0,"Wi-Fi not on battery line");
                    float gap = Math.abs(r.firstNet()-dy-r.secondNet());
                    check(gap >= h*.75f && r.anchor()+gap+h < top, "header collision");
                }
                var single = HeaderRows.place(false,false,dy,h,top);
                near(single.firstNet(),0,"single SIM moved");
                near(single.secondNet(),0,"stale second SIM translation");
            }
        }
        var layout = ControlLayout.connections();
        int rows = layout.items.stream().mapToInt(s -> s.y()+s.h()).max().orElseThrow();
        check(layout.items.size()==7, "connection controls missing");
        for (float limit : new float[]{13,45,88,308}) {
            float held = PageMotion.stretch(500,0,limit);
            for (int frame=0;frame<=120;frame++) {
                float pull = held*(1-PageMotion.spring(frame/120f));
                for (var s : layout.items) {
                    float offset = PageMotion.rowPull(pull,s.y(),rows);
                    if (frame==120) near(offset,0,"residual offset");
                    if (pull>=0) near(PageMotion.rowPull(PageMotion.stretch(0,pull,limit),s.y(),rows),offset,"regrab jump");
                    for (var other : layout.items) {
                        float next = PageMotion.rowPull(pull,other.y(),rows);
                        if (s.y()==other.y()) near(next,offset,"uneven pair");
                        if (other.y()==s.y()+s.h()) {
                            if (frame==0) check(next>offset,"rows failed to separate");
                            check(next+limit*.1f>offset,"overshoot collision");
                        }
                    }
                }
            }
        }
        System.out.println("PASS: SIM swap, header spacing, seven controls, pull, re-grab and return");
    }
}
