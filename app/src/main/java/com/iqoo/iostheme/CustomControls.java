package com.iqoo.iostheme;

import android.graphics.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import de.robv.android.xposed.XposedHelpers;

final class CustomControls extends FrameLayout {
    private static final ControlSymbol[] GROUP = {ControlSymbol.AIRPLANE, ControlSymbol.SHARE, ControlSymbol.WIFI,
            ControlSymbol.CELLULAR, ControlSymbol.BLUETOOTH, ControlSymbol.HOTSPOT, ControlSymbol.MORE};
    private final ControlLayout layout;
    private int rows, unavailable;
    private boolean connectionStyle;
    private final Runnable updateStates = new Runnable() {
        @Override public void run() {
            removeCallbacks(this);
            if (!isAttachedToWindow() || !isShown() || getWindowVisibility() != VISIBLE) return;
            for (int i=0; i<getChildCount(); i++) {
                if (getChildAt(i) instanceof Tile tile) tile.sampleState();
            }
            postDelayed(this, 300);
        }
    };

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        removeCallbacks(updateStates);
        if (visible) post(updateStates);
    }
    @Override protected void onDetachedFromWindow() {
        removeCallbacks(updateStates);
        super.onDetachedFromWindow();
    }
    Runnable openConnections;
    private float lastPull;
    private int pullRoom, contentHeight;
    int contentHeight() { return contentHeight; }
    void reservePull(int room) {
        if (pullRoom == room) return;
        pullRoom = room;
        forceLayout();
    }
    void styleConnections() {
        connectionStyle=true;
        setClipChildren(false);
        if (android.os.Build.VERSION.SDK_INT >= 29) setForceDarkAllowed(false);
    }
    void pullRows(float pull) {
        if (pull == lastPull) return;
        lastPull = pull;
        for (int i=0; i<getChildCount(); i++) {
            getChildAt(i).setTranslationY(PageMotion.rowPull(pull, layout.items.get(i).y(), rows));
        }
    }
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
        contentHeight = unit*rows;
        // Chrome clips this child to its measured bounds even when our own clipChildren is off.
        super.onMeasure(MeasureSpec.makeMeasureSpec(unit*4,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(contentHeight+pullRoom,MeasureSpec.EXACTLY));
    }
    void refreshTiles() { updateStates.run(); }
    private static void collect(ViewGroup grid,java.util.Map<String,View> out){
        Object raw=XposedHelpers.callMethod(grid,"getTileRecords");
        if(raw instanceof Iterable<?> records)for(Object r:records){Object t=XposedHelpers.getObjectField(r,"tile");Object view=XposedHelpers.getObjectField(r,"tileView");
            if(t!=null&&view instanceof View v){String id=String.valueOf(XposedHelpers.callMethod(t,"getTileSpec"));out.put(switch(id){case "light_seek_bar"->"brightness";case "volume_seek_bar"->"volume";default->id;},v);}}
    }
    private final class Tile extends FrameLayout {
        private android.graphics.drawable.Drawable originalIcon;
        private int state = -1;
        private String detail = "";
        final View source;final ControlLayout.Slot slot;final Paint p=new Paint(3);final Path path=new Path();
        Tile(ControlLayout.Slot s,View v,ControlCenter.ConnectionCard card){super(CustomControls.this.getContext());source=v;slot=s;
            if (connectionStyle && android.os.Build.VERSION.SDK_INT >= 29) setForceDarkAllowed(false);
            if((connectionStyle || s.connection()) && card!=null) attachMaterial(card);
            sampleState();
            setContentDescription(name());setFocusable(true);if (s.connection()) {
                setOnClickListener(w->{if(openConnections!=null)openConnections.run();});
                setOnLongClickListener(w->{performClick();return true;});
                return;
            }
            if (s.id().equals("vpn")) {
                setOnClickListener(w->{try{getContext().startActivity(new android.content.Intent(android.provider.Settings.ACTION_VPN_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));}catch(RuntimeException ignored){}});
                return;
            }
            setEnabled(source!=null);
            if(source==null)return;
            setOnClickListener(w -> {
                source.performClick();
                CustomControls.this.removeCallbacks(updateStates);
                CustomControls.this.postOnAnimation(updateStates);
            });
            setOnLongClickListener(w->source.performLongClick());
        }

        private PanelSurface surface;
        private Bitmap switchFace;
        private int faceColor;
        private ControlCenter.ConnectionCard connections;
        private void attachMaterial(ControlCenter.ConnectionCard card) {
            connections = card;
            surface = new PanelSurface();
            surface.bind(card, this);
            if (connectionStyle) surface.attachEffect(this);
        }
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b) {
            super.onLayout(changed,l,t,r,b);
            if (connectionStyle && surface != null) surface.resize(getHeight()*(slot.square()?.17f:.5f));
        }
        @Override protected void onConfigurationChanged(android.content.res.Configuration config) {
            super.onConfigurationChanged(config);
            if (surface != null) surface.readMaterial();
            requestLayout();
            invalidate();
        }
        private void drawCardBase(Canvas c,float w,float h,float radius) {
            if (surface == null) {
                surface = new PanelSurface();
                surface.bind(null, this);
            }
            surface.draw(c,p,w,h,radius);
        }
        String name(){return slot.id().equals("vpn")?"VPN":ControlLayout.names.get(slot.id());}
        @Override public boolean onTouchEvent(MotionEvent e){if(source==null||!slot.slider())return super.onTouchEvent(e);
            MotionEvent mapped=MotionEvent.obtain(e);Matrix m=new Matrix();m.setScale(source.getWidth()/(float)getWidth(),source.getHeight()/(float)getHeight());mapped.transform(m);try{return source.dispatchTouchEvent(mapped);}finally{mapped.recycle();}}
        private void sampleState() {
            if (slot.slider()) { invalidate(); return; }
            int next = 0;
            if (slot.connection()) {
                if (connections != null) for (int i=0; i<6; i++) {
                    if (ControlCenter.ConnectionCard.state(connections.source(i)) == 2) next |= 1 << i;
                }
                if (next != state) { state = next; invalidate(); }
                return;
            }
            String label = source == null ? "不可用" : "";
            try {
                if (slot.id().equals("vpn")) {
                    var cm = getContext().getSystemService(android.net.ConnectivityManager.class);
                    if (cm != null) {
                        next = 1;
                        for (var network : cm.getAllNetworks()) {
                            var caps = cm.getNetworkCapabilities(network);
                            if (caps != null && caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) {
                                next = 2;
                                break;
                            }
                        }
                        label = next == 2 ? "已连接" : "未连接";
                    }
                } else if (source != null) {
                    Object raw = XposedHelpers.getObjectField(source,"mQSTileState");
                    if (raw == null && state >= 0) return;
                    if (raw != null) {
                        next = XposedHelpers.getIntField(raw,"state");
                        Object secondary = XposedHelpers.getObjectField(raw,"secondaryLabel");
                        if (secondary instanceof CharSequence text) label = text.toString();
                    }
                }
            } catch (RuntimeException | LinkageError ignored) { if (state >= 0) return; }
            if (state == next && label.equals(detail)) return;
            state = next;
            detail = label;
            if (ControlSymbol.nativeIcon(slot.id())) {
                originalIcon = NativeTileIcons.load(source == null ? getContext() : source.getContext(), slot.id(), state == 2);
            }
            invalidate();
        }
        @Override protected void dispatchDraw(Canvas c){
            super.dispatchDraw(c);
            float h=getHeight(),w=getWidth(),u=Math.min(h,w);
            String detail = this.detail;
            if(source!=null&&slot.slider()&&source.getWidth()>0&&source.getHeight()>0){int save=c.save();c.scale(w/source.getWidth(),h/source.getHeight());source.draw(c);c.restoreToCount(save);return;}
            if(slot.connection()) { drawConnectionGroup(c,w,h); return; }
            boolean on=state==2;
            if(connectionStyle){drawConnection(c,w,h,on,state,detail);return;}int ink=on&&!slot.id().equals("vibrate_mode")&&!slot.id().equals("silent_mode")?0xff17171a:0xfff7f7fa;
            p.setStyle(Paint.Style.FILL);p.setColor(on && slot.id().equals("lower_power_mode") ? Color.WHITE : ink==0xff17171a ? 0xfff5f5f7 : 0x664f4f55);c.drawRoundRect(0,0,w,h,u/2,u/2,p);
            ControlSymbol glyph=switch(slot.id()){case "music"->ControlSymbol.MUSIC;case "brightness"->ControlSymbol.SUN;case "volume"->ControlSymbol.SPEAKER;default->ControlSymbol.forSpec(slot.id());};if(glyph!=null)glyph.paint(c,p,path,slot.w()==1?w/2:u/2,h/2,u*.46f,on?switch(slot.id()){case "wifi","bluetooth"->0xff3696ea;case "cellular"->0xff46b85e;case "offline"->0xffff8b37;default->ink;}:ink,on);
            if(glyph==null) {
                View icon=source==null?null:source.findViewById(android.R.id.icon);
                float cx=slot.w()==1?w/2:u/2;
                if (originalIcon != null) {
                    originalIcon.setBounds(Math.round(cx-u*.23f),Math.round(h*.27f),Math.round(cx+u*.23f),Math.round(h*.73f));
                    originalIcon.setTint(ink);
                    originalIcon.draw(c);
                } else if(icon instanceof ImageView image && image.getDrawable()!=null) {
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
            for(int i=0;i<GROUP.length;i++) {
                float x=w*(i<3 ? (i==1?.73f:.27f) : ((i-3)%2==0?.63f:.83f));
                float y=h*(i<3 ? (i==2?.73f:.27f) : (i<5?.63f:.83f));
                float side=unit*(i<3?.36f:.164f);
                boolean on=(state & (1 << i))!=0;
                if (!on && connections!=null) connections.drawOff(c,x,y,side);
                else {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(!on ? 0x40ededed : switch(i) {
                        case 0 -> 0xffff9336;
                        case 3,5 -> 0xff35b966;
                        default -> 0xff2984f7;
                    });
                    c.drawCircle(x,y,side/2,p);
                }
                GROUP[i].paint(c,p,path,x,y,side*.55f,Color.WHITE,on);
            }
        }
        // Bake the glyph and disc as one untinted foreground. The native effect stays behind it.
        private void drawSwitch(Canvas c,float x,float y,int size,boolean on) {
            if (size < 1) return;
            int fill = on ? Color.WHITE : connections != null ? connections.offColor() : 0x40ededed;
            if (switchFace == null || switchFace.getWidth() != size || faceColor != fill) {
                faceColor = fill;
                switchFace = Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
                switchFace.setDensity(Bitmap.DENSITY_NONE);
                Canvas face = new Canvas(switchFace);
                Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
                ink.setColor(fill);
                float r = size * .5f;
                face.drawCircle(r,r,r,ink);
                ControlSymbol glyph = ControlSymbol.forSpec(slot.id());
                if (glyph != null) glyph.paint(face,ink,path,r,r,size*.586f,on ? Color.BLACK : Color.WHITE,on);
            }
            c.drawBitmap(switchFace, Math.round(x-size*.5f), Math.round(y-size*.5f), null);
        }
        private void drawConnection(Canvas c,float w,float h,boolean on,int state,String detail){
            boolean square=slot.square();float u=square?h*.5f:h;
            float radius=square?u*.34f:h*.5f;
            drawCardBase(c,w,h,radius);
            float cx=u*.53f,cy=square?u*.49f:h*.5f;
            drawSwitch(c,cx,cy,Math.round(u*.58f),on);
            float x=square?u*.23f:u*.96f,y=square?h-u*.48f:h*.46f;
            p.setStyle(Paint.Style.FILL);p.setTypeface(Typeface.create("sans-serif-medium",0));p.setColor(Color.WHITE);p.setTextSize(u*.2f);
            c.drawText(name(),x,y,p);
            p.setTypeface(Typeface.DEFAULT);p.setColor(0xcaffffff);p.setTextSize(u*.17f);
            String text=detail.trim().isEmpty()?(state==0?"不可用":on?"打开":"关闭"):detail;
            c.drawText(TextUtils.ellipsize(text,new android.text.TextPaint(p),Math.max(0,w-x-u*.15f),TextUtils.TruncateAt.END).toString(),x,y+u*.23f,p);
        }
    }
}
