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
    void tapDial(int level)throws Exception{View dial=button("dial");float density=activity.getResources().getDisplayMetrics().density;float top=Math.round(104*density),r=Math.min(dial.getWidth(),dial.getHeight()-top)/2f-Math.round(22*density);double a=Math.toRadians(135+(level-1)*54);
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
        section("protocol: all controls, ranges, malformed packets, 256 state combinations");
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
        void command(Work click,String key,int value,boolean confirmed)throws Exception{
            ui(click);JSONObject payload=receive();check(payload.length()==(key.equals("speed")?2:1),"exact command keys: "+key);
            check(key.equals("power")||key.equals("led")||key.equals("sleep")?payload.getBoolean(key)==(value==1):payload.getInt(key)==value,"outgoing "+key+"="+value);
            if(confirmed){until("waiting for "+key,()->field(activity,"pendingKey")!=null);switch(key){case "power":bits=value==1?bits|16:bits&~16;break;case "speed":bits=(bits&~7)|value|16;check(payload.getBoolean("power"),"speed also powers on");break;case "led":bits=value==1?bits|32:bits&~32;break;case "sleep":bits=value==1?bits|128:bits&~128;break;}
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
        until("nothing to fix once the fan is online",()->button("banner").getVisibility()==View.GONE&&text("title").equals("Renesa Elite S2"));
        until("single device before peers",()->text("connection").equals("Connected · 1 device"));
        ui(()->call("showDevices",new Class<?>[0]));sheetReady();
        check(getUiAutomation().getRootInActiveWindow().findAccessibilityNodeInfosByText("This Android").size()>0,"header tap lists this device");closeSheet();
        until("strict state detail",()->((String)call("stateDetail",new Class<?>[0])).startsWith("Reported "));
        ui(()->check(text("detail").startsWith("Changed "),"under the speed: when the fan last changed"));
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
            peer.send(new DatagramPacket(shared,shared.length,InetAddress.getByName("127.0.0.1"),FanProtocol.PEER_PORT));
            until("newer report shared by another device is shown",()->text("status").equals("Speed 3"));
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
        ui(()->button("timer").performClick());sheetReady();
        List<AccessibilityNodeInfo> rows=getUiAutomation().getRootInActiveWindow().findAccessibilityNodeInfosByText("Turn off after 2 hours");check(!rows.isEmpty(),"Timer sheet lists the presets");
        AccessibilityNodeInfo rowNode=rows.get(0);while(rowNode!=null&&!rowNode.isClickable())rowNode=rowNode.getParent();check(rowNode!=null&&rowNode.performAction(AccessibilityNodeInfo.ACTION_CLICK),"choose 2 hours");
        JSONObject chosenTimer=fan.receive();check(chosenTimer.length()==1&&chosenTimer.getInt("timer")==2,"Timer sheet sends the chosen preset");
        until("Timer tile shows what was asked",()->tileValue("timer").equals("2 hours")&&button("timer").isSelected()&&field(activity,"openDialog")==null);
        for(int timer=0;timer<=4;timer++){final int choice=timer;fan.command(()->call("sendTimer",new Class<?>[]{int.class},choice),"timer",timer,false);ui(()->check((int)field(activity,"timerChoice")==choice,"timer choice kept"));}
        section("five timer presets and the Timer sheet, brightness slider endpoints; delivery-only feedback");
    }
    void recovery(Fan fan)throws Exception{
        long before=fan.bits;ui(()->button("power").performClick());check(!fan.receive().getBoolean("power"),"timeout command sent");
        ui(()->{check(button("power").isSelected(),"unconfirmed command preserves reported state");check(!button("power").isEnabled(),"pending command disables controls");});
        // Wrong-state feedback must not acknowledge the requested power-off.
        fan.state(before);Thread.sleep(100);ui(()->check(field(activity,"pendingKey")!=null,"wrong state is not acknowledgement"));
        until("missing reply times out",()->field(activity,"pendingKey")==null&&text("notice").contains("No confirmation"));
        ui(()->check(button("power").isEnabled()&&button("power").isSelected(),"timeout restores controls without faking success"));
        fan.broadcasting=false;Thread.sleep(500);
        ui(()->{Object device=((Map<?,?>)field(activity,"devices")).get("001122334455");set(device,"lastSeen",SystemClock.elapsedRealtime()-9000);call("update",new Class<?>[0]);check(text("connection").startsWith("Offline · seen"),"offline status with age");check(button("banner").getVisibility()==View.VISIBLE&&text("bannerTitle").equals("Fan offline")&&button("connect").getVisibility()==View.VISIBLE&&text("connect").equals("Reconnect"),"offline: says so and offers Reconnect");check(said("power").contains("Last reported"),"offline freshness label");check(!button("power").isEnabled(),"offline controls disabled");check(!dialFlag("running")&&!dialFlag("enabled"),"offline stops animation and locks the dial");});
        ui(()->button("connect").performClick());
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
        Thread.sleep(300);ui(()->{callActivityOnStart(activity);callActivityOnResume(activity);});until("foreground reopens discovery",()->field(activity,"listener")!=null);
        fan.state(18);until("discovery works after resume",()->text("status").equals("Speed 2"));
        section("background cleanup, multicast-lock release, foreground socket restart and fresh state reception");
    }
    void restorePreferences(){if(preferences==null||savedPreferences==null)return;SharedPreferences.Editor e=preferences.edit().clear();for(Map.Entry<String,?> item:savedPreferences.entrySet()){Object v=item.getValue();if(v instanceof String)e.putString(item.getKey(),(String)v);else if(v instanceof Float)e.putFloat(item.getKey(),(Float)v);else if(v instanceof Integer)e.putInt(item.getKey(),(Integer)v);else if(v instanceof Long)e.putLong(item.getKey(),(Long)v);else if(v instanceof Boolean)e.putBoolean(item.getKey(),(Boolean)v);}e.commit();}
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){Bundle result=new Bundle();boolean success=false;try{
        protocol();android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;getUiAutomation().setServiceInfo(info);preferences=getTargetContext().getSharedPreferences("MainActivity",0);savedPreferences=new HashMap<>(preferences.getAll());
        Intent intent=new Intent(Intent.ACTION_MAIN).setClassName("local.atomcontrol.mobile","local.atomcontrol.mobile.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        activity=startActivitySync(intent);until("discovery socket starts",()->field(activity,"listener")!=null);
        connectionAndSettings();try(Fan fan=new Fan()){controls(fan);recovery(fan);relay();}
        success=true;report.append("PASS: ").append(checks).append(" assertions completed; no physical-fan traffic.\n");
    }catch(Throwable e){report.append("FAIL: ").append(e).append('\n');for(StackTraceElement frame:e.getStackTrace())report.append("  ").append(frame).append('\n');}
    finally{restorePreferences();if(activity!=null)ui(()->activity.finish());result.putString("stream",report.toString());finish(success?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);}}
}
