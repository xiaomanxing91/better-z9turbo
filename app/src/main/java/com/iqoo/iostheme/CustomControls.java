package com.iqoo.iostheme;

import android.graphics.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import de.robv.android.xposed.XposedHelpers;

final class CustomControls extends FrameLayout {
    private int connectionDiameter;
    private final ControlLayout layout;
    private int rows, unavailable;
    private boolean connectionStyle;
    private final Runnable updateStates = new Runnable() {
        @Override public void run() {
            removeCallbacks(this);
            if (!isAttachedToWindow() || !isShown() || getWindowVisibility() != VISIBLE) return;
            for (int i=0; i<getChildCount(); i++) {
                if (getChildAt(i) instanceof Tile tile) tile.sampleState();
                else if (getChildAt(i) instanceof NativeMedia media) media.invalidate();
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
    boolean hitsTile(float x, float y) {
        for (int i=0; i<getChildCount(); i++) {
            if (ControlPages.hit(getChildAt(i),x,y,false)) return true;
        }
        return false;
    }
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
    boolean lostSource() {
        for (int i = 0; i < getChildCount(); i++) {
            if (getChildAt(i) instanceof Tile tile && tile.source != null && !tile.source.isAttachedToWindow())
                return true;
        }
        return false;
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
        boolean connectionReady = card != null && card.ready();
        for(var s:layout.items){
            View source=sources.get(s.id());View v;
            if (source==null && card!=null && !s.slider() && !s.connection()
                    && !s.id().equals("music") && !s.id().equals("vpn")) source=card.layoutSource(s.id());
            if(s.id().equals("music")&&media!=null){
                bound++; v = new NativeMedia(media);
            }else{
                if (source != null && !source.isAttachedToWindow()) source = null;
                boolean available = s.available(source != null, connectionReady);
                if (available) bound++; else unavailable++;
                v=new Tile(s,source,card,available);
            }
            var p = new FrameLayout.LayoutParams(s.w()*unit-2*gap, s.h()*unit-2*gap);
            p.leftMargin=s.x()*unit+gap; p.topMargin=s.y()*unit+gap; addView(v,p);
        }
        return bound>0;
    }
    @Override protected void onMeasure(int width, int height) {
        int unit=Math.min(MeasureSpec.getSize(width)/4,MeasureSpec.getSize(height)/Math.max(1,rows));
        int gap=Math.max(1,unit/14);
        connectionDiameter = Math.round((unit - 2 * gap) * .58f);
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
    void refreshFaces() {
        for (int i=0; i<getChildCount(); i++) getChildAt(i).invalidate();
    }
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
        Tile(ControlLayout.Slot s,View v,ControlCenter.ConnectionCard card,boolean available){super(CustomControls.this.getContext());source=v;slot=s;
            if (android.os.Build.VERSION.SDK_INT >= 29) setForceDarkAllowed(false);
            if (!s.slider()) attachMaterial(card);
            sampleState();
            setContentDescription(name());
            setEnabled(available);
            setFocusable(available);
            if (!available) return;
            if (s.connection()) {
                setOnClickListener(w->{if(openConnections!=null)openConnections.run();});
                setOnLongClickListener(w->{performClick();return true;});
                return;
            }
            if (s.id().equals("vpn")) {
                setOnClickListener(w->{try{getContext().startActivity(new android.content.Intent(android.provider.Settings.ACTION_VPN_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));}catch(RuntimeException ignored){}});
                return;
            }
            setOnClickListener(w -> {
                source.performClick();
                CustomControls.this.removeCallbacks(updateStates);
                CustomControls.this.postOnAnimation(updateStates);
            });
            setOnLongClickListener(w->source.performLongClick());
        }

        private PanelSurface surface;
        private ConnectionSurface connectionSurface;
        private ControlCenter.ConnectionCard connections;
        private void attachMaterial(ControlCenter.ConnectionCard card) {
            connections = card;
            if (connectionStyle) {
                connectionSurface = ConnectionSurface.attach(this, card, slot.square());
                if (connectionSurface != null) return;
            }
            surface = new PanelSurface();
            surface.bind(card, this, connectionStyle && !slot.square());
            if (connectionStyle || slot.connection() || source == null) surface.attachEffect(this);
        }
        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (connectionSurface != null) connectionSurface.onAttached();
            if (surface != null) {
                surface.readMaterial();
                requestLayout();
            }
        }
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b) {
            super.onLayout(changed,l,t,r,b);
            if (connectionSurface != null) connectionSurface.resize();
            if (surface != null) surface.resize(cardRadius(getHeight()));
        }
        private float cardRadius(float height) { return height * (slot.square() || slot.connection() ? .24f : .5f); }
        @Override protected void onConfigurationChanged(android.content.res.Configuration config) {
            super.onConfigurationChanged(config);
            if (connectionSurface != null) connectionSurface.updateMaterial();
            if (surface != null) surface.readMaterial();
            requestLayout();
            invalidate();
        }
        private void drawCardBase(Canvas c,float w,float h,float radius) {
            if (connectionSurface != null) return;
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
                if (slot.id().equals("wifi")) {
                    String ssid = wifiName();
                    if (!ssid.isEmpty() && next != 0) {
                        next = 2;
                        label = ssid;
                    }
                } else if (slot.id().equals("bluetooth") && next != 0) {
                    String device = bluetoothName();
                    if (!device.isEmpty()) label = device;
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
        private String wifiName() {
            try {
                var manager = getContext().getApplicationContext()
                        .getSystemService(android.net.wifi.WifiManager.class);
                if (manager == null || manager.getConnectionInfo() == null) return "";
                String ssid = manager.getConnectionInfo().getSSID();
                if (ssid == null || ssid.isEmpty() || "<unknown ssid>".equalsIgnoreCase(ssid)) return "";
                if (ssid.length() > 1 && ssid.charAt(0) == '"' && ssid.charAt(ssid.length() - 1) == '"')
                    ssid = ssid.substring(1, ssid.length() - 1);
                return ssid;
            } catch (RuntimeException ignored) { return ""; }
        }
        private String bluetoothName() {
            try {
                var adapter = android.bluetooth.BluetoothAdapter.getDefaultAdapter();
                if (adapter == null || !adapter.isEnabled()) return "";
                for (var device : adapter.getBondedDevices()) {
                    String name = device.getName();
                    if (name == null || name.isBlank()) continue;
                    int battery = -1;
                    try {
                        if (android.os.Build.VERSION.SDK_INT >= 33) {
                            Object value = device.getClass().getMethod("getBatteryLevel").invoke(device);
                            if (value instanceof Integer level) battery = level;
                        }
                    } catch (RuntimeException ignored) { }
                    catch (ReflectiveOperationException ignored) { }
                    return battery >= 0 ? name + " " + battery + "%" : name;
                }
            } catch (RuntimeException ignored) { }
            return "";
        }
        @Override protected void dispatchDraw(Canvas c){
            super.dispatchDraw(c);
            float h=getHeight(),w=getWidth(),u=Math.min(h,w);
            String detail = this.detail;
            if(source!=null&&slot.slider()&&source.getWidth()>0&&source.getHeight()>0){int save=c.save();c.scale(w/source.getWidth(),h/source.getHeight());source.draw(c);c.restoreToCount(save);return;}
            if(slot.connection()) { drawConnectionGroup(c,w,h); return; }
            boolean on=state==2;
            if(connectionStyle){drawConnection(c,w,h,on,state,detail);return;}
            boolean nativeTile = drawNativeBackground(c, w, h);
            if (!nativeTile) drawCardBase(c,w,h,h*.5f);
            int ink = nativeTile ? ControlCenter.tileInk(source, on) : Color.WHITE;
            ControlSymbol glyph = ControlSymbol.forSpec(slot.id());
            if (glyph != null) {
                float cx = slot.w()==1 ? w/2 : u/2;
                if (nativeTile && ControlCenter.connectionBackground(source)) {
                    ink = Color.WHITE;
                    ConnectionFace.icon(c, glyph, cx, h/2, u*.46f, 255);
                } else glyph.paint(c,p,path,cx,h/2,u*.46f,ink,on);
            }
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
        private boolean drawNativeBackground(Canvas c, float w, float h) {
            ImageView bg = ControlCenter.ConnectionCard.background(source);
            if (bg == null || bg.getWidth() <= 0 || bg.getHeight() <= 0) return false;
            int save = c.save();
            try {
                if (slot.w() == 1) {
                    c.scale(w/bg.getWidth(), h/bg.getHeight());
                    bg.draw(c);
                } else {
                    // Extend the middle of the system surface without stretching its end caps.
                    float sx = h/bg.getWidth(), sy = h/bg.getHeight(), half = h/2;
                    for (int i=0; i<3; i++) {
                        int part = c.save();
                        float from = i==0 ? 0 : i==1 ? half : w-half;
                        float to = i==0 ? half : i==1 ? w-half : w;
                        c.clipRect(from,0,to,h);
                        if (i==1) {
                            c.translate(half,0); c.scale(w-h,sy); c.translate(.5f-bg.getWidth()/2f,0);
                        } else { c.translate(i==0 ? 0 : w-h,0); c.scale(sx,sy); }
                        bg.draw(c);
                        c.restoreToCount(part);
                    }
                }
                return true;
            } finally { c.restoreToCount(save); }
        }
        private void drawConnectionGroup(Canvas c,float w,float h){
            float unit=Math.min(w,h);
            drawCardBase(c,w,h,cardRadius(h));
            for(int i=0;i<ConnectionFace.GROUP.length;i++) {
                float x=w*(i<3 ? (i==1?.73f:.27f) : ((i-3)%2==0?.63f:.83f));
                float y=h*(i<3 ? (i==2?.73f:.27f) : (i<5?.63f:.83f));
                float side=unit*(i<3?.36f:.164f);
                boolean on=(state & (1 << i))!=0;
                ConnectionFace.draw(c,p,x,y,side,ConnectionFace.GROUP[i],on,i<3?.46f:.55f);
            }
        }
        private void drawConnection(Canvas c,float w,float h,boolean on,int state,String detail){
            boolean square=slot.square();float u=square?h*.5f:h;
            drawCardBase(c,w,h,cardRadius(h));
            float cx=connectionDiameter*.92f,cy=square?cx:h*.5f;
            ControlSymbol glyph = ControlSymbol.forSpec(slot.id());
            if (glyph != null) ConnectionFace.draw(c,p,cx,cy,connectionDiameter,glyph,on,.55f);
            float x=square?u*.23f:u*.96f,y=square?h-u*.48f:h*.46f;
            p.setStyle(Paint.Style.FILL);p.setTypeface(Typeface.create("sans-serif-medium",0));p.setColor(Color.WHITE);p.setTextSize(u*.2f);
            c.drawText(name(),x,y,p);
            p.setTypeface(Typeface.DEFAULT);p.setColor(0xcaffffff);p.setTextSize(u*.17f);
            String text=detail.trim().isEmpty()?(state==0?"不可用":on?"打开":"关闭"):detail;
            c.drawText(TextUtils.ellipsize(text,new android.text.TextPaint(p),Math.max(0,w-x-u*.15f),TextUtils.TruncateAt.END).toString(),x,y+u*.23f,p);
        }
    }
}
