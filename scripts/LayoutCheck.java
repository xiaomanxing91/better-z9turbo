package com.iqoo.iostheme;
class LayoutCheck {
 public static void main(String[] args) {
  var p=ControlLayout.parse(ControlLayout.PRESET);
  if(p==null || p.items.size()!=15) throw new AssertionError();
  if(ControlLayout.parse("1;wifi,0,2;offline,1,1")!=null || ControlLayout.parse("1;wifi,3,2")!=null) throw new AssertionError();
  var moved=p.move(p.find("wifi"),10,2);
  if(moved==null || moved.find("cellular").cell()!=8 || ControlLayout.parse(moved.encode())==null) throw new AssertionError();
  var group = ControlLayout.parse("1;connect_group,0,2").find("connect_group");
  if (group.available(false,false) || group.available(true,false) || !group.available(false,true))
      throw new AssertionError("connection entry must follow the live card");
  if (!ControlLayout.names.containsKey("dnd_group"))
      throw new AssertionError("long native focus strip must be an available layout control");
  if (p.find("brightness").available(false,true) || !p.find("brightness").available(true,false)
          || !ControlLayout.connections().find("vpn").available(false,false))
      throw new AssertionError("source and independent controls");
  System.out.println("PASS: preset and round trip, collision relocation, invalid layouts");
 }
}
