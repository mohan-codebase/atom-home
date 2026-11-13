package local.atomcontrol.mobile;
import android.view.View;
import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.*;
import org.json.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.lang.reflect.*;
public class AndroidChecks extends Instrumentation {
 public void onCreate(Bundle args){super.onCreate(args);start();}
 void check(boolean value,String what){if(!value)throw new AssertionError(what);}
 Object get(Object obj,String name)throws Exception{Field f=obj.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(obj);}
 public void onStart(){Bundle result=new Bundle();try{
  byte[] plain="{\"device_id\":\"001122334455\",\"message_id\":\"plain\",\"state_string\":\"20,END\"}".getBytes(StandardCharsets.UTF_8);
  FanProtocol.Packet p=FanProtocol.parse(plain,plain.length);check(p!=null&&p.state.speed==4&&p.state.power,"plain state");
  StringBuilder hex=new StringBuilder();for(byte b:plain)hex.append(String.format("%02x",b&255));byte[] encoded=hex.toString().getBytes(StandardCharsets.UTF_8);p=FanProtocol.parse(encoded,encoded.length);check(p!=null&&p.state.speed==4,"hex state");
  check(FanProtocol.parse("invalid".getBytes(),7)==null,"invalid packet");
  byte[] hi=FanProtocol.peerPacket("abcdef12-3456","Mohan's Mac","Mac","A1B2C3D4E5F6","192.168.1.50",false);FanProtocol.Peer peer=FanProtocol.parsePeer(hi,hi.length);
  check(peer!=null&&peer.name.equals("Mohan's Mac")&&peer.fan.equals("a1b2c3d4e5f6")&&peer.fanIP.equals("192.168.1.50")&&!peer.bye,"peer round trip");
  for(String bad:new String[]{"{}","{\"app\":\"atomcontrol\",\"v\":2,\"id\":\"abcdef12\",\"platform\":\"Mac\"}","{\"app\":\"atomcontrol\",\"v\":1,\"id\":\"x\",\"platform\":\"Mac\"}","{\"app\":\"atomcontrol\",\"v\":1,\"id\":\"abcdef12\",\"platform\":\"Linux\"}","not json"}){byte[] b=bad.getBytes(StandardCharsets.UTF_8);check(FanProtocol.parsePeer(b,b.length)==null,"reject bad peer "+bad);}
  byte[] odd="{\"app\":\"atomcontrol\",\"v\":1,\"id\":\"abcdef12\",\"platform\":\"Android\",\"fan\":\"zzz\",\"fanIP\":\"nope\"}".getBytes(StandardCharsets.UTF_8);FanProtocol.Peer o=FanProtocol.parsePeer(odd,odd.length);check(o!=null&&o.fan==null&&o.fanIP==null,"sanitize peer fan fields");
  check(FanProtocol.command("speed",4).getBoolean("power"),"speed powers on");
  boolean rejected=false;try{FanProtocol.command("speed",7);}catch(IllegalArgumentException e){rejected=true;}check(rejected,"range validation");
  Intent i=new Intent(Intent.ACTION_MAIN).setClassName("local.atomcontrol.mobile","local.atomcontrol.mobile.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  Activity activity=startActivitySync(i);waitForIdleSync();Thread.sleep(1000);
  runOnMainSync(()->{try{
   check(String.valueOf(((View)get(activity,"power")).getContentDescription()).contains("unknown"),"unknown power is explicit");
   check(String.valueOf(((View)get(activity,"light")).getContentDescription()).contains("unknown"),"unknown light is explicit");
   check(!((View)get(activity,"power")).isSelected(),"unknown power is not highlighted");
  }catch(Exception e){throw new RuntimeException(e);}});
  try(DatagramSocket socket=new DatagramSocket()){
   byte[] beacon="001122334455_S2".getBytes(StandardCharsets.UTF_8);socket.send(new DatagramPacket(beacon,beacon.length,InetAddress.getByName("127.0.0.1"),5625));
   Thread.sleep(300);socket.send(new DatagramPacket(encoded,encoded.length,InetAddress.getByName("127.0.0.1"),5625));
  }
  long stateDeadline=SystemClock.elapsedRealtime()+4000;boolean[] stateReady={false};
  while(!stateReady[0]&&SystemClock.elapsedRealtime()<stateDeadline){runOnMainSync(()->{try{Object current=get(activity,"dial");stateReady[0]=(boolean)get(current,"running")&&(int)get(current,"speed")==4;}catch(Exception e){throw new RuntimeException(e);}});if(!stateReady[0])Thread.sleep(50);}
  check(stateReady[0],"state received before deadline");
  check("001122334455".equals(get(activity,"selected")),"real UDP discovery");
  runOnMainSync(()->{try{
   check(((View)get(activity,"power")).isSelected(),"reported power highlights On");
   check((int)get(get(activity,"dial"),"level")==4,"dial shows only the reported speed");
   check(String.valueOf(((View)get(activity,"light")).getContentDescription()).contains("Light off"),"reported light off is explicit");
   check(String.valueOf(((View)get(activity,"sleep")).getContentDescription()).contains("Sleep off"),"reported sleep off is explicit");
  }catch(Exception e){throw new RuntimeException(e);}});
  Object art=get(activity,"dial");check((boolean)get(art,"running")&&(int)get(art,"speed")==4,"state drives animation");
  try(DatagramSocket receiver=new DatagramSocket(5600,InetAddress.getByName("127.0.0.1"))){receiver.setSoTimeout(2000);
   runOnMainSync(()->{try{Method m=activity.getClass().getDeclaredMethod("send",String.class,int.class);m.setAccessible(true);m.invoke(activity,"speed",3);}catch(Exception e){throw new RuntimeException(e);}});
   byte[] bytes=new byte[1024];DatagramPacket packet=new DatagramPacket(bytes,bytes.length);receiver.receive(packet);JSONObject j=new JSONObject(new String(bytes,0,packet.getLength(),StandardCharsets.UTF_8));check(j.getInt("speed")==3&&j.getBoolean("power"),"real UDP command envelope");
  }
  runOnMainSync(()->{try{
   FanProtocol.Packet state=new FanProtocol.Packet();state.id="001122334455";state.messageId="off-with-features";state.state=new FanProtocol.State(164);
   Method accept=activity.getClass().getDeclaredMethod("accept",FanProtocol.Packet.class,String.class);accept.setAccessible(true);accept.invoke(activity,state,"127.0.0.1");
   check(!((View)get(activity,"power")).isSelected()&&String.valueOf(((View)get(activity,"power")).getContentDescription()).contains("Fan off"),"reported power shows Off");
   check((int)get(get(activity,"dial"),"level")==0,"fan off clears the dial");
   check(((View)get(activity,"light")).isSelected()&&String.valueOf(((View)get(activity,"light")).getContentDescription()).contains("Light on"),"light on remains independent of fan power");
   check(((View)get(activity,"sleep")).isSelected(),"reported sleep on highlighted");
   Object device=((java.util.Map<?,?>)get(activity,"devices")).get(state.id);Field lastSeen=device.getClass().getDeclaredField("lastSeen");lastSeen.setAccessible(true);lastSeen.setLong(device,SystemClock.elapsedRealtime()-9000);
   Method update=activity.getClass().getDeclaredMethod("update");update.setAccessible(true);update.invoke(activity);
   check(String.valueOf(((View)get(activity,"power")).getContentDescription()).contains("Last reported"),"offline state clearly marked last reported");
   check(!((View)get(activity,"power")).isEnabled()&&String.valueOf(((View)get(activity,"power")).getContentDescription()).contains("Fan off"),"offline state visible with controls disabled");
  }catch(Exception e){throw new RuntimeException(e);}});
  result.putString("stream","PASS: control states (unknown/on/off/offline), Android plain/hex state, invalid input, bounds, UDP discovery, animation state, outgoing command\n");finish(Activity.RESULT_OK,result);
 }catch(Throwable e){result.putString("stream","FAIL: "+e.toString()+"\n");finish(Activity.RESULT_CANCELED,result);}}
}
