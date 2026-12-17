package com.iqoo.iostheme;

import android.app.AlertDialog;
import android.graphics.*;
import android.view.*;
import android.widget.*;

final class LayoutEditor extends View {
    private ControlLayout layout, candidate;
    private ControlLayout.Slot picked;
    private String selected;
    private float dx, dy;
    private boolean resize;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final java.util.Map<String,android.graphics.drawable.Drawable> originals = new java.util.HashMap<>();
    private LayoutEditor(MainActivity a, ControlLayout value) {
        super(a); layout=value;
        for (String id : ControlLayout.names.keySet()) if (ControlSymbol.nativeIcon(id))
            originals.put(id, NativeTileIcons.load(a, id, false));
    }
    static void show(MainActivity a) {
        android.content.SharedPreferences prefs;
        try { prefs=a.getSharedPreferences("control_layout",android.content.Context.MODE_WORLD_READABLE); }
        catch (SecurityException e) { Toast.makeText(a,"请在 LSPosed 中启用模块后重新打开应用",Toast.LENGTH_LONG).show(); return; }
        var saved=ControlLayout.parse(prefs.getString("layout",null));
        LayoutEditor grid=new LayoutEditor(a,saved==null?ControlLayout.parse(ControlLayout.PRESET):saved);
        LinearLayout body=new LinearLayout(a); body.setOrientation(1);
        TextView help=new TextView(a); help.setText("拖动控件换位，拖右下角或点「切换宽度」调整大小。保存后重启系统界面。"); body.addView(help);
        ScrollView scroll=new ScrollView(a);scroll.addView(grid);body.addView(scroll,new LinearLayout.LayoutParams(-1,Math.round(a.getResources().getDisplayMetrics().heightPixels*.52f)));
        LinearLayout actions=new LinearLayout(a);body.addView(actions);
        for(String title:new String[]{"参考布局","切换宽度","添加","移除"}) {
            Button btn=new Button(a);btn.setText(title);actions.addView(btn,new LinearLayout.LayoutParams(0,-2,1));btn.setOnClickListener(v->{
                var slot=grid.layout.find(grid.selected);
                switch(title){
                    case "参考布局" -> grid.layout=ControlLayout.parse(ControlLayout.PRESET);
                    case "切换宽度" -> {if(slot!=null&&!slot.slider()&&!slot.connection())grid.accept(grid.layout.move(slot,slot.cell(),slot.id().equals("music")?(slot.w()==4?2:4):(slot.w()==1?2:1)));}
                    case "移除" -> {if(slot!=null&&grid.layout.items.size()>1)grid.layout.items.remove(slot);}
                    case "添加" -> {var ids=ControlLayout.names.keySet().stream().filter(id->grid.layout.find(id)==null).toArray(String[]::new);
                        if(ids.length>0)new AlertDialog.Builder(a).setTitle("添加控件").setAdapter(choices(a,ids),(dialog,n)->{
                            if(!grid.layout.add(ids[n],ids[n].equals("music")?4:ids[n].equals("connect_group")?2:1))grid.notice("没有可用位置");grid.invalidate();}).show();}
                }grid.invalidate();
            });
        }
        new AlertDialog.Builder(a).setTitle("控制中心布局").setView(body).setNegativeButton("取消",null)
                .setNeutralButton("恢复默认",(x,y)->{if(prefs.edit().remove("layout").commit())grid.notice("已恢复默认，重启系统界面后生效");})
                .setPositiveButton("保存",(x,y)->{if(prefs.edit().putString("layout",grid.layout.encode()).commit())grid.notice("布局已保存，重启系统界面后应用");else grid.notice("保存失败");}).show();
    }
    private static ListAdapter choices(MainActivity activity, String[] ids) {
        int edge = Math.round(24 * activity.getResources().getDisplayMetrics().density);
        return new ArrayAdapter<String>(activity, android.R.layout.simple_list_item_1, ids) {
            @Override public View getView(int index, View recycled, ViewGroup parent) {
                TextView row = (TextView) super.getView(index, recycled, parent);
                String id = ids[index];
                row.setText(ControlLayout.names.get(id));
                ControlSymbol symbol = ControlSymbol.forSpec(id);
                if (symbol != null) {
                    Bitmap bitmap = Bitmap.createBitmap(edge, edge, Bitmap.Config.ARGB_8888);
                    symbol.paint(new Canvas(bitmap), new Paint(Paint.ANTI_ALIAS_FLAG), new Path(),
                            edge*.5f, edge*.5f, edge*.92f, row.getCurrentTextColor(), false);
                    var icon = new android.graphics.drawable.BitmapDrawable(row.getResources(), bitmap);
                    icon.setBounds(0, 0, edge, edge);
                    row.setCompoundDrawablePadding(edge / 2);
                    row.setCompoundDrawablesRelative(icon, null, null, null);
                } else {
                    var original = NativeTileIcons.load(activity, id, false);
                    if (original != null) {
                        original.setBounds(0,0,edge,edge);
                        original.setTint(row.getCurrentTextColor());
                        row.setCompoundDrawablePadding(edge / 2);
                    }
                    row.setCompoundDrawablesRelative(original, null, null, null);
                }
                return row;
            }
        };
    }
    private void notice(String text){Toast.makeText(getContext(),text,Toast.LENGTH_SHORT).show();}
    private void accept(ControlLayout next){if(next!=null)layout=next;else notice("此处放不下控件");}
    @Override protected void onMeasure(int w,int h){int width=MeasureSpec.getSize(w);setMeasuredDimension(width,width*2);}
    @Override protected void onDraw(Canvas c){float u=getWidth()/4f,g=u*.075f;
        for(var s:(candidate==null?layout:candidate).items){float x=s.x()*u+g,y=s.y()*u+g,w=s.w()*u-2*g,h=s.h()*u-2*g;
            rect.set(x,y,x+w,y+h);paint.setStyle(Paint.Style.FILL);paint.setColor(0xff45454a);float r=Math.min(w,h)*(s.id().equals("music")?.19f:.5f);c.drawRoundRect(rect,r,r,paint);
            ControlSymbol icon=ControlSymbol.forSpec(s.id());
            if(icon!=null)icon.paint(c,paint,path,x+(s.w()==1?w*.5f:u*.4f),y+h*.5f,u*.43f,Color.WHITE,false);
            if(icon==null){
                var original=originals.get(s.id());
                if(original!=null){
                    float cx=x+(s.w()==1?w*.5f:u*.4f),cy=y+h*.5f,radius=u*.23f;
                    original.setBounds(Math.round(cx-radius),Math.round(cy-radius),Math.round(cx+radius),Math.round(cy+radius));
                    original.setTint(Color.WHITE);
                    original.draw(c);
                } else {
                    paint.setColor(Color.WHITE); paint.setTextSize(u*.16f);
                    c.drawText(ControlLayout.names.get(s.id()).substring(0,1),x+w*.44f,y+h*.57f,paint);
                }
            }
            if(s.w()>1){paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);paint.setTextSize(u*.15f);c.drawText(ControlLayout.names.get(s.id()),x+u*.78f,y+h*.5f+u*.055f,paint);}
            if(s.id().equals(selected)){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2);paint.setColor(0xff75befe);c.drawRoundRect(rect,r,r,paint);paint.setStyle(Paint.Style.FILL);if(!s.slider()&&!s.connection())c.drawCircle(x+w-g,y+h-g,g*.85f,paint);}
        }
    }
    @Override public boolean onTouchEvent(MotionEvent e){float u=getWidth()/4f;if(u<=0)return false;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN -> {int x=(int)(e.getX()/u),y=(int)(e.getY()/u);picked=null;candidate=null;
                for(var s:layout.items)if(x>=s.x()&&x<s.x()+s.w()&&y>=s.y()&&y<s.y()+s.h()){picked=s;break;}
                if(picked==null)return false;resize=picked.id().equals(selected)&&!picked.slider()&&!picked.connection()&&e.getX()/u>picked.x()+picked.w()-.35f&&e.getY()/u>picked.y()+picked.h()-.35f;
                selected=picked.id();dx=e.getX()/u-picked.x();dy=e.getY()/u-picked.y();getParent().requestDisallowInterceptTouchEvent(true);invalidate();return true;}
            case MotionEvent.ACTION_MOVE -> {if(picked==null)return false;int width=picked.w(),cell=picked.cell();
                if(resize){float span=e.getX()/u-picked.x();width=picked.id().equals("music")?(span>=3?4:2):(span>=1.4f?2:1);}
                else {int x=Math.max(0,Math.min(4-width,Math.round(e.getX()/u-dx)));int y=Math.max(0,Math.min(ControlLayout.ROWS-picked.h(),Math.round(e.getY()/u-dy)));cell=y*4+x;}
                candidate=layout.move(picked,cell,width);invalidate();return true;}
            case MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL -> {if(e.getActionMasked()==MotionEvent.ACTION_UP&&candidate!=null)layout=candidate;picked=null;candidate=null;getParent().requestDisallowInterceptTouchEvent(false);invalidate();return true;}
        }return true;
    }
}
