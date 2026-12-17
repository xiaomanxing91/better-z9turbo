package com.iqoo.iostheme;

public final class PanelGeometryCheck {
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
    private static void near(float a, float b, String label) {
        check(Math.abs(a-b) < .01f, label);
    }
    public static void main(String[] args) {
        for (int hz : new int[]{60,90,120,144}) {
            float prevX = 23, prevY = 19;
            float[] path = new float[hz+1];
            for (int i=0; i<=hz; i++) {
                float t = i/(float)hz;
                float travel = PageMotion.arrive(t,.10f);
                float x = 23*PageMotion.signalArc(travel);
                float y = 19+65*PageMotion.batteryTravel(t);
                float label = PageMotion.pop(t,.24f), status = PageMotion.pop(t,.34f);
                check(Math.abs(x-prevX)<4 && Math.abs(y-prevY)<5,"header discontinuity");
                check(label>=0 && label<=1.04f && status>=0 && status<=1.04f,"pop overshoot");
                if (t>.25f && t<.34f) check(label>0 && status==0,"reveal order");
                if (PageMotion.actionReveal(t)>0) check(y - 41 > 7+19*PageMotion.actionScale(t),"power overlaps battery");
                path[i] = x;
                prevX=x; prevY=y;
            }
            near(prevX,0,"signal not seated"); near(prevY,84,"battery not seated");
            for(int i=hz;i>=0;i--) near(23*PageMotion.signalArc(PageMotion.arrive(i/(float)hz,.10f)),path[i],"reverse jump");
        }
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
        for(int viewport : new int[]{790,820,940,1032}) {
            int content=784, reserve=141;
            float limit = PageMotion.pullRoom(viewport,content,reserve);
            float pull = PageMotion.stretch(2000,0,limit);
            check(PageMotion.headerPull(pull)>0 && PageMotion.headerPull(pull)<PageMotion.rowPull(pull,0,rows),"header left behind");
            float bottom = content+PageMotion.rowPull(pull,rows-1,rows);
            check(bottom<=viewport && bottom<=content+reserve,"last tile clipped");
        }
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
