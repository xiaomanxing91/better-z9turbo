package com.iqoo.iostheme;

import android.graphics.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import de.robv.android.xposed.XposedHelpers;

final class CustomControls extends FrameLayout {
    private final ControlLayout layout;
    private int rows, unavailable;
    boolean hasUnavailable() { return unavailable > 0; }
    int rows() { return rows; }
    CustomControls(android.content.Context context, ControlLayout layout) {
        super(context); this.layout=layout;
    }
    boolean populate(ViewGroup fixed, ControlCenter.ConnectionCard card, View media, int width, int height) {
        if(getChildCount()>0)return true;
        rows=0;for(var s:layout.items)rows=Math.max(rows,s.y()+s.h());
        int unit=Math.min(width/4,height/rows);if(unit<1)return false;
        java.util.Map<String,View> sources=new java.util.HashMap<>();
        collect(fixed,sources);
        if(fixed.getParent() instanceof ViewGroup parent)for(int i=0;i<parent.getChildCount();i++){
            View child=parent.getChildAt(i);if(child!=fixed&&child instanceof ViewGroup g&&ControlCenter.liveGrid(g))collect(g,sources);
        }
        if(card!=null&&card.arranged){sources.put("wifi",card.wifiTile);sources.put("offline",card.plane.getChildAt(0));sources.put("cellular",card.data.getChildAt(0));
            for(int i=0;i<3;i++)if(card.extras[i]!=null)sources.put(new String[]{"vivo_share","bluetooth","hotspot"}[i],card.extras[i].getChildAt(0));}
        int gap=Math.max(1,unit/14); int bound=0;
        for(var s:layout.items){
            View source=sources.get(s.id());View v;
            if(s.id().equals("music")&&media!=null){
                bound++; MusicPage music=new MusicPage(getContext());music.compact();music.show(media);v=music;
            }else{
                if(source==null) unavailable++; else bound++;
                v=new Tile(s,source);
            }
            var p = new FrameLayout.LayoutParams(s.w()*unit-2*gap, s.h()*unit-2*gap);
            p.leftMargin=s.x()*unit+gap; p.topMargin=s.y()*unit+gap; addView(v,p);
        }
        return bound>0;
    }
    @Override protected void onMeasure(int width, int height) {
        int unit=Math.min(MeasureSpec.getSize(width)/4,MeasureSpec.getSize(height)/Math.max(1,rows));
        int gap=Math.max(1,unit/14);
        for(int i=0;i<getChildCount();i++) {
            var s=layout.items.get(i);var p=(FrameLayout.LayoutParams)getChildAt(i).getLayoutParams();
            p.width=Math.max(0,s.w()*unit-2*gap);p.height=Math.max(0,s.h()*unit-2*gap);
            p.leftMargin=s.x()*unit+gap;p.topMargin=s.y()*unit+gap;
        }
        super.onMeasure(MeasureSpec.makeMeasureSpec(unit*4,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(unit*rows,MeasureSpec.EXACTLY));
    }
    void refreshTiles() { for(int i=0;i<getChildCount();i++) getChildAt(i).invalidate(); }
    private static void collect(ViewGroup grid,java.util.Map<String,View> out){
        Object raw=XposedHelpers.callMethod(grid,"getTileRecords");
        if(raw instanceof Iterable<?> records)for(Object r:records){Object t=XposedHelpers.getObjectField(r,"tile");Object view=XposedHelpers.getObjectField(r,"tileView");
            if(t!=null&&view instanceof View v){String id=String.valueOf(XposedHelpers.callMethod(t,"getTileSpec"));out.put(switch(id){case "light_seek_bar"->"brightness";case "volume_seek_bar"->"volume";default->id;},v);}}
    }
    private final class Tile extends View {
        final View source;final ControlLayout.Slot slot;final Paint p=new Paint(3);final Path path=new Path();
        Tile(ControlLayout.Slot s,View v){super(CustomControls.this.getContext());source=v;slot=s;setContentDescription(ControlLayout.names.get(s.id()));setFocusable(true);setEnabled(source!=null);if(source==null)return;setOnClickListener(w->source.performClick());setOnLongClickListener(w->source.performLongClick());}
        @Override public boolean onTouchEvent(MotionEvent e){if(source==null||!slot.slider())return super.onTouchEvent(e);
            MotionEvent mapped=MotionEvent.obtain(e);Matrix m=new Matrix();m.setScale(source.getWidth()/(float)getWidth(),source.getHeight()/(float)getHeight());mapped.transform(m);try{return source.dispatchTouchEvent(mapped);}finally{mapped.recycle();}}
        @Override protected void onDraw(Canvas c){
            if(source!=null&&isShown()) postInvalidateDelayed(250);
            float h=getHeight(),w=getWidth(),u=Math.min(h,w);int state=0;String detail=source==null?"不可用":"";
            try{Object s=source==null?null:XposedHelpers.getObjectField(source,"mQSTileState");if(s!=null){state=XposedHelpers.getIntField(s,"state");Object secondary=XposedHelpers.getObjectField(s,"secondaryLabel");if(secondary instanceof CharSequence t)detail=t.toString();}}catch(RuntimeException ignored){}
            if(source!=null&&slot.slider()&&source.getWidth()>0&&source.getHeight()>0){int save=c.save();c.scale(w/source.getWidth(),h/source.getHeight());source.draw(c);c.restoreToCount(save);return;}
            boolean on=state==2;int ink=on?0xff17171a:0xfff7f7fa;
            p.setStyle(Paint.Style.FILL);p.setColor(on?0xfff5f5f7:0x664f4f55);c.drawRoundRect(0,0,w,h,u/2,u/2,p);
            ControlSymbol glyph=switch(slot.id()){case "music"->ControlSymbol.MUSIC;case "brightness"->ControlSymbol.SUN;case "volume"->ControlSymbol.SPEAKER;default->ControlSymbol.forSpec(slot.id());};if(glyph!=null)glyph.paint(c,p,path,slot.w()==1?w/2:u/2,h/2,u*.46f,on?switch(slot.id()){case "wifi","bluetooth"->0xff3696ea;case "cellular"->0xff46b85e;case "offline"->0xffff8b37;default->ink;}:ink,on);
            if(slot.w()>1){float x=u*.87f;p.setStyle(Paint.Style.FILL);p.setColor(ink);p.setTextSize(u*.18f);String name=ControlLayout.names.get(slot.id());c.drawText(name,x,h*.46f,p);p.setAlpha(161);p.setTextSize(u*.16f);if(detail.trim().isEmpty()&&state!=0)detail=on?"打开":"关闭";c.drawText(TextUtils.ellipsize(detail,new android.text.TextPaint(p),Math.max(0,w-x-u*.14f),TextUtils.TruncateAt.END).toString(),x,h*.68f,p);}
        }
    }
}
