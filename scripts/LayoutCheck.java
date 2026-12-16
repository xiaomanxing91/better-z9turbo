package com.iqoo.iostheme;
class LayoutCheck {
 public static void main(String[] args) {
  var p=ControlLayout.parse(ControlLayout.PRESET);
  if(p==null || p.items.size()!=15) throw new AssertionError();
  if(ControlLayout.parse("1;wifi,0,2;offline,1,1")!=null || ControlLayout.parse("1;wifi,3,2")!=null) throw new AssertionError();
  var moved=p.move(p.find("wifi"),10,2);
  if(moved==null || moved.find("cellular").cell()!=8 || ControlLayout.parse(moved.encode())==null) throw new AssertionError();
  System.out.println("PASS: preset and round trip, collision relocation, invalid layouts");
 }
}
