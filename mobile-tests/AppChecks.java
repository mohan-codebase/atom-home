package local.atomcontrol.mobile;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import org.json.*;
import java.lang.reflect.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** End-to-end Android checks. All traffic is confined to emulator loopback. */
public class AppChecks extends Instrumentation {
    Activity activity;
    int checks;
    final StringBuilder report=new StringBuilder();
    SharedPreferences preferences;
    Map<String,?> savedPreferences;
    interface Work { void run() throws Exception; }
    interface Condition { boolean matches() throws Exception; }
    void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    void ui(Work work){final Throwable[] error={null};runOnMainSync(()->{try{work.run();}catch(Throwable e){error[0]=e;}});if(error[0] instanceof AssertionError)throw (AssertionError)error[0];if(error[0]!=null)throw new RuntimeException(error[0]);}
    Object field(Object object,String name)throws Exception{Field f=object.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(object);}
    void set(Object object,String name,Object value)throws Exception{Field f=object.getClass().getDeclaredField(name);f.setAccessible(true);f.set(object,value);}
    Object call(String name,Class<?>[] types,Object...args)throws Exception{Method m=activity.getClass().getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(activity,args);}
    String text(String name)throws Exception{return ((TextView)field(activity,name)).getText().toString();}
    View button(String name)throws Exception{return (View)field(activity,name);}
    String said(String name)throws Exception{CharSequence c=button(name).getContentDescription();return c==null?"":c.toString();}
    void until(String message,Condition condition)throws Exception{
        long limit=SystemClock.elapsedRealtime()+6000;
        while(SystemClock.elapsedRealtime()<limit){final boolean[] ok={false};ui(()->ok[0]=condition.matches());if(ok[0]){check(true,message);return;}Thread.sleep(60);}
        throw new AssertionError("Timed out: "+message);
    }
    void section(String name){report.append("PASS: ").append(name).append('\n');Bundle b=new Bundle();b.putString("stream","PASS: "+name+"\n");sendStatus(0,b);}
    View find(View root,Class<?> type,String label){
        if(type.isInstance(root)&&(label==null||(root instanceof TextView&&((TextView)root).getText().toString().equals(label))||label.contentEquals(root.getContentDescription()==null?"":root.getContentDescription())))return root;
        if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;for(int n=0;n<group.getChildCount();n++){View result=find(group.getChildAt(n),type,label);if(result!=null)return result;}}
        return null;
    }
    View root(){return activity.findViewById(android.R.id.content);}
    AccessibilityNodeInfo node(String id){AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();if(root==null)return null;List<AccessibilityNodeInfo> found=root.findAccessibilityNodeInfosByViewId(id);return found.isEmpty()?null:found.get(0);}
    AccessibilityNodeInfo editNode(){AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();return editNode(root);}
    AccessibilityNodeInfo editNode(AccessibilityNodeInfo root){if(root==null)return null;if("android.widget.EditText".contentEquals(root.getClassName()))return root;for(int n=0;n<root.getChildCount();n++){AccessibilityNodeInfo found=editNode(root.getChild(n));if(found!=null)return found;}return null;}
    void sheetReady()throws Exception{until("sheet appears",()->{Object d=field(activity,"openDialog");return d!=null&&((Dialog)d).isShowing();});Thread.sleep(350);}
    void closeSheet()throws Exception{ui(()->{Object d=field(activity,"openDialog");if(d!=null)((Dialog)d).dismiss();});Thread.sleep(200);}
    AccessibilityNodeInfo labelled(AccessibilityNodeInfo root,String label){if(root==null)return null;if(root.isClickable()&&root.getText()!=null&&label.contentEquals(root.getText()))return root;for(int n=0;n<root.getChildCount();n++){AccessibilityNodeInfo found=labelled(root.getChild(n),label);if(found!=null)return found;}return null;}
    void sheetClick(String label)throws Exception{AccessibilityNodeInfo button=labelled(getUiAutomation().getRootInActiveWindow(),label);check(button!=null&&button.performAction(AccessibilityNodeInfo.ACTION_CLICK),"sheet button "+label);Thread.sleep(220);}
    int dialInt(String name)throws Exception{return (int)field(field(activity,"dial"),name);}
    boolean dialFlag(String name)throws Exception{return (boolean)field(field(activity,"dial"),name);}
    String tileValue(String name)throws Exception{return ((TextView)field(button(name),"value")).getText().toString();}
    /** A finger tap on one stop of the speed dial. */
    void tapDial(int level)throws Exception{View dial=button("dial");float density=activity.getResources().getDisplayMetrics().density;float top=Math.round(104*density),r=Math.min(dial.getWidth()*.4f,(dial.getHeight()-top)/2f-Math.round(4*density)-Math.round(16*density));double a=Math.toRadians(135+(level-1)*54);
        float x=dial.getWidth()/2f+(float)Math.cos(a)*r,y=top+(dial.getHeight()-top)/2f+Math.round(8*density)+(float)Math.sin(a)*r;long now=SystemClock.uptimeMillis();
        MotionEvent down=MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,x,y,0),up=MotionEvent.obtain(now,now+60,MotionEvent.ACTION_UP,x,y,0);dial.dispatchTouchEvent(down);dial.dispatchTouchEvent(up);down.recycle();up.recycle();}
    void enter(String value)throws Exception{AccessibilityNodeInfo edit=editNode();check(edit!=null,"IP field exists");Bundle args=new Bundle();args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value);check(edit.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args),"IP text entry");Thread.sleep(100);}
    void protocol()throws Exception{
        for(int speed=1;speed<=6;speed++){JSONObject j=FanProtocol.command("speed",speed);check(j.getInt("speed")==speed&&j.getBoolean("power"),"speed payload "+speed);}
        for(String key:new String[]{"power","led","sleep"})for(int value=0;value<=1;value++)check(FanProtocol.command(key,value).getBoolean(key)==(value==1),"boolean payload "+key);
        for(int value=0;value<=4;value++)check(FanProtocol.command("timer",value).getInt("timer")==value,"timer payload");
        for(int value:new int[]{10,50,100})check(FanProtocol.command("brightness",value).getInt("brightness")==value,"brightness payload");
        for(String key:new String[]{"speed","timer","brightness","invalid"})for(int value:new int[]{-1,101}){boolean rejected=false;try{FanProtocol.command(key,value);}catch(IllegalArgumentException e){rejected=true;}check(rejected,"reject invalid "+key);}
        for(String raw:new String[]{"", "broken", "001122334455_", "{\"device_id\":\"invalid\"}","{\"device_id\":\"001122334455\",\"message_id\":\"x\",\"state_string\":\"4294967296,END\"}"}){byte[] b=raw.getBytes(StandardCharsets.UTF_8);check(FanProtocol.parse(b,b.length)==null,"reject malformed packet");}
        for(int bits=0;bits<256;bits++){FanProtocol.State s=new FanProtocol.State(bits);check(s.power==((bits&16)!=0)&&s.light==((bits&32)!=0)&&s.sleep==((bits&128)!=0)&&s.speed==(bits&7),"state bitfield "+bits);}
        StringBuilder deep=new StringBuilder("{\"device_id\":\"001122334455\",\"message_id\":\"x\",\"state_string\":");for(int i=0;i<4000;i++)deep.append('[');
        byte[] nested=deep.toString().getBytes(StandardCharsets.UTF_8);check(FanProtocol.parse(nested,nested.length)==null,"a deeply nested fan packet is refused, not parsed");
        StringBuilder deepPeer=new StringBuilder("{\"app\":\"atomcontrol\",\"v\":1,\"id\":\"abcdef12\",\"platform\":\"Mac\",\"x\":");for(int i=0;i<900;i++)deepPeer.append('[');
        byte[] nestedPeer=deepPeer.toString().getBytes(StandardCharsets.UTF_8);check(FanProtocol.parsePeer(nestedPeer,nestedPeer.length)==null,"a deeply nested device packet is refused");
        // Does the system's own JSON reader overflow on such a packet (on a normal-sized thread, like the app's reader)? Reported, not required.
        final StringBuilder worst=new StringBuilder("{\"a\":");for(int i=0;i<8100;i++)worst.append('[');final String[] overflow={"no"};
        Thread probe=new Thread(()->{try{new JSONObject(worst.toString());}catch(StackOverflowError e){overflow[0]="yes";}catch(Throwable e){overflow[0]="no ("+e.getClass().getSimpleName()+")";}});probe.start();probe.join();
        section("protocol: all controls, ranges, malformed packets, deep nesting, 256 state combinations (system JSON reader overflows on 8 KB of nesting: "+overflow[0]+")");
    }
    /** A fan this phone can't hear itself appears through a device that hears it directly; hearsay is ignored. */
    void relay()throws Exception{
        long now=System.currentTimeMillis()/1000;
        try(DatagramSocket peer=new DatagramSocket()){
            byte[] hearsay=FanProtocol.peerPacket("peer-relay-0002","Relay Mac","Mac","a1b2c3d4e5f7","10.0.2.98",false,false,16|2,now,"S2",false);
            peer.send(new DatagramPacket(hearsay,hearsay.length,InetAddress.getByName("127.0.0.1"),FanProtocol.PEER_PORT));Thread.sleep(400);
            ui(()->check(!((Map<?,?>)field(activity,"devices")).containsKey("a1b2c3d4e5f7"),"fan from a device that doesn't hear it is ignored"));
            byte[] direct=FanProtocol.peerPacket("peer-relay-0001","Relay Mac","Mac","a1b2c3d4e5f6","10.0.2.99",false,false,16|2,now,"S2",true);
            peer.send(new DatagramPacket(direct,direct.length,InetAddress.getByName("127.0.0.1"),FanProtocol.PEER_PORT));
            until("fan reached through a relaying device",()->((Map<?,?>)field(activity,"devices")).containsKey("a1b2c3d4e5f6"));
            ui(()->{Object d=((Map<?,?>)field(activity,"devices")).get("a1b2c3d4e5f6");check((boolean)field(d,"relayed"),"relayed fan is marked relayed");check("10.0.2.99".equals(field(d,"ip")),"relayed fan uses announced IP");check("S2".equals(field(d,"series")),"relayed fan keeps series");
                Object st=field(d,"state");check(st!=null&&(int)field(st,"speed")==2,"relayed fan shows shared speed");});
            byte[] moved=FanProtocol.peerPacket("peer-relay-0003","Other Mac","Mac","a1b2c3d4e5f6","10.0.2.77",false,false,16|2,now,"S2",true);
            peer.send(new DatagramPacket(moved,moved.length,InetAddress.getByName("127.0.0.1"),FanProtocol.PEER_PORT));Thread.sleep(400);
            ui(()->check("10.0.2.99".equals(field(((Map<?,?>)field(activity,"devices")).get("a1b2c3d4e5f6"),"ip")),"a relay can't move the fan to another address"));
            byte[] outside=FanProtocol.peerPacket("peer-relay-0004","Far away","Mac","a1b2c3d4e5f8","8.8.8.8",false,false,16|2,now,"S2",true);
            peer.send(new DatagramPacket(outside,outside.length,InetAddress.getByName("127.0.0.1"),FanProtocol.PEER_PORT));Thread.sleep(400);
            ui(()->check(!((Map<?,?>)field(activity,"devices")).containsKey("a1b2c3d4e5f8"),"relay to a non-local fan address is ignored"));
        }
        ui(()->{check(!(boolean)call("isLocalAddress",new Class<?>[]{String.class},"8.8.8.8"),"public address is not local");check((boolean)call("isLocalAddress",new Class<?>[]{String.class},"192.168.1.50"),"home address is local");check(!(boolean)call("isLocalAddress",new Class<?>[]{String.class},"192.168.0.255"),"broadcast address is not a device");});
        byte[] nameJson=("{\"app\":\"atomcontrol\",\"v\":1,\"id\":\"abcdef12\",\"platform\":\"Mac\",\"name\":\"Mohan\u202e\u200b\u0007’s iPhone\"}").getBytes(StandardCharsets.UTF_8);FanProtocol.Peer named=FanProtocol.parsePeer(nameJson,nameJson.length);
        check(named!=null&&"Mohan’s iPhone".equals(named.name),"bidi, zero-width and control characters removed from names");
        section("sync & security: shared reports labelled not saved, stale ignored, relay pinned and local-only, hearsay ignored, names cleaned");
    }
    final class Fan implements AutoCloseable {
        final DatagramSocket receiver=new DatagramSocket(5600,InetAddress.getByName("127.0.0.1"));
        final DatagramSocket broadcaster=new DatagramSocket();
        final ScheduledExecutorService heartbeat=Executors.newSingleThreadScheduledExecutor();
        final AtomicInteger sequence=new AtomicInteger();
        volatile boolean broadcasting=true;
        long bits=20;
        Fan()throws Exception{receiver.setSoTimeout(2500);heartbeat.scheduleAtFixedRate(()->{if(broadcasting)try{send("001122334455_S2");}catch(Exception ignored){}},0,400,TimeUnit.MILLISECONDS);}
        synchronized void send(String raw)throws Exception{byte[] b=raw.getBytes(StandardCharsets.UTF_8);broadcaster.send(new DatagramPacket(b,b.length,InetAddress.getByName("127.0.0.1"),5625));}
        void state(long value)throws Exception{bits=value;send("{\"device_id\":\"001122334455\",\"message_id\":\"app-"+sequence.incrementAndGet()+"\",\"state_string\":\""+bits+",END\"}");}
        JSONObject receive()throws Exception{byte[] b=new byte[2048];DatagramPacket p=new DatagramPacket(b,b.length);receiver.receive(p);return new JSONObject(new String(b,0,p.getLength(),StandardCharsets.UTF_8));}
        /** Drops anything the app sent on its own (its "no timer" state request when it starts listening). */
        void drain()throws Exception{receiver.setSoTimeout(60);try{while(true)receive();}catch(SocketTimeoutException ignored){}finally{receiver.setSoTimeout(2500);}}
        void command(Work click,String key,int value,boolean confirmed)throws Exception{
            drain();ui(click);JSONObject payload=receive();check(payload.length()==(key.equals("speed")?2:1),"exact command keys: "+key);
            check(key.equals("power")||key.equals("led")||key.equals("sleep")?payload.getBoolean(key)==(value==1):payload.getInt(key)==value,"outgoing "+key+"="+value);
            if(confirmed){until("waiting for "+key,()->field(activity,"pendingKey")!=null);switch(key){case "power":bits=value==1?bits|16:bits&~16;break;case "speed":bits=(bits&~7)|value|16;check(payload.getBoolean("power"),"speed also powers on");break;case "led":bits=value==1?bits|32:bits&~32;break;case "sleep":bits=value==1?bits|128:bits&~128;break;case "timer":bits=(bits&~0x0F0000L)|((long)new int[]{0,1,2,3,6}[value]<<16);break;}
                state(bits);until("confirmed "+key,()->field(activity,"pendingKey")==null&&text("notice").isEmpty());
            }else ui(()->{check(field(activity,"pendingKey")==null,"no invented confirmation for "+key);check(text("notice").contains("doesn’t confirm"),"delivery-only wording for "+key);});
        }
        public void close(){heartbeat.shutdownNow();broadcaster.close();receiver.close();}
    }
    void connectionAndSettings()throws Exception{
        ui(()->{check(text("status").equals("—")&&said("power").contains("unknown"),"initial power unknown");check(!button("power").isEnabled(),"power blocked before connection");check(said("light").contains("unknown")&&said("sleep").contains("unknown"),"unknown feature states");
            check(button("banner").getVisibility()==View.VISIBLE&&text("bannerTitle").equals("Looking for your fan")&&button("controls").getVisibility()==View.GONE,"no fan: says so and hides the controls");
            check(text("connect").equals("Enter IP address"),"no fan: offers the IP address");button("connect").performClick();});sheetReady();
        enter("");sheetClick("Connect");check(editNode()!=null&&editNode().getError()!=null,"empty IP rejected inline");
        enter("999.1.1.1");sheetClick("Connect");check(editNode()!=null&&editNode().getError()!=null,"invalid IP rejected inline");
        enter("8.8.8.8");sheetClick("Connect");check(editNode()!=null&&editNode().getError()!=null,"address outside the local network rejected inline");
        enter("127.0.0.1");sheetClick("Cancel");ui(()->check(field(activity,"selected")==null,"cancel does not connect"));
        ui(()->button("connect").performClick());sheetReady();enter("127.0.0.1");sheetClick("Connect");
        until("manual connection selected",()->"manual-127.0.0.1".equals(field(activity,"selected")));
        check(preferences.getString("ip","").equals("127.0.0.1"),"manual IP saved");
        ui(()->check(text("status").equals("—"),"manual IP does not invent fan state"));
        ui(()->{check(button("controls").getVisibility()==View.VISIBLE&&button("power").isEnabled(),"a fan connected by IP can be controlled before it answers");button("settingsButton").performClick();});until("Settings opens",()->field(activity,"settingsPage")!=null);Thread.sleep(400);
        AccessibilityNodeInfo dialog=getUiAutomation().getRootInActiveWindow();AccessibilityNodeInfo slider=findSlider(dialog,"Animation pace");check(slider!=null,"animation slider exists");
        Bundle reset=new Bundle();reset.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,2);slider.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(),reset);Thread.sleep(100);
        Bundle args=new Bundle();args.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,8);check(slider.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(),args),"adjust animation pace");Thread.sleep(150);
        check(Math.abs(preferences.getFloat("pace",0)-1.3f)<.01,"animation pace saved");ui(()->activity.onBackPressed());until("Back closes Settings",()->field(activity,"settingsPage")==null);
        section("empty state, Connect sheet, empty/invalid/outside IP, cancel, manual IP, Settings page and saved animation pace");
    }
    AccessibilityNodeInfo findSlider(AccessibilityNodeInfo root,String label){if(root==null)return null;if("android.widget.SeekBar".contentEquals(root.getClassName())&&label.contentEquals(root.getContentDescription()==null?"":root.getContentDescription()))return root;for(int n=0;n<root.getChildCount();n++){AccessibilityNodeInfo found=findSlider(root.getChild(n),label);if(found!=null)return found;}return null;}
    void controls(Fan fan)throws Exception{
        until("UDP discovery merges manual entry",()->"001122334455".equals(field(activity,"selected")));
        fan.state(20);until("initial fan state received",()->button("power").isSelected());
        until("nothing to fix once the fan is online",()->button("banner").getVisibility()==View.GONE&&text("title").equals("Renesa Elite"));
        until("single device before peers",()->text("connection").equals("Connected · 1 device"));
        ui(()->call("showDevices",new Class<?>[0]));sheetReady();
        check(getUiAutomation().getRootInActiveWindow().findAccessibilityNodeInfosByText("This Android").size()>0,"header tap lists this device");closeSheet();
        until("strict state detail",()->((String)call("stateDetail",new Class<?>[0])).startsWith("Reported "));
        ui(()->check(button("connLine").isShown()&&button("connLine").getY()>button("dial").getY(),"the connection line sits under the ring"));
        ui(()->call("openSpeedCard",new Class<?>[0]));ui(()->check(field(activity,"card")!=null&&((View)field(activity,"speedTrack")).isShown(),"the arrow raises the speed card"));
        ui(()->call("closeCards",new Class<?>[]{boolean.class},false));ui(()->check(field(activity,"card")==null,"Done closes the speed card"));
        ui(()->check(!button("sleep").isShown()&&!button("timer").isShown()&&button("power").isShown()&&!button("light").isShown(),"the main screen has Power; Light, Sleep and Timer are in Settings"));
        try(DatagramSocket peer=new DatagramSocket()){
            byte[] hello=FanProtocol.peerPacket("peer-test-0001","Test iPhone","iPhone","001122334455",null,false);
            peer.send(new DatagramPacket(hello,hello.length,InetAddress.getByName("127.0.0.1"),FanProtocol.PEER_PORT));
            until("peer using same fan is counted",()->text("connection").equals("Connected · 2 devices"));
            byte[] other=FanProtocol.peerPacket("peer-test-0002","Other Mac","Mac","aabbccddeeff",null,false);
            peer.send(new DatagramPacket(other,other.length,InetAddress.getByName("127.0.0.1"),FanProtocol.PEER_PORT));Thread.sleep(300);
            ui(()->check(text("connection").equals("Connected · 2 devices"),"peer on another fan is not counted"));
            long now=System.currentTimeMillis()/1000;
            byte[] shared=FanProtocol.peerPacket("peer-test-0001","Test iPhone","iPhone","001122334455",null,false,false,16|3,now,"S2",true);
            fan.drain();peer.send(new DatagramPacket(shared,shared.length,InetAddress.getByName("127.0.0.1"),FanProtocol.PEER_PORT));
            JSONObject settle=fan.receive();check(settle.length()==1&&settle.getInt("timer")==0,"a different report from another device is checked with the fan first");
            ui(()->check(text("status").equals("Speed 4"),"and is not shown while the fan's answer is awaited"));
            // This pretend fan stays silent, as when the phone can't hear its fan: the other device's report is shown when it comes again.
            Thread.sleep(1300);peer.send(new DatagramPacket(shared,shared.length,InetAddress.getByName("127.0.0.1"),FanProtocol.PEER_PORT));
            until("with no answer from the fan, the newer report shared by another device is shown",()->text("status").equals("Speed 3"));
            byte[] stale=FanProtocol.peerPacket("peer-test-0001","Test iPhone","iPhone","001122334455",null,false,false,16|1,now-3600,"S2",true);
            peer.send(new DatagramPacket(stale,stale.length,InetAddress.getByName("127.0.0.1"),FanProtocol.PEER_PORT));Thread.sleep(400);
            ui(()->check(text("status").equals("Speed 3"),"older shared report is ignored"));
            check(activity.getPreferences(0).getLong("report.001122334455",-1)!=(16|3),"shared report is not saved (only the fan's own reports are)");
            ui(()->check(((String)call("stateDetail",new Class<?>[0])).contains("via Test iPhone"),"shared report is labelled with the device that shared it"));
            // A device whose clock is an hour behind still wins when its report is newer: the age is used, not the clock.
            byte[] skewed=FanProtocol.peerPacket("peer-test-0001","Test iPhone","iPhone","001122334455",null,false,false,16|5,now-3600,"S2",true,0.2,false);
            peer.send(new DatagramPacket(skewed,skewed.length,InetAddress.getByName("127.0.0.1"),FanProtocol.PEER_PORT));
            until("newer report from a device with a wrong clock is shown",()->text("status").equals("Speed 5"));
            byte[] olderAge=FanProtocol.peerPacket("peer-test-0001","Test iPhone","iPhone","001122334455",null,false,false,16|2,now+3600,"S2",true,600,false);
            peer.send(new DatagramPacket(olderAge,olderAge.length,InetAddress.getByName("127.0.0.1"),FanProtocol.PEER_PORT));Thread.sleep(400);
            ui(()->check(text("status").equals("Speed 5"),"older report is ignored even when its clock runs ahead"));
            ui(()->{call("sync",new Class<?>[0]);check((boolean)field(activity,"syncing")&&button("syncChip").getVisibility()==View.VISIBLE&&text("syncChip").startsWith("Syncing")&&!button("syncChip").isEnabled(),"syncing says so");});
            byte[] packet=(byte[])activity.getClass().getDeclaredMethod("ownPacket",boolean.class,boolean.class,boolean.class).invoke(activity,false,false,true);
            FanProtocol.Peer asked=FanProtocol.parsePeer(packet,packet.length);
            check(asked!=null&&asked.sync&&asked.state==(16|5)&&asked.stateAge>=0&&asked.stateAge<5,"Sync request carries this phone's report and its age");
            until("Sync reports the result",()->text("notice").startsWith("In sync with 1 other device"));
            until("sync finishes",()->!(boolean)field(activity,"syncing"));
            byte[] bye=FanProtocol.peerPacket("peer-test-0001","Test iPhone","iPhone","001122334455",null,true);
            peer.send(new DatagramPacket(bye,bye.length,InetAddress.getByName("127.0.0.1"),FanProtocol.PEER_PORT));
            until("goodbye removes peer",()->text("connection").equals("Connected · 1 device"));
        }
        section("device presence: own count, peer on same fan counted, other fan ignored, goodbye removes; strict state detail");
        for(int speed=1;speed<=6;speed++){final int index=speed-1;final int wanted=speed;fan.command(()->tapDial(wanted),"speed",speed,true);ui(()->{check(dialInt("level")==index+1&&dialInt("pending")==0,"dial shows the reported speed");check(dialFlag("running"),"fan animation running");check(dialInt("speed")==index+1,"animation follows speed");});}
        fan.command(()->call("setSpeed",new Class<?>[]{int.class},2),"speed",2,true);ui(()->check(text("status").equals("Speed 2"),"speed readout"));
        fan.command(()->button("power").performClick(),"power",0,true);ui(()->{check(!button("power").isSelected()&&text("status").equals("Off"),"power off selection");check(dialInt("level")==0,"off clears the dial");check(!dialFlag("running"),"off stops fan animation");});
        fan.command(()->button("power").performClick(),"power",1,true);
        // The Light tile turns the light on at the chosen brightness (100% until changed): led on, then that brightness once confirmed.
        final int[] chosen={0};ui(()->chosen[0]=(int)call("chosenBrightness",new Class<?>[0]));
        fan.command(()->button("light").performClick(),"led",1,true);
        JSONObject full=fan.receive();check(full.optInt("brightness",-1)==chosen[0],"Light tile applies the chosen brightness after the light is on");
        ui(()->{check(button("light").isSelected()&&tileValue("light").equals("On"),"Light tile shows On");check(dialFlag("light"),"Moonbeam artwork glow");check(!button("brightness").isShown(),"brightness is not on the main screen");});
        ui(()->button("settingsButton").performClick());until("Settings shows the brightness slider",()->field(activity,"settingsPage")!=null&&button("brightness").isShown()&&button("brightness").getWidth()>0);ui(()->check(button("sleep").isShown()&&button("timer").isShown()&&button("light").isShown(),"Settings shows Light, Sleep and Timer"));Thread.sleep(400);
        for(boolean maximum:new boolean[]{false,true}){
            ui(()->{View slider=button("brightness");float x=maximum?slider.getWidth()-slider.getPaddingRight():slider.getPaddingLeft();long now=SystemClock.uptimeMillis();MotionEvent down=MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,x,slider.getHeight()/2f,0);MotionEvent up=MotionEvent.obtain(now,now+50,MotionEvent.ACTION_UP,x,slider.getHeight()/2f,0);slider.onTouchEvent(down);slider.onTouchEvent(up);down.recycle();up.recycle();});
            JSONObject payload=fan.receive();check(payload.getInt("brightness")== (maximum?100:10),"brightness slider endpoint "+maximum);ui(()->check(field(activity,"pendingKey")==null&&text("notice").contains("doesn’t confirm"),"brightness does not claim confirmation"));
        }
        ui(()->activity.onBackPressed());until("Back closes Settings",()->field(activity,"settingsPage")==null);
        fan.command(()->button("light").performClick(),"led",0,true);
        ui(()->{check(!button("light").isSelected()&&tileValue("light").equals("Off"),"Light tile shows Off");check(!dialFlag("light"),"glow off");});
        for(int value:new int[]{1,0}){fan.command(()->button("sleep").performClick(),"sleep",value,true);final boolean active=value==1;ui(()->check(button("sleep").isSelected()==active,"Sleep indicator"));}
        section("all six dial stops by touch, power on/off, Moonbeam on/off with brightness, Sleep on/off, UDP commands and reported-state confirmation");
        fan.drain();ui(()->button("timer").performClick());until("the timer card opens",()->field(activity,"timerTrack")!=null&&((View)field(activity,"timerTrack")).isShown());
        ui(()->{Object track=field(activity,"timerTrack");java.util.function.IntConsumer pick=(java.util.function.IntConsumer)field(track,"onPick");pick.accept(3);});   // the third stop: 2 hours
        JSONObject chosenTimer=fan.receive();check(chosenTimer.length()==1&&chosenTimer.getInt("timer")==2,"Timer card sends the chosen preset");
        until("Timer row shows what was asked while the fan answers",()->tileValue("timer").equals("2 hours")&&button("timer").isSelected());
        fan.state(fan.bits|(2L<<16));   // the fan confirms: it reports its timer, in hours
        until("the fan's report confirms the timer and gives the time left",()->field(activity,"pendingKey")==null&&tileValue("timer").equals("2 h 0 min left")&&button("timer").isSelected());
        ui(()->call("closeCards",new Class<?>[]{boolean.class},false));
        final int[] hours={0,1,2,3,6};
        for(int timer=0;timer<=4;timer++){final int choice=timer;fan.command(()->call("sendTimer",new Class<?>[]{int.class},choice),"timer",timer,true);
            ui(()->{check((int)call("timerShown",new Class<?>[0])==choice,"the timer the fan reports is the one shown");check(tileValue("timer").equals(choice==0?"Off":hours[choice]+" h 0 min left"),"time left for preset "+choice);});}
        fan.state(fan.bits&~0x0F0000L);until("no timer after it is cancelled",()->tileValue("timer").equals("Off")&&!button("timer").isSelected());
        // A timer set somewhere else (the remote, another app) is the fan's own too: it is shown with the time it has left.
        final long plain=fan.bits;fan.state(plain|(1L<<16)|(5L<<24));
        until("a timer set elsewhere is shown, less the time it has already run",()->tileValue("timer").equals("40 min left")&&button("timer").isSelected());
        fan.state(plain);until("and is gone when the fan says so",()->tileValue("timer").equals("Off"));
        section("five timer presets confirmed by the fan's report, time left, a timer set elsewhere; brightness slider endpoints");
    }
    void recovery(Fan fan)throws Exception{
        long before=fan.bits;ui(()->button("power").performClick());check(!fan.receive().getBoolean("power"),"timeout command sent");
        ui(()->{check(!button("power").isSelected(),"Power shows what was asked at once");check(button("power").isEnabled(),"controls stay usable while a command waits");});
        JSONObject resent=fan.receive();check(!resent.getBoolean("power"),"an unanswered command is sent again");
        // Wrong-state feedback must not acknowledge the requested power-off.
        fan.state(before);Thread.sleep(100);ui(()->check(field(activity,"pendingKey")!=null,"wrong state is not acknowledgement"));
        until("missing reply times out",()->field(activity,"pendingKey")==null&&text("notice").contains("No confirmation"));
        ui(()->check(button("power").isEnabled()&&button("power").isSelected(),"timeout restores controls without faking success"));
        // A second press while the first still waits for the fan is sent at once and wins (it used to be refused).
        fan.drain();ui(()->button("power").performClick());check(!fan.receive().getBoolean("power"),"first press sent");
        ui(()->call("setSpeed",new Class<?>[]{int.class},4));JSONObject second=fan.receive();while(second.has("power")&&!second.has("speed"))second=fan.receive();
        check(second.getInt("speed")==4,"second press goes out while the first is still waiting");
        fan.state((before&~7)|16|4);until("the newest press is the one confirmed",()->field(activity,"pendingKey")==null&&dialInt("level")==4);
        before=(before&~7)|16|4;
        fan.broadcasting=false;Thread.sleep(500);
        ui(()->{Object device=((Map<?,?>)field(activity,"devices")).get("001122334455");set(device,"lastSeen",SystemClock.elapsedRealtime()-9000);call("update",new Class<?>[0]);check(text("connection").startsWith("Offline · seen"),"offline status with age");check(button("banner").getVisibility()==View.VISIBLE&&text("bannerTitle").equals("Fan offline")&&button("connect").getVisibility()==View.VISIBLE&&text("connect").equals("Reconnect"),"offline: says so and offers Reconnect");check(said("power").contains("Last reported"),"offline freshness label");check(!button("power").isEnabled(),"offline controls disabled");check(!dialFlag("running")&&!dialFlag("enabled"),"offline stops animation and locks the dial");});
        fan.drain();ui(()->button("connect").performClick());
        boolean silent=false;try{fan.receive();}catch(SocketTimeoutException e){silent=true;}check(silent,"Connect sends nothing to the fan");
        until("Connect restarts discovery",()->field(activity,"listener")!=null&&field(activity,"peerSocket")!=null);
        fan.broadcasting=true;fan.state(before);until("fan reconnects",()->button("power").isEnabled()&&!said("power").contains("Last reported"));until("banner gone after reconnect",()->button("banner").getVisibility()==View.GONE);
        fan.send("aabbccddeeff_X9");until("second fan found",()->((Map<?,?>)field(activity,"devices")).containsKey("aabbccddeeff"));
        ui(()->{check("001122334455".equals(field(activity,"selected")),"another fan appearing doesn't take over");call("showDevices",new Class<?>[0]);});sheetReady();
        check(!getUiAutomation().getRootInActiveWindow().findAccessibilityNodeInfosByText("Fans on this Wi-Fi").isEmpty(),"several fans are listed to choose from");closeSheet();
        ui(()->call("choose",new Class<?>[]{String.class},"aabbccddeeff"));
        until("second fan selected",()->"aabbccddeeff".equals(field(activity,"selected")));
        ui(()->{check(!button("power").isEnabled()&&!dialFlag("enabled"),"unsupported series cannot be controlled");check(button("banner").getVisibility()==View.VISIBLE&&text("bannerTitle").equals("This fan isn’t supported")&&button("connect").getVisibility()==View.GONE,"unsupported series is explained");});
        ui(()->call("choose",new Class<?>[]{String.class},"001122334455"));until("first fan reselected",()->"001122334455".equals(field(activity,"selected"))&&button("power").isEnabled());
        section("unconfirmed commands, wrong-state reply, four-second timeout, offline/reconnect, multiple fans and unsupported-series handling");
        ui(()->{callActivityOnPause(activity);callActivityOnStop(activity);check(field(activity,"listener")==null,"background closes discovery socket");Object lock=field(activity,"wifiLock");check(lock==null||!(boolean)lock.getClass().getMethod("isHeld").invoke(lock),"background releases multicast lock");});
        Thread.sleep(300);fan.drain();ui(()->{callActivityOnStart(activity);callActivityOnResume(activity);});until("foreground reopens discovery",()->field(activity,"listener")!=null);
        JSONObject askedState=fan.receive();check(askedState.length()==1&&askedState.getInt("timer")==0,"back from the background, the app asks the fan for its state");
        // While the app was away the fan may have changed without it hearing: its old report is only "last known".
        until("an older report shows as last known after the app was away",()->text("detail").startsWith("Last known")&&!dialFlag("confirmed"));
        fan.state(18);until("discovery works after resume",()->text("status").equals("Speed 2"));
        until("a fresh report replaces the last-known note",()->!text("detail").startsWith("Last known")&&dialFlag("confirmed"));
        section("background cleanup, multicast-lock release, foreground socket restart, last-known state and fresh state reception");
    }
    /** What the app tells the network about its user, and whom it believes. */
    void trust(Fan fan)throws Exception{
        final Method own=activity.getClass().getDeclaredMethod("ownPacket",boolean.class,boolean.class,boolean.class);own.setAccessible(true);
        // A fan that is only remembered (as on another Wi-Fi) is not announced, and neither is this phone's name.
        fan.broadcasting=false;Thread.sleep(500);
        ui(()->{callActivityOnPause(activity);callActivityOnStop(activity);});Thread.sleep(300);
        ui(()->{callActivityOnStart(activity);callActivityOnResume(activity);});until("listening again",()->field(activity,"listener")!=null);
        ui(()->{byte[] b=(byte[])own.invoke(activity,false,false,false);FanProtocol.Peer me=FanProtocol.parsePeer(b,b.length);
            check(me!=null&&me.fan==null&&me.fanIP==null&&"Android".equals(me.name)&&me.state<0&&!me.direct&&me.series==null,"a remembered fan that hasn't been heard here is not announced, nor is this phone's name");});
        fan.broadcasting=true;
        until("once the fan is heard it is announced again",()->{byte[] b=(byte[])own.invoke(activity,false,false,false);FanProtocol.Peer me=FanProtocol.parsePeer(b,b.length);return me!=null&&"001122334455".equals(me.fan)&&me.direct;});
        // A fan that is still answering can't be moved to another address by a different sender.
        ui(()->{FanProtocol.Packet spoof=new FanProtocol.Packet();spoof.id="001122334455";spoof.series="S2";call("accept",new Class<?>[]{FanProtocol.Packet.class,String.class},spoof,"10.0.2.50");
            check("127.0.0.1".equals(field(((Map<?,?>)field(activity,"devices")).get("001122334455"),"ip")),"a fan that is still answering can't be moved to another address");
            check("127.0.0.1".equals(activity.getPreferences(0).getString("fanAddress.001122334455",null)),"and its saved address stays");});
        // The fan's own word beats another device's: a different report is checked with the fan, and the fan's answer stands.
        fan.state(20);until("the fan reports speed 4",()->text("status").equals("Speed 4"));
        ui(()->set(((Map<?,?>)field(activity,"devices")).get("001122334455"),"verifyAt",0L));Thread.sleep(1100);fan.drain();
        try(DatagramSocket peer=new DatagramSocket()){
            byte[] claim=FanProtocol.peerPacket("peer-test-0009","Stranger","Mac","001122334455",null,false,false,16|6,System.currentTimeMillis()/1000,"S2",true,0.0,false);
            peer.send(new DatagramPacket(claim,claim.length,InetAddress.getByName("127.0.0.1"),FanProtocol.PEER_PORT));
            JSONObject settle=fan.receive();check(settle.length()==1&&settle.getInt("timer")==0,"a claim that the fan changed is checked with the fan");
            fan.state(20);Thread.sleep(400);
            byte[] again=FanProtocol.peerPacket("peer-test-0009","Stranger","Mac","001122334455",null,false,false,16|6,System.currentTimeMillis()/1000,"S2",true,0.0,false);
            peer.send(new DatagramPacket(again,again.length,InetAddress.getByName("127.0.0.1"),FanProtocol.PEER_PORT));Thread.sleep(500);
            ui(()->check(text("status").equals("Speed 4")&&!((String)call("stateDetail",new Class<?>[0])).contains("via"),"the fan's own answer stands against a different report from another device"));
            byte[] bye=FanProtocol.peerPacket("peer-test-0009","Stranger","Mac","001122334455",null,true);
            peer.send(new DatagramPacket(bye,bye.length,InetAddress.getByName("127.0.0.1"),FanProtocol.PEER_PORT));Thread.sleep(200);
        }
        ui(()->{for(String odd:new String[]{"010.0.0.1","10..0.1","+10.0.0.1","10.0.0.1.5"," 10.0.0.1","0x0a.0.0.1"})check(!(boolean)call("isLocalAddress",new Class<?>[]{String.class},odd),"odd address form is not local: "+odd);});
        section("privacy & trust: remembered fan not announced, address can't be hijacked, the fan's own word wins, strict local addresses");
    }
    void restorePreferences(){if(preferences==null||savedPreferences==null)return;SharedPreferences.Editor e=preferences.edit().clear();for(Map.Entry<String,?> item:savedPreferences.entrySet()){Object v=item.getValue();if(v instanceof String)e.putString(item.getKey(),(String)v);else if(v instanceof Float)e.putFloat(item.getKey(),(Float)v);else if(v instanceof Integer)e.putInt(item.getKey(),(Integer)v);else if(v instanceof Long)e.putLong(item.getKey(),(Long)v);else if(v instanceof Boolean)e.putBoolean(item.getKey(),(Boolean)v);}e.commit();}
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){Bundle result=new Bundle();boolean success=false;try{
        protocol();android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;getUiAutomation().setServiceInfo(info);preferences=getTargetContext().getSharedPreferences("MainActivity",0);savedPreferences=new HashMap<>(preferences.getAll());
        Intent intent=new Intent(Intent.ACTION_MAIN).setClassName("local.atomcontrol.mobile","local.atomcontrol.mobile.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        activity=startActivitySync(intent);until("discovery socket starts",()->field(activity,"listener")!=null);
        connectionAndSettings();try(Fan fan=new Fan()){controls(fan);recovery(fan);trust(fan);relay();}
        success=true;report.append("PASS: ").append(checks).append(" assertions completed; no physical-fan traffic.\n");
    }catch(Throwable e){report.append("FAIL: ").append(e).append('\n');for(StackTraceElement frame:e.getStackTrace())report.append("  ").append(frame).append('\n');}
    finally{restorePreferences();if(activity!=null)ui(()->activity.finish());result.putString("stream",report.toString());finish(success?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);}}
}
