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
    /** Obsidian with ivory controls (Dark) or ivory with ink controls (Light); champagne marks what is on.
     *  KEY is the colour of the solid controls (round keys, knob, slider), INK what is drawn on them; ON_GOLD is drawn on champagne. */
    static final int ON_GOLD=Color.rgb(23,25,29);
    static boolean DARK=true;
    static int GOLD_HI=Color.rgb(240,220,176), GOLD_LO=Color.rgb(170,130,70), BG_TOP=Color.rgb(22,25,31), BG_END=Color.rgb(6,7,9);
    static int GOLD=Color.rgb(207,174,120), FG=Color.rgb(244,239,231), BG=Color.rgb(13,15,18), SURF=Color.rgb(21,24,29), WELL=Color.rgb(21,24,29), MUTED=Color.rgb(156,151,143), TILE=Color.rgb(27,31,38), KEY=Color.rgb(244,239,231), INK=Color.rgb(13,15,18);
    static final String[] THEMES={"system","light","dark"}, THEME_TITLES={"Automatic","Light","Dark"};
    static final String[] TIMER_TITLES={"Off","1 hour","2 hours","3 hours","6 hours"};
    static int goldText(){return DARK?GOLD:Color.rgb(140,104,44);}
    static int fg(int alpha){return Color.argb(alpha,Color.red(FG),Color.green(FG),Color.blue(FG));}
    void applyTheme(){
        String a=getPreferences(0).getString("appearance","system");
        boolean night=(getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;
        DARK=a.equals("dark")||(!a.equals("light")&&night);
        if(DARK){GOLD=Color.rgb(212,178,122);GOLD_HI=Color.rgb(240,220,176);GOLD_LO=Color.rgb(170,130,70);FG=Color.rgb(246,241,233);BG=Color.rgb(12,14,17);BG_TOP=Color.rgb(24,27,34);BG_END=Color.rgb(5,6,8);SURF=Color.rgb(20,23,28);MUTED=Color.rgb(150,146,139);TILE=Color.rgb(28,32,39);KEY=FG;INK=BG;}
        else{GOLD=Color.rgb(198,162,102);GOLD_HI=Color.rgb(232,208,160);GOLD_LO=Color.rgb(172,134,76);BG_TOP=Color.rgb(250,247,241);BG_END=Color.rgb(232,224,212);FG=Color.rgb(23,25,29);BG=Color.rgb(241,236,228);SURF=Color.rgb(248,245,239);MUTED=Color.rgb(112,107,99);TILE=Color.rgb(228,221,210);KEY=FG;INK=Color.rgb(244,239,231);setTheme(R.style.AppTheme_Light);}
        WELL=SURF;}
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
    /** The timer last sent from this phone (index into TIMER_TITLES). The fan doesn't report it, so it is only what was asked. */
    int timerChoice=0;
    boolean syncing=false, lightToMax=false;
    float pace=1;

    FrameLayout frame;
    TextView title,connection,status,detail,notice,syncChip,bannerTitle,bannerText,brightnessValue;
    View dot,settingsPage;
    TextView settingsButton;
    Dial dial;
    Tile power,light,sleep,timer;
    LinearLayout controls,banner,brightnessCard,pills;
    ProgressBar searching;
    Button connect;
    PillSlider brightness;
    /** The sheet on screen (devices, connect, timer), dismissed when the activity goes away so its window isn't leaked. */
    Dialog openDialog;

    static final class Device {
        String id,ip,series="",messageId,stateVia;long lastSeen,stateSeen;boolean manual,relayed;
        FanProtocol.State state;
        boolean online(){return manual||SystemClock.elapsedRealtime()-lastSeen<8000;}
        boolean supported(){return Arrays.asList("S1","S2","S3").contains(series);}
    }

    // ---- Small building blocks -------------------------------------------------------------------------------
    int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    static final Typeface MEDIUM=Typeface.create("sans-serif-medium",Typeface.NORMAL), THIN=Typeface.create("sans-serif-light",Typeface.NORMAL), HAIR=Typeface.create("sans-serif-thin",Typeface.NORMAL);
    /** The ground: a slow fall from a lit top to a deep foot, so the screen has depth instead of one flat colour. */
    Drawable ground(){return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{BG_TOP,BG,BG_END});}
    /** A solid round key (ivory on obsidian, ink on ivory) with a faint sheen, standing a little off the ground. */
    Drawable keyFace(){GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{DARK?Color.WHITE:Color.rgb(52,55,62),KEY});g.setShape(GradientDrawable.OVAL);return pressable(g,28);}
    TextView text(String value,int size,int color){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);return t;}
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
    /** A wide pill you drag to set a level in ten steps: the white part grows with it, with the name on it and the value at the far end. */
    final class PillSlider extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final Drawable glyph;final String label;int progress=9;Runnable changed,released;
        PillSlider(String label,int drawable){super(MainActivity.this);this.label=label;glyph=getResources().getDrawable(drawable,getTheme()).mutate();setFocusable(true);}
        int getProgress(){return progress;}
        void setProgress(int value){value=Math.max(0,Math.min(9,value));if(value!=progress){progress=value;if(changed!=null)changed.run();invalidate();}}
        @Override public boolean onTouchEvent(MotionEvent e){if(!isEnabled())return false;int a=e.getActionMasked();
            if(a==MotionEvent.ACTION_DOWN)getParent().requestDisallowInterceptTouchEvent(true);
            if(a==MotionEvent.ACTION_DOWN||a==MotionEvent.ACTION_MOVE||a==MotionEvent.ACTION_UP){int before=progress;setProgress(Math.round(9*e.getX()/Math.max(1,getWidth())));if(progress!=before)tapHaptic(this);}
            if(a==MotionEvent.ACTION_UP&&released!=null)released.run();return true;}
        @Override public CharSequence getAccessibilityClassName(){return SeekBar.class.getName();}
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){super.onInitializeAccessibilityNodeInfo(info);
            info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_PERCENT,10,100,progress*10+10));
            if(isEnabled()){info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);}}
        @Override public boolean performAccessibilityAction(int action,Bundle args){
            if(isEnabled()&&(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD||action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)){setProgress(progress+(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD?1:-1));if(released!=null)released.run();return true;}
            return super.performAccessibilityAction(action,args);}
        @Override protected void onDraw(Canvas c){float w=getWidth(),h=getHeight(),r=h/2f,sp=getResources().getDisplayMetrics().scaledDensity;
            p.setStyle(Paint.Style.FILL);p.setColor(fg(24));c.drawRoundRect(0,0,w,h,r,r,p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));p.setColor(fg(DARK?26:20));c.drawRoundRect(dp(.5f),dp(.5f),w-dp(.5f),h-dp(.5f),r,r,p);p.setStyle(Paint.Style.FILL);
            float least=dp(168),most=w-dp(74),white=least+(most-least)*progress/9f;if(progress==9)white=w;
            p.setColor(KEY);p.setShader(new LinearGradient(0,0,white,h,DARK?Color.WHITE:Color.rgb(52,55,62),KEY,Shader.TileMode.CLAMP));c.drawRoundRect(0,0,white,h,r,r,p);p.setShader(null);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));p.setColor((INK&0x00FFFFFF)|0x46000000);c.drawCircle(dp(7)+dp(25),r,dp(25),p);p.setStyle(Paint.Style.FILL);
            int half=dp(12),ix=dp(32);glyph.setBounds(ix-half,(int)r-half,ix+half,(int)r+half);glyph.setTint(INK);glyph.draw(c);
            p.setTypeface(Typeface.DEFAULT);p.setTextSize(16*sp);p.setTextAlign(Paint.Align.LEFT);p.setColor(INK);c.drawText(label,dp(70),r-(p.ascent()+p.descent())/2,p);
            p.setTextAlign(Paint.Align.RIGHT);p.setTextSize(20*sp);p.setTypeface(THIN);p.setColor(progress==9?INK:FG);c.drawText((progress*10+10)+"%",w-dp(22),r-(p.ascent()+p.descent())/2,p);}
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
        LinearLayout line=row();
        dot=new View(this);GradientDrawable d=new GradientDrawable();d.setShape(GradientDrawable.OVAL);d.setColor(GOLD);dot.setBackground(d);
        LinearLayout.LayoutParams dotSize=new LinearLayout.LayoutParams(dp(8),dp(8));dotSize.setMargins(dp(2),0,dp(8),0);line.addView(dot,dotSize);
        connection=text("Searching for fan",13,MUTED);connection.setLetterSpacing(.04f);connection.setSingleLine(true);line.addView(connection);
        LinearLayout.LayoutParams lineParams=new LinearLayout.LayoutParams(-2,-2);lineParams.topMargin=dp(4);who.addView(line,lineParams);
        root.addView(who);

        // Shown only when another Atom Control device reports a different state.
        syncChip=text("",13,goldText());syncChip.setGravity(Gravity.CENTER);syncChip.setPadding(dp(16),0,dp(16),0);syncChip.setMinHeight(dp(44));
        syncChip.setBackground(new Mould(22,4,false,0));LinearLayout.LayoutParams.class.getName();
        syncChip.setOnClickListener(v->{tapHaptic(v);sync();});syncChip.setVisibility(View.GONE);
        root.addView(syncChip,new LinearLayout.LayoutParams(-1,-2));

        // The arc is the speed: drag its knob or tap a stop.
        FrameLayout hero=new FrameLayout(this);hero.setClipChildren(false);
        dial=new Dial(this);hero.addView(dial,new FrameLayout.LayoutParams(-1,dp(300)));
        LinearLayout.LayoutParams heroParams=new LinearLayout.LayoutParams(-1,-2);heroParams.topMargin=dp(6);root.addView(hero,heroParams);
        status=text("—",15,FG);status.setVisibility(View.GONE);root.addView(status);   // read by screen readers through the dial; not drawn
        detail=text("",12,MUTED);detail.setLetterSpacing(.05f);detail.setGravity(Gravity.CENTER);detail.setPadding(0,dp(2),0,0);detail.setMaxLines(2);root.addView(detail);
        notice=text("",13,goldText());notice.setGravity(Gravity.CENTER);notice.setMaxLines(3);notice.setPadding(dp(8),dp(8),dp(8),0);notice.setVisibility(View.GONE);
        notice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);root.addView(notice,new LinearLayout.LayoutParams(-1,-2));
        // Passing messages ("Sent", "No confirmation yet") clear themselves; ones that describe a lasting problem stay.
        notice.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int b,int c){}public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable s){main.removeCallbacks(clearNotice);String now=s.toString();if(!now.isEmpty()&&!now.equals(WAITING)&&!now.equals(PORT_BUSY)&&!now.equals(DISCOVERY_DOWN))main.postDelayed(clearNotice,6000);}});

        root.addView(new View(this),new LinearLayout.LayoutParams(1,0,1));   // the space left over goes here, so the buttons sit low
        // No fan, fan offline, or a fan this app can't control: say what is wrong and offer the one useful action.
        banner=column();banner.setPadding(dp(22),dp(20),dp(22),dp(20));banner.setBackground(new Mould(24,6,false,BG));
        bannerTitle=text("",17,FG);banner.addView(bannerTitle);
        bannerText=text("",14,MUTED);bannerText.setPadding(0,dp(4),0,0);bannerText.setLineSpacing(dp(2),1);banner.addView(bannerText);
        searching=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);searching.setIndeterminate(true);searching.setIndeterminateTintList(ColorStateList.valueOf(KEY));
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.topMargin=dp(10);banner.addView(searching,sp);
        connect=primaryButton("Enter IP address",this::connectTapped);connect.setBackground(new Mould(26,4,false,KEY));LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,dp(50));cp.topMargin=dp(14);banner.addView(connect,cp);
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,-2);bp.topMargin=dp(18);root.addView(banner,bp);

        controls=column();
        LinearLayout two=new LinearLayout(this);two.setClipChildren(false);two.setClipToPadding(false);
        power=new Tile("Power",R.drawable.ic_power,false,()->send("power",nextPower()?1:0));power.warm=true;power.value.setVisibility(View.GONE);   // its colour says on or off; screen readers still hear the state
        light=new Tile("Light",R.drawable.ic_light,false,this::toggleLight);light.warm=true;light.value.setVisibility(View.GONE);
        two.setGravity(Gravity.CENTER_HORIZONTAL);two.addView(power,new LinearLayout.LayoutParams(dp(200),dp(68)));   // centred, like Settings below it; Light is in Settings
        controls.addView(two,new LinearLayout.LayoutParams(-1,-2));
        pills=new LinearLayout(this);pills.setClipChildren(false);pills.setClipToPadding(false);   // Sleep and Timer: shown in Settings
        sleep=new Tile("Sleep",R.drawable.ic_sleep,false,()->send("sleep",nextSleep()?1:0));
        timer=new Tile("Timer",R.drawable.ic_timer,false,this::pickTimer);
        pills.addView(sleep,new LinearLayout.LayoutParams(0,dp(64),1));LinearLayout.LayoutParams timerParams=new LinearLayout.LayoutParams(0,dp(64),1);timerParams.leftMargin=dp(8);pills.addView(timer,timerParams);
        // Brightness lives in Settings; the slider is built here so the chosen level is known from launch.
        brightnessCard=column();brightnessValue=text("",14,MUTED);brightnessValue.setVisibility(View.GONE);brightnessCard.addView(brightnessValue);
        brightness=new PillSlider("Brightness",R.drawable.ic_light);brightness.progress=(Math.max(10,Math.min(100,getPreferences(0).getInt("lightBrightness",100)))-10)/10;   // 10% steps, 100% until changed
        brightness.setContentDescription("Light brightness");
        brightness.changed=()->label(brightnessValue,chosenBrightness()+"%");
        brightness.released=()->{getPreferences(0).edit().putInt("lightBrightness",chosenBrightness()).apply();send("brightness",chosenBrightness());};
        LinearLayout.LayoutParams controlParams=new LinearLayout.LayoutParams(-1,-2);controlParams.topMargin=dp(18);root.addView(controls,controlParams);

        // The two round keys sit at the foot of the screen, under a thumb: the fan and its devices, and Settings.
        LinearLayout.LayoutParams footParams=new LinearLayout.LayoutParams(-1,-2);footParams.topMargin=dp(10);root.addView(header,footParams);

        // A fan connected by IP address survives the screen being rebuilt (dark mode, theme) and relaunches.
        String manualIp=getPreferences(0).getString("manualIp",null);if(manualIp!=null&&validIP(manualIp)&&isLocalAddress(manualIp))addManual(manualIp);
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
    void sendTimer(int choice){if(choice<0||choice>4)return;int before=requestGeneration;send("timer",choice);if(requestGeneration!=before){timerChoice=choice;update();}}
    /** Chooses which fan this phone controls when several answer. */
    void choose(String id){if(!devices.containsKey(id)||id.equals(selected))return;selected=id;prefer(id);timerChoice=0;update();announce(false);}
    void refreshPicker(){}
    /** Adds (or selects) a fan by IP address. An already-discovered fan at that address is selected instead of duplicated. */
    void addManual(String address){
        for(Device item:devices.values())if(!item.manual&&address.equals(item.ip)){selected=item.id;update();return;}
        Device d=new Device();d.id="manual-"+address;d.ip=address;d.series="S2";d.manual=true;devices.put(d.id,d);selected=d.id;
        getPreferences(0).edit().putString("ip",address).putString("manualIp",address).apply();update();}
    Device device(){return devices.get(selected);}

    void update(){Device d=device();boolean online=d!=null&&d.online(),usable=online&&d.supported(),ready=usable&&pendingKey==null;
        FanProtocol.State s=d==null?null:d.state;
        label(title,d==null?"Atom Control":d.manual?"Fan at "+d.ip:d.series.isEmpty()?"Renesa Elite":"Renesa Elite "+d.series);
        label(connection,connectionSummary());
        ((GradientDrawable)dot.getBackground()).setColor(d==null||d.manual?GOLD:online?GREEN:Color.rgb(235,87,87));
        String line=d==null?"":statusLine();if(line.isEmpty())line=doingLine();label(detail,line);show(detail,!line.isEmpty());
        show(notice,notice.getText().length()>0);
        boolean differ=needsSync(d);show(syncChip,differ||syncing);label(syncChip,syncing?"Syncing with your other devices…":"Another device shows a different state. Tap to sync.");syncChip.setEnabled(!syncing);

        boolean unsupported=online&&!d.supported()&&!d.series.isEmpty();
        show(banner,d==null||!online||unsupported);
        if(d==null){label(bannerTitle,"Looking for your fan");label(bannerText,"Keep the fan switched on at the wall and this phone on the same Wi-Fi. It appears here by itself.");label(connect,"Enter IP address");connect.setContentDescription("Enter the fan’s IP address");}
        else if(!online){label(bannerTitle,"Fan offline");label(bannerText,"Last heard "+age(SystemClock.elapsedRealtime()-d.lastSeen)+". Check that it’s switched on at the wall and on this Wi-Fi.");label(connect,reconnecting?"Reconnecting…":"Reconnect");connect.setContentDescription(reconnecting?"Reconnecting":"Reconnect to the fan");}
        else if(unsupported){label(bannerTitle,"This fan isn’t supported");label(bannerText,"Atom Control works with Renesa Elite S1, S2 and S3. This one reports series "+d.series+".");}
        show(searching,d==null);show(connect,d==null||!online);connect.setEnabled(!reconnecting);connect.setAlpha(reconnecting?.6f:1);
        show(controls,d!=null);

        boolean stale=d!=null&&!online;String freshness=stale?"Last reported: ":"";
        label(status,s==null?"—":!s.power?"Off":s.speed==6?"Boost":"Speed "+s.speed);
        boolean dim=!usable;
        power.set(s!=null&&s.power,ready,dim,s==null?"—":s.power?"On":"Off",s==null?"Power unknown":freshness+(s.power?"Fan on":"Fan off"));
        light.set(s!=null&&s.light,ready,dim,s==null?"—":s.light?"On":"Off",s==null?"Light unknown":freshness+(s.light?"Light on":"Light off"));
        sleep.set(s!=null&&s.sleep,ready,dim,s==null?"—":s.sleep?"On":"Off",s==null?"Sleep unknown":freshness+(s.sleep?"Sleep on":"Sleep off"));
        if(s!=null&&!s.power)timerChoice=0;   // a fan that is off has no timer running
        timer.set(timerChoice>0,ready,dim,timerChoice>0?TIMER_TITLES[timerChoice]:"Off",timerChoice>0?"Set to turn off after "+TIMER_TITLES[timerChoice]:"No timer set from this phone");
        brightness.setEnabled(ready);brightness.setAlpha(ready?1:.45f);label(brightnessValue,chosenBrightness()+"%");
        dial.level=s!=null&&s.power?s.speed:0;dial.pending="speed".equals(pendingKey)?pendingValue:0;dial.enabled=ready;dial.setAlpha(d==null?.4f:dim?.5f:1);dial.glyph=d==null?"":s==null?"—":!s.power?"Off":s.speed==6?"Boost":""+s.speed;
        dial.running=online&&s!=null&&s.power;dial.speed=s==null?1:s.speed;dial.light=s!=null&&s.light;if(dial.running)dial.spinning=false;
        describe(dial,"Fan speed",s==null?"Speed unknown":freshness+(!s.power?"Fan off":s.speed==6?"Boost":"Speed "+s.speed+" of 5"));
        dial.invalidate();
    }

    /** The arc takes the height the rest of the screen leaves, between 250dp and 330dp. */
    void sizeDial(View viewport,LinearLayout root){
        int available=viewport.getHeight()-viewport.getPaddingTop()-viewport.getPaddingBottom();
        int width=root.getWidth()-root.getPaddingLeft()-root.getPaddingRight();
        int want=Math.max(dp(250),Math.min(width,dp(400)))+dp(104);want=Math.max(dp(330),Math.min(want,available-dp(58+86+24+18+68+24)));
        if(width>0&&dial.getLayoutParams().height!=want){dial.getLayoutParams().height=want;dial.post(dial::requestLayout);}
    }

    // ---- Fan reports and commands ---------------------------------------------------------------------------
    void accept(FanProtocol.Packet p,String ip){Device d=devices.get(p.id);boolean added=false;
        for(Device item:new ArrayList<>(devices.values()))if(item.manual&&item.ip.equals(ip)){if(item.id.equals(selected))selected=p.id;if(item.id.equals(preferred))prefer(p.id);
            if(item.id.equals(pendingId))pendingId=p.id;   // the fan answered under its real id: its reply can still confirm a command sent to the typed address
            for(String k:new String[]{".power",".light"}){Boolean v=asked.remove(item.id+k);if(v!=null)asked.put(p.id+k,v);}
            devices.remove(item.id);added=true;getPreferences(0).edit().remove("manualIp").apply();}   // heard directly now: no manual entry needed
        if(d==null){if(devices.size()>=32)return;d=new Device();d.id=p.id;restoreReport(d);devices.put(p.id,d);added=true;if(p.id.equals(preferred))selected=p.id;}
        d.ip=ip;d.lastSeen=SystemClock.elapsedRealtime();d.relayed=false;if(!ip.equals(getPreferences(0).getString("fanAddress."+d.id,null)))getPreferences(0).edit().putString("fanAddress."+d.id,ip).apply();
        if(p.series!=null)d.series=p.series;
        // The fan repeats each report; skip only an exact repeat, never a changed state that reuses an id.
        if(p.state!=null&&(!Objects.equals(d.messageId,p.messageId)||d.state==null||d.state.raw!=p.state.raw)){d.messageId=p.messageId;d.state=p.state;d.stateVia=null;d.stateSeen=SystemClock.elapsedRealtime();saveReport(d);announce(false);
            if(p.id.equals(pendingId)&&pendingKey!=null&&FanProtocol.confirmed(pendingKey,pendingValue,p.state)){boolean maxLight=lightToMax&&"led".equals(pendingKey)&&pendingValue==1;lightToMax=false;pendingKey=null;pendingId=null;notice.setText("");confirmHaptic();
                if(maxLight){send("brightness",chosenBrightness());notice.setText("");}}}
        if(selected==null)selected=d.id;if(added)refreshPicker();update();
    }
    static final String[] HAPTIC_LEVELS={"Off","Light","Medium","Strong"};
    /** 0 Off, 1 Light (default), 2 Medium, 3 Strong. An older "off" switch carries over. */
    int hapticLevel(){SharedPreferences p=getPreferences(0);return p.contains("hapticLevel")?p.getInt("hapticLevel",1):(p.getBoolean("haptics",true)?1:0);}
    /** Tap when a control is pressed, at the chosen strength. */
    void tapHaptic(View v){tapHaptic(v,hapticLevel());}
    void tapHaptic(View v,int level){if(v==null||level<=0)return;int kind=level==1?HapticFeedbackConstants.CLOCK_TICK:level==2?(Build.VERSION.SDK_INT>=27?HapticFeedbackConstants.KEYBOARD_TAP:HapticFeedbackConstants.VIRTUAL_KEY):HapticFeedbackConstants.LONG_PRESS;v.performHapticFeedback(kind);}
    /** Tick when the fan confirms. */
    void confirmHaptic(){int level=hapticLevel();if(level<=0)return;getWindow().getDecorView().performHapticFeedback(level==1?HapticFeedbackConstants.CLOCK_TICK:Build.VERSION.SDK_INT>=30?HapticFeedbackConstants.CONFIRM:HapticFeedbackConstants.VIRTUAL_KEY);}
    void send(String key,int value){Device d=device();
        if(pendingKey!=null){notice.setText("Waiting for the fan to answer the last command…");update();return;}
        if(d==null||!d.online()||!d.supported()){notice.setText("Connect to a supported fan on your Wi-Fi first.");update();return;}
        try{byte[] body=FanProtocol.command(key,value).toString().getBytes(StandardCharsets.UTF_8);String ip=d.ip;boolean feedback=!key.equals("timer")&&!key.equals("brightness");int request=++requestGeneration;
            if(key.equals("power"))asked.put(d.id+".power",value!=0);else if(key.equals("speed"))asked.put(d.id+".power",true);else if(key.equals("led"))asked.put(d.id+".light",value!=0);
            if(feedback){pendingKey=key;pendingId=d.id;pendingValue=value;}notice.setText(feedback?WAITING:"Sent. The fan doesn’t confirm this setting.");update();
            sender.execute(()->{try(DatagramSocket out=new DatagramSocket()){out.send(new DatagramPacket(body,body.length,InetAddress.getByName(ip),5600));}catch(Exception e){main.post(()->{if(request==requestGeneration){pendingKey=null;notice.setText("Could not reach the fan. Check local network access.");update();}});}});
            if(feedback)main.postDelayed(()->{if(request==requestGeneration&&pendingKey!=null){pendingKey=null;notice.setText("No confirmation yet. Check the fan or try again.");update();}},4000);
        }catch(Exception e){notice.setText("Invalid control value.");}
    }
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
        EditText ip=new EditText(this);ip.setHint("192.168.1.20");ip.setContentDescription("Fan IP address");ip.setSingleLine();ip.setTextSize(17);ip.setTextColor(FG);ip.setHintTextColor(fg(90));
        ip.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);ip.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789."));
        ip.setBackground(new Mould(16,0,true,0));ip.setPadding(dp(16),0,dp(16),0);ip.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        ip.setText(getPreferences(0).getString("ip",""));ip.setSelection(ip.getText().length());panel.addView(ip,new LinearLayout.LayoutParams(-1,dp(54)));
        final Dialog[] holder=new Dialog[1];
        Runnable submit=()->{
            String address=ip.getText().toString().trim();if(!validIP(address)){ip.setError("Enter a valid IPv4 address");return;}
            if(!isLocalAddress(address)){ip.setError("Enter the fan’s address on your Wi-Fi, like 192.168.1.20");return;}
            addManual(address);if(selected!=null)prefer(selected);Device d=device();notice.setText(d!=null&&d.manual?"Connected by IP. The fan hasn’t answered yet; use any control once.":"");update();holder[0].dismiss();};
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
        kv(fan,"IP address",d.ip);if(!d.manual)kv(fan,"Device ID","…"+d.id.substring(Math.max(0,d.id.length()-4)).toUpperCase(Locale.ROOT));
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
    void pickTimer(){
        LinearLayout panel=column();final Dialog[] holder=new Dialog[1];
        LinearLayout list=card(panel,WELL);list.setPadding(dp(6),dp(6),dp(6),dp(6));
        for(int i=0;i<TIMER_TITLES.length;i++){final int choice=i;LinearLayout r=row();r.setMinimumHeight(dp(52));r.setPadding(dp(12),0,dp(12),0);r.setBackground(pressable(round(Color.TRANSPARENT,14),14));
            TextView name=text(i==0?"No timer":"Turn off after "+TIMER_TITLES[i],16,FG);r.addView(name,new LinearLayout.LayoutParams(0,-2,1));
            if(i==timerChoice){ImageView tick=new ImageView(this);tick.setImageResource(R.drawable.ic_check);tick.setColorFilter(KEY);r.addView(tick,new LinearLayout.LayoutParams(dp(22),dp(22)));name.setTypeface(MEDIUM);}
            r.setContentDescription(name.getText()+(i==timerChoice?", selected":""));r.setClickable(true);r.setFocusable(true);r.setOnClickListener(v->{tapHaptic(v);holder[0].dismiss();sendTimer(choice);});list.addView(r);}
        note(panel,"The fan doesn’t report its timer, so the tile shows what this phone last asked for.");
        holder[0]=sheet("Timer",panel);holder[0].show();}

    void openSettings(){openSettings(true);}
    void openSettings(boolean animate){if(settingsPage!=null)return;
        LinearLayout page=column();page.setBackground(ground());page.setClickable(true);padForBars(page);
        LinearLayout bar=row();bar.setMinimumHeight(dp(72));bar.setPadding(dp(18),0,dp(20),0);page.setClipChildren(false);
        ImageButton back=new ImageButton(this);back.setImageResource(R.drawable.ic_back);back.setColorFilter(FG);back.setContentDescription("Back");GradientDrawable backRing=new GradientDrawable();backRing.setShape(GradientDrawable.OVAL);backRing.setColor(fg(16));backRing.setStroke(dp(1),fg(90));back.setBackground(pressable(backRing,28));back.setOnClickListener(v->{tapHaptic(v);closeSettings();});
        bar.addView(back,new LinearLayout.LayoutParams(dp(56),dp(56)));TextView heading=text("Settings",26,FG);heading.setTypeface(THIN);heading.setPadding(dp(16),0,0,0);bar.addView(heading);page.addView(bar);
        ScrollView scroll=new ScrollView(this);LinearLayout panel=column();panel.setPadding(dp(20),0,dp(20),dp(32));scroll.addView(panel);page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

        section(panel,"Light");if(brightness.getParent() instanceof ViewGroup)((ViewGroup)brightness.getParent()).removeView(brightness);
        if(light.getParent() instanceof ViewGroup)((ViewGroup)light.getParent()).removeView(light);
        LinearLayout.LayoutParams lightRow=new LinearLayout.LayoutParams(-1,dp(68));lightRow.setMargins(dp(2),dp(4),dp(2),dp(8));panel.addView(light,lightRow);
        LinearLayout.LayoutParams sliderParams=new LinearLayout.LayoutParams(-1,dp(64));sliderParams.setMargins(dp(2),dp(4),dp(2),0);panel.addView(brightness,sliderParams);
        note(panel,"Turn the light on or off, and drag to set how bright it is. The level is applied each time you turn the light on.");
        section(panel,"Sleep and timer");if(pills.getParent() instanceof ViewGroup)((ViewGroup)pills.getParent()).removeView(pills);
        LinearLayout.LayoutParams pillParams=new LinearLayout.LayoutParams(-1,-2);pillParams.setMargins(dp(2),dp(4),dp(2),0);panel.addView(pills,pillParams);
        note(panel,"Sleep turns the fan’s sleep mode on or off. The timer turns the fan off after the time you choose.");
        section(panel,"Appearance");LinearLayout look=card(panel,SURF);look.setPadding(dp(16),dp(14),dp(16),dp(16));
        look.addView(text("Theme",15,FG));addSpace(look,8);
        look.addView(segmented(THEME_TITLES,"Theme",Math.max(0,Arrays.asList(THEMES).indexOf(getPreferences(0).getString("appearance","system"))),i->{tapHaptic(frame);getPreferences(0).edit().putString("appearance",THEMES[i]).apply();recreate();}));
        addSpace(look,18);look.addView(text("Haptic feedback",15,FG));addSpace(look,8);
        look.addView(segmented(HAPTIC_LEVELS,"Haptic feedback",hapticLevel(),level->{getPreferences(0).edit().putInt("hapticLevel",level).apply();tapHaptic(frame,level);}));
        addSpace(look,18);look.addView(text("Fan animation speed",15,FG));
        SeekBar paceBar=new SeekBar(this);paceBar.setContentDescription("Animation pace");paceBar.setMax(10);paceBar.setProgress(Math.round((pace-.5f)*10));paceBar.setProgressTintList(ColorStateList.valueOf(KEY));paceBar.setThumbTintList(ColorStateList.valueOf(KEY));paceBar.setProgressBackgroundTintList(ColorStateList.valueOf(fg(90)));
        paceBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int p,boolean user){pace=.5f+p*.1f;getPreferences(0).edit().putFloat("pace",pace).apply();}});
        look.addView(paceBar,new LinearLayout.LayoutParams(-1,dp(44)));
        note(panel,"Automatic follows your phone. Haptics tap when you press a control and tick when the fan confirms. The animation speed only changes how the picture moves.");

        section(panel,"Connection");LinearLayout conn=card(panel,SURF);
        Switch share=new Switch(this);share.setText("Share this phone’s name");share.setTextColor(FG);share.setTextSize(15);share.setMinHeight(dp(52));share.setChecked(getPreferences(0).getBoolean("shareDeviceName",true));
        share.setOnCheckedChangeListener((b,on)->getPreferences(0).edit().putBoolean("shareDeviceName",on).apply());conn.addView(share);
        LinearLayout ipRow=row();ipRow.setMinimumHeight(dp(52));ipRow.addView(text("Connect by IP address",15,FG),new LinearLayout.LayoutParams(0,-2,1));ipRow.addView(text("›",18,MUTED));
        ipRow.setClickable(true);ipRow.setFocusable(true);ipRow.setContentDescription("Connect by IP address");ipRow.setOnClickListener(v->{tapHaptic(v);connect();});conn.addView(ipRow);
        note(panel,"Other Atom Control devices see your phone’s name only on the Wi-Fi where your fan is. Use the IP address when your fan isn’t found by itself.");

        section(panel,"About");LinearLayout about=card(panel,SURF);
        LinearLayout id=row();id.setPadding(0,dp(8),0,dp(8));ImageView icon=new ImageView(this);icon.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));id.addView(icon,new LinearLayout.LayoutParams(dp(52),dp(52)));
        LinearLayout names=column();names.setPadding(dp(14),0,0,0);TextView appName=text("Atom Control",17,FG);appName.setTypeface(MEDIUM);names.addView(appName);names.addView(text(versionLine(),14,MUTED));id.addView(names,new LinearLayout.LayoutParams(0,-2,1));about.addView(id);
        kv(about,"Developer",DEVELOPER);
        TextView mail=kv(about,"Support",SUPPORT_EMAIL);mail.setTextColor(goldText());mail.setContentDescription("Email support at "+SUPPORT_EMAIL);
        mail.setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_SENDTO,android.net.Uri.parse("mailto:"+SUPPORT_EMAIL)).putExtra(Intent.EXTRA_SUBJECT,"Atom Control support"));}catch(Exception e){notice.setText("No email app found. Write to "+SUPPORT_EMAIL);closeSettings();}});
        kv(about,"Works with",SUPPORTED);
        section(panel,"Privacy");LinearLayout privacy=card(panel,SURF);TextView pt=text(PRIVACY,14,FG);pt.setPadding(0,dp(8),0,dp(8));pt.setLineSpacing(dp(2),1);privacy.addView(pt);
        note(panel,DISCLAIMER);note(panel,COPYRIGHT);
        TextView credit=text("",12,MUTED);android.text.SpannableString creditLine=new android.text.SpannableString(CREDIT);int heart=CREDIT.indexOf('♥');if(heart>=0)creditLine.setSpan(new android.text.style.ForegroundColorSpan(Color.rgb(235,59,69)),heart,heart+1,0);
        credit.setText(creditLine);credit.setGravity(Gravity.CENTER);credit.setPadding(0,dp(24),0,0);credit.setContentDescription("Made with love by "+DEVELOPER);panel.addView(credit);

        frame.getChildAt(0).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        frame.addView(page,new FrameLayout.LayoutParams(-1,-1));page.requestApplyInsets();settingsPage=page;
        if(animate&&ValueAnimator.areAnimatorsEnabled()){page.setAlpha(0);page.setTranslationX(dp(48));page.animate().alpha(1).translationX(0).setDuration(180).start();}
    }
    void closeSettings(){final View page=settingsPage;if(page==null)return;settingsPage=null;
        frame.getChildAt(0).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        if(ValueAnimator.areAnimatorsEnabled())page.animate().alpha(0).translationX(dp(48)).setDuration(140).withEndAction(()->frame.removeView(page)).start();else frame.removeView(page);
        update();}
    @Override public void onBackPressed(){if(settingsPage!=null)closeSettings();else super.onBackPressed();}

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
    byte[] ownPacket(boolean bye,boolean reply,boolean sync){Device d=device();boolean known=d!=null&&d.state!=null&&d.stateSeen!=0;boolean direct=listener!=null&&d!=null&&d.online()&&!d.relayed&&!d.manual;boolean shareName=d!=null&&d.online()&&getPreferences(0).getBoolean("shareDeviceName",true);return FanProtocol.peerPacket(deviceId,shareName?deviceName():"Android","Android",d==null?null:d.id,d==null?null:d.ip,bye,reply,known?d.state.raw:-1,known?wallSeconds(d.stateSeen):-1,d==null?null:d.series,direct,known?Math.max(0,SystemClock.elapsedRealtime()-d.stateSeen)/1000.0:-1,sync);}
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
        // Shown and labelled, but never saved and never confirms a command: only the fan's own reply can.
        d.state=new FanProtocol.State(p.state);d.stateSeen=seen;d.stateVia=p.name;}
    /** When this phone can't hear the fan, a device that hears it directly vouches for it. Commands still go straight to the fan. */
    void relayFan(FanProtocol.Peer p){if(!p.direct||p.fan==null||!p.fan.matches("[0-9a-f]{12}")||p.fanIP==null||!isLocalAddress(p.fanIP))return;Device d=devices.get(p.fan);
        if(d!=null){if(!d.relayed||!d.ip.equals(p.fanIP))return;d.lastSeen=SystemClock.elapsedRealtime();if(p.series!=null)d.series=p.series;return;}   // a relay can't move the fan
        String known=getPreferences(0).getString("fanAddress."+p.fan,null);if(known!=null&&!known.equals(p.fanIP))return;   // must agree with what this phone heard itself
        if(devices.size()>=32)return;for(Device item:devices.values())if(item.manual&&item.ip.equals(p.fanIP))return;
        d=new Device();d.id=p.fan;d.ip=p.fanIP;d.relayed=true;d.lastSeen=SystemClock.elapsedRealtime();if(p.series!=null)d.series=p.series;restoreReport(d);devices.put(d.id,d);if(d.id.equals(preferred))selected=d.id;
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
    static boolean isLocalAddress(String ip){String[] q=ip.split("\\.");if(q.length!=4)return false;int[] n=new int[4];try{for(int i=0;i<4;i++){n[i]=Integer.parseInt(q[i]);if(n[i]<0||n[i]>255)return false;}}catch(NumberFormatException e){return false;}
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
    void startNetwork(){final int token=++generation;main.post(pulse);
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
    /** The hero: an arc of six stops (1 to 5, then Boost) around the reported speed, with a small fan turning above the number.
     *  Drag the knob or tap a stop; the speed is sent when the finger lifts. The bright arc and the knob show only what
     *  the fan reported; a ring marks a speed that was asked for and is still waiting for the fan. */
    final class Dial extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final Path blade=new Path();final RectF oval=new RectF();
        int level=0,pending=0,dragLevel=0,speed=1,mode=0;boolean enabled=false,running=false,light=false,spinning=false;String glyph="";
        float shown=0;double angle=0,velocity=0,lastTouch=Double.NaN,flick=0;long previous=0,lastTouchTime=0;
        final double[] rates={240,420,660,960,1320,1680};
        Dial(Context c){super(c);setFocusable(true);}
        float cx(){return getWidth()/2f;}
        float top(){return dp(104);}   // the band above the arc where the fan turns, just under the fan's name
        float cy(){return top()+(getHeight()-top())/2f+dp(8);}
        float radius(){return Math.min(getWidth(),getHeight()-top())/2f-dp(22);}
        float fanY(){return dp(56);}
        float fanRadius(){return dp(36);}
        float stopAngle(float l){return 135+(l-1)*54;}
        int levelAt(float x,float y){double a=Math.toDegrees(Math.atan2(y-cy(),x-cx()));if(a<90)a+=360;return Math.max(1,Math.min(6,(int)Math.round((a-135)/54)+1));}
        @Override public boolean onTouchEvent(MotionEvent e){
            float r=radius();float dist=(float)Math.hypot(e.getX()-cx(),e.getY()-cy());float dx=e.getX()-cx(),dy=e.getY()-fanY();long now=SystemClock.elapsedRealtimeNanos();
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    if(enabled&&dist>r-dp(34)&&dist<r+dp(30)){mode=1;getParent().requestDisallowInterceptTouchEvent(true);dragLevel=levelAt(e.getX(),e.getY());tapHaptic(this);invalidate();return true;}
                    if(!running&&Math.hypot(dx,dy)<=fanRadius()+dp(14)){mode=2;getParent().requestDisallowInterceptTouchEvent(true);spinning=true;velocity=0;flick=0;lastTouch=Double.NaN;return true;}
                    mode=0;return false;
                case MotionEvent.ACTION_MOVE:
                    if(mode==1){int l=levelAt(e.getX(),e.getY());if(l!=dragLevel){dragLevel=l;tapHaptic(this);invalidate();}return true;}
                    if(mode==2){if(running||Math.hypot(dx,dy)<dp(6)){lastTouch=Double.NaN;return true;}
                        double a=Math.toDegrees(Math.atan2(dy,dx));
                        if(!Double.isNaN(lastTouch)){double d=a-lastTouch;if(d>180)d-=360;else if(d<-180)d+=360;angle=(angle+d)%360;double t=(now-lastTouchTime)/1e9;if(t>.001)flick=flick*.35+(d/t)*.65;invalidate();}
                        lastTouch=a;lastTouchTime=now;return true;}
                    return false;
                case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:{
                    boolean up=e.getActionMasked()==MotionEvent.ACTION_UP;int was=mode;mode=0;getParent().requestDisallowInterceptTouchEvent(false);
                    if(was==1){int l=dragLevel;dragLevel=0;if(up&&l>0&&l!=level)setSpeed(l);invalidate();return true;}
                    if(was==2){boolean still=(now-lastTouchTime)/1e9>.08;velocity=Math.max(-2400,Math.min(2400,still||!up?0:flick));spinning=false;lastTouch=Double.NaN;previous=0;postInvalidateOnAnimation();return true;}
                    return false;}
            }
            return false;
        }
        @Override public CharSequence getAccessibilityClassName(){return SeekBar.class.getName();}
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){super.onInitializeAccessibilityNodeInfo(info);
            info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT,0,6,level));
            if(enabled){if(level<6)info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);if(level>1)info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);}}
        @Override public boolean performAccessibilityAction(int action,Bundle args){
            if(enabled&&action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD&&level<6){setSpeed(level+1);return true;}
            if(enabled&&action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD&&level>1){setSpeed(level-1);return true;}
            return super.performAccessibilityAction(action,args);}
        @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);long now=SystemClock.elapsedRealtimeNanos();double dt=previous==0?0:Math.min((now-previous)/1e9,1.0/15);previous=now;
            boolean animate=ValueAnimator.areAnimatorsEnabled();float cx=cx(),cy=cy(),r=radius();float sp=getResources().getDisplayMetrics().scaledDensity;
            // The knob glides to the reported (or dragged) stop.
            int target=dragLevel>0?dragLevel:level;boolean moving=false;
            if(target==0)shown=0;else if(shown<1||!animate)shown=target;
            if(target>0&&Math.abs(shown-target)>.004f){shown+=(target-shown)*(float)(1-Math.exp(-dt/.09));moving=true;}else if(target>0)shown=target;
            p.setShader(null);p.clearShadowLayer();oval.set(cx-r,cy-r,cx+r,cy+r);
            p.setStyle(Paint.Style.FILL);p.setShader(new RadialGradient(cx,cy,r*1.15f,new int[]{(GOLD&0x00FFFFFF)|(running?(DARK?0x30000000:0x3C000000):0x12000000),Color.TRANSPARENT},null,Shader.TileMode.CLAMP));canvas.drawCircle(cx,cy,r*1.15f,p);p.setShader(null);
            p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(dp(1.5f));p.setColor(fg(DARK?54:60));canvas.drawArc(oval,135,270,false,p);
            if(shown>=1){p.setStrokeWidth(dp(4));p.setColor(GOLD);p.setShader(new LinearGradient(cx-r,cy+r,cx+r,cy-r,new int[]{GOLD_LO,GOLD_HI,GOLD},null,Shader.TileMode.CLAMP));p.setShadowLayer(dp(8),0,0,(GOLD&0x00FFFFFF)|0x70000000);canvas.drawArc(oval,135,Math.max(.1f,(shown-1)*54),false,p);p.clearShadowLayer();p.setShader(null);}
            p.setStyle(Paint.Style.FILL);
            for(int i=1;i<=6;i++){if(shown>=1&&i<=Math.round(shown))continue;double a=Math.toRadians(stopAngle(i));p.setColor(fg(150));canvas.drawCircle(cx+(float)Math.cos(a)*r,cy+(float)Math.sin(a)*r,dp(2),p);}
            // The two ends of the arc are named, inside it.
            double a1=Math.toRadians(135),a6=Math.toRadians(405);p.setTypeface(Typeface.DEFAULT);p.setTextSize(13*sp);p.setColor(MUTED);
            p.setTextAlign(Paint.Align.LEFT);canvas.drawText("1",cx+(float)Math.cos(a1)*r+dp(20),cy+(float)Math.sin(a1)*r+dp(4),p);
            p.setTextAlign(Paint.Align.RIGHT);canvas.drawText("Boost",cx+(float)Math.cos(a6)*r-dp(20),cy+(float)Math.sin(a6)*r+dp(4),p);
            if(pending>0&&pending!=level){double a=Math.toRadians(stopAngle(pending));p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setColor(KEY);canvas.drawCircle(cx+(float)Math.cos(a)*r,cy+(float)Math.sin(a)*r,dp(13),p);p.setStyle(Paint.Style.FILL);}
            if(shown>=1){double a=Math.toRadians(stopAngle(shown));float kx=cx+(float)Math.cos(a)*r,ky=cy+(float)Math.sin(a)*r,kr=dp(dragLevel>0?16:13);p.setColor(KEY);p.setShader(new LinearGradient(kx-kr,ky-kr,kx+kr,ky+kr,DARK?Color.WHITE:Color.rgb(60,63,70),KEY,Shader.TileMode.CLAMP));p.setShadowLayer(dp(8),0,dp(3),0x66000000);canvas.drawCircle(kx,ky,kr,p);p.clearShadowLayer();p.setShader(null);p.setColor(GOLD);canvas.drawCircle(kx,ky,dp(4),p);}
            // The fan, turning at the reported speed.
            double goal=running?rates[Math.max(0,Math.min(speed-1,5))]*pace:0;
            if(animate&&!spinning){velocity+=(goal-velocity)*(1-Math.exp(-dt/(running?.45:.9)));if(!running&&Math.abs(velocity)<.05)velocity=0;angle=(angle+velocity*dt)%360;}
            float fy=fanY(),fr=fanRadius();
            if(light){p.setShader(new RadialGradient(cx,fy,fr*1.7f,new int[]{(GOLD&0x00FFFFFF)|0x80000000,Color.TRANSPARENT},null,Shader.TileMode.CLAMP));canvas.drawCircle(cx,fy,fr*1.7f,p);p.setShader(null);}
            float scale=fr/123f;canvas.save();canvas.translate(cx,fy);canvas.scale(scale,scale);canvas.save();canvas.rotate((float)angle);
            blade.reset();blade.moveTo(-9,-10);blade.cubicTo(-15,-40,-34,-102,-23,-114);blade.quadTo(-4,-123,11,-116);blade.cubicTo(23,-84,8,-44,13,-22);blade.quadTo(20,0,-9,-10);blade.close();
            for(int i=0;i<3;i++){p.setColor(KEY);p.setAlpha(running?255:110);if(running)p.setShader(new LinearGradient(-30,-110,24,-20,new int[]{GOLD_LO,GOLD_HI,GOLD},null,Shader.TileMode.CLAMP));canvas.drawPath(blade,p);p.setShader(null);canvas.rotate(120);}
            canvas.restore();p.setColor(BG);canvas.drawCircle(0,0,22,p);p.setColor(running?GOLD:KEY);p.setAlpha(running?255:110);canvas.drawCircle(0,0,9,p);canvas.restore();p.setAlpha(255);
            // The reported speed between the two keys. While a finger is on the arc it previews the stop under it, dimmed.
            String say=dragLevel>0?(dragLevel==6?"Boost":""+dragLevel):glyph;boolean word=say.length()>1;   // the speed, alone in the middle of the arc
            p.setTextAlign(Paint.Align.CENTER);p.setTypeface(HAIR);p.setTextSize((word?46:104)*sp);p.setColor(dragLevel>0?fg(150):FG);
            float ny=cy-dp(8);canvas.drawText(say,cx,ny-(p.ascent()+p.descent())/2,p);
            if(!say.isEmpty()&&!say.equals("—")){p.setTypeface(Typeface.DEFAULT);p.setTextSize(12*sp);p.setLetterSpacing(.18f);p.setColor(MUTED);canvas.drawText(say.equals("Off")?"Fan":"Speed",cx,ny+dp(word?46:72),p);p.setLetterSpacing(0);}
            if(animate&&(running||moving||Math.abs(velocity)>.05))postInvalidateOnAnimation();
        }
    }
}
