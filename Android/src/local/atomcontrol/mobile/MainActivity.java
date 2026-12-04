package local.atomcontrol.mobile;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.wifi.WifiManager;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import android.animation.ValueAnimator;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.IntConsumer;

public class MainActivity extends Activity {
    static final int GREEN=Color.rgb(48,209,88);
    /** Boost: one solid ice blue instead of champagne, set in applyTheme(). */
    static int BOOST=Color.rgb(120,190,255);
    /** Obsidian with ivory controls (Dark) or ivory with ink controls (Light); champagne marks what is on.
     *  KEY is the colour of the solid controls (round keys, knob, slider), INK what is drawn on them; ON_GOLD is drawn on champagne. */
    static final int ON_GOLD=Color.rgb(23,25,29);
    static boolean DARK=true;
    static int GOLD_HI=Color.rgb(240,220,176), GOLD_LO=Color.rgb(170,130,70), BG_TOP=Color.rgb(22,25,31), BG_END=Color.rgb(6,7,9);
    static int GOLD=Color.rgb(207,174,120), FG=Color.rgb(244,239,231), BG=Color.rgb(13,15,18), SURF=Color.rgb(21,24,29), WELL=Color.rgb(21,24,29), MUTED=Color.rgb(156,151,143), TILE=Color.rgb(27,31,38), KEY=Color.rgb(244,239,231), INK=Color.rgb(13,15,18);
    static final String[] THEMES={"system","light","dark"}, THEME_TITLES={"Automatic","Light","Dark"};
    static final String[] TIMER_TITLES={"Off","1 hour","2 hours","3 hours","6 hours"};
    /** Accent colours, the same as the Mac and Windows apps: base, highlight, shade and text tones, dark then light. The fields keep the name GOLD from when it was the only one. */
    static final String[] ACCENTS={"gold","rose","sage","lavender","silver"}, ACCENT_TITLES={"Gold","Rose","Sage","Lavender","Silver"};
    static final int[][][] ACCENT_TONES={
        {{212,178,122,240,220,176,170,130,70,212,178,122},{198,162,102,232,208,160,172,134,76,140,104,44}},
        {{226,150,142,246,200,192,184,104,98,226,150,142},{214,132,124,240,186,178,176,96,90,160,72,66}},
        {{150,190,150,200,226,196,98,142,100,150,190,150},{128,170,128,186,214,182,88,130,90,66,112,70}},
        {{176,160,232,214,204,250,126,108,196,176,160,232},{156,138,220,204,192,244,112,94,186,98,78,176}},
        {{196,200,208,236,238,242,140,146,156,196,200,208},{168,174,184,220,224,230,122,128,140,86,92,104}}};
    static int GOLD_TEXT=Color.rgb(212,178,122);
    static int goldText(){return GOLD_TEXT;}
    static int tone(int[] t,int i){return Color.rgb(t[i*3],t[i*3+1],t[i*3+2]);}
    int accentIndex(){return Math.max(0,Arrays.asList(ACCENTS).indexOf(accentName()));}
    String accentName(){return getPreferences(0).getString("accent","gold");}
    String customHex(){return getPreferences(0).getString("customAccent","");}

    /** Custom accent: one picked colour becomes the four tones (base, highlight, shade, text) as 12 numbers, like ACCENT_TONES.
     *  Same steps as CustomAccent in src/Theme.swift and customTones() in the Windows app.js. */
    static final String CUSTOM_STARTER="#4FB6A8";
    static int[] parseHex(String h){if(h==null)return null;String d=h.startsWith("#")?h.substring(1):h;if(d.length()!=6)return null;
        try{int v=Integer.parseInt(d,16);return new int[]{(v>>16)&255,(v>>8)&255,v&255};}catch(NumberFormatException e){return null;}}
    static int[] mixRGB(int[] a,int[] b,double t){int[] o=new int[3];for(int i=0;i<3;i++)o[i]=(int)Math.round(a[i]+(b[i]-a[i])*t);return o;}
    static double luminance(int[] c){double[] w={.2126,.7152,.0722};double s=0;for(int i=0;i<3;i++){double v=c[i]/255.0;v=v<=.04045?v/12.92:Math.pow((v+.055)/1.055,2.4);s+=w[i]*v;}return s;}
    static double contrast(int[] a,int[] b){double x=luminance(a),y=luminance(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
    static int[] customTones(String hex,boolean dark){
        int[] W={255,255,255},K={0,0,0},ink={23,25,29},paper={241,236,228};
        int[] base=parseHex(hex);if(base==null)base=parseHex(CUSTOM_STARTER);
        for(int i=0;i<20&&contrast(base,ink)<4.5;i++)base=mixRGB(base,W,.12);   // keep dark glyphs on it readable
        int[][] t;
        if(dark)t=new int[][]{base,mixRGB(base,W,.5),mixRGB(base,K,.25),base};
        else{int[] text=mixRGB(base,K,.35);for(int i=0;i<20&&contrast(text,paper)<4.5;i++)text=mixRGB(text,K,.12);t=new int[][]{mixRGB(base,K,.06),mixRGB(base,W,.4),mixRGB(base,K,.2),text};}
        int[] out=new int[12];for(int i=0;i<4;i++)System.arraycopy(t[i],0,out,i*3,3);return out;}
    static int fg(int alpha){return Color.argb(alpha,Color.red(FG),Color.green(FG),Color.blue(FG));}
    void applyTheme(){
        String a=getPreferences(0).getString("appearance","system");
        boolean night=(getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;
        DARK=a.equals("dark")||(!a.equals("light")&&night);
        BOOST=DARK?Color.rgb(120,190,255):Color.rgb(36,120,210);
        if(DARK){GOLD=Color.rgb(212,178,122);GOLD_HI=Color.rgb(240,220,176);GOLD_LO=Color.rgb(170,130,70);FG=Color.rgb(246,241,233);BG=Color.rgb(12,14,17);BG_TOP=Color.rgb(24,27,34);BG_END=Color.rgb(5,6,8);SURF=Color.rgb(20,23,28);MUTED=Color.rgb(150,146,139);TILE=Color.rgb(28,32,39);KEY=FG;INK=BG;}
        else{GOLD=Color.rgb(198,162,102);GOLD_HI=Color.rgb(232,208,160);GOLD_LO=Color.rgb(172,134,76);BG_TOP=Color.rgb(250,247,241);BG_END=Color.rgb(232,224,212);FG=Color.rgb(23,25,29);BG=Color.rgb(241,236,228);SURF=Color.rgb(248,245,239);MUTED=Color.rgb(112,107,99);TILE=Color.rgb(228,221,210);KEY=FG;INK=Color.rgb(244,239,231);setTheme(R.style.AppTheme_Light);}
        WELL=SURF;
        int[] t="custom".equals(accentName())?customTones(customHex(),DARK):ACCENT_TONES[accentIndex()][DARK?0:1];GOLD=tone(t,0);GOLD_HI=tone(t,1);GOLD_LO=tone(t,2);GOLD_TEXT=tone(t,3);}
    /** A row of colour dots for the accent; the chosen one has a ring. Choosing rebuilds the screen, like the theme.
     *  The last dot is your own colour: with none picked yet, or once it is chosen, a tap opens the colour picker; otherwise a tap chooses it. */
    LinearLayout swatches(){
        LinearLayout box=row();String current=accentName();String hex=customHex();boolean picked=parseHex(hex)!=null;
        for(int i=0;i<=ACCENTS.length;i++){final boolean custom=i==ACCENTS.length;final String name=custom?"custom":ACCENTS[i];boolean chosen=name.equals(current);
            FrameLayout cell=new FrameLayout(this);cell.setClickable(true);cell.setFocusable(true);cell.setSelected(chosen);
            cell.setContentDescription((custom?(picked?"Custom colour":"Pick a custom colour"):"Accent "+ACCENT_TITLES[i])+(chosen?", selected":""));
            if(chosen){GradientDrawable ring=new GradientDrawable();ring.setShape(GradientDrawable.OVAL);ring.setStroke(dp(2),FG);cell.setBackground(ring);}
            View dot=new View(this);GradientDrawable fill;
            if(custom&&!picked){fill=new GradientDrawable();fill.setGradientType(GradientDrawable.SWEEP_GRADIENT);
                fill.setColors(new int[]{Color.rgb(235,87,87),Color.rgb(240,200,80),Color.rgb(110,200,120),Color.rgb(80,190,220),Color.rgb(90,120,230),Color.rgb(190,100,220),Color.rgb(235,87,87)});}
            else{int[] t=custom?customTones(hex,DARK):ACCENT_TONES[i][DARK?0:1];fill=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{tone(t,1),tone(t,0),tone(t,2)});}
            fill.setShape(GradientDrawable.OVAL);fill.setStroke(1,fg(36));dot.setBackground(fill);
            cell.addView(dot,new FrameLayout.LayoutParams(dp(30),dp(30),Gravity.CENTER));
            if(custom&&!picked){TextView plus=text("+",18,Color.WHITE);plus.setTypeface(MEDIUM);plus.setGravity(Gravity.CENTER);plus.setShadowLayer(dp(2),0,dp(1),0x59000000);cell.addView(plus,new FrameLayout.LayoutParams(-1,-1));}
            cell.setOnClickListener(v->{tapHaptic(v);
                if(custom&&(!picked||"custom".equals(accentName()))){pickColour(picked?hex:CUSTOM_STARTER);return;}
                if(name.equals(accentName()))return;
                getPreferences(0).edit().putString("accent",name).apply();recreate();});
            FrameLayout slot=new FrameLayout(this);slot.addView(cell,new FrameLayout.LayoutParams(dp(40),dp(40),Gravity.CENTER));
            box.addView(slot,new LinearLayout.LayoutParams(0,dp(40),1));}
        return box;}
    /** Android has no colour picker of its own: hue, saturation and brightness sliders with a live dot. */
    void pickColour(String start){
        int[] c=parseHex(start);float[] hsv=new float[3];Color.RGBToHSV(c[0],c[1],c[2],hsv);
        LinearLayout box=column();box.setPadding(dp(24),dp(16),dp(24),0);
        View preview=new View(this);GradientDrawable pd=new GradientDrawable();pd.setShape(GradientDrawable.OVAL);pd.setStroke(1,fg(36));preview.setBackground(pd);
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(dp(56),dp(56));pp.gravity=Gravity.CENTER_HORIZONTAL;pp.bottomMargin=dp(8);box.addView(preview,pp);
        SeekBar hue=colourBar(box,"Hue",359,Math.round(hsv[0])),sat=colourBar(box,"Saturation",100,Math.round(hsv[1]*100)),val=colourBar(box,"Brightness",100,Math.round(hsv[2]*100));
        final int[] chosen=new int[1];
        Runnable update=()->{float h=hue.getProgress(),sa=sat.getProgress()/100f,va=val.getProgress()/100f;chosen[0]=Color.HSVToColor(new float[]{h,sa,va});pd.setColor(chosen[0]);
            int[] rainbow=new int[7];for(int i=0;i<7;i++)rainbow[i]=Color.HSVToColor(new float[]{i*60%360,1,1});
            track(hue,rainbow);track(sat,new int[]{Color.HSVToColor(new float[]{h,0,va}),Color.HSVToColor(new float[]{h,1,va})});track(val,new int[]{Color.BLACK,Color.HSVToColor(new float[]{h,sa,1})});};
        SeekBar.OnSeekBarChangeListener live=new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int p,boolean user){update.run();}};
        hue.setOnSeekBarChangeListener(live);sat.setOnSeekBarChangeListener(live);val.setOnSeekBarChangeListener(live);update.run();
        new AlertDialog.Builder(this).setTitle("Custom colour").setView(box).setNegativeButton("Cancel",null)
            .setPositiveButton("Use colour",(d,w)->{int col=chosen[0];getPreferences(0).edit().putString("customAccent",String.format(Locale.ROOT,"#%02X%02X%02X",Color.red(col),Color.green(col),Color.blue(col))).putString("accent","custom").apply();recreate();})
            .show();}
    SeekBar colourBar(LinearLayout box,String label,int max,int value){
        TextView t=text(label,13,MUTED);t.setPadding(0,dp(8),0,0);box.addView(t);
        SeekBar b=new SeekBar(this);b.setContentDescription(label);b.setMax(max);b.setProgress(value);b.setProgressDrawable(new ColorDrawable(Color.TRANSPARENT));b.setThumbTintList(ColorStateList.valueOf(FG));
        box.addView(b,new LinearLayout.LayoutParams(-1,dp(36)));return b;}
    /** The slider's track: a rounded gradient strip drawn as its background, inset to the thumb's travel. */
    void track(SeekBar b,int[] colours){GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,colours);g.setCornerRadius(dp(4));g.setStroke(1,fg(36));
        b.setBackground(new InsetDrawable(g,b.getPaddingLeft(),dp(13),b.getPaddingRight(),dp(13)));}
    final Handler main=new Handler(Looper.getMainLooper());
    final ExecutorService sender=Executors.newSingleThreadExecutor();
    final LinkedHashMap<String,Device> devices=new LinkedHashMap<>();
    volatile DatagramSocket listener, peerSocket;
    final LinkedHashMap<String,FanProtocol.Peer> peers=new LinkedHashMap<>();
    String deviceId, presenceError;
    int ticks=0;
    volatile int generation=0;
    WifiManager.MulticastLock wifiLock;
    String selected, pendingKey, pendingId;
    /** The fan the user chose, kept across launches. Another fan answering first is shown meanwhile but doesn't replace it. */
    String preferred;
    void prefer(String id){preferred=id;getPreferences(0).edit().putString("selectedFan",id).apply();}
    /** What this phone last asked each fan for ("<fan id>.power" / ".light"). Only used to choose the next Power or Light
     *  toggle while the fan's state is unknown, so a second tap can turn it off again. Never shown as the fan's state. */
    final HashMap<String,Boolean> asked=new HashMap<>();
    boolean nextPower(){Device x=device();if(x==null)return true;Boolean v=asked.get(x.id+".power");if(x.state!=null)v=x.state.power;return !(v!=null&&v);}
    boolean nextLight(){Device x=device();if(x==null)return true;Boolean v=asked.get(x.id+".light");if(x.state!=null)v=x.state.light;return !(v!=null&&v);}
    boolean nextSleep(){Device x=device();return !(x!=null&&x.state!=null&&x.state.sleep);}
    int pendingValue, requestGeneration=0;
    /** Minutes left on the fan's own timer, wherever it was set (here, the remote, another device); -1 when none runs. */
    int timerLeft(){Device d=device();if(d==null||!d.online()||d.state==null||d.stateSeen==0)return -1;return d.state.timerMinutesLeft(SystemClock.elapsedRealtime()-d.stateSeen);}
    /** The timer shown (index into TIMER_TITLES): the one just asked for while the fan is answering, otherwise the one the fan reports. */
    int timerShown(){if("timer".equals(pendingKey))return pendingValue;Device d=device();return timerLeft()<0?0:d.state.timerPreset();}
    /** "1 h 35 min left", from the fan's own count. */
    static String left(int minutes){return minutes>=60?(minutes/60)+" h "+(minutes%60)+" min left":Math.max(minutes,1)+" min left";}
    boolean syncing=false, lightToMax=false;
    float pace=1;

    FrameLayout frame;
    TextView title,connection,status,detail,notice,syncChip,bannerTitle,bannerText,brightnessValue,brightnessHint;
    View dot,settingsPage;
    TextView settingsButton;
    Dial dial;
    PowerKey power;SettingRow light,sleep,timer;LinearLayout connLine;
    LinearLayout controls,banner,tips;TextView problemName;ImageView problemIcon;FanMini problemFan;Button problemSecond;
    ProgressBar searching;
    Button connect;
    SeekBar brightness;
    /** The sheet on screen (devices, connect, timer), dismissed when the activity goes away so its window isn't leaked. */
    Dialog openDialog;

    static final class Device {
        String id,ip,series="",messageId,stateVia;long lastSeen,stateSeen;boolean manual,relayed;
        /** When this phone last had proof that the fan is on the network it is on now: the fan's own packet, another device
         *  that hears it, or the user connecting to it by address. A remembered fan has none until then. 0 = never. */
        long heardAt;
        /** When the fan itself last reported its state to this phone, and when this phone last asked it to settle a report
         *  from another device that disagreed with the fan's own. 0 = never. */
        long directAt,verifyAt;
        FanProtocol.State state;
        boolean online(){return manual||SystemClock.elapsedRealtime()-lastSeen<8000;}
        boolean supported(){return Arrays.asList("S1","S2","S3").contains(series);}
    }

    // ---- Small building blocks -------------------------------------------------------------------------------
    int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    /** Text weights: hairline 200 (big numbers), thin 400 (titles), body 500, medium 600, bold 800.
     *  Android 9+ takes exact weights; older phones use the nearest Roboto style. */
    static Typeface weight(int w,Typeface older){return Build.VERSION.SDK_INT>=28?Typeface.create(Typeface.DEFAULT,w,false):older;}
    static final Typeface HAIR=weight(200,Typeface.create("sans-serif-light",Typeface.NORMAL)), THIN=weight(400,Typeface.DEFAULT),
        BODY=weight(500,Typeface.create("sans-serif-medium",Typeface.NORMAL)), MEDIUM=weight(600,Typeface.create("sans-serif-medium",Typeface.NORMAL)),
        BOLD=weight(800,Typeface.DEFAULT_BOLD);
    /** The ground: a slow fall from a lit top to a deep foot, so the screen has depth instead of one flat colour. */
    Drawable ground(){return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{BG_TOP,BG,BG_END});}
    /** A solid round key (ivory on obsidian, ink on ivory) with a faint sheen, standing a little off the ground. */
    Drawable keyFace(){GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{DARK?Color.WHITE:Color.rgb(52,55,62),KEY});g.setShape(GradientDrawable.OVAL);return pressable(g,28);}
    TextView text(String value,int size,int color){TextView t=new TextView(this);t.setTypeface(BODY);t.setText(value);t.setTextSize(size);t.setTextColor(color);return t;}
    GradientDrawable round(int color,float radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    /** A rounded background that ripples when pressed. */
    Drawable pressable(Drawable content,float radius){return new RippleDrawable(ColorStateList.valueOf(fg(44)),content,round(Color.WHITE,radius));}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setClipChildren(false);l.setClipToPadding(false);return l;}
    LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setClipChildren(false);r.setClipToPadding(false);return r;}
    /** A flat rounded panel: a soft translucent fill, a darker one when it is a recess (sunk), or a solid colour.
     *  It darkens a little while pressed. */
    final class Mould extends Drawable {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final RectF r=new RectF();final float radius,depth;final boolean sunken;final int fill;boolean down=false;
        /** fill: a colour for the face, or 0 for the moulded face that catches the light. */
        Mould(float radiusDp,float depthDp,boolean sunk,int fill){radius=dp(radiusDp);depth=dp(depthDp);sunken=sunk;this.fill=fill;}
        @Override public boolean isStateful(){return true;}
        @Override protected boolean onStateChange(int[] states){boolean now=false;for(int state:states)if(state==android.R.attr.state_pressed)now=true;if(now==down)return false;down=now;invalidateSelf();return true;}
        @Override public void draw(Canvas c){r.set(getBounds());p.setStyle(Paint.Style.FILL);
            int colour=fill!=0&&fill!=BG?fill:sunken?Color.argb(56,0,0,0):fg(26);
            if(down)colour=fill!=0&&fill!=BG?Color.rgb(Math.round(Color.red(fill)*.9f),Math.round(Color.green(fill)*.9f),Math.round(Color.blue(fill)*.9f)):fg(48);
            p.setColor(colour);c.drawRoundRect(r,radius,radius,p);}
        @Override public void setAlpha(int a){}
        @Override public void setColorFilter(ColorFilter f){}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    void addSpace(LinearLayout root,int height){root.addView(new View(this),new LinearLayout.LayoutParams(1,dp(height)));}
    Button plainButton(String label,Runnable action){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(15);b.setTypeface(MEDIUM);b.setStateListAnimator(null);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);b.setPadding(dp(20),0,dp(20),0);b.setOnClickListener(v->{tapHaptic(v);action.run();});return b;}
    /** The one filled button on a surface: the main thing to do there. */
    Button primaryButton(String label,Runnable action){Button b=plainButton(label,action);b.setTextColor(INK);b.setBackground(new Mould(26,4,false,KEY));return b;}
    /** A quieter button beside or below a primary one. */
    Button quietButton(String label,Runnable action){Button b=plainButton(label,action);b.setTextColor(FG);b.setBackground(new Mould(26,4,false,0));return b;}
    void label(TextView view,String value){if(!value.contentEquals(view.getText()))view.setText(value);}
    void show(View v,boolean visible){int want=visible?View.VISIBLE:View.GONE;if(v.getVisibility()!=want)v.setVisibility(want);}
    void describe(View b,String name,String state){String description=name+", "+state;if(!description.contentEquals(b.getContentDescription()==null?"":b.getContentDescription()))b.setContentDescription(description);if(Build.VERSION.SDK_INT>=30&&!state.contentEquals(b.getStateDescription()==null?"":b.getStateDescription()))b.setStateDescription(state);}
    void padForBars(View v){v.setOnApplyWindowInsetsListener((x,insets)->{
        if(Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());x.setPadding(bars.left,bars.top,bars.right,bars.bottom);}
        else x.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
        return insets;});}

    /** One control on the main screen. A big tile (Power, Light) shows its state in large type and turns warm when on;
     *  a pill (Sleep, Timer) carries its state at the right and turns white when on. */
    final class Tile extends LinearLayout {
        final ImageView icon;final TextView name,value;final String spoken;final boolean big;
        /** A pill that turns champagne when on (Power, Light) rather than ivory (Sleep, Timer). */
        boolean warm=false;
        final GradientDrawable fill=new GradientDrawable(),ring=new GradientDrawable();
        Tile(String label,int drawable,boolean big,Runnable action){
            super(MainActivity.this);spoken=label;this.big=big;
            setOrientation(big?VERTICAL:HORIZONTAL);setGravity(big?Gravity.START:Gravity.CENTER_VERTICAL);
            if(big)setPadding(dp(18),dp(18),dp(18),dp(18));else setPadding(dp(7),0,dp(22),0);
            fill.setCornerRadius(dp(big?36:34));setBackground(pressable(fill,big?36:34));
            icon=new ImageView(MainActivity.this);icon.setImageResource(drawable);int pad=dp(big?14:13);icon.setPadding(pad,pad,pad,pad);ring.setShape(GradientDrawable.OVAL);icon.setBackground(ring);
            name=text(label,16,FG);name.setSingleLine(true);
            value=text("",big?30:15,FG);value.setSingleLine(true);if(big)value.setTypeface(HAIR);
            if(big){LinearLayout top=row();top.addView(icon,new LayoutParams(dp(54),dp(54)));LayoutParams np=new LayoutParams(-2,-2);np.leftMargin=dp(14);top.addView(name,np);addView(top);
                addView(new View(MainActivity.this),new LayoutParams(1,0,1));addView(value);}
            else{addView(icon,new LayoutParams(dp(50),dp(50)));LayoutParams np=new LayoutParams(0,-2,1);np.leftMargin=dp(12);addView(name,np);addView(value);}
            setClickable(true);setFocusable(true);setOnClickListener(v->{tapHaptic(v);action.run();});
        }
        void set(boolean on,boolean enabled,boolean dim,String shown,String state){
            boolean rich=big||warm;setSelected(on);setEnabled(enabled);setAlpha(dim?.45f:1);
            int ink=on?(rich?ON_GOLD:INK):FG;fill.setOrientation(GradientDrawable.Orientation.TL_BR);
            if(rich&&on)fill.setColors(new int[]{GOLD_HI,GOLD,GOLD_LO});else if(rich)fill.setColors(new int[]{DARK?Color.rgb(38,43,52):Color.rgb(240,235,226),TILE,DARK?Color.rgb(20,23,28):Color.rgb(220,212,200)});
            else if(on)fill.setColors(new int[]{DARK?Color.WHITE:Color.rgb(52,55,62),KEY});else fill.setColors(new int[]{fg(34),fg(18)});
            fill.setStroke(dp(1),on?(rich?Color.argb(120,255,240,205):Color.TRANSPARENT):fg(DARK?26:20));
            setElevation(on?dp(rich?12:6):0);if(Build.VERSION.SDK_INT>=28){setOutlineSpotShadowColor(rich?GOLD_LO:Color.BLACK);setOutlineAmbientShadowColor(rich?GOLD_LO:Color.BLACK);}
            ring.setColor(Color.TRANSPARENT);ring.setStroke(dp(1),on?(ink&0x00FFFFFF)|0x50000000:fg(80));icon.setColorFilter(ink);
            name.setTextColor(ink);value.setTextColor(ink);label(value,shown);describe(this,spoken,state);
        }
        @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
    }
    /** A row in a Settings panel: an icon, a name, and a switch (Light, Sleep) or a value and chevron (Timer) on the right.
     *  The switch only shows state: the row is the button, and the fan decides what the state is. */
    final class SettingRow extends LinearLayout {
        final ImageView icon;final TextView name,value,hint;final Switch toggle;final String spoken;final boolean nav;
        SettingRow(String label,int drawable,boolean nav,Runnable action){
            super(MainActivity.this);spoken=label;this.nav=nav;setGravity(Gravity.CENTER_VERTICAL);setMinimumHeight(dp(56));setPadding(dp(16),0,dp(16),0);
            icon=new ImageView(MainActivity.this);icon.setImageResource(drawable);icon.setColorFilter(MUTED);addView(icon,new LayoutParams(dp(26),dp(26)));
            name=text(label,16,FG);name.setSingleLine(true);LayoutParams np=new LayoutParams(0,-2,1);np.leftMargin=dp(14);
            LinearLayout texts=new LinearLayout(MainActivity.this);texts.setOrientation(VERTICAL);texts.addView(name);hint=text("",12,MUTED);hint.setVisibility(View.GONE);texts.addView(hint);addView(texts,np);
            value=text("",15,MUTED);value.setSingleLine(true);
            toggle=new Switch(MainActivity.this);toggle.setClickable(false);toggle.setFocusable(false);toggle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            int[][] states={{android.R.attr.state_checked},{}};
            toggle.setThumbTintList(new ColorStateList(states,new int[]{GOLD,MUTED}));toggle.setTrackTintList(new ColorStateList(states,new int[]{(GOLD&0x00FFFFFF)|0x70000000,fg(40)}));
            if(nav){addView(value);TextView chevron=text("›",22,MUTED);chevron.setPadding(dp(10),0,0,dp(2));chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);addView(chevron);}
            else addView(toggle);
            setBackground(new RippleDrawable(ColorStateList.valueOf(fg(30)),null,new ColorDrawable(Color.WHITE)));
            setClickable(true);setFocusable(true);if(action!=null)setOnClickListener(v->{tapHaptic(v);action.run();});
        }
        void set(boolean on,boolean enabled,boolean dim,String shown,String state){
            setSelected(on);setEnabled(enabled);setAlpha(dim?.5f:1);
            if(!nav&&toggle.isChecked()!=on)toggle.setChecked(on);
            icon.setColorFilter(on?goldText():MUTED);label(value,shown);describe(this,spoken,state);
        }
        /** A short line under the name, e.g. why the state isn't known; null hides it. */
        void hint(String text){show(hint,text!=null);if(text!=null)label(hint,text);}
        @Override public CharSequence getAccessibilityClassName(){return (nav?Button.class:Switch.class).getName();}
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){super.onInitializeAccessibilityNodeInfo(info);if(!nav){info.setCheckable(true);info.setChecked(isSelected());}}
    }

    @Override public void onCreate(Bundle saved){applyTheme();super.onCreate(saved);
        pace=getPreferences(0).getFloat("pace",1);
        preferred=getPreferences(0).getString("selectedFan",null);
        deviceId=UUID.randomUUID().toString();getPreferences(0).edit().remove("deviceID").apply();   // new each launch: not trackable across networks
        frame=new FrameLayout(this);frame.setBackground(ground());
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        LinearLayout root=column();root.setPadding(dp(20),dp(4),dp(20),dp(18));scroll.addView(root);
        frame.addView(scroll,new FrameLayout.LayoutParams(-1,-1));setContentView(frame);
        padForBars(scroll);
        scroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->sizeDial(v,root));

        // The fan's name, large, and whether this phone hears it. (The two round keys built here are added at the foot of the screen.)
        // Settings is a single word centred at the foot of the screen. (The fan and its devices open from the fan's name.)
        LinearLayout header=row();header.setGravity(Gravity.CENTER);header.setMinimumHeight(dp(52));
        settingsButton=text("Settings",15,FG);settingsButton.setLetterSpacing(.08f);settingsButton.setGravity(Gravity.CENTER);settingsButton.setMinHeight(dp(48));settingsButton.setPadding(dp(28),0,dp(28),0);
        settingsButton.setBackground(pressable(round(Color.TRANSPARENT,24),24));settingsButton.setClickable(true);settingsButton.setFocusable(true);
        settingsButton.setOnClickListener(v->{tapHaptic(v);openSettings();});header.addView(settingsButton,new LinearLayout.LayoutParams(-2,dp(48)));
        LinearLayout who=column();who.setPadding(dp(6),dp(22),dp(6),0);who.setGravity(Gravity.CENTER_HORIZONTAL);who.setClickable(true);who.setFocusable(true);who.setContentDescription(null);who.setOnClickListener(v->{tapHaptic(v);showDevices();});
        title=text("Atom Control",38,FG);title.setTypeface(HAIR);title.setLetterSpacing(.01f);title.setSingleLine(true);title.setGravity(Gravity.CENTER);who.addView(title,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout line=row();connLine=line;line.setGravity(Gravity.CENTER);line.setMinimumHeight(dp(36));line.setClickable(true);line.setFocusable(true);line.setOnClickListener(v->{tapHaptic(v);showDevices();});
        dot=new View(this);GradientDrawable d=new GradientDrawable();d.setShape(GradientDrawable.OVAL);d.setColor(GOLD);dot.setBackground(d);
        LinearLayout.LayoutParams dotSize=new LinearLayout.LayoutParams(dp(8),dp(8));dotSize.setMargins(dp(2),0,dp(8),0);line.addView(dot,dotSize);
        connection=text("Searching for fan",13,MUTED);connection.setLetterSpacing(.04f);connection.setSingleLine(true);line.addView(connection);
        root.addView(who);

        // Shown only when another Atom Control device reports a different state.
        syncChip=text("",13,goldText());syncChip.setGravity(Gravity.CENTER);syncChip.setPadding(dp(16),0,dp(16),0);syncChip.setMinHeight(dp(44));
        syncChip.setBackground(new Mould(22,4,false,0));LinearLayout.LayoutParams.class.getName();
        syncChip.setOnClickListener(v->{tapHaptic(v);sync();});syncChip.setVisibility(View.GONE);
        root.addView(syncChip,new LinearLayout.LayoutParams(-1,-2));

        // The arc is the speed: drag its knob or tap a stop.
        FrameLayout hero=new FrameLayout(this);hero.setClipChildren(false);
        dial=new Dial(this);hero.addView(dial,new FrameLayout.LayoutParams(-1,dp(300)));
        LinearLayout.LayoutParams heroParams=new LinearLayout.LayoutParams(-1,-2);heroParams.topMargin=dp(20);root.addView(hero,heroParams);   // a little lower, so the ring sits mid-screen
        // Under the ring: whether this phone hears the fan and how many devices use it. Tapping it opens those devices.
        LinearLayout.LayoutParams lineParams=new LinearLayout.LayoutParams(-1,-2);lineParams.topMargin=dp(2);root.addView(line,lineParams);
        status=text("—",15,FG);status.setVisibility(View.GONE);root.addView(status);   // read by screen readers through the dial; not drawn
        detail=text("",12,MUTED);detail.setLetterSpacing(.05f);detail.setGravity(Gravity.CENTER);detail.setPadding(0,dp(2),0,0);detail.setMaxLines(2);root.addView(detail);
        notice=text("",13,goldText());notice.setGravity(Gravity.CENTER);notice.setMaxLines(3);notice.setPadding(dp(8),dp(8),dp(8),0);notice.setVisibility(View.GONE);
        notice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);root.addView(notice,new LinearLayout.LayoutParams(-1,-2));
        // Passing messages ("Sent", "No confirmation yet") clear themselves; ones that describe a lasting problem stay.
        notice.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int b,int c){}public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable s){main.removeCallbacks(clearNotice);String now=s.toString();if(!now.isEmpty()&&!now.equals(WAITING)&&!now.equals(PORT_BUSY)&&!now.equals(DISCOVERY_DOWN))main.postDelayed(clearNotice,6000);}});

        root.addView(new View(this),new LinearLayout.LayoutParams(1,0,1));   // the space left over goes here, so the buttons sit low
        // No fan, fan offline, or a fan this app can't control: say what is wrong and offer the one useful action.
        // No fan, fan offline, or a fan this app can't control: a full page (added over the main screen below) that says
        // what is wrong, what to check, and offers the one useful action.
        banner=column();banner.setBackground(ground());banner.setClickable(true);padForBars(banner);   // the system bars pad the page; its content has its own margins
        LinearLayout pb=column();pb.setGravity(Gravity.CENTER_HORIZONTAL);pb.setPadding(dp(24),0,dp(24),dp(8));banner.addView(pb,new LinearLayout.LayoutParams(-1,-1));
        problemName=text("Atom Control",17,MUTED);problemName.setGravity(Gravity.CENTER);LinearLayout.LayoutParams pn=new LinearLayout.LayoutParams(-1,-2);pn.topMargin=dp(24);pb.addView(problemName,pn);
        pb.addView(new View(this),new LinearLayout.LayoutParams(1,0,1));
        FrameLayout badge=new FrameLayout(this);GradientDrawable ring=oval(fg(13));ring.setStroke(dp(1),fg(DARK?30:26));badge.setBackground(ring);
        problemFan=new FanMini();problemFan.speed=1;badge.addView(problemFan,new FrameLayout.LayoutParams(dp(72),dp(72),Gravity.CENTER));
        problemIcon=new ImageView(this);problemIcon.setColorFilter(MUTED);badge.addView(problemIcon,new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.CENTER));
        pb.addView(badge,new LinearLayout.LayoutParams(dp(132),dp(132)));
        bannerTitle=text("",30,FG);bannerTitle.setTypeface(THIN);bannerTitle.setGravity(Gravity.CENTER);LinearLayout.LayoutParams bt=new LinearLayout.LayoutParams(-1,-2);bt.topMargin=dp(28);pb.addView(bannerTitle,bt);
        bannerText=text("",15,MUTED);bannerText.setGravity(Gravity.CENTER);bannerText.setLineSpacing(dp(3),1);bannerText.setPadding(dp(12),dp(10),dp(12),0);pb.addView(bannerText,new LinearLayout.LayoutParams(-1,-2));
        searching=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);searching.setIndeterminate(true);searching.setIndeterminateTintList(ColorStateList.valueOf(GOLD));
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(dp(160),-2);sp.topMargin=dp(14);pb.addView(searching,sp);
        tips=column();tips.setPadding(dp(20),dp(18),dp(20),dp(18));GradientDrawable tipsBg=round(DARK?Color.argb(15,255,255,255):Color.argb(184,255,255,255),22);tipsBg.setStroke(dp(1),fg(DARK?30:26));tips.setBackground(tipsBg);
        int[] tipIcons={R.drawable.ic_power,R.drawable.ic_wifi,R.drawable.ic_refresh};String[] tipTexts={"Fan switched on at the wall","Phone on the same Wi-Fi as the fan","Router not restarting"};
        for(int t=0;t<3;t++){LinearLayout r=row();if(t>0)r.setPadding(0,dp(14),0,0);ImageView ic=new ImageView(this);ic.setImageResource(tipIcons[t]);ic.setColorFilter(GOLD);r.addView(ic,new LinearLayout.LayoutParams(dp(20),dp(20)));
            TextView tt=text(tipTexts[t],15,FG);tt.setPadding(dp(14),0,0,0);r.addView(tt);tips.addView(r);}
        LinearLayout.LayoutParams tp2=new LinearLayout.LayoutParams(-1,-2);tp2.topMargin=dp(28);pb.addView(tips,tp2);
        pb.addView(new View(this),new LinearLayout.LayoutParams(1,0,1));
        connect=primaryButton("Enter IP address",this::connectTapped);connect.setBackground(new Mould(27,4,false,KEY));pb.addView(connect,new LinearLayout.LayoutParams(-1,dp(54)));
        problemSecond=quietButton("Enter IP address",this::connect);LinearLayout.LayoutParams ps=new LinearLayout.LayoutParams(-1,dp(54));ps.topMargin=dp(10);pb.addView(problemSecond,ps);
        TextView problemSettings=text("Settings",15,FG);problemSettings.setLetterSpacing(.08f);problemSettings.setGravity(Gravity.CENTER);problemSettings.setPadding(dp(28),0,dp(28),0);problemSettings.setBackground(pressable(round(Color.TRANSPARENT,24),24));
        problemSettings.setClickable(true);problemSettings.setFocusable(true);problemSettings.setOnClickListener(v->{tapHaptic(v);openSettings();});
        LinearLayout.LayoutParams pst=new LinearLayout.LayoutParams(-2,dp(48));pst.topMargin=dp(12);pb.addView(problemSettings,pst);

        controls=column();
        LinearLayout two=new LinearLayout(this);two.setClipChildren(false);two.setClipToPadding(false);
        power=new PowerKey(()->send("power",nextPower()?1:0));   // its colour says on or off; screen readers hear the state
        light=new SettingRow("Light",R.drawable.ic_light,false,this::toggleLight);light.value.setVisibility(View.GONE);   // the switch shows the state
        two.setGravity(Gravity.CENTER_HORIZONTAL);two.addView(power,new LinearLayout.LayoutParams(dp(110),dp(110)));   // centred, like Settings below it; Light is in Settings
        controls.addView(two,new LinearLayout.LayoutParams(-1,-2));
        sleep=new SettingRow("Sleep mode",R.drawable.ic_sleep,false,()->send("sleep",nextSleep()?1:0));sleep.value.setVisibility(View.GONE);
        timer=new SettingRow("Timer",R.drawable.ic_timer,true,this::pickTimer);
        // Brightness lives in Settings; the slider is built here so the chosen level is known from launch.
        brightnessValue=text("",15,MUTED);brightnessHint=text("Used when the light is on",12,MUTED);
        brightness=new SeekBar(this);brightness.setMax(9);brightness.setProgress((Math.max(10,Math.min(100,getPreferences(0).getInt("lightBrightness",100)))-10)/10);   // 10% steps, 100% until changed
        brightness.setContentDescription("Light brightness");brightness.setProgressTintList(ColorStateList.valueOf(GOLD));brightness.setThumbTintList(ColorStateList.valueOf(GOLD));brightness.setProgressBackgroundTintList(ColorStateList.valueOf(fg(90)));
        brightness.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int p,boolean user){label(brightnessValue,chosenBrightness()+"%");if(user)tapHaptic(b);}
            public void onStopTrackingTouch(SeekBar b){getPreferences(0).edit().putInt("lightBrightness",chosenBrightness()).apply();send("brightness",chosenBrightness());}});
        LinearLayout.LayoutParams controlParams=new LinearLayout.LayoutParams(-1,-2);controlParams.topMargin=dp(18);root.addView(controls,controlParams);

        // The two round keys sit at the foot of the screen, under a thumb: the fan and its devices, and Settings.
        LinearLayout.LayoutParams footParams=new LinearLayout.LayoutParams(-1,-2);footParams.topMargin=dp(10);root.addView(header,footParams);

        // A fan connected by IP address survives the screen being rebuilt (dark mode, theme) and relaunches.
        String manualIp=getPreferences(0).getString("manualIp",null);if(manualIp!=null&&validIP(manualIp)&&isLocalAddress(manualIp))addManual(manualIp);
        frame.addView(banner,new FrameLayout.LayoutParams(-1,-1));   // over the main screen, under the Connecting page
        buildConnecting();
        update();
        if(saved!=null&&saved.getBoolean("settingsOpen",false))openSettings(false);   // choosing a theme rebuilds the screen: stay in Settings
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putBoolean("settingsOpen",settingsPage!=null);}
    static final String WAITING="Waiting for the fan…";
    final Runnable clearNotice=()->{if(pendingKey==null){notice.setText("");update();}};
    int chosenBrightness(){return brightness.getProgress()*10+10;}
    void track(Dialog dialog){openDialog=dialog;dialog.setOnDismissListener(x->{if(openDialog==dialog)openDialog=null;});}
    /** Turning the light on also applies the chosen brightness once the fan confirms the light is on. */
    void toggleLight(){boolean on=nextLight();lightToMax=on;send("led",on?1:0);}
    /** Sends a speed (1 to 5, 6 is Boost); the fan turns on with it. */
    void setSpeed(int speed){if(speed>=1&&speed<=6)send("speed",speed);}
    void sendTimer(int choice){if(choice<0||choice>4)return;send("timer",choice);}
    /** Chooses which fan this phone controls when several answer. */
    void choose(String id){if(!devices.containsKey(id)||id.equals(selected))return;selected=id;prefer(id);update();announce(false);}
    void refreshPicker(){}
    /** Adds (or selects) a fan by IP address. An already-discovered fan at that address is selected instead of duplicated. */
    void addManual(String address){
        for(Device item:devices.values())if(!item.manual&&address.equals(item.ip)){selected=item.id;update();return;}
        Device d=new Device();d.id="manual-"+address;d.ip=address;d.series="S2";d.manual=true;devices.put(d.id,d);selected=d.id;
        getPreferences(0).edit().putString("ip",address).putString("manualIp",address).apply();update();}
    Device device(){return devices.get(selected);}

    void update(){Device d=device();boolean online=d!=null&&d.online(),usable=online&&d.supported(),ready=usable;   // usable while a command waits: a new press replaces it
        FanProtocol.State known=d==null?null:d.state,s=live(d)?known:null;   // an older report is only "last known"
        label(title,d==null?"Atom Control":d.manual?"Fan at "+d.ip:"Renesa Elite");   // the model (S1, S2, S3) is in the fan details
        boolean isLive=live(d),confirmed=isLive||starting();
        // The main screen shows the last known state while the fan is reachable, dimmed until the fan confirms it.
        FanProtocol.State k=isLive||online?known:null;
        label(connection,starting()&&!isLive&&d!=null?"Connecting…":connectionSummary());
        show(connectingView,freshOpen()&&!isLive);if(d!=null)label(connectingTo,"to "+(d.manual?"Fan at "+d.ip:"Renesa Elite"));else label(connectingTo,"Looking for your fan on this Wi-Fi");
        ((GradientDrawable)dot.getBackground()).setColor(d==null||d.manual?GOLD:online?GREEN:Color.rgb(235,87,87));
        String line=d==null||(starting()&&!isLive)?"":statusLine();
        if(!starting()&&online&&known!=null&&s==null&&pendingKey==null)line="Last known: "+(!known.power?"off":known.speed==6?"on Boost":"on speed "+known.speed)+", "+age(SystemClock.elapsedRealtime()-d.stateSeen)+". It updates as soon as the fan reports.";
        label(detail,line);show(detail,!line.isEmpty());
        show(notice,notice.getText().length()>0);
        boolean differ=needsSync(d);show(syncChip,differ||syncing);label(syncChip,syncing?"Syncing with your other devices…":"Another device shows a different state. Tap to sync.");syncChip.setEnabled(!syncing);

        boolean unsupported=online&&!d.supported()&&!d.series.isEmpty();
        boolean problem=d==null||!online||unsupported;show(banner,problem);
        if(problem){label(problemName,d==null?"Atom Control":d.manual?"Fan at "+d.ip:"Renesa Elite");
            show(problemFan,d==null);show(problemIcon,d!=null);problemIcon.setImageResource(unsupported?R.drawable.ic_alert:R.drawable.ic_wifi_off);problemIcon.setColorFilter(unsupported?GOLD:MUTED);problemFan.running=d==null;problemFan.invalidate();
            show(tips,!unsupported);((TextView)((LinearLayout)tips.getChildAt(2)).getChildAt(1)).setText(d==null?"Atomberg Home app closed":"Router not restarting");}
        if(d==null){label(bannerTitle,"Looking for your fan");label(bannerText,"Searching this Wi-Fi. Your fan appears here by itself as soon as it answers.");label(connect,"Enter IP address");connect.setContentDescription("Enter the fan’s IP address");}
        else if(!online){label(bannerTitle,"Fan offline");label(bannerText,"Your fan stopped answering. Last heard "+age(SystemClock.elapsedRealtime()-d.lastSeen)+".");label(connect,reconnecting?"Reconnecting…":"Reconnect");connect.setContentDescription(reconnecting?"Reconnecting":"Reconnect to the fan");}
        else if(unsupported){label(bannerTitle,"This fan isn’t supported");label(bannerText,"Atom Control works with Renesa Elite S1, S2 and S3. This one reports series "+d.series+".");}
        show(searching,d==null);show(connect,d==null||!online);show(problemSecond,d!=null&&!online);connect.setEnabled(!reconnecting);connect.setAlpha(reconnecting?.6f:1);
        show(controls,d!=null);

        boolean stale=d!=null&&!online;String freshness=stale?"Last reported: ":"";
        label(status,k==null?"—":!k.power?"Off":k.speed==6?"Boost":"Speed "+k.speed);
        boolean boost=online&&k!=null&&k.power&&k.speed==6;
        boolean dim=!usable;
        power.set("power".equals(pendingKey)?pendingValue!=0:k!=null&&k.power,ready,dim,   // shows what was asked at once, settles on the fan's report
                k==null?"—":k.power?"On":"Off",k==null?"Power unknown":freshness+(k.power?"Fan on":"Fan off"),boost);if(!dim&&!confirmed)power.setAlpha(.6f);
        boolean lightShown="led".equals(pendingKey)?pendingValue!=0:s!=null&&s.light,sleepShown="sleep".equals(pendingKey)?pendingValue!=0:s!=null&&s.sleep;   // a switch moves as soon as it is asked
        light.set(lightShown,ready,dim,s==null?"—":s.light?"On":"Off",s==null?"Light unknown":freshness+(s.light?"Light on":"Light off"));
        sleep.set(sleepShown,ready,dim,s==null?"—":s.sleep?"On":"Off",s==null?"Sleep unknown":freshness+(s.sleep?"Sleep on":"Sleep off"));
        int timerNow=timerShown(),timerMinutes="timer".equals(pendingKey)?-1:timerLeft();   // the fan's own timer, with its time left
        timer.set(timerNow>0,ready,dim,timerNow>0?(timerMinutes>0?left(timerMinutes):TIMER_TITLES[timerNow]):"Off",timerNow>0?"Timer, "+TIMER_TITLES[timerNow]+(timerMinutes>0?", "+left(timerMinutes):""):"No timer running");
        brightness.setEnabled(ready&&lightShown);brightness.setAlpha(ready&&lightShown?1:.45f);label(brightnessValue,chosenBrightness()+"%");   // the light must be on to change its brightness
        show(brightnessHint,!lightShown);String unknown=online&&s==null?"Unknown until the fan reports":null;light.hint(unknown);sleep.hint(unknown);
        dial.level=k!=null&&k.power?k.speed:0;dial.pending="speed".equals(pendingKey)?pendingValue:0;dial.enabled=ready;dial.boost=boost;dial.confirmed=confirmed;
        dial.setAlpha((d==null?.4f:dim&&pendingKey==null?.5f:1)*(confirmed?1:.55f));dial.glyph=d==null?"":k==null?"—":!k.power?"Off":k.speed==6?"Boost":""+k.speed;
        dial.running=online&&k!=null&&k.power;dial.speed=k==null?1:k.speed;dial.light=k!=null&&k.light;if(dial.running)dial.spinning=false;
        describe(dial,"Fan speed",k==null?"Speed unknown":freshness+(!k.power?"Fan off":k.speed==6?"Boost":"Speed "+k.speed+" of 5"));
        dial.invalidate();refreshCards();
    }

    /** The arc takes the height the rest of the screen leaves, between 250dp and 330dp. */
    void sizeDial(View viewport,LinearLayout root){
        int available=viewport.getHeight()-viewport.getPaddingTop()-viewport.getPaddingBottom();
        int width=root.getWidth()-root.getPaddingLeft()-root.getPaddingRight();
        int want=Math.max(dp(250),Math.min(width,dp(400)))+dp(104);want=Math.max(dp(300),Math.min(want,available-dp(52+70+20+42+18+110+24)));
        if(width>0&&dial.getLayoutParams().height!=want){dial.getLayoutParams().height=want;dial.post(dial::requestLayout);}
    }

    // ---- Fan reports and commands ---------------------------------------------------------------------------
    void accept(FanProtocol.Packet p,String ip){Device d=devices.get(p.id);boolean added=false;
        // A fan that is still answering from its address can't be moved to another address by a different sender.
        // A fan whose address really changed goes quiet at the old one, and is followed after a few seconds.
        if(d!=null&&!d.relayed&&!ip.equals(d.ip)&&SystemClock.elapsedRealtime()-d.lastSeen<ADDRESS_HOLD)return;
        for(Device item:new ArrayList<>(devices.values()))if(item.manual&&item.ip.equals(ip)){if(item.id.equals(selected))selected=p.id;if(item.id.equals(preferred))prefer(p.id);
            if(item.id.equals(pendingId))pendingId=p.id;   // the fan answered under its real id: its reply can still confirm a command sent to the typed address
            for(String k:new String[]{".power",".light"}){Boolean v=asked.remove(item.id+k);if(v!=null)asked.put(p.id+k,v);}
            devices.remove(item.id);added=true;getPreferences(0).edit().remove("manualIp").apply();}   // heard directly now: no manual entry needed
        if(d==null){makeRoom();if(devices.size()>=32)return;d=new Device();d.id=p.id;restoreReport(d);devices.put(p.id,d);added=true;if(p.id.equals(preferred))selected=p.id;}
        d.ip=ip;d.lastSeen=SystemClock.elapsedRealtime();d.relayed=false;d.heardAt=d.lastSeen;if(p.state!=null)d.directAt=d.lastSeen;if(!ip.equals(getPreferences(0).getString("fanAddress."+d.id,null)))getPreferences(0).edit().putString("fanAddress."+d.id,ip).apply();
        if(p.series!=null){d.series=p.series;if(!p.series.equals(getPreferences(0).getString("fanSeries."+d.id,null)))getPreferences(0).edit().putString("fanSeries."+d.id,p.series).apply();requestStateIfNeeded(d);}
        // The fan repeats each report; skip only an exact repeat, never a changed state that reuses an id.
        // Any report that shows what was asked confirms it, even a repeat of the last one (the fan answers a command that
        // changes nothing with the same state).
        boolean confirmedNow=p.state!=null&&p.id.equals(pendingId)&&pendingKey!=null&&FanProtocol.confirmed(pendingKey,pendingValue,p.state);
        boolean maxLight=confirmedNow&&lightToMax&&"led".equals(pendingKey)&&pendingValue==1;
        if(confirmedNow){lightToMax=false;pendingKey=null;pendingId=null;notice.setText("");confirmHaptic();}
        if(p.state!=null&&(!Objects.equals(d.messageId,p.messageId)||d.state==null||d.state.raw!=p.state.raw)){d.messageId=p.messageId;d.state=p.state;d.stateVia=null;d.stateSeen=SystemClock.elapsedRealtime();saveReport(d);announce(false);}
        if(maxLight){send("brightness",chosenBrightness());notice.setText("");}
        if(selected==null){selected=d.id;if(preferred==null)prefer(d.id);}   // remembered, so next launch shows it at once
        if(added)refreshPicker();update();
    }
    static final String[] HAPTIC_LEVELS={"Off","Light","Medium","Strong"};
    /** 0 Off, 1 Light (default), 2 Medium, 3 Strong. An older "off" switch carries over. */
    int hapticLevel(){SharedPreferences p=getPreferences(0);return p.contains("hapticLevel")?p.getInt("hapticLevel",3):(p.getBoolean("haptics",true)?3:0);}
    /** Tap when a control is pressed, at the chosen strength. */
    void tapHaptic(View v){tapHaptic(v,hapticLevel());}
    /** Drives the motor directly: the system's touch feedback is faint on many phones, or switched off. */
    void tapHaptic(View v,int level){if(level<=0)return;try{Vibrator vib=(Vibrator)getSystemService(VIBRATOR_SERVICE);if(vib==null||!vib.hasVibrator())return;
        if(level>=3)vib.vibrate(VibrationEffect.createOneShot(28,255));
        else if(Build.VERSION.SDK_INT>=29)vib.vibrate(VibrationEffect.createPredefined(level==2?VibrationEffect.EFFECT_HEAVY_CLICK:VibrationEffect.EFFECT_CLICK));
        else vib.vibrate(VibrationEffect.createOneShot(level==2?20:12,level==2?200:140));}catch(Exception ignored){}}
    /** Tick when the fan confirms. */
    /** Tick when the fan confirms: a double pulse, so it feels different from the tap. */
    void confirmHaptic(){int level=hapticLevel();if(level<=0)return;try{Vibrator vib=(Vibrator)getSystemService(VIBRATOR_SERVICE);if(vib==null||!vib.hasVibrator())return;
        int amp=level>=3?255:level==2?200:140;vib.vibrate(VibrationEffect.createWaveform(new long[]{0,18,60,18},new int[]{0,amp,0,amp},-1));}catch(Exception ignored){}}
    /** Sends a command. The newest press always wins: one sent while an earlier command is still waiting for the fan
     *  replaces it instead of being refused. Commands set absolute values, so a lost packet is simply sent again (twice,
     *  within about 1.5 s) until the fan's report confirms it. */
    void send(String key,int value){Device d=device();
        if(d==null||!d.online()||!d.supported()){notice.setText("Connect to a supported fan on your Wi-Fi first.");update();return;}
        try{byte[] body=FanProtocol.command(key,value).toString().getBytes(StandardCharsets.UTF_8);String ip=d.ip;boolean feedback=!key.equals("brightness");   // the fan's report confirms everything else, the timer included
            if(key.equals("power"))asked.put(d.id+".power",value!=0);else if(key.equals("speed"))asked.put(d.id+".power",true);else if(key.equals("led"))asked.put(d.id+".light",value!=0);
            if(!feedback){notice.setText("Sent. The fan doesn’t confirm this setting.");update();transmit(body,ip,-1);return;}
            if(!key.equals("led"))lightToMax=false;   // a light-on that was replaced no longer needs its brightness
            final int request=++requestGeneration;pendingKey=key;pendingId=d.id;pendingValue=value;notice.setText(WAITING);update();
            transmit(body,ip,request);
            for(long wait:new long[]{600,1500})main.postDelayed(()->{if(request==requestGeneration&&pendingKey!=null)transmit(body,ip,request);},wait);
            main.postDelayed(()->{if(request==requestGeneration&&pendingKey!=null){pendingKey=null;notice.setText("No confirmation yet. Check the fan or try again.");update();}},4000);
        }catch(Exception e){notice.setText("Invalid control value.");}
    }
    /** One UDP packet to the fan; request is the command it belongs to (-1 for one the fan doesn't confirm). */
    void transmit(byte[] body,String ip,int request){sender.execute(()->{try(DatagramSocket out=new DatagramSocket()){out.send(new DatagramPacket(body,body.length,InetAddress.getByName(ip),5600));}
        catch(Exception e){main.post(()->{if(request<0||request==requestGeneration){if(request>=0)pendingKey=null;notice.setText("Could not reach the fan. Check local network access.");update();}});}});}
    // ---- Sheets and pages ------------------------------------------------------------------------------------
    /** A sheet that rises from the bottom edge: a heading, then its content. */
    Dialog sheet(String heading,View content){
        Dialog dialog=new Dialog(this,DARK?android.R.style.Theme_Material_Dialog:android.R.style.Theme_Material_Light_Dialog);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box=column();box.setPadding(dp(20),dp(10),dp(20),dp(22));
        GradientDrawable fill=new GradientDrawable();fill.setColor(SURF);float r=dp(36);fill.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});box.setBackground(fill);
        View grab=new View(this);grab.setBackground(round(fg(56),2));LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(dp(36),dp(4));gp.gravity=Gravity.CENTER_HORIZONTAL;gp.bottomMargin=dp(16);box.addView(grab,gp);
        TextView head=text(heading,24,FG);head.setTypeface(THIN);head.setPadding(dp(4),0,dp(4),dp(10));box.addView(head);
        box.addView(content,new LinearLayout.LayoutParams(-1,-2));
        ScrollView scroll=new ScrollView(this);scroll.addView(box);dialog.setContentView(scroll);
        Window w=dialog.getWindow();w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setGravity(Gravity.BOTTOM);w.setLayout(-1,-2);
        w.setWindowAnimations(android.R.style.Animation_InputMethod);w.setDimAmount(.55f);
        // The sheet runs to the bottom edge, under the gesture bar, and rises above the keyboard.
        if(Build.VERSION.SDK_INT>=30){w.setDecorFitsSystemWindows(false);w.setNavigationBarColor(Color.TRANSPARENT);WindowManager.LayoutParams lp=w.getAttributes();lp.setFitInsetsTypes(0);lp.setFitInsetsSides(0);lp.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;w.setAttributes(lp);
            WindowInsets own=frame.getRootWindowInsets();final int gestureBar=own==null?0:own.getInsets(WindowInsets.Type.systemBars()).bottom;box.setPadding(dp(20),dp(10),dp(20),dp(22)+gestureBar);   // until the sheet hears its own insets
            scroll.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime());box.setPadding(dp(20),dp(10),dp(20),dp(22)+Math.max(bars.bottom,gestureBar));v.setPadding(0,bars.top,0,0);return insets;});}
        track(dialog);return dialog;}
    void detach(View v){if(v.getParent() instanceof ViewGroup)((ViewGroup)v.getParent()).removeView(v);}
    /** A titled panel for Settings rows: the title sits above it, the rows inside have their own padding. */
    LinearLayout group(LinearLayout panel,String title,int gapDp){
        TextView t=text(title,13,MUTED);t.setPadding(dp(20),dp(gapDp),0,dp(8));panel.addView(t);
        LinearLayout c=column();c.setBackground(new Mould(22,0,false,0));panel.addView(c,new LinearLayout.LayoutParams(-1,-2));return c;}
    /** A footnote under a panel, lined up with the panel's title. */
    void footnote(LinearLayout panel,String value){TextView t=text(value,12,MUTED);t.setPadding(dp(20),dp(8),dp(20),0);t.setLineSpacing(dp(2),1);panel.addView(t);}
    /** Adds a row to a panel, with a hairline above it unless it is the first. */
    void row(LinearLayout c,View v,int insetDp){
        if(c.getChildCount()>0){View line=new View(this);line.setBackgroundColor(fg(DARK?26:22));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,Math.max(1,dp(1)));lp.leftMargin=dp(insetDp);c.addView(line,lp);}
        c.addView(v,new LinearLayout.LayoutParams(-1,-2));}
    TextView section(LinearLayout panel,String name){addSpace(panel,26);TextView t=text(name,13,MUTED);t.setPadding(dp(4),0,0,dp(8));panel.addView(t);return t;}
    LinearLayout card(LinearLayout panel,int color){LinearLayout c=column();c.setPadding(dp(16),dp(8),dp(16),dp(8));c.setBackground(new Mould(22,6,false,BG));LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.setMargins(dp(2),dp(4),dp(2),dp(4));panel.addView(c,cp);return c;}
    TextView kv(LinearLayout card,String key,String value){LinearLayout r=row();r.setMinimumHeight(dp(44));TextView k=text(key,15,FG);LinearLayout.LayoutParams kp=new LinearLayout.LayoutParams(-2,-2);kp.setMargins(0,0,dp(12),0);r.addView(k,kp);
        TextView v=text(value,15,MUTED);v.setGravity(Gravity.END);v.setSingleLine(true);v.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);r.addView(v,new LinearLayout.LayoutParams(0,-2,1));card.addView(r);return v;}
    TextView note(LinearLayout panel,String value){TextView t=text(value,13,MUTED);t.setPadding(dp(4),dp(8),dp(4),0);t.setLineSpacing(dp(2),1);panel.addView(t);return t;}
    /** One choice among a few, shown side by side; the chosen one is gold. */
    LinearLayout segmented(String[] titles,String spoken,int current,IntConsumer picked){
        LinearLayout box=new LinearLayout(this);box.setPadding(dp(4),dp(4),dp(4),dp(4));box.setClipChildren(false);box.setBackground(new Mould(20,0,true,0));
        final TextView[] items=new TextView[titles.length];
        final IntConsumer paint=on->{for(int n=0;n<items.length;n++){items[n].setSelected(n==on);items[n].setBackground(n==on?new Mould(16,3,false,KEY):null);items[n].setTextColor(n==on?INK:FG);}};
        for(int i=0;i<titles.length;i++){final int index=i;TextView t=text(titles[i],14,FG);t.setTypeface(MEDIUM);t.setGravity(Gravity.CENTER);t.setSingleLine(true);t.setContentDescription(spoken+" "+titles[i]);
            t.setClickable(true);t.setFocusable(true);t.setOnClickListener(v->{paint.accept(index);picked.accept(index);});items[i]=t;box.addView(t,new LinearLayout.LayoutParams(0,dp(40),1));}
        paint.accept(current);return box;}

    void connect(){
        LinearLayout panel=column();
        TextView help=text("Fans on this Wi-Fi appear by themselves. If yours hasn’t, enter the IP address your router shows for it.",14,MUTED);help.setPadding(dp(4),0,dp(4),dp(14));help.setLineSpacing(dp(2),1);panel.addView(help);
        EditText ip=new EditText(this);ip.setHint("192.168.1.20");ip.setContentDescription("Fan IP address");ip.setSingleLine();ip.setTypeface(BODY);ip.setTextSize(17);ip.setTextColor(FG);ip.setHintTextColor(fg(90));
        ip.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);ip.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789."));
        ip.setBackground(new Mould(16,0,true,0));ip.setPadding(dp(16),0,dp(16),0);ip.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        ip.setText(getPreferences(0).getString("ip",""));ip.setSelection(ip.getText().length());panel.addView(ip,new LinearLayout.LayoutParams(-1,dp(54)));
        final Dialog[] holder=new Dialog[1];
        Runnable submit=()->{
            String address=ip.getText().toString().trim();if(!validIP(address)){ip.setError("Enter a valid IPv4 address");return;}
            if(!isLocalAddress(address)){ip.setError("Enter the fan’s address on your Wi-Fi, like 192.168.1.20");return;}
            addManual(address);if(selected!=null)prefer(selected);Device d=device();if(d!=null&&d.manual)d.heardAt=SystemClock.elapsedRealtime();   // the user says the fan is on this network
            notice.setText(d!=null&&d.manual?"Connected by IP. The fan hasn’t answered yet; use any control once.":"");update();holder[0].dismiss();};
        ip.setOnEditorActionListener((v,action,event)->{if(action==android.view.inputmethod.EditorInfo.IME_ACTION_DONE){submit.run();return true;}return false;});
        LinearLayout buttons=row();Button cancel=quietButton("Cancel",()->holder[0].dismiss());buttons.addView(cancel,new LinearLayout.LayoutParams(0,dp(50),1));
        Button go=primaryButton("Connect",submit);LinearLayout.LayoutParams goParams=new LinearLayout.LayoutParams(0,dp(50),1);goParams.leftMargin=dp(10);buttons.addView(go,goParams);
        LinearLayout.LayoutParams buttonParams=new LinearLayout.LayoutParams(-1,-2);buttonParams.topMargin=dp(18);panel.addView(buttons,buttonParams);
        holder[0]=sheet("Connect by IP address",panel);holder[0].getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);holder[0].show();
    }
    static final String CREDIT="Made with ♥ by Mohan";
    static final String DEVELOPER="Mohanavenkatesh A", SUPPORT_EMAIL="mohanavenkatesh.a@icloud.com",
        COPYRIGHT="© 2026 Mohanavenkatesh A. All rights reserved.",
        PRIVACY="No account, cloud service or analytics. Atom Control talks only to fans and other Atom Control apps on your local Wi-Fi, and stores nothing but your settings on this device.",
        DISCLAIMER="Independent app. Not affiliated with or endorsed by Atomberg. Atomberg and Renesa are trademarks of their respective owners.",
        SUPPORTED="Renesa Elite S1, S2, S3";
    String versionLine(){try{android.content.pm.PackageInfo i=getPackageManager().getPackageInfo(getPackageName(),0);long code=Build.VERSION.SDK_INT>=28?i.getLongVersionCode():i.versionCode;return "Version "+i.versionName+" ("+code+")";}catch(Exception e){return "Version 1.0.0";}}
    /** What the fan last reported, and which Atom Control devices are using it. */
    void addStatusCards(LinearLayout panel,Device d,int color){
        LinearLayout fan=card(panel,color);
        long nowMs=SystemClock.elapsedRealtime();FanProtocol.State st=d.state;
        kv(fan,"Connection",!d.online()?"Offline, heard "+age(nowMs-d.lastSeen):d.series.isEmpty()?"Identifying fan":!d.supported()?"Unsupported series":d.manual?"By IP, fan not heard yet":d.relayed?"Through another device":"Connected");
        kv(fan,"Last fan report",d.stateSeen==0?"None yet":age(nowMs-d.stateSeen));
        kv(fan,"Power",st==null?"Unknown":st.power?"On":"Off");
        kv(fan,"Speed",st==null?"Unknown":!st.power?"Off":st.speed==6?"Boost":st.speed+" of 5");
        kv(fan,"Light",st==null?"Unknown":st.light?"On":"Off");
        kv(fan,"Sleep mode",st==null?"Unknown":st.sleep?"On":"Off");
        kv(fan,"Model",d.series.isEmpty()?"Unknown":"Renesa Elite "+d.series);kv(fan,"IP address",d.ip);if(!d.manual)kv(fan,"Device ID","…"+d.id.substring(Math.max(0,d.id.length()-4)).toUpperCase(Locale.ROOT));
        if(st!=null&&!d.online())note(panel,"The fan stopped reporting. These are the values from its last report.");
        List<FanProtocol.Peer> others=peersFor(d);
        section(panel,others.isEmpty()?"Devices using this fan":"Devices using this fan ("+(others.size()+1)+")");LinearLayout devs=card(panel,color);
        kv(devs,deviceName(),"This Android");for(FanProtocol.Peer peer:others)kv(devs,peer.name,peer.platform+", "+age(nowMs-peer.lastSeen));
        note(panel,presenceError!=null?presenceError:"Only Atom Control apps that are open on this Wi-Fi are listed. The Atomberg Home app and the remote can’t be seen.");
    }
    /** Tapping the header: the connect sheet when no fan is known, otherwise the fan, its devices and the other fans found. */
    void showDevices(){Device d=device();if(d==null){connect();return;}
        LinearLayout panel=column();final Dialog[] holder=new Dialog[1];
        addStatusCards(panel,d,WELL);
        if(devices.size()>1){section(panel,"Fans on this Wi-Fi");LinearLayout fans=card(panel,WELL);
            for(Device item:devices.values()){final String id=item.id;TextView v=kv(fans,item.manual?"Fan at "+item.ip:(item.series.isEmpty()?"Fan":"Renesa Elite "+item.series)+" …"+id.substring(Math.max(0,id.length()-4)).toUpperCase(Locale.ROOT),id.equals(selected)?"Selected":item.online()?"Use this fan":"Offline");
                if(id.equals(selected))v.setTextColor(goldText());View rowView=(View)v.getParent();rowView.setClickable(true);rowView.setFocusable(true);rowView.setOnClickListener(x->{tapHaptic(x);choose(id);holder[0].dismiss();});}}
        addSpace(panel,20);
        Button syncNow=quietButton("Sync with other devices",()->{holder[0].dismiss();sync();});panel.addView(syncNow,new LinearLayout.LayoutParams(-1,dp(50)));addSpace(panel,10);
        Button byIP=quietButton("Connect by IP address",()->{holder[0].dismiss();connect();});panel.addView(byIP,new LinearLayout.LayoutParams(-1,dp(50)));
        holder[0]=sheet(title.getText().toString(),panel);holder[0].show();}
    /** The Timer tile: choose when the fan turns itself off. */
    void openSettings(){openSettings(true);}
    void openSettings(boolean animate){if(settingsPage!=null)return;
        LinearLayout page=column();page.setClipChildren(true);page.setClipToPadding(true);page.setBackground(ground());page.setClickable(true);padForBars(page);   // the scrolling list must not draw over the title bar
        LinearLayout bar=row();bar.setMinimumHeight(dp(72));bar.setPadding(dp(20),0,dp(20),0);
        ImageButton back=new ImageButton(this);back.setImageResource(R.drawable.ic_back);back.setColorFilter(FG);back.setContentDescription("Back");GradientDrawable backRing=new GradientDrawable();backRing.setShape(GradientDrawable.OVAL);backRing.setColor(fg(16));backRing.setStroke(dp(1),fg(90));back.setBackground(pressable(backRing,28));back.setOnClickListener(v->{tapHaptic(v);closeSettings();});
        bar.addView(back,new LinearLayout.LayoutParams(dp(56),dp(56)));TextView heading=text("Settings",26,FG);heading.setTypeface(THIN);heading.setPadding(dp(16),0,0,0);bar.addView(heading);page.addView(bar);
        ScrollView scroll=new ScrollView(this);scroll.setClipChildren(true);scroll.setClipToPadding(true);LinearLayout panel=column();panel.setPadding(dp(20),dp(8),dp(20),dp(32));scroll.addView(panel);page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

        LinearLayout fanCard=group(panel,"Fan",8);
        detach(light);row(fanCard,light,56);
        LinearLayout br=column();br.setPadding(dp(16),dp(12),dp(16),dp(8));
        LinearLayout bh=row();bh.setMinimumHeight(dp(32));ImageView bi=new ImageView(this);bi.setImageResource(R.drawable.ic_tune);bi.setColorFilter(MUTED);bh.addView(bi,new LinearLayout.LayoutParams(dp(26),dp(26)));
        TextView bn=text("Brightness",16,FG);LinearLayout bt=column();bt.addView(bn);detach(brightnessHint);bt.addView(brightnessHint);LinearLayout.LayoutParams bnp=new LinearLayout.LayoutParams(0,-2,1);bnp.leftMargin=dp(14);bh.addView(bt,bnp);detach(brightnessValue);bh.addView(brightnessValue);br.addView(bh);
        detach(brightness);br.addView(brightness,new LinearLayout.LayoutParams(-1,dp(40)));row(fanCard,br,56);
        detach(sleep);row(fanCard,sleep,56);detach(timer);row(fanCard,timer,56);
        footnote(panel,"The fan reports its state only when something changes. Light, sleep and the timer show its report; brightness is sent but not confirmed.");

        LinearLayout look=group(panel,"Appearance",28);
        LinearLayout themeBlock=column();themeBlock.setPadding(dp(16),dp(16),dp(16),dp(16));themeBlock.addView(text("Theme",16,FG));addSpace(themeBlock,10);
        themeBlock.addView(segmented(THEME_TITLES,"Theme",Math.max(0,Arrays.asList(THEMES).indexOf(getPreferences(0).getString("appearance","system"))),i->{tapHaptic(frame);getPreferences(0).edit().putString("appearance",THEMES[i]).apply();recreate();}));
        addSpace(themeBlock,16);themeBlock.addView(text("Accent",16,FG));addSpace(themeBlock,10);themeBlock.addView(swatches());row(look,themeBlock,16);
        LinearLayout hapticBlock=column();hapticBlock.setPadding(dp(16),dp(16),dp(16),dp(16));hapticBlock.addView(text("Haptic feedback",16,FG));addSpace(hapticBlock,10);
        hapticBlock.addView(segmented(HAPTIC_LEVELS,"Haptic feedback",hapticLevel(),level->{getPreferences(0).edit().putInt("hapticLevel",level).apply();tapHaptic(frame,level);}));row(look,hapticBlock,16);
        LinearLayout paceBlock=column();paceBlock.setPadding(dp(16),dp(16),dp(16),dp(8));paceBlock.addView(text("Fan animation speed",16,FG));
        SeekBar paceBar=new SeekBar(this);paceBar.setContentDescription("Animation pace");paceBar.setMax(10);paceBar.setProgress(Math.round((pace-.5f)*10));paceBar.setProgressTintList(ColorStateList.valueOf(GOLD));paceBar.setThumbTintList(ColorStateList.valueOf(GOLD));paceBar.setProgressBackgroundTintList(ColorStateList.valueOf(fg(90)));
        paceBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int p,boolean user){pace=.5f+p*.1f;getPreferences(0).edit().putFloat("pace",pace).apply();}});
        paceBlock.addView(paceBar,new LinearLayout.LayoutParams(-1,dp(40)));row(look,paceBlock,16);

        LinearLayout conn=group(panel,"Connection",28);
        SettingRow share=new SettingRow("Share this phone’s name",R.drawable.ic_phone,false,null);share.value.setVisibility(View.GONE);share.toggle.setChecked(getPreferences(0).getBoolean("shareDeviceName",true));share.setSelected(share.toggle.isChecked());share.icon.setColorFilter(share.toggle.isChecked()?goldText():MUTED);
        share.setOnClickListener(v->{tapHaptic(v);boolean on=!share.toggle.isChecked();share.toggle.setChecked(on);share.setSelected(on);share.icon.setColorFilter(on?goldText():MUTED);getPreferences(0).edit().putBoolean("shareDeviceName",on).apply();});
        row(conn,share,56);
        SettingRow ip=new SettingRow("Connect by IP address",R.drawable.ic_wifi,true,this::connect);row(conn,ip,56);
        footnote(panel,"Other Atom Control devices see your phone’s name only on the Wi-Fi where your fan is.");

        LinearLayout about=group(panel,"About",28);
        LinearLayout id=row();id.setPadding(dp(16),dp(16),dp(16),dp(16));ImageView icon=new ImageView(this);icon.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));id.addView(icon,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout names=column();names.setPadding(dp(14),0,0,0);TextView appName=text("Atom Control",17,FG);appName.setTypeface(MEDIUM);names.addView(appName);names.addView(text(versionLine(),14,MUTED));id.addView(names,new LinearLayout.LayoutParams(0,-2,1));row(about,id,16);
        LinearLayout kvBox=column();about.addView(kvBox);   // rows below carry their own padding
        TextView dev=kv(kvBox,"Developer",DEVELOPER);TextView mail=kv(kvBox,"Support",SUPPORT_EMAIL);TextView works=kv(kvBox,"Works with",SUPPORTED);
        for(TextView v:new TextView[]{dev,mail,works})((View)v.getParent()).setPadding(dp(16),0,dp(16),0);
        mail.setTextColor(goldText());mail.setContentDescription("Email support at "+SUPPORT_EMAIL);
        mail.setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_SENDTO,android.net.Uri.parse("mailto:"+SUPPORT_EMAIL)).putExtra(Intent.EXTRA_SUBJECT,"Atom Control support"));}catch(Exception e){notice.setText("No email app found. Write to "+SUPPORT_EMAIL);closeSettings();}});
        TextView pt=text(PRIVACY,13,MUTED);pt.setPadding(dp(16),dp(16),dp(16),dp(16));pt.setLineSpacing(dp(2),1);row(about,pt,16);
        footnote(panel,DISCLAIMER+"\n"+COPYRIGHT);
        TextView credit=text("",12,MUTED);android.text.SpannableString creditLine=new android.text.SpannableString(CREDIT);int heart=CREDIT.indexOf('♥');if(heart>=0)creditLine.setSpan(new android.text.style.ForegroundColorSpan(Color.rgb(235,59,69)),heart,heart+1,0);
        credit.setText(creditLine);credit.setGravity(Gravity.CENTER);credit.setPadding(0,dp(28),0,0);credit.setContentDescription("Made with love by "+DEVELOPER);panel.addView(credit);

        frame.getChildAt(0).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        frame.addView(page,new FrameLayout.LayoutParams(-1,-1));page.requestApplyInsets();settingsPage=page;
        if(animate&&ValueAnimator.areAnimatorsEnabled()){page.setAlpha(0);page.setTranslationX(dp(48));page.animate().alpha(1).translationX(0).setDuration(180).start();}
    }
    void closeSettings(){final View page=settingsPage;if(page==null)return;settingsPage=null;
        frame.getChildAt(0).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        if(ValueAnimator.areAnimatorsEnabled())page.animate().alpha(0).translationX(dp(48)).setDuration(140).withEndAction(()->frame.removeView(page)).start();else frame.removeView(page);
        update();}
    @Override public void onBackPressed(){if(card!=null)closeCards(true);else if(settingsPage!=null)closeSettings();else super.onBackPressed();}

    // ---- Network ---------------------------------------------------------------------------------------------
    boolean validIP(String ip){String[] a=ip.split("\\.",-1);if(a.length!=4)return false;for(String s:a){if(!s.matches("[0-9]{1,3}")||Integer.parseInt(s)>255)return false;}return true;}
    final Runnable pulse=new Runnable(){public void run(){ticks++;if(ticks%3==0)announce(false);long now=SystemClock.elapsedRealtime();peers.values().removeIf(p->now-p.lastSeen>30000);update();main.postDelayed(this,1000);}};
    static String age(long ms){long s=Math.max(0,ms/1000);if(s<3)return "just now";if(s<60)return s+"s ago";if(s<3600)return (s/60)+"m ago";return (s/3600)+"h ago";}
    String deviceName(){String n=null;try{n=android.provider.Settings.Global.getString(getContentResolver(),"device_name");}catch(Exception ignored){}return n==null||n.trim().isEmpty()?Build.MODEL:n.trim();}
    List<FanProtocol.Peer> peersFor(Device d){ArrayList<FanProtocol.Peer> out=new ArrayList<>();if(d==null)return out;long now=SystemClock.elapsedRealtime();
        for(FanProtocol.Peer p:peers.values())if(now-p.lastSeen<10000&&(d.id.equals(p.fan)||(p.fanIP!=null&&p.fanIP.equals(d.ip))))out.add(p);
        out.sort((a,b)->a.name.compareToIgnoreCase(b.name));return out;}
    String connectionSummary(){Device d=device();if(d==null)return "Searching for fan";if(!d.online())return "Offline · seen "+age(SystemClock.elapsedRealtime()-d.lastSeen);if(d.series.isEmpty())return "Identifying fan…";if(!d.supported())return "Series "+d.series+" not supported";
        int count=peersFor(d).size()+1;return (d.manual?"By IP · unconfirmed":"Connected")+" · "+count+" device"+(count==1?"":"s");}
    /** Line under the speed: only when something needs attention (waiting, no fan, state unknown); a known state's age stays in the devices list. */
    /** Under the speed once the fan has reported: "Sleep mode"/"Fan off" (if any) and when it last changed. */
    String doingLine(){Device d=device();if(d==null||d.state==null||d.stateSeen==0)return "";
        String doing="";
        String changed="Changed "+age(SystemClock.elapsedRealtime()-d.stateSeen)+(d.stateVia==null?"":" · from "+d.stateVia);
        return doing.isEmpty()?changed:doing+"\n"+changed;}
    /** Another device on this fan reports a different state for a few seconds, so Sync would help. */
    boolean needsSync(Device d){if(d==null||!d.online())return false;long settled=d.stateSeen+4000;
        for(FanProtocol.Peer p:peersFor(d))if(p.state>=0&&p.lastSeen>settled&&(d.state==null||p.state!=d.state.raw))return true;return false;}
    /** "Waiting for the fan…" lives only in the notice line below, so it isn't shown twice. */
    String statusLine(){Device d=device();if(d!=null&&d.state!=null&&d.stateSeen!=0)return "";if(pendingKey!=null)return "";return stateDetail();}
    String stateDetail(){Device d=device();if(pendingKey!=null)return WAITING;if(d==null)return "No fan found on this Wi-Fi yet";FanProtocol.State s=d.state;if(s==null||d.stateSeen==0)return "The fan hasn’t reported yet. Use any control once.";
        return (d.online()?"Reported ":"Last reported ")+age(SystemClock.elapsedRealtime()-d.stateSeen)+(d.stateVia==null?"":" · via "+d.stateVia);}
    byte[] ownPacket(boolean bye,boolean reply){return ownPacket(bye,reply,false);}
    /** True once the fan is proven to be on the network this phone is on now (see Device.heardAt), and recently. A fan that
     *  is only remembered from an earlier session is not: on another Wi-Fi it must not be mentioned at all. */
    boolean present(Device d){long now=SystemClock.elapsedRealtime();return d!=null&&d.heardAt!=0&&d.heardAt>=listeningSince&&now-d.heardAt<30000;}
    /** Fans that have been silent for a while make room when the list is full, so pretend fans can't block a real one. */
    void makeRoom(){if(devices.size()<32)return;long now=SystemClock.elapsedRealtime();devices.values().removeIf(x->!x.id.equals(selected)&&!x.id.equals(preferred)&&!x.manual&&now-x.lastSeen>30000);}
    /** How long a fan must be silent at its address before a packet from another address may move it. */
    static final long ADDRESS_HOLD=3000;
    /** Asks the fan to report its state. "No timer" changes nothing when no timer runs and never changes power. Tested on a
     *  Renesa Elite S2 (15 Nov 2026): nothing else does the job. {"speedDelta":0} is answered and keeps a timer, but turns a
     *  fan that is off back on; {"brightnessDelta":0} and {} get no answer. So never replace this with speedDelta. */
    void askFan(final String ip){final byte[] body="{\"timer\":0}".getBytes(StandardCharsets.UTF_8);
        sender.execute(()->{try(DatagramSocket out=new DatagramSocket()){out.send(new DatagramPacket(body,body.length,InetAddress.getByName(ip),5600));}catch(Exception ignored){}});}
    // The fan, its address and this phone's name are only announced on the fan's own network: after the fan has been heard
    // there. Until then (and on any other Wi-Fi) this phone says nothing that identifies the user.
    byte[] ownPacket(boolean bye,boolean reply,boolean sync){Device d=device();if(!present(d))d=null;boolean known=d!=null&&d.state!=null&&d.stateSeen!=0;boolean direct=listener!=null&&d!=null&&d.online()&&!d.relayed&&!d.manual;boolean shareName=d!=null&&d.online()&&getPreferences(0).getBoolean("shareDeviceName",true);return FanProtocol.peerPacket(deviceId,shareName?deviceName():"Android","Android",d==null?null:d.id,d==null?null:d.ip,bye,reply,known?d.state.raw:-1,known?wallSeconds(d.stateSeen):-1,d==null?null:d.series,direct,known?Math.max(0,SystemClock.elapsedRealtime()-d.stateSeen)/1000.0:-1,sync);}
    /** Converts an elapsedRealtime timestamp to Unix seconds, and back. */
    static long wallSeconds(long elapsed){return (System.currentTimeMillis()-(SystemClock.elapsedRealtime()-elapsed))/1000;}
    static long elapsedFor(long unixSeconds){long ms=Math.min(unixSeconds*1000,System.currentTimeMillis());long e=SystemClock.elapsedRealtime()-(System.currentTimeMillis()-ms);return e==0?-1:e;}
    /** Last fan report, kept across launches so speed and power show right away (with their age). */
    void saveReport(Device d){if(d.manual||d.state==null||d.stateSeen==0)return;getPreferences(0).edit().putLong("report."+d.id.toLowerCase(Locale.ROOT),d.state.raw).putLong("reportAt."+d.id.toLowerCase(Locale.ROOT),wallSeconds(d.stateSeen)).apply();}
    void restoreReport(Device d){SharedPreferences prefs=getPreferences(0);String k=d.id.toLowerCase(Locale.ROOT);long bits=prefs.getLong("report."+k,-1),at=prefs.getLong("reportAt."+k,-1);
        if(bits<0||at<=0||System.currentTimeMillis()/1000-at>7*86400L)return;d.state=new FanProtocol.State(bits);d.stateSeen=elapsedFor(at);}
    /** Adopts a newer fan report heard by another Atom Control device on the same fan. Nothing is sent to the fan. */
    void adoptReport(FanProtocol.Peer p){if(p.state<0||(p.stateAt<=0&&p.stateAge<0))return;Device d=null;for(Device item:devices.values())if(item.id.equalsIgnoreCase(p.fan==null?"":p.fan)||(p.fanIP!=null&&p.fanIP.equals(item.ip)))d=item;if(d==null)return;
        // Prefer the report's age: it doesn't depend on the two devices' clocks agreeing.
        long seen=p.stateAge>=0?SystemClock.elapsedRealtime()-Math.round(p.stateAge*1000):elapsedFor(p.stateAt);if(seen==0)seen=-1;
        if(d.state!=null&&d.stateSeen!=0){if(d.state.raw==p.state)return;if(seen<=d.stateSeen)return;}
        // The fan's own word wins. When this phone has heard the fan itself since it started listening, a different report
        // from another device is not believed: the fan is asked instead, and its answer is the truth. Only when the fan
        // doesn't answer (this phone can't hear it right now) is the other device's report shown.
        // Not asked while a timer may be running: the question is "no timer", which would cancel it.
        long now=SystemClock.elapsedRealtime();
        if(d.directAt!=0&&d.directAt>=listeningSince&&d.online()&&d.supported()&&!d.manual&&d.state!=null&&d.state.timer==0&&new FanProtocol.State(p.state).timer==0){
            if(d.verifyAt>d.directAt){if(now-d.verifyAt<1200)return;}                    // still waiting for the fan's answer
            else if(d.verifyAt==0||now-d.verifyAt>=5000){d.verifyAt=now;askFan(d.ip);return;}
            else return;}                                                              // asked a moment ago and the fan answered: its word stands
        // Shown and labelled, but never saved and never confirms a command: only the fan's own reply can.
        d.state=new FanProtocol.State(p.state);d.stateSeen=seen;d.stateVia=p.name;}
    /** When this phone can't hear the fan, a device that hears it directly vouches for it. Commands still go straight to the fan. */
    void relayFan(FanProtocol.Peer p){if(!p.direct||p.fan==null||!p.fan.matches("[0-9a-f]{12}")||p.fanIP==null||!isLocalAddress(p.fanIP))return;Device d=devices.get(p.fan);
        if(d!=null){if(!d.relayed||!d.ip.equals(p.fanIP))return;d.lastSeen=SystemClock.elapsedRealtime();d.heardAt=d.lastSeen;if(p.series!=null)d.series=p.series;return;}   // a relay can't move the fan
        String known=getPreferences(0).getString("fanAddress."+p.fan,null);if(known!=null&&!known.equals(p.fanIP))return;   // must agree with what this phone heard itself
        // A fan connected by address stays as it is; a device that hears a fan there proves it is on this network.
        for(Device item:devices.values())if(item.manual&&item.ip.equals(p.fanIP)){item.heardAt=SystemClock.elapsedRealtime();return;}
        makeRoom();if(devices.size()>=32)return;
        d=new Device();d.id=p.fan;d.ip=p.fanIP;d.relayed=true;d.lastSeen=SystemClock.elapsedRealtime();d.heardAt=d.lastSeen;if(p.series!=null)d.series=p.series;restoreReport(d);devices.put(d.id,d);if(d.id.equals(preferred))selected=d.id;
        if(PORT_BUSY.contentEquals(notice.getText()))notice.setText("");if(selected==null||!devices.containsKey(selected))selected=d.id;refreshPicker();}
    void replyTo(String ip){final DatagramSocket socket=peerSocket;if(socket==null)return;final byte[] body=ownPacket(false,true);sender.execute(()->{try{socket.send(new DatagramPacket(body,body.length,InetAddress.getByName(ip),FanProtocol.PEER_PORT));}catch(Exception ignored){}});}
    void announce(boolean bye){announce(bye,false);}
    void announce(boolean bye,boolean sync){final DatagramSocket socket=peerSocket;if(socket==null)return;
        final byte[] body=ownPacket(bye,false,sync);final ArrayList<String> known=new ArrayList<>();for(FanProtocol.Peer p:peers.values())if(known.size()<16)known.add(p.ip);
        Runnable task=()->{for(String ip:known){try{socket.send(new DatagramPacket(body,body.length,InetAddress.getByName(ip),FanProtocol.PEER_PORT));}catch(Exception ignored){}}
            try{socket.send(new DatagramPacket(body,body.length,InetAddress.getByName("255.255.255.255"),FanProtocol.PEER_PORT));if(!bye)main.post(()->presenceError=null);}
            catch(Exception e){if(!bye)main.post(()->{if(peers.isEmpty())presenceError="This Android can’t send local broadcasts, so other Atom Control devices may not see it until one of them answers. Controlling the fan is not affected.";});}};
        if(bye){try{sender.submit(task).get(300,TimeUnit.MILLISECONDS);}catch(Exception ignored){}}else sender.execute(task);}
    final HashMap<String,Long> lastReply=new HashMap<>();
    /** Private, link-local or loopback IPv4 only: Atom Control devices and fans live on the local network. */
    static boolean isLocalAddress(String ip){
        // Plain numbers only: no empty parts, signs or leading zeros, which some systems read as another address.
        if(ip==null||!ip.matches("(0|[1-9][0-9]{0,2})(\\.(0|[1-9][0-9]{0,2})){3}"))return false;
        String[] q=ip.split("\\.");if(q.length!=4)return false;int[] n=new int[4];try{for(int i=0;i<4;i++){n[i]=Integer.parseInt(q[i]);if(n[i]<0||n[i]>255)return false;}}catch(NumberFormatException e){return false;}
        if(n[3]==255)return false;return n[0]==10||n[0]==127||(n[0]==192&&n[1]==168)||(n[0]==169&&n[1]==254)||(n[0]==172&&n[1]>=16&&n[1]<=31);}
    void acceptPeer(FanProtocol.Peer p,String ip){if(p.id.equals(deviceId)||!isLocalAddress(ip))return;presenceError=null;
        long nowMs=SystemClock.elapsedRealtime();Long last=lastReply.get(ip);if(!p.bye&&!p.reply&&(last==null||nowMs-last>(p.sync?1000:4000))){lastReply.put(ip,nowMs);if(lastReply.size()>128)lastReply.values().removeIf(t->nowMs-t>10000);replyTo(ip);}peers.remove(p.id);if(!p.bye&&peers.size()<64){p.ip=ip;p.lastSeen=SystemClock.elapsedRealtime();peers.put(p.id,p);}if(!p.bye){relayFan(p);adoptReport(p);}update();}
    boolean reconnecting=false;
    /** Asks every Atom Control device on this Wi-Fi for its latest fan report and shows the newest one. */
    void sync(){if(syncing)return;syncing=true;notice.setText("");Device before=device();final long seenBefore=before==null?0:before.stateSeen;announce(false,true);update();
        main.postDelayed(()->announce(false,true),700);
        main.postDelayed(()->{syncing=false;Device d=device();int others=peersFor(d).size();String result;
            if(d!=null&&d.stateSeen!=seenBefore&&d.stateVia!=null)result="Updated from "+d.stateVia;
            else if(others==0)result=d==null||d.state==null?"No report yet · use any control once":"No other devices to sync with";
            else result="In sync with "+others+" other device"+(others==1?"":"s");
            notice.setText(result);confirmHaptic();update();main.postDelayed(()->{if(result.contentEquals(notice.getText())){notice.setText("");update();}},4000);},1800);}
    /** Connect never sends anything to the fan: it opens the IP dialog, restarts listening, or (once connected) syncs with other devices. */
    void connectTapped(){Device d=device();if(d==null){connect();return;}if(d.online()){sync();return;}reconnect();}
    void reconnect(){if(reconnecting)return;reconnecting=true;notice.setText("");stopNetwork();startNetwork();update();main.postDelayed(()->{reconnecting=false;update();},2500);}
    @Override public void onStart(){super.onStart();startNetwork();}
    @Override public void onStop(){stopNetwork();super.onStop();}
    /** When this phone last started listening for the fan. The fan reports its state only when something changes, so a
     *  report from before then (saved from an earlier session, or heard before the app was in the background) may be out of date. */
    long listeningSince=0;
    /** The fan's state was heard while listening (or shared by a device that heard it), so it can be shown as current. */
    boolean live(Device d){return d!=null&&d.state!=null&&d.stateSeen!=0&&(d.stateVia!=null||d.stateSeen>=listeningSince);}
    void startNetwork(){final int token=++generation;listeningSince=SystemClock.elapsedRealtime();askedForState.clear();main.post(pulse);
        // The fan this phone used last time appears at once with its last known state and is asked for its state right away,
        // instead of waiting for its once-a-second beacon (which only says it is there, not how it is).
        if(preferred!=null&&!devices.containsKey(preferred)&&preferred.matches("[0-9a-f]{12}")){String ip=getPreferences(0).getString("fanAddress."+preferred,null),series=getPreferences(0).getString("fanSeries."+preferred,null);
            if(ip!=null&&series!=null&&isLocalAddress(ip)){Device x=new Device();x.id=preferred;x.ip=ip;x.series=series;x.lastSeen=SystemClock.elapsedRealtime();restoreReport(x);devices.put(x.id,x);selected=x.id;}}
        requestStateIfNeeded(device());
        // Both listeners reopen their socket if it fails (for example when Wi-Fi changes), instead of staying deaf until the app is reopened.
        new Thread(()->{while(token==generation){DatagramSocket socket=null;try{socket=new DatagramSocket(null);socket.setReuseAddress(true);socket.setBroadcast(true);socket.bind(new InetSocketAddress(FanProtocol.PEER_PORT));socket.setSoTimeout(1000);if(token!=generation)return;peerSocket=socket;main.post(()->{if(token==generation)announce(false,true);});
            while(token==generation){try{byte[] bytes=new byte[1025];DatagramPacket packet=new DatagramPacket(bytes,bytes.length);socket.receive(packet);FanProtocol.Peer peer=FanProtocol.parsePeer(bytes,packet.getLength());String ip=packet.getAddress().getHostAddress();if(peer!=null)main.post(()->{if(token==generation)acceptPeer(peer,ip);});}catch(SocketTimeoutException ignored){}}
        }catch(Exception e){if(token==generation)main.post(()->{if(token==generation)presenceError="Other devices can’t be counted: "+e.getMessage();});}finally{if(socket!=null)socket.close();if(peerSocket==socket)peerSocket=null;}
            if(token!=generation)return;try{Thread.sleep(2000);}catch(InterruptedException e){return;}}},"peer-presence").start();
        try{WifiManager wifi=(WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE);wifiLock=wifi.createMulticastLock("AtomControlDiscovery");wifiLock.setReferenceCounted(false);wifiLock.acquire();}catch(Exception ignored){}
        new Thread(()->{while(token==generation){DatagramSocket socket=null;try{socket=bindFanPort(token);if(socket==null)return;socket.setSoTimeout(1000);if(token!=generation)return;listener=socket;main.post(()->{if(token==generation&&(PORT_BUSY.contentEquals(notice.getText())||DISCOVERY_DOWN.contentEquals(notice.getText()))){notice.setText("");update();}});
            while(token==generation){try{byte[] bytes=new byte[8193];DatagramPacket packet=new DatagramPacket(bytes,bytes.length);socket.receive(packet);FanProtocol.Packet decoded=FanProtocol.parse(bytes,packet.getLength());String ip=packet.getAddress().getHostAddress();if(decoded!=null)main.post(()->{if(token==generation)accept(decoded,ip);});}catch(SocketTimeoutException ignored){}}
        }catch(InterruptedException e){return;}catch(Exception e){if(token==generation)main.post(()->{Device d=device();if(token==generation&&(d==null||!d.online())){notice.setText(DISCOVERY_DOWN);update();}});}finally{if(socket!=null)socket.close();if(listener==socket)listener=null;}
            if(token!=generation)return;try{Thread.sleep(2000);}catch(InterruptedException e){return;}}},"fan-discovery").start();
    }
    static final String DISCOVERY_DOWN="Discovery unavailable. Tap Connect to enter the fan IP.";
    static final String PORT_BUSY="Another app is using the fan connection, often Atomberg Home. Close it; Atom Control reconnects by itself.";
    /** Binds UDP 5625, retrying while the port is briefly busy (old socket closing or another app holding it). */
    DatagramSocket bindFanPort(int token)throws InterruptedException{for(int attempt=1;token==generation;attempt++){DatagramSocket socket=null;
        try{socket=new DatagramSocket(null);socket.setReuseAddress(true);socket.setBroadcast(true);socket.bind(new InetSocketAddress(5625));return socket;}
        catch(Exception e){if(socket!=null)socket.close();if(attempt==3)main.post(()->{Device d=device();if(token==generation&&(d==null||!d.online())){notice.setText(PORT_BUSY);update();}});Thread.sleep(attempt<3?700:3000);}}
        return null;}
    void stopNetwork(){announce(true);generation++;DatagramSocket s=listener;if(s!=null)s.close();listener=null;DatagramSocket ps=peerSocket;if(ps!=null)ps.close();peerSocket=null;peers.clear();main.removeCallbacks(pulse);if(wifiLock!=null&&wifiLock.isHeld())wifiLock.release();if(pendingKey!=null)notice.setText("");pendingKey=null;requestGeneration++;}
    @Override public void onDestroy(){if(openDialog!=null&&openDialog.isShowing())openDialog.dismiss();openDialog=null;main.removeCallbacksAndMessages(null);sender.shutdownNow();super.onDestroy();}

    // ---- Round Power key ------------------------------------------------------------------------------------
    /** The round Power button: flat gold with a soft glow while the fan is on (blue at Boost), smoked glass while it is off. */
    final class PowerKey extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final Drawable glyph;boolean on=false,boost=false;final String spoken="Power";
        PowerKey(Runnable action){super(MainActivity.this);glyph=getResources().getDrawable(R.drawable.ic_power,getTheme()).mutate();setClickable(true);setFocusable(true);
            setOnClickListener(v->{tapHaptic(v);action.run();});
            setOnTouchListener((v,e)->{if(e.getActionMasked()==MotionEvent.ACTION_DOWN)animate().scaleX(.95f).scaleY(.95f).setDuration(80).start();else if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL)animate().scaleX(1).scaleY(1).setDuration(160).start();return false;});}
        void set(boolean on,boolean enabled,boolean dim,String shown,String state,boolean boost){this.on=on;this.boost=boost;setSelected(on);setEnabled(enabled);setAlpha(dim?.45f:1);describe(this,spoken,state);invalidate();}
        @Override protected void onDraw(Canvas c){float cx=getWidth()/2f,cy=getHeight()/2f,r=dp(38);int accent=boost?BOOST:GOLD;
            p.setStyle(Paint.Style.FILL);
            if(on){p.setColor(accent);p.setShadowLayer(dp(16),0,dp(6),(accent&0x00FFFFFF)|0x73000000);c.drawCircle(cx,cy,r,p);p.clearShadowLayer();
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));p.setColor(0x59FFFFFF);c.drawCircle(cx,cy,r-dp(.5f),p);}
            else{p.setColor(fg(DARK?18:15));c.drawCircle(cx,cy,r,p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));p.setColor(fg(DARK?36:30));c.drawCircle(cx,cy,r-dp(.5f),p);}
            int half=dp(14);glyph.setBounds((int)cx-half,(int)cy-half,(int)cx+half,(int)cy+half);glyph.setTint(on?(boost&&!DARK?Color.WHITE:ON_GOLD):FG);glyph.draw(c);}
        @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
    }

    // ---- A small turning fan, for the Connecting page and the speed card -------------------------------------
    final class FanMini extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final Path blade=new Path();boolean running=true,boost=false;int speed=2;double angle=0;long previous=0;
        FanMini(){super(MainActivity.this);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas c){long now=SystemClock.elapsedRealtimeNanos();double dt=previous==0?0:Math.min((now-previous)/1e9,1.0/15);previous=now;
            boolean animate=ValueAnimator.areAnimatorsEnabled();if(animate&&running)angle=(angle+RATES[Math.max(0,Math.min(speed-1,5))]*pace*dt)%360;
            float cx=getWidth()/2f,cy=getHeight()/2f,scale=Math.min(getWidth(),getHeight())/2f/123f*.92f;
            c.save();c.translate(cx,cy);c.scale(scale,scale);c.save();c.rotate((float)angle);
            blade.reset();blade.moveTo(-9,-10);blade.cubicTo(-15,-40,-34,-102,-23,-114);blade.quadTo(-4,-123,11,-116);blade.cubicTo(23,-84,8,-44,13,-22);blade.quadTo(20,0,-9,-10);blade.close();
            p.setStyle(Paint.Style.FILL);int col=boost?BOOST:GOLD;p.setColor(col);p.setAlpha(running?255:102);
            for(int i=0;i<3;i++){c.drawPath(blade,p);c.rotate(120);}
            c.restore();p.setAlpha(255);p.setColor(BG);c.drawCircle(0,0,22,p);p.setColor(col);c.drawCircle(0,0,9,p);c.restore();
            if(animate&&running)postInvalidateOnAnimation();}
    }

    // ---- The straight slider of the speed and timer cards ---------------------------------------------------
    /** A capsule with dots (six for speed, five for the timer), filled up to a white knob. Slide or tap a dot; the choice is
     *  previewed while the finger moves and sent when it lifts. */
    final class Track extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final int count;int target=1,drag=0;int accent=GOLD;IntConsumer onPreview,onPick;final String spoken;
        Track(int count,String spoken){super(MainActivity.this);this.count=count;this.spoken=spoken;setFocusable(true);}
        float inset(){return getHeight()/2f;}
        float x(int stop){return inset()+(stop-1)*(getWidth()-2*inset())/(count-1);}
        int stopAt(float x){return Math.max(1,Math.min(count,Math.round((x-inset())/((getWidth()-2*inset())/(count-1)))+1));}
        @Override public boolean onTouchEvent(MotionEvent e){if(!isEnabled())return false;int s=stopAt(e.getX());
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:getParent().requestDisallowInterceptTouchEvent(true);
                case MotionEvent.ACTION_MOVE:if(s!=drag){drag=s;tapHaptic(this);if(onPreview!=null)onPreview.accept(s);invalidate();}return true;
                case MotionEvent.ACTION_UP:{int chosen=drag;drag=0;if(chosen>0&&onPick!=null)onPick.accept(chosen);if(onPreview!=null)onPreview.accept(0);invalidate();return true;}
                case MotionEvent.ACTION_CANCEL:drag=0;if(onPreview!=null)onPreview.accept(0);invalidate();return true;}
            return true;}
        @Override protected void onDraw(Canvas c){float w=getWidth(),h=getHeight(),r=h/2f;int t=drag>0?drag:target;
            p.setStyle(Paint.Style.FILL);p.setColor(fg(DARK?20:18));c.drawRoundRect(0,0,w,h,r,r,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));p.setColor(fg(DARK?26:22));c.drawRoundRect(dp(.5f),dp(.5f),w-dp(.5f),h-dp(.5f),r,r,p);
            p.setStyle(Paint.Style.FILL);float knob=x(Math.max(t,1));
            if(t>=1){p.setColor(accent);c.drawRoundRect(0,0,knob+inset(),h,r,r,p);}
            for(int i=1;i<=count;i++){p.setColor(i<=t?0xA6FFFFFF:fg(82));c.drawCircle(x(i),r,dp(2.5f),p);}
            if(t>=1){p.setColor(Color.WHITE);p.setShadowLayer(dp(4),0,dp(2),0x4D000000);c.drawCircle(knob,r,dp(17),p);p.clearShadowLayer();}}
        @Override public CharSequence getAccessibilityClassName(){return SeekBar.class.getName();}
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){super.onInitializeAccessibilityNodeInfo(info);
            info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT,1,count,target));
            if(isEnabled()){if(target<count)info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);if(target>1)info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);}}
        @Override public boolean performAccessibilityAction(int action,Bundle args){
            if(isEnabled()&&action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD&&target<count){if(onPick!=null)onPick.accept(target+1);return true;}
            if(isEnabled()&&action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD&&target>1){if(onPick!=null)onPick.accept(target-1);return true;}
            return super.performAccessibilityAction(action,args);}
    }
    /** The names under a Track's dots, each centred under its dot; tapping one picks it. */
    final class TrackLabels extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final Track track;final String[] names;int current=0;IntConsumer onPick;
        TrackLabels(Track track,String[] names){super(MainActivity.this);this.track=track;this.names=names;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override public boolean onTouchEvent(MotionEvent e){if(e.getActionMasked()==MotionEvent.ACTION_UP&&track.isEnabled()&&onPick!=null){int s=track.stopAt(e.getX());tapHaptic(this);onPick.accept(s);}return true;}
        @Override protected void onDraw(Canvas c){float sp=getResources().getDisplayMetrics().scaledDensity;p.setTextAlign(Paint.Align.CENTER);p.setTextSize(12*sp);
            for(int i=1;i<=names.length;i++){boolean here=i==current;p.setTypeface(here?BOLD:BODY);p.setColor(here?FG:MUTED);
                c.drawText(names[i-1],track.x(i),getHeight()/2f-(p.ascent()+p.descent())/2,p);}}
    }

    // ---- Speed and timer cards ------------------------------------------------------------------------------
    /** The card raised over a blurred screen (speed from the arrow under the dial, timer from Settings). */
    FrameLayout card;Track speedTrack,timerTrack;TrackLabels speedLabels,timerLabels;FanMini cardFan;TextView cardName,cardHint,timerNote;ImageView timerIcon;int speedPreview=0,timerPreview=-1;
    static final String[] SPEED_NAMES={"1","2","3","4","5","Boost"}, TIMER_SHORT={"Off","1h","2h","3h","6h"};
    String speedName(int s){return s<=0?"Off":s==6?"Boost":"Speed "+s;}
    String speedHint(int s){return s<=0?"The fan is off. Choose a speed to turn it on.":s<=2?"Gentle breeze, quiet for sleeping":s<=4?"Steady airflow for everyday comfort":s==5?"Strong airflow":"Full power, for the quickest cool-down";}
    void blurBehind(boolean on){if(Build.VERSION.SDK_INT<31)return;for(int i=0;i<frame.getChildCount();i++){View v=frame.getChildAt(i);if(v==card||v==connectingView)continue;v.setRenderEffect(on?RenderEffect.createBlurEffect(dp(16),dp(16),Shader.TileMode.CLAMP):null);}}
    /** Builds the card's frame: the dim layer that closes it, the panel at the foot of the screen with a grabber and a header
     *  (icon, kicker, large name, one line), then whatever the caller adds, then Done. Returns the panel. */
    LinearLayout openCard(View icon,String kicker){closeCards(false);
        card=new FrameLayout(this);card.setClickable(true);
        View dimLayer=new View(this);dimLayer.setBackgroundColor(DARK?0x66000000:0x26000000);dimLayer.setContentDescription("Close");dimLayer.setOnClickListener(v->closeCards(true));
        card.addView(dimLayer,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout panel=column();panel.setPadding(dp(24),dp(10),dp(24),dp(28));GradientDrawable bg=round(DARK?Color.rgb(28,29,31):Color.WHITE,32);bg.setStroke(dp(1),fg(DARK?26:22));panel.setBackground(bg);panel.setElevation(dp(16));panel.setClickable(true);
        View grab=new View(this);grab.setBackground(round(fg(64),3));LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(dp(36),dp(5));gp.gravity=Gravity.CENTER_HORIZONTAL;panel.addView(grab,gp);
        LinearLayout head=row();head.setPadding(0,dp(30),0,0);head.addView(icon,new LinearLayout.LayoutParams(dp(76),dp(76)));
        LinearLayout texts=column();texts.setPadding(dp(16),0,0,0);TextView k=text(kicker,13,MUTED);k.setLetterSpacing(.04f);texts.addView(k);
        cardName=text("",30,FG);cardName.setTypeface(THIN);cardName.setPadding(0,dp(4),0,dp(4));texts.addView(cardName);cardHint=text("",13,MUTED);cardHint.setMaxLines(2);texts.addView(cardHint);
        head.addView(texts,new LinearLayout.LayoutParams(0,-2,1));panel.addView(head);
        // Swipe the top of the card down to close it.
        final float[] start={0};head.setOnTouchListener((v,e)->{switch(e.getActionMasked()){case MotionEvent.ACTION_DOWN:start[0]=e.getRawY();return true;
            case MotionEvent.ACTION_MOVE:panel.setTranslationY(Math.max(0,e.getRawY()-start[0]));return true;
            case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:if(panel.getTranslationY()>dp(80))closeCards(true);else panel.animate().translationY(0).setDuration(180).start();return true;}return false;});
        FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);pp.setMargins(dp(20),0,dp(20),dp(12));
        card.addView(panel,pp);card.setOnApplyWindowInsetsListener((v,insets)->{int bottom=Build.VERSION.SDK_INT>=30?insets.getInsets(WindowInsets.Type.systemBars()).bottom:insets.getSystemWindowInsetBottom();pp.bottomMargin=dp(12)+bottom;panel.setLayoutParams(pp);return insets;});
        frame.addView(card,new FrameLayout.LayoutParams(-1,-1));card.requestApplyInsets();blurBehind(true);
        for(int i=0;i<frame.getChildCount()-1;i++)frame.getChildAt(i).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        if(ValueAnimator.areAnimatorsEnabled()){dimLayer.setAlpha(0);dimLayer.animate().alpha(1).setDuration(200).start();panel.setTranslationY(dp(400));panel.animate().translationY(0).setDuration(280).setInterpolator(new android.view.animation.DecelerateInterpolator(2)).start();}
        return panel;}
    void addTrack(LinearLayout panel,Track track,TrackLabels labels){
        LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-1,dp(44));tp.topMargin=dp(40);panel.addView(track,tp);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(18));lp.topMargin=dp(14);panel.addView(labels,lp);}
    void addDone(LinearLayout panel,int topDp){Button done=primaryButton("Done",()->closeCards(true));LinearLayout.LayoutParams dp2=new LinearLayout.LayoutParams(-1,dp(52));dp2.topMargin=dp(topDp);panel.addView(done,dp2);}
    /** The speed card, raised by the arrow under the dial. */
    void openSpeedCard(){cardFan=new FanMini();LinearLayout panel=openCard(cardFan,"Fan speed");
        speedTrack=new Track(6,"Fan speed");speedLabels=new TrackLabels(speedTrack,SPEED_NAMES);
        speedTrack.onPreview=s->{speedPreview=s;refreshCards();};
        IntConsumer pick=s->{if(s!=dial.level)setSpeed(s);};speedTrack.onPick=pick;speedLabels.onPick=pick;
        addTrack(panel,speedTrack,speedLabels);addDone(panel,40);refreshCards();}
    /** The timer card, raised from Settings. */
    void pickTimer(){timerIcon=new ImageView(this);timerIcon.setPadding(dp(23),dp(23),dp(23),dp(23));timerIcon.setBackground(oval(fg(15)));
        LinearLayout panel=openCard(timerIcon,"Timer");
        timerTrack=new Track(5,"Timer");timerLabels=new TrackLabels(timerTrack,TIMER_SHORT);
        timerTrack.onPreview=s->{timerPreview=s-1;refreshCards();};
        IntConsumer pick=s->{if(s-1!=timerShown())sendTimer(s-1);refreshCards();};timerTrack.onPick=pick;timerLabels.onPick=pick;
        addTrack(panel,timerTrack,timerLabels);
        timerNote=text("This shows the fan’s own timer, wherever it was set.",12,MUTED);timerNote.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-1,-2);np.topMargin=dp(24);panel.addView(timerNote,np);
        addDone(panel,24);refreshCards();}
    GradientDrawable oval(int color){GradientDrawable g=new GradientDrawable();g.setShape(GradientDrawable.OVAL);g.setColor(color);return g;}
    /** Keeps an open card in step with the fan (its reports arrive while the card is open). */
    void refreshCards(){if(card==null)return;Device d=device();boolean ready=d!=null&&d.online()&&d.supported()&&pendingKey==null;
        if(speedTrack!=null&&speedTrack.getParent()!=null){int shown=speedPreview>0?speedPreview:("speed".equals(pendingKey)?pendingValue:dial.level);
            speedTrack.target=Math.max(shown,0);speedTrack.accent=dial.boost?BOOST:GOLD;speedTrack.setEnabled(ready);speedTrack.setAlpha(ready?1:.5f);speedTrack.invalidate();
            speedLabels.current=shown;speedLabels.invalidate();label(cardName,speedName(shown));label(cardHint,speedHint(shown));
            cardFan.running=dial.running||speedPreview>0;cardFan.speed=Math.max(shown,1);cardFan.boost=dial.boost;cardFan.invalidate();}
        if(timerTrack!=null&&timerTrack.getParent()!=null){int shown=timerPreview>=0?timerPreview:timerShown();int minutes=timerPreview<0&&pendingKey==null?timerLeft():-1;
            if(timerNote!=null)label(timerNote,minutes>0?left(minutes)+". This is the fan’s own timer, wherever it was set.":"This shows the fan’s own timer, wherever it was set.");
            timerTrack.target=shown+1;timerTrack.setEnabled(ready);timerTrack.setAlpha(ready?1:.5f);timerTrack.invalidate();timerLabels.current=shown+1;timerLabels.invalidate();
            label(cardName,shown==0?"No timer":TIMER_TITLES[shown]);label(cardHint,shown==0?"The fan stays on until you turn it off.":"The fan turns itself off after "+TIMER_TITLES[shown]+".");
            timerIcon.setImageResource(shown==0?R.drawable.ic_timer:R.drawable.ic_sleep);timerIcon.setColorFilter(shown==0?MUTED:GOLD);}}
    void closeCards(boolean animate){final FrameLayout c=card;if(c==null)return;card=null;speedTrack=null;timerTrack=null;speedPreview=0;timerPreview=-1;
        blurBehind(false);for(int i=0;i<frame.getChildCount();i++){View v=frame.getChildAt(i);if(v!=c)v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);}
        if(settingsPage!=null)frame.getChildAt(0).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        if(animate&&ValueAnimator.areAnimatorsEnabled())c.animate().alpha(0).setDuration(180).withEndAction(()->frame.removeView(c)).start();else frame.removeView(c);}

    // ---- Connecting page ------------------------------------------------------------------------------------
    /** When the process started: a fresh open (not a return from the background) shows the Connecting page. */
    static final double[] RATES={240,420,660,960,1320,1680};
    static final long LAUNCHED=SystemClock.elapsedRealtime();
    FrameLayout connectingView;TextView connectingTo;
    boolean starting(){return SystemClock.elapsedRealtime()-listeningSince<3000;}
    boolean freshOpen(){return starting()&&listeningSince-LAUNCHED<1500;}
    void buildConnecting(){connectingView=new FrameLayout(this);connectingView.setBackground(ground());connectingView.setClickable(true);
        FanMini fan=new FanMini();connectingView.addView(fan,new FrameLayout.LayoutParams(dp(96),dp(96),Gravity.CENTER));
        LinearLayout texts=column();TextView t=text("Connecting…",22,FG);t.setTypeface(THIN);t.setGravity(Gravity.CENTER);texts.addView(t,new LinearLayout.LayoutParams(-1,-2));
        connectingTo=text("",13,MUTED);connectingTo.setLetterSpacing(.04f);connectingTo.setGravity(Gravity.CENTER);connectingTo.setPadding(0,dp(8),0,0);texts.addView(connectingTo,new LinearLayout.LayoutParams(-1,-2));
        FrameLayout.LayoutParams tp=new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER);tp.topMargin=dp(150);connectingView.addView(texts,tp);
        frame.addView(connectingView,new FrameLayout.LayoutParams(-1,-1));}

    // ---- Asking the fan for its state -----------------------------------------------------------------------
    /** Fans asked for their state since listening started, so each is asked once. */
    final HashSet<String> askedForState=new HashSet<>();
    /** The fan reports only after a change, so a phone that just started listening (app opened, or back from the background)
     *  asks once by re-sending "no timer", which changes nothing when no timer is running. UDP may lose it, so it tries
     *  up to three times until the fan answers. */
    void requestStateIfNeeded(Device d){if(d==null||!d.online()||!d.supported()||d.manual||live(d)||askedForState.contains(d.id))return;   // an offline fan is asked once its beacon is heard again
        // A timer that may still be running is never asked about: the question is "no timer", which would cancel it.
        // Once its full length has passed it has ended, and asking is safe again.
        if(d.state!=null&&d.state.timerMayBeRunning(SystemClock.elapsedRealtime()-d.stateSeen))return;
        askedForState.add(d.id);final String id=d.id;final int token=generation;
        for(int attempt=0;attempt<3;attempt++)main.postDelayed(()->{Device x=devices.get(id);if(token!=generation||x==null||live(x))return;final String ip=x.ip;
            final byte[] body="{\"timer\":0}".getBytes(StandardCharsets.UTF_8);
            sender.execute(()->{try(DatagramSocket out=new DatagramSocket()){out.send(new DatagramPacket(body,body.length,InetAddress.getByName(ip),5600));}catch(Exception ignored){}});},attempt==0?0:attempt==1?700:2200);}

    /** The hero: a slim ring of six stops (1 to 5, then Boost) around the reported speed, with a small fan turning above.
     *  Drag the knob or tap a stop; the speed is sent when the finger lifts. The arrow in the gap at its foot raises the
     *  speed card. The knob stays on a speed that was asked for until the fan answers. At Boost everything turns ice blue. */
    final class Dial extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final Path blade=new Path(),chevron=new Path();final RectF oval=new RectF();
        int level=0,pending=0,dragLevel=0,speed=1,mode=0;boolean enabled=false,running=false,light=false,spinning=false,boost=false,confirmed=true;String glyph="";
        float shown=0;double angle=0,velocity=0,lastTouch=Double.NaN,flick=0;long previous=0,lastTouchTime=0;
        Dial(Context c){super(c);setFocusable(true);}   // no offscreen layer: it would cut the glow off at the view's edge
        float band(){return dp(8);}
        float cx(){return getWidth()/2f;}
        float top(){return dp(104);}   // the band above the ring where the fan turns, just under the fan's name
        float cy(){return top()+(getHeight()-top())/2f+dp(8);}
        float radius(){return Math.min(getWidth()*.4f,(getHeight()-top())/2f-band()/2-dp(16));}   // margins all round, like the iPhone
        float arrowY(){return cy()+radius()*.72f;}
        float fanY(){return dp(62);}   // low enough that its glow stays inside the view
        float fanRadius(){return dp(36);}
        float stopAngle(float l){return 135+(l-1)*54;}
        int levelAt(float x,float y){double a=Math.toDegrees(Math.atan2(y-cy(),x-cx()));if(a<90)a+=360;return Math.max(1,Math.min(6,(int)Math.round((a-135)/54)+1));}
        @Override public boolean onTouchEvent(MotionEvent e){
            float r=radius();float dist=(float)Math.hypot(e.getX()-cx(),e.getY()-cy());float dx=e.getX()-cx(),dy=e.getY()-fanY();long now=SystemClock.elapsedRealtimeNanos();
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    if(enabled&&Math.abs(e.getX()-cx())<dp(32)&&Math.abs(e.getY()-arrowY())<dp(26)){mode=3;return true;}
                    if(enabled&&dist>r-dp(34)&&dist<r+dp(30)){mode=1;getParent().requestDisallowInterceptTouchEvent(true);dragLevel=levelAt(e.getX(),e.getY());tapHaptic(this);invalidate();return true;}
                    if(!running&&Math.hypot(dx,dy)<=fanRadius()+dp(14)){mode=2;getParent().requestDisallowInterceptTouchEvent(true);spinning=true;velocity=0;flick=0;lastTouch=Double.NaN;return true;}
                    mode=0;return false;
                case MotionEvent.ACTION_MOVE:
                    if(mode==1){int l=levelAt(e.getX(),e.getY());if(l!=dragLevel){dragLevel=l;tapHaptic(this);invalidate();}return true;}
                    if(mode==2){if(running||Math.hypot(dx,dy)<dp(6)){lastTouch=Double.NaN;return true;}
                        double a=Math.toDegrees(Math.atan2(dy,dx));
                        if(!Double.isNaN(lastTouch)){double d=a-lastTouch;if(d>180)d-=360;else if(d<-180)d+=360;angle=(angle+d)%360;double t=(now-lastTouchTime)/1e9;if(t>.001)flick=flick*.35+(d/t)*.65;invalidate();}
                        lastTouch=a;lastTouchTime=now;return true;}
                    return mode==3;
                case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:{
                    boolean up=e.getActionMasked()==MotionEvent.ACTION_UP;int was=mode;mode=0;getParent().requestDisallowInterceptTouchEvent(false);
                    if(was==3){if(up){tapHaptic(this);openSpeedCard();}return true;}
                    if(was==1){int l=dragLevel;dragLevel=0;if(up&&l>0&&l!=level)setSpeed(l);invalidate();return true;}
                    if(was==2){boolean still=(now-lastTouchTime)/1e9>.08;velocity=Math.max(-2400,Math.min(2400,still||!up?0:flick));spinning=false;lastTouch=Double.NaN;previous=0;postInvalidateOnAnimation();return true;}
                    return false;}
            }
            return false;
        }
        @Override public CharSequence getAccessibilityClassName(){return SeekBar.class.getName();}
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){super.onInitializeAccessibilityNodeInfo(info);
            info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT,0,6,level));
            if(enabled){if(level<6)info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);if(level>1)info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK,"Show speed slider"));}}
        @Override public boolean performAccessibilityAction(int action,Bundle args){
            if(enabled&&action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD&&level<6){setSpeed(level+1);return true;}
            if(enabled&&action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD&&level>1){setSpeed(level-1);return true;}
            if(enabled&&action==AccessibilityNodeInfo.ACTION_CLICK){openSpeedCard();return true;}
            return super.performAccessibilityAction(action,args);}
        @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);long now=SystemClock.elapsedRealtimeNanos();double dt=previous==0?0:Math.min((now-previous)/1e9,1.0/15);previous=now;
            boolean animate=ValueAnimator.areAnimatorsEnabled();float cx=cx(),cy=cy(),r=radius(),band=band();float sp=getResources().getDisplayMetrics().scaledDensity;
            // The knob follows the finger, then stays on a speed that was asked for until the fan answers.
            boolean waiting=pending>0&&pending!=level;int target=dragLevel>0?dragLevel:waiting?pending:level;boolean unconfirmed=dragLevel>0||waiting||!confirmed;boolean moving=false;
            boolean blue=boost&&target==6&&dragLevel==0&&!waiting;int accent=blue?BOOST:GOLD;
            if(target==0)shown=0;else if(shown<1||!animate)shown=target;
            if(target>0&&Math.abs(shown-target)>.004f){shown+=(target-shown)*(float)(1-Math.exp(-dt/(dragLevel>0?.05:.09)));moving=true;}else if(target>0)shown=target;
            p.setShader(null);p.clearShadowLayer();p.setMaskFilter(null);oval.set(cx-r,cy-r,cx+r,cy+r);
            p.setStyle(Paint.Style.FILL);p.setShader(new RadialGradient(cx,cy,r*1.15f,new int[]{(accent&0x00FFFFFF)|(running?0x30000000:0x12000000),Color.TRANSPARENT},null,Shader.TileMode.CLAMP));canvas.drawCircle(cx,cy,r*1.15f,p);p.setShader(null);
            double t=now/1e9;
            if(blue){   // Boost: a faint halo that breathes slowly, and a soft light gliding round the ring
                float breath=(float)(.5+.5*Math.sin(t*1.5));p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(6));p.setMaskFilter(new BlurMaskFilter(dp(8),BlurMaskFilter.Blur.NORMAL));
                p.setColor(accent);p.setAlpha((int)(255*(.08f+.1f*breath)));canvas.drawCircle(cx,cy,r+dp(6),p);p.setMaskFilter(null);p.setAlpha(255);}
            // The track: a hairline edge, then the groove.
            p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(band+dp(2));p.setColor(fg(DARK?30:26));canvas.drawArc(oval,135,270,false,p);
            p.setStrokeWidth(band);p.setColor(DARK?Color.rgb(41,42,44):Color.rgb(230,229,226));canvas.drawArc(oval,135,270,false,p);
            // The fill brightens toward the knob, with a soft glow.
            if(shown>=1){float sweep=Math.max(.5f,(shown-1)*54);
                SweepGradient g=new SweepGradient(cx,cy,new int[]{(accent&0x00FFFFFF)|0x59000000,(accent&0x00FFFFFF)|0xBF000000,accent},new float[]{0,sweep/720f,sweep/360f});
                Matrix m=new Matrix();m.setRotate(135,cx,cy);g.setLocalMatrix(m);p.setShader(g);p.setShadowLayer(dragLevel>0?dp(3):dp(7),0,0,(accent&0x00FFFFFF)|0xD9000000);
                canvas.drawArc(oval,135,sweep,false,p);p.clearShadowLayer();p.setShader(null);}
            if(blue){float sweepPos=(float)((t%2.6)/2.6);p.setStrokeWidth(dp(2));p.setColor(0x8CFFFFFF);canvas.drawArc(oval,135+270*.7f*sweepPos,270*.05f,false,p);}
            p.setStyle(Paint.Style.FILL);
            for(int i=1;i<=6;i++){double a=Math.toRadians(stopAngle(i));p.setColor(shown>=1&&i<=Math.round(shown)?Color.WHITE:fg(DARK?160:150));canvas.drawCircle(cx+(float)Math.cos(a)*r,cy+(float)Math.sin(a)*r,dp(2.8f),p);}
            // The arrow in the gap at the foot of the ring: raises the speed card.
            float ay=arrowY();chevron.reset();chevron.moveTo(cx-dp(9),ay+dp(4.5f));chevron.lineTo(cx,ay-dp(4.5f));chevron.lineTo(cx+dp(9),ay+dp(4.5f));
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2.5f));p.setStrokeJoin(Paint.Join.ROUND);p.setColor(FG);p.setAlpha(enabled?255:100);canvas.drawPath(chevron,p);p.setAlpha(255);
            // The knob: a white pearl lit by the ring's colour, with a halo.
            if(shown>=1){double a=Math.toRadians(stopAngle(shown));float kx=cx+(float)Math.cos(a)*r,ky=cy+(float)Math.sin(a)*r,kr=dp(dragLevel>0?14:12);
                p.setStyle(Paint.Style.FILL);p.setColor(Color.WHITE);p.setShadowLayer(dragLevel>0?dp(6):dp(10),0,0,(accent&0x00FFFFFF)|0xE6000000);canvas.drawCircle(kx,ky,kr,p);p.clearShadowLayer();
                p.setShader(new RadialGradient(kx-kr*.2f,ky-kr*.3f,kr*1.2f,new int[]{Color.WHITE,Color.WHITE,(accent&0x00FFFFFF)|0x8C000000},new float[]{0,.55f,1},Shader.TileMode.CLAMP));canvas.drawCircle(kx,ky,kr,p);p.setShader(null);
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));p.setColor(0xE6FFFFFF);canvas.drawCircle(kx,ky,kr-dp(.5f),p);}
            // The fan, turning at the reported speed, in one flat colour.
            double goal=running?RATES[Math.max(0,Math.min(speed-1,5))]*pace:0;
            if(animate&&!spinning){velocity+=(goal-velocity)*(1-Math.exp(-dt/(running?.45:.9)));if(!running&&Math.abs(velocity)<.05)velocity=0;angle=(angle+velocity*dt)%360;}
            float fy=fanY(),fr=fanRadius();int fanColor=boost&&running?BOOST:GOLD;
            p.setStyle(Paint.Style.FILL);
            if(light||(boost&&running)){p.setShader(new RadialGradient(cx,fy,fr*1.7f,new int[]{(fanColor&0x00FFFFFF)|(light?0x80000000:0x38000000),Color.TRANSPARENT},null,Shader.TileMode.CLAMP));canvas.drawCircle(cx,fy,fr*1.7f,p);p.setShader(null);}
            float scale=fr/123f;canvas.save();canvas.translate(cx,fy);canvas.scale(scale,scale);canvas.save();canvas.rotate((float)angle);
            blade.reset();blade.moveTo(-9,-10);blade.cubicTo(-15,-40,-34,-102,-23,-114);blade.quadTo(-4,-123,11,-116);blade.cubicTo(23,-84,8,-44,13,-22);blade.quadTo(20,0,-9,-10);blade.close();
            p.setColor(fanColor);p.setAlpha(running?255:102);for(int i=0;i<3;i++){canvas.drawPath(blade,p);canvas.rotate(120);}
            canvas.restore();p.setAlpha(255);p.setColor(BG);canvas.drawCircle(0,0,22,p);p.setColor(fanColor);p.setAlpha(running?255:128);canvas.drawCircle(0,0,9,p);canvas.restore();p.setAlpha(255);
            // The speed in the middle; while a finger is on the ring, or the fan hasn't confirmed it, it is dimmed.
            String say=dragLevel>0||waiting?(target==6?"Boost":""+target):glyph;boolean word=say.length()>1;
            p.setTextAlign(Paint.Align.CENTER);p.setTypeface(HAIR);p.setTextSize((word?Math.min(46,r*.36f/sp):Math.min(104,r*.8f/sp))*sp);p.setColor(unconfirmed?fg(150):FG);
            float ny=cy-dp(8);canvas.drawText(say,cx,ny-(p.ascent()+p.descent())/2,p);
            if(!say.isEmpty()&&!say.equals("—")){p.setTypeface(BODY);p.setTextSize(12*sp);p.setLetterSpacing(.18f);p.setColor(blue?BOOST:MUTED);canvas.drawText(blue?"Full power":say.equals("Off")?"Fan":"Speed",cx,ny+dp(word?46:72),p);p.setLetterSpacing(0);}
            if(animate&&(running||moving||blue||Math.abs(velocity)>.05))postInvalidateOnAnimation();
        }
    }
}
