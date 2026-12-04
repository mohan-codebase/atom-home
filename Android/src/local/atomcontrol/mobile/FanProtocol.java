package local.atomcontrol.mobile;
import org.json.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class FanProtocol {
    public static final class Packet {
        public String id, series, messageId;
        public State state;
    }
    public static final class State {
        public boolean power, light, sleep;
        public int speed, timer;
        public final long raw;
        public State(long bits) { raw=bits;power=(bits&16)!=0;light=(bits&32)!=0;sleep=(bits&128)!=0;speed=(int)(bits&7);timer=(int)((bits&0x0F0000)>>16); }
        static final int[] TIMER_HOURS={0,1,2,3,6};
        /** The timer as the setting the apps send: 0 off, 1 = 1 hour, 2 = 2 hours, 3 = 3 hours, 4 = 6 hours. The fan reports
         *  the hours in `timer` (6 for the six-hour setting, checked on an S2); 4 is accepted too, in case a fan reports the setting. */
        public int timerPreset(){return timer>=1&&timer<=3?timer:(timer==4||timer==6)?4:0;}
        /** Minutes of the timer already used when this report was made (the fan counts in steps of four minutes). */
        public int timerElapsedMinutes(){return (int)((raw>>>24)&0xff)*4;}
        /** Minutes left on the timer for a report heard `agoMs` ago; -1 when no timer runs or it has ended. */
        public int timerMinutesLeft(long agoMs){int p=timerPreset();if(p==0)return -1;double left=TIMER_HOURS[p]*60-timerElapsedMinutes()-agoMs/60000.0;return left>0?(int)Math.ceil(left):-1;}
        /** A reported timer may still be running: its full length (plus a margin) has not passed since the report. */
        public boolean timerMayBeRunning(long agoMs){if(timer==0)return false;int p=timerPreset();return agoMs<(p==0?6:TIMER_HOURS[p])*3600000L+120000;}
    }
    /** A real packet is one flat object. Deep nesting is refused before it is parsed: it could overflow the reader's stack
     *  and close the app. */
    static boolean tooDeep(String text){int open=0;for(int i=0;i<text.length();i++){char c=text.charAt(i);if((c=='{'||c=='[')&&++open>16)return true;}return false;}
    public static Packet parse(byte[] bytes, int count) {
        if(count<1||count>8192)return null;
        String text=new String(bytes,0,count,StandardCharsets.UTF_8).trim();
        Packet p=new Packet();
        if(text.matches("[0-9a-fA-F]{12}_[A-Za-z0-9]{1,3}")) {
            p.id=text.substring(0,12).toLowerCase(Locale.ROOT);p.series=text.substring(13);return p;
        }
        try {
            if(text.length()%2==0&&text.matches("[0-9a-fA-F]+")) {
                byte[] decoded=new byte[text.length()/2];
                for(int i=0;i<decoded.length;i++)decoded[i]=(byte)Integer.parseInt(text.substring(i*2,i*2+2),16);
                text=new String(decoded,StandardCharsets.UTF_8);
            }
            if(tooDeep(text))return null;
            JSONObject json=new JSONObject(text);
            p.id=json.getString("device_id").toLowerCase(Locale.ROOT);
            if(!p.id.matches("[0-9a-f]{12}"))return null;
            p.messageId=json.getString("message_id");
            String first=json.getString("state_string").split(",",-1)[0];
            if(!first.matches("[0-9]+"))return null;
            long bits=Long.parseLong(first);if(bits>0xffffffffL)return null;
            p.state=new State(bits);return p;
        }catch(Exception|StackOverflowError e){return null;}
    }
    public static JSONObject command(String key,int value) throws JSONException {
        JSONObject j=new JSONObject();
        switch(key) {
            case "power":case "led":case "sleep": j.put(key,value!=0);break;
            case "speed":if(value<1||value>6)throw new IllegalArgumentException();j.put("power",true);j.put(key,value);break;
            case "timer":if(value<0||value>4)throw new IllegalArgumentException();j.put(key,value);break;
            case "brightness":if(value<10||value>100)throw new IllegalArgumentException();j.put(key,value);break;
            default:throw new IllegalArgumentException();
        }return j;
    }
    public static boolean confirmed(String key,int value,State s) {
        switch(key){case "power":return s.power==(value!=0);case "speed":return s.power&&s.speed==value;case "led":return s.light==(value!=0);case "sleep":return s.sleep==(value!=0);case "timer":return s.timerPreset()==value;default:return false;}
    }
    /** Presence announcement exchanged between Atom Control apps on UDP 5627 (never sent to the fan). */
    public static final int PEER_PORT=5627;
    public static final class Peer {
        public String id,name,platform,fan,fanIP,ip;public boolean bye,reply;public long lastSeen;
        /** Last fan state bits the peer heard, and when (Unix seconds); -1 when absent. */
        public long state=-1,stateAt=-1;
        /** Fan series, and whether the peer hears the fan itself (so others may connect through it). */
        public String series;public boolean direct;
        /** Seconds since the peer heard that state (clock-independent, preferred over stateAt); -1 when absent. */
        public double stateAge=-1;
        /** Asks every device to answer right away with its latest report. */
        public boolean sync;
    }
    public static byte[] peerPacket(String id,String name,String platform,String fan,String fanIP,boolean bye) {return peerPacket(id,name,platform,fan,fanIP,bye,false);}
    public static byte[] peerPacket(String id,String name,String platform,String fan,String fanIP,boolean bye,boolean reply) {return peerPacket(id,name,platform,fan,fanIP,bye,reply,-1,-1,null,false);}
    public static byte[] peerPacket(String id,String name,String platform,String fan,String fanIP,boolean bye,boolean reply,long state,long stateAt,String series,boolean direct) {return peerPacket(id,name,platform,fan,fanIP,bye,reply,state,stateAt,series,direct,-1,false);}
    public static byte[] peerPacket(String id,String name,String platform,String fan,String fanIP,boolean bye,boolean reply,long state,long stateAt,String series,boolean direct,double stateAge,boolean sync) {
        try{JSONObject j=new JSONObject();j.put("app","atomcontrol");j.put("v",1);j.put("id",id);j.put("name",name);j.put("platform",platform);
            if(fan!=null)j.put("fan",fan);if(fanIP!=null)j.put("fanIP",fanIP);if(bye)j.put("bye",true);if(reply)j.put("reply",true);
            if(state>=0&&stateAt>0){j.put("state",state);j.put("stateAt",stateAt);}
            if(state>=0&&stateAge>=0)j.put("stateAge",Math.round(stateAge*10)/10.0);if(sync)j.put("sync",true);
            if(series!=null&&!series.isEmpty())j.put("series",series);if(direct)j.put("direct",true);
            return j.toString().getBytes(StandardCharsets.UTF_8);}catch(JSONException e){return new byte[0];}
    }
    public static Peer parsePeer(byte[] bytes,int count) {
        if(count<1||count>1024)return null;
        try{String text=new String(bytes,0,count,StandardCharsets.UTF_8);if(tooDeep(text))return null;JSONObject j=new JSONObject(text);
            if(!"atomcontrol".equals(j.optString("app"))||j.optInt("v")!=1)return null;
            Peer p=new Peer();p.id=j.getString("id");if(!p.id.matches("[A-Za-z0-9-]{8,64}"))return null;
            p.platform=j.getString("platform");if(!java.util.Arrays.asList("Mac","iPhone","iPad","Android","Windows").contains(p.platform))return null;
            String name=j.optString("name",p.platform).replaceAll("[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}\\p{Co}\\p{Cs}\\p{Cn}]","").trim();/* no control, bidi or zero-width characters */p.name=name.isEmpty()?p.platform:name.substring(0,Math.min(40,name.length()));
            String fan=j.has("fan")?j.getString("fan").toLowerCase(Locale.ROOT):null;
            p.fan=fan!=null&&(fan.matches("[0-9a-f]{12}")||fan.startsWith("manual-"))?fan:null;
            String ip=j.has("fanIP")?j.getString("fanIP"):null;p.fanIP=ip!=null&&ip.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")?ip:null;
            p.bye=j.optBoolean("bye",false);p.reply=j.optBoolean("reply",false);
            long st=j.optLong("state",-1),at=j.optLong("stateAt",-1);double age=j.optDouble("stateAge",-1);
            if(st>=0&&st<=0xffffffffL){boolean atOk=at>1600000000L&&at<4000000000L,ageOk=!Double.isNaN(age)&&age>=0&&age<7*86400;
                if(atOk||ageOk){p.state=st;if(atOk)p.stateAt=at;if(ageOk)p.stateAge=age;}}
            p.sync=j.optBoolean("sync",false);
            String series=j.optString("series","");p.series=series.matches("[A-Za-z0-9]{1,4}")?series:null;p.direct=j.optBoolean("direct",false);
            return p;
        }catch(Exception|StackOverflowError e){return null;}
    }
}
