package com.iqoo.iostheme;

import android.graphics.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import de.robv.android.xposed.XposedHelpers;

final class CustomControls extends FrameLayout {
    private final ControlLayout layout;
    private int rows, unavailable;
    private boolean connectionStyle;
    Runnable openConnections;
    void styleConnections() { connectionStyle=true; }
    boolean hasUnavailable() { return unavailable > 0; }
    MusicPage musicCard() {
        for (int i=0;i<getChildCount();i++) if (getChildAt(i) instanceof MusicPage card) return card;
        return null;
    }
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
            if (source==null && card!=null && !s.slider() && !s.connection()
                    && !s.id().equals("music") && !s.id().equals("vpn")) source=card.layoutSource(s.id());
            if(s.id().equals("music")&&media!=null){
                bound++; MusicPage music=new MusicPage(getContext());music.compact();music.show(media);v=music;
            }else{
                if(source==null && !s.connection() && !s.id().equals("vpn")) unavailable++; else bound++;
                v=new Tile(s,source,card);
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
    private final class Tile extends FrameLayout {
        private View material;
        final View source;final ControlLayout.Slot slot;final Paint p=new Paint(3);final Path path=new Path();
        private boolean usingBlur;
        private int cardTint = 0x26ebebeb;
        Tile(ControlLayout.Slot s,View v,ControlCenter.ConnectionCard card){super(CustomControls.this.getContext());source=v;slot=s;
            if((connectionStyle || s.connection()) && card!=null) attachMaterial(card);
            setContentDescription(name());setFocusable(true);if (s.connection()) {
                setOnClickListener(w->{if(openConnections!=null)openConnections.run();});
                setOnLongClickListener(w->{performClick();return true;});
                return;
            }
            if (s.id().equals("vpn")) {
                setOnClickListener(w->{try{getContext().startActivity(new android.content.Intent(android.provider.Settings.ACTION_VPN_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));}catch(RuntimeException ignored){}});
                return;
            }
            setEnabled(source!=null);if(source==null)return;setOnClickListener(w->source.performClick());setOnLongClickListener(w->source.performLongClick());}
        private void attachMaterial(ControlCenter.ConnectionCard card) {
            // The card background wraps root_view. Its descendants are individual
            // switches whose material can change when Wi-Fi or mobile data toggles.
            View sample = card.root.getParent() instanceof View parent ? parent : card.card;
            try {
                var res = sample.getResources();
                int id = res.getIdentifier("vivo_qs_tile_inactive", "color", "com.vivo.systemuiplugin");
                if (id != 0) cardTint = res.getColor(id, sample.getContext().getTheme());
            } catch (RuntimeException ignored) {}
            if (!sample.getClass().getName().equals("com.vivo.systemuiplugin.systemui.qs.ui.VivoEffectFrameLayout")) return;
            try {
                Object helper=XposedHelpers.callMethod(sample,"getMEffectHelper");
                Object light=XposedHelpers.getObjectField(helper,"mMaterialParamsLight");
                Object dark=XposedHelpers.getObjectField(helper,"mMaterialParamsDark");
                View surface=(View)XposedHelpers.newInstance(sample.getClass(),sample.getContext());
                if(light!=null&&dark!=null)XposedHelpers.callMethod(surface,"setLightAndDarkMaterialParam",light,dark);
                else {
                    Object current=XposedHelpers.getObjectField(helper,"mMaterialParams");
                    if(current==null)return;
                    XposedHelpers.callMethod(surface,"setMaterialParam",current);
                }
                surface.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
                addView(surface,new FrameLayout.LayoutParams(-1,-1));
                material=surface;
            }catch(RuntimeException|LinkageError|XposedHelpers.InvocationTargetError ignored){}
        }
        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (material != null) post(this::refreshMaterial);
        }
        @Override protected void onConfigurationChanged(android.content.res.Configuration config) {
            super.onConfigurationChanged(config);
            if (material != null) post(this::refreshMaterial);
        }
        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
            super.onSizeChanged(w,h,oldW,oldH);
            refreshMaterial();
        }
        private void refreshMaterial() {
            int w=getWidth(), h=getHeight();
            if(material==null || !material.isAttachedToWindow() || w<=0 || h<=0)return;
            try {
                float r=slot.connection()?Math.min(w,h)*.24f:slot.square()?h*.17f:h*.5f;
                XposedHelpers.callMethod(material,"setCustomRadius",r,r);
                XposedHelpers.callMethod(material,"refreshBlur",true);
                usingBlur=Boolean.TRUE.equals(XposedHelpers.callMethod(material,"supportBlur"));
            }catch(RuntimeException|LinkageError|XposedHelpers.InvocationTargetError ignored){usingBlur=false;}
            material.setVisibility(usingBlur ? VISIBLE : INVISIBLE);
            invalidate();
        }
        private void drawCardBase(Canvas c,float w,float h,float radius) {
            p.setStyle(Paint.Style.FILL);
            if (usingBlur) return;
            p.setColor(cardTint);
            c.drawRoundRect(0,0,w,h,radius,radius,p);
        }
        String name(){return slot.id().equals("vpn")?"VPN":ControlLayout.names.get(slot.id());}
        @Override public boolean onTouchEvent(MotionEvent e){if(source==null||!slot.slider())return super.onTouchEvent(e);
            MotionEvent mapped=MotionEvent.obtain(e);Matrix m=new Matrix();m.setScale(source.getWidth()/(float)getWidth(),source.getHeight()/(float)getHeight());mapped.transform(m);try{return source.dispatchTouchEvent(mapped);}finally{mapped.recycle();}}
        @Override protected void dispatchDraw(Canvas c){
            super.dispatchDraw(c);
            if((source!=null||slot.id().equals("vpn"))&&isShown()) postInvalidateDelayed(250);
            float h=getHeight(),w=getWidth(),u=Math.min(h,w);int state=0;String detail=source==null?"不可用":"";
            try{Object s=source==null?null:XposedHelpers.getObjectField(source,"mQSTileState");if(s!=null){state=XposedHelpers.getIntField(s,"state");Object secondary=XposedHelpers.getObjectField(s,"secondaryLabel");if(secondary instanceof CharSequence t)detail=t.toString();}}catch(RuntimeException ignored){}
            if(source!=null&&slot.slider()&&source.getWidth()>0&&source.getHeight()>0){int save=c.save();c.scale(w/source.getWidth(),h/source.getHeight());source.draw(c);c.restoreToCount(save);return;}
            if(slot.id().equals("vpn")) {
                detail="不可用";
                try {
                    var cm=getContext().getSystemService(android.net.ConnectivityManager.class);
                    if(cm!=null) {
                        state=1;
                        for(var network:cm.getAllNetworks()) {
                            var caps=cm.getNetworkCapabilities(network);
                            if(caps!=null&&caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)){state=2;break;}
                        }
                        detail=state==2?"已连接":"未连接";
                    }
                }catch(RuntimeException ignored){}
            }
            if(slot.connection()) { drawConnectionGroup(c,w,h); return; }
            boolean on=state==2;
            if(connectionStyle){drawConnection(c,w,h,on,state,detail);return;}int ink=on&&!slot.id().equals("vibrate_mode")&&!slot.id().equals("silent_mode")?0xff17171a:0xfff7f7fa;
            p.setStyle(Paint.Style.FILL);p.setColor(on&&!slot.id().equals("vibrate_mode")&&!slot.id().equals("silent_mode")?0xfff5f5f7:0x664f4f55);c.drawRoundRect(0,0,w,h,u/2,u/2,p);
            ControlSymbol glyph=switch(slot.id()){case "music"->ControlSymbol.MUSIC;case "brightness"->ControlSymbol.SUN;case "volume"->ControlSymbol.SPEAKER;default->ControlSymbol.forSpec(slot.id());};if(glyph!=null)glyph.paint(c,p,path,slot.w()==1?w/2:u/2,h/2,u*.46f,on?switch(slot.id()){case "wifi","bluetooth"->0xff3696ea;case "cellular"->0xff46b85e;case "offline"->0xffff8b37;default->ink;}:ink,on);
            if(glyph==null) {
                View icon=source==null?null:source.findViewById(android.R.id.icon);
                float cx=slot.w()==1?w/2:u/2;
                if(icon instanceof ImageView image && image.getDrawable()!=null) {
                    var drawable=image.getDrawable(); Rect old=new Rect(drawable.getBounds());
                    int save=c.save();c.translate(cx-u*.23f,h*.27f);
                    try { drawable.setBounds(0,0,(int)(u*.46f),(int)(u*.46f)); drawable.draw(c); }
                    finally { drawable.setBounds(old);c.restoreToCount(save); }
                } else {
                    p.setColor(ink);p.setTextSize(u*.24f);c.drawText(name().substring(0,1),cx-u*.12f,h*.59f,p);
                }
            }
            if(slot.w()>1){float x=u*.87f;p.setStyle(Paint.Style.FILL);p.setColor(ink);p.setTextSize(u*.18f);String name=ControlLayout.names.get(slot.id());c.drawText(name,x,h*.46f,p);p.setAlpha(161);p.setTextSize(u*.16f);if(detail.trim().isEmpty()&&state!=0)detail=on?"打开":"关闭";c.drawText(TextUtils.ellipsize(detail,new android.text.TextPaint(p),Math.max(0,w-x-u*.14f),TextUtils.TruncateAt.END).toString(),x,h*.68f,p);}
        }
        private void drawConnectionGroup(Canvas c,float w,float h){
            float unit=Math.min(w,h);
            drawCardBase(c,w,h,unit*.24f);
            ControlSymbol[] symbols={ControlSymbol.AIRPLANE,ControlSymbol.SHARE,ControlSymbol.WIFI,ControlSymbol.MORE};
            for(int i=0;i<symbols.length;i++) {
                float x=w*(i%2==0?.27f:.73f),y=h*(i<2?.27f:.73f);
                p.setStyle(Paint.Style.FILL);p.setColor(0xc976808e);c.drawCircle(x,y,unit*.18f,p);
                symbols[i].paint(c,p,path,x,y,unit*.20f,Color.WHITE,false);
            }
        }
        private void drawConnection(Canvas c,float w,float h,boolean on,int state,String detail){
            boolean square=slot.square();float u=square?h*.5f:h;
            float radius=square?u*.34f:h*.5f;
            drawCardBase(c,w,h,radius);
            float cx=u*.53f,cy=square?u*.49f:h*.5f;
            p.setColor(on?0xffedf1f7:0xc976808e);
            c.drawCircle(cx,cy,u*.29f,p);
            ControlSymbol glyph=ControlSymbol.forSpec(slot.id());
            if(glyph!=null)glyph.paint(c,p,path,cx,cy,u*.34f,on?switch(slot.id()){
                case "wifi","bluetooth","vivo_share"->0xff1256a5;
                case "cellular","hotspot"->0xff196b3b;
                case "offline"->0xffa64315;
                default->0xff365696;
            }:state==0?0xffeff1f5:Color.WHITE,on);
            float x=square?u*.23f:u*.96f,y=square?h-u*.48f:h*.46f;
            p.setStyle(Paint.Style.FILL);p.setTypeface(Typeface.create("sans-serif-medium",0));p.setColor(Color.WHITE);p.setTextSize(u*.2f);
            c.drawText(name(),x,y,p);
            p.setTypeface(Typeface.DEFAULT);p.setColor(0xcaffffff);p.setTextSize(u*.17f);
            String text=detail.trim().isEmpty()?(state==0?"不可用":on?"打开":"关闭"):detail;
            c.drawText(TextUtils.ellipsize(text,new android.text.TextPaint(p),Math.max(0,w-x-u*.15f),TextUtils.TruncateAt.END).toString(),x,y+u*.23f,p);
        }
    }
}
