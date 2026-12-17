package cn.yin.island;
import android.content.*;
import android.content.pm.*;
import android.app.*;
import android.os.*;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.view.*;
import android.widget.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;
import static cn.yin.island.Geometry.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.lang.reflect.Field;
import java.io.*;
import java.util.zip.ZipFile;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=37)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class IslandTest {
    private static Plan forRotation(int rotation){
        return (rotation&1)==0?forScreen(1440,3200,rotation,600):forScreen(3200,1440,rotation,600);
    }
    static final Plan STRIP=forRotation(0),WIDE=forRotation(1);

    @Test @Config(qualifiers="port-480dpi") public void allowSwitchOnAlternateScreen(){
        ActivityController<Home> ctl=Robolectric.buildActivity(Home.class).setup();
        Home home=ctl.get();
        ShadowDisplay d=Shadows.shadowOf(home.getWindowManager().getDefaultDisplay());
        d.setRealWidth(1200);d.setRealHeight(2608);
        try{
            home.toggle.performClick();
            assertFalse(home.toggle.isChecked());
            Bridge.prefs(home).edit().putBoolean("su_verified",true).commit();
            home.toggle.performClick();
            assertTrue(home.toggle.isChecked());assertTrue(Bridge.prefs(home).getBoolean("enabled",false));
            assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    home.getPackageManager().getComponentEnabledSetting(ReplyBanner.RECEIVER));
            assertTrue(Bridge.currentDisplay(home,layout(1200,2608,0,480,1110,174)));
            assertFalse(Bridge.currentDisplay(home,STRIP));
            home.toggle.performClick();assertFalse(home.toggle.isChecked());
        }finally{ctl.pause().stop().destroy();}
    }
    @Test public void adaptScreensAndDensity(){
        int[][] screens={{720,1600},{1080,2340},{1080,2400},{1200,2608},{1220,2712},
                {1260,2800},{1440,3200},{1440,3120},{1800,2200},{2136,3200},{2160,3840}};
        for(int[] size:screens)for(int rot=0;rot<4;rot++)for(int dpi:new int[]{280,360,420,480,520,560,600,640}){
            int x=size[rot%2],y=size[1-rot%2],row=(int)Math.round(size[0]*(x>y?1.02:.93));
            Plan p=layout(x,y,rot,dpi,row,0);
            assertNotNull(p);assertEquals(row,p.w());assertTrue(p.h()<p.w());
            assertTrue(p.r<=x&&p.b<=y&&p.t>=0&&p.l>=0);
            assertTrue(Math.abs(p.l-(x-p.r))<=1);assertTrue(p.h()<=Math.round(.55f*y));
            Plan parsed=parseBanner(encode(p));
            assertTrue(p.near(parsed,0));assertTrue(parsed.matches(x,y,rot));
            assertFalse(parsed.matches(x,y,(rot+1)%4));assertFalse(parsed.matches(x+1,y,rot));
            Box raw=initial(p);
            assertEquals(p.w(),Math.round(raw.w()*.70f));assertEquals(p.h(),Math.round(raw.h()*.70f));
            Box natural;
            if(rot==0)natural=p;
            else if(rot==1)natural=new Box(y-p.b,p.l,y-p.t,p.r);
            else if(rot==2)natural=new Box(x-p.r,y-p.b,x-p.l,y-p.t);
            else natural=new Box(p.t,x-p.r,p.b,x-p.l);
            assertTrue(p.near(logical(natural,parsed),0));
        }
    }
    @Test public void preserveCutoutsAndMeasuredWidths(){
        Plan a=layout(1200,2608,0,480,1102,209);
        assertEquals(1102,a.w());assertEquals(209,a.t);assertEquals(49,a.l);
        Plan b=layout(2608,1200,1,480,1185,0);
        assertEquals(1185,b.w());assertEquals(712,b.l);assertTrue(b.b<1200);
        assertTrue(layout(1440,3200,0,600,1334,0).near(STRIP,0));
        assertTrue(layout(3200,1440,3,600,1471,0).near(WIDE,0));
        assertTrue(layout(1080,2400,0,640,985,0).h()>layout(1080,2400,0,320,985,0).h());
    }
    @Test public void samePanelAtDifferentDensities(){
        Plan a=layout(1200,2608,0,420,1112,0),b=layout(1200,2608,0,480,1112,0);
        assertEquals(a.w(),b.w());assertTrue(a.h()<b.h());assertTrue(a.t<b.t);
        assertTrue(layout(2608,1200,3,420,1210,0).h()<layout(2608,1200,3,480,1210,0).h());
        assertTrue(b.near(parseBanner(encode(b)),0));
    }
    @Test @Config(qualifiers="port-640dpi") public void compactNotificationAtHighDensity(){
        FrameLayout row=new FrameLayout(app);row.layout(0,0,665,150);
        View body=new View(app);row.addView(body);
        ReplyBanner b=new ReplyBanner(row);b.mount(body,150);
        View button=row.getChildAt(1);
        assertTrue(button.getLayoutParams().height<=150);
        assertTrue(button.getLayoutParams().width<=665/3);
        assertTrue(body.getPaddingRight()<665/2);
        b.finish();assertEquals(0,body.getPaddingRight());
    }
    @Test public void rejectInvalidScreenRequests(){
        for(String bad:new String[]{"","D1/0/0/0/600/0/0","D1/1200/2608/4/480/1100/0","D1/1200/2608/0/480/9999/0",
                "D1/1200/2608/0/480/1100/-1","D1/1200/2608/0/480/1100/2608","D1/1200/2608/0/480/1100/0;cmd",
                "D1/1200/2608/0/480/1100/0/","D1/99999999999/2608/0/480/0/0","D1/1200/2608/0/480/0/01"})
            assertNull(bad,parseBanner(bad));
        assertNull(parseBanner(null));assertFalse(banner(new Box(53,196,1387,899)));
    }
    @Test public void alternateWindowKeepsSize() throws Exception{
        for(Plan p:new Plan[]{layout(1200,2608,0,480,1110,0),layout(2400,1080,1,420,1160,0),
                layout(2712,1220,3,500,1302,0),layout(1080,2400,2,440,990,0)}){
            Simulation w=new Simulation(p);
            assertEquals("ALIGNED",w.align(7,new CountDownLatch(1)));
            assertTrue(exact(p,w.visible));assertTrue(w.raw.near(initial(p),0));
            assertEquals(1,w.changes);
        }
    }

    Application app;
    @Before public void init(){
        app=RuntimeEnvironment.getApplication();Bridge.prefs(app).edit().clear().commit();
    }
    @Test public void metadata() throws Exception {
        PackageManager pm=app.getPackageManager();
        PackageInfo info=pm.getPackageInfo("cn.yin.island",PackageManager.GET_PERMISSIONS|PackageManager.GET_SERVICES);
        assertEquals("轻回",info.applicationInfo.loadLabel(pm).toString());
        assertNotNull(info.applicationInfo.loadIcon(pm));
        assertEquals(1,info.services.length);
        assertEquals(ReplyService.class.getName(),info.services[0].name);
        assertEquals("android.permission.STATUS_BAR_SERVICE",info.services[0].permission);
        for(String perm:info.requestedPermissions)assertNotEquals("android.permission.SYSTEM_ALERT_WINDOW",perm);
        for(String perm:info.requestedPermissions)assertNotEquals("android.permission.INTERNET",perm);
        Intent i=new Intent(Intent.ACTION_MAIN).setPackage("cn.yin.island").addCategory("de.robv.android.xposed.category.MODULE_SETTINGS");
        assertEquals("cn.yin.island.Home",pm.resolveActivity(i,PackageManager.MATCH_DEFAULT_ONLY).activityInfo.name);
        System.out.println("Android "+Build.VERSION.SDK_INT+" / "+info.applicationInfo.loadLabel(pm));
    }
    @Test public void api102() throws Exception {
        try(ZipFile zip=new ZipFile(System.getProperty("island.file"))){
            String[] keys={"java_init.list","scope.list","module.prop"};
            String[] vals={"cn.yin.island.IslandModule","com.android.systemui","minApiVersion=102\ntargetApiVersion=102\nstaticScope=true"};
            for(int i=0;i<keys.length;i++){
                InputStream r=zip.getInputStream(zip.getEntry("META-INF/xposed/"+keys[i]));
                assertEquals(vals[i],new String(r.readAllBytes(),"UTF-8").replace("\r","").trim());
            }
            assertNull(zip.getEntry("assets/xposed_init"));
            assertNull(zip.getEntry("classes2.dex"));
        }
        assertEquals("io.github.libxposed.api.XposedModule",IslandModule.class.getSuperclass().getName());
    }
    @Test public void testLaunch(){launch();}
    @Test @Config(qualifiers="zh-rCN-night") public void night(){launch();}
    private void launch(){
        ActivityController<Home> c=Robolectric.buildActivity(Home.class).setup();
        Home home=c.get();
        assertFalse(home.toggle.isChecked());
        assertEquals("通知快捷回复",home.toggle.getText().toString());
        home.toggle.performClick();
        assertFalse(home.toggle.isChecked());
        assertFalse(Bridge.prefs(home).getBoolean("enabled",false));
        assertTrue(home.permission.getText().toString().contains("Root"));
        c.pause().stop().restart().start().resume();
        c.pause().stop().destroy();
    }
    @Test public void measuredLandscape(){
        Box region=logical(new Box(1229,865,1440,2336),WIDE);
        assertEquals("865,0,2336,211",region.toString());
        int notificationHeight=region.h()-27;
        assertEquals(184,notificationHeight);
        assertEquals(region.l,WIDE.l);assertEquals(region.r,WIDE.r);
        assertEquals("865,27,2336,717",WIDE.toString());
        assertEquals(1471,WIDE.w());assertEquals(Math.round(notificationHeight*2.5f*1.5f),WIDE.h());
        assertTrue(WIDE.near(parseBanner(encode(WIDE)),0));
        assertNull(parseBanner("865,27,2336,718"));
        assertTrue(WIDE.near(forScreen(3200,1440,1,600),0));
        assertTrue(WIDE.near(forScreen(3200,1440,3,600),0));
        assertTrue(STRIP.near(forScreen(1440,3200,0,600),0));
        assertNotNull(forScreen(3200,1440,0,600));
        assertNotNull(forScreen(1440,3200,1,600));
        assertNotNull(forScreen(3200,1440,1,420));
    }
    @Test public void tallerLandscapeDoesNotChangePortrait(){
        Box prior=new Box(865,27,2336,487);
        assertNull(parseBanner(prior.toString()));
        assertEquals(prior.l,WIDE.l);assertEquals(prior.t,WIDE.t);assertEquals(prior.r,WIDE.r);
        assertEquals(prior.h()+prior.h()/2,WIDE.h());
        assertFalse(exact(WIDE,prior));
        assertEquals("53,196,1387,899",STRIP.toString());
        assertEquals("865,27,2966,1013",initial(WIDE).toString());
        assertTrue(initial(WIDE).near(BoxAgent.Windows.correction(WIDE,new Box(865,27,2966,684),prior,.70f,2),0));
    }
    @Test public void rotatedPhysicalFrames(){
        Box left=logical(frame(" frame=[723,865][1413,2336]"),WIDE);
        Box right=logical(frame(" frame=[27,864][717,2335]"),forRotation(3));
        assertTrue(left.near(WIDE,0));assertTrue(right.near(WIDE,0));
        assertTrue(exact(WIDE,left));assertFalse(exact(STRIP,left));
        assertSame(STRIP,logical(STRIP,STRIP));
        assertNotNull(logical(STRIP,forRotation(2)));assertNull(logical(null,forRotation(3)));
    }
    @Test public void landscapeLaunch(){
        Box b=initial(WIDE);
        assertEquals("865,27,2966,1013",b.toString());
        assertEquals(1471,Math.round(b.w()*.70f));assertEquals(690,Math.round(b.h()*.70f));
        Bundle request=ReplyBanner.launchOptions(app,WIDE);
        assertEquals(5,request.getInt("android.activity.windowingMode"));
        boolean found=false;
        for(String k:request.keySet()){
            if(new android.graphics.Rect(865,27,2966,1013).equals(request.get(k)))found=true;
        }
        assertTrue(found);
        assertTrue(b.near(target(WIDE,b,WIDE),0));
        assertNull(target(STRIP,b,WIDE));
        assertNull(BoxAgent.Windows.correction(WIDE,b,WIDE,.70f,1));
        for(int i=340;i<=1000;i++){
            Box raw=scaled(WIDE,i/1000d);
            assertEquals(1471,Math.round(raw.w()*i/1000d));
            assertEquals(690,Math.round(raw.h()*i/1000d));
        }
    }
    @Test public void landscapeLock()throws Exception{
        for(int r:new int[]{1,3}){
            Simulation w=new Simulation(r);
            assertEquals("ALIGNED",w.align(7,new CountDownLatch(1)));
            assertTrue(exact(WIDE,w.visible));assertTrue(w.raw.near(initial(WIDE),0));
            assertEquals(1,w.changes);
            assertEquals("ALIGNED",w.align(7,new CountDownLatch(1)));
            assertEquals(1,w.changes);
        }
    }
    @Test public void screenChangeEndsOldCheck()throws Exception{
        Simulation w=new Simulation(1){@Override boolean sameDisplay(){return false;}};
        assertEquals("STALE",w.align(7,new CountDownLatch(1)));
        assertEquals(0,w.changes);
    }
    @Test public void landscapeGuard(){
        for(int r:new int[]{1,3}){
            ReplyOrientation.Ticket s=ReplyOrientation.arm(app,forRotation(r));
            try{
                android.graphics.Rect rect=new android.graphics.Rect(865,27,2966,1013);
                assertTrue(ReplyOrientation.target(s,s.start+710,24128,WX,0,0,true,false,false,rect));
                assertFalse(ReplyOrientation.target(s,s.start+710,24128,WX,0,0,false,false,false,rect));
                assertFalse(ReplyOrientation.target(s,s.start+710,24128,WX,0,0,true,false,false,openFrame()));
                assertTrue(WIDE.near(parseBanner(ReplyBanner.signal(s.goal).getStringExtra("rect")),0));
            }finally{s.end();}
        }
    }
    @Test @Config(qualifiers="land-600dpi") public void shorterLandscapeNotification(){
        FrameLayout row=new FrameLayout(app);View body=new View(app);row.addView(body);
        ReplyBanner b=new ReplyBanner(row);b.mount(body,184);
        View reply=row.getChildAt(1);
        assertTrue(reply.isClickable());assertEquals("回复",((TextView)reply).getText().toString());
        assertTrue(reply.getTranslationY()>=0);
        assertTrue(reply.getTranslationY()+reply.getLayoutParams().height<=184);
        b.finish();assertEquals(1,row.getChildCount());
    }
    @Test public void measuredDeviceGeometry(){
        assertEquals("53,196,1387,899",STRIP.toString());
        assertEquals(1334,STRIP.w());assertEquals(703,STRIP.h());
        assertTrue(banner(parseBanner(encode(STRIP))));
        assertNull(parseBanner("120,181,1320,747"));assertNull(parseBanner("53,196,1387,900"));
        assertNull(parseBanner("53,196,1387,899;cmd"));
        assertFalse(exact(STRIP,new Box(53,196,1386,899)));
        assertFalse(exact(STRIP,new Box(53,196,1387,900)));
    }
    @Test public void tallerReplyKeepsBannerOrigin(){
        assertNull(parseBanner("53,196,1387,477"));
        assertFalse(exact(STRIP,new Box(53,196,1387,477)));
        assertEquals(53,STRIP.l);assertEquals(196,STRIP.t);
        assertEquals(1387,STRIP.r);assertEquals(899,STRIP.b);
        assertEquals(703,Math.round(281f*2.5f));
        Box start=initial(STRIP);
        assertEquals(1906,start.w());assertEquals(1004,start.h());
    }
    @Test public void scaleCoverage(){
        for(int i=340;i<=1000;i++){
            Box raw=scaled(STRIP,i/1000d);
            assertEquals(1334,Math.round(raw.w()*i/1000d));assertEquals(703,Math.round(raw.h()*i/1000d));
        }
        assertNull(scaled(STRIP,.20));assertNull(scaled(STRIP,Double.NaN));
        assertNull(initial(new Box(120,181,1320,747)));
    }
    @Test public void launchBounds(){
        Box b=target(STRIP,new Box(378,964,1062,2404),new Box(378,964,857,1972));
        assertEquals("53,196,1959,1200",b.toString());
        assertEquals(1334,Math.round(b.w()*.70f));assertEquals(703,Math.round(b.h()*.70f));
        assertNull(target(STRIP,new Box(378,964,1818,3268),new Box(378,964,738,1540)));
        assertNull(target(STRIP,new Box(0,0,1440,2304),new Box(100,0,1108,1613)));
        assertNull(target(STRIP,new Box(0,0,1440,2304),new Box(0,0,1008,350)));
    }
    @Test public void inputFrames(){
        BoxAgent.Sample s=new BoxAgent.Sample();
        s.input("name='com.tencent.mm.fake/.ui.LauncherUI', frame=[53,196][1387,899]");
        s.input("name='com.tencent.mm/.ui.LauncherUI', frame=[53,196][1387,899] NO_INPUT_CHANNEL");
        assertNull(s.result());
        s.input("name='com.tencent.mm/.ui.LauncherUI', frame=[53,196][1387,899]");assertTrue(exact(STRIP,s.result()));
        s.input("name='com.tencent.mm/.ui.LauncherUI', frame=[53,196][1387,902]");assertNull(s.result());
        BoxAgent.Sample t=new BoxAgent.Sample();
        t.input("name='com.tencent.mm/.ui.LauncherUI', frame=[53,196][1387,899] NOT_FOCUSABLE");
        assertNull(t.result());
    }
    static class Simulation extends BoxAgent.Windows {
        Simulation(){this(0);}
        Simulation(int rotation){super(forRotation(rotation));}
        Simulation(Plan plan){super(plan);}
        @Override boolean sameDisplay(){return true;}
        int changes,reads;boolean bounce,blocked,focus=true;
        Box raw=new Box(216,169,1656,2473),visible=new Box(216,169,1224,1782);
        @Override boolean focused(int id){return id==7&&focus;}
        @Override Box bounds(int id){return raw;}
        @Override float scale(int id){return .70f;}
        @Override Box touch(){
            reads++;
            if(bounce&&changes==1&&reads>=3){raw=new Box(216,169,1656,2473);visible=new Box(216,169,1224,1782);}
            return visible;
        }
        @Override void resize(int id,Box b){
            assertEquals(7,id);changes++;
            if(!blocked){raw=b;visible=new Box(b.l,b.t,b.l+Math.round(b.w()*.70f),b.t+Math.round(b.h()*.70f));}
        }
    }
    @Test public void expansionDuringLaunch()throws Exception{
        Simulation w=new Simulation();w.bounce=true;
        assertEquals("ALIGNED",w.align(7,new CountDownLatch(1)));
        assertEquals(2,w.changes);assertTrue(exact(STRIP,w.visible));
    }
    @Test public void mandatoryMinimum()throws Exception{
        Simulation w=new Simulation();w.blocked=true;
        assertEquals("UNSIZED",w.align(7,new CountDownLatch(1)));
        assertEquals(4,w.changes);assertFalse(exact(STRIP,w.visible));
    }
    static android.graphics.Rect openFrame(){return new android.graphics.Rect(53,196,1959,1200);}
    @Test public void onlyActiveReplyMayHoldOrientation(){
        ReplyOrientation.Ticket s=ReplyOrientation.arm(app,forRotation(0));
        try{
            assertTrue(ReplyOrientation.target(s,s.start+701,24128,WX,0,0,true,false,false,openFrame()));
            assertFalse(ReplyOrientation.target(s,s.start+701,24128,"different.app",0,0,true,false,false,openFrame()));
            assertFalse(ReplyOrientation.target(s,s.start+701,24128,WX,999,0,true,false,false,openFrame()));
            assertFalse(ReplyOrientation.target(s,s.start+701,24128,WX,0,1,true,false,false,openFrame()));
            assertFalse(ReplyOrientation.target(s,s.start+701,24128,WX,0,0,false,false,false,openFrame()));
            assertFalse(ReplyOrientation.target(s,s.start+701,24128,WX,0,0,true,true,false,openFrame()));
            assertFalse(ReplyOrientation.target(s,s.start+701,24128,WX,0,0,true,false,true,openFrame()));
            assertFalse(ReplyOrientation.target(s,s.start+701,24128,WX,0,0,true,false,false,new android.graphics.Rect(216,169,1656,2473)));
            assertFalse(ReplyOrientation.target(s,s.start+3300,24128,WX,0,0,true,false,false,openFrame()));
        }finally{s.end();}
        assertFalse(ReplyOrientation.target(s,s.start+701,24128,WX,0,0,true,false,false,openFrame()));
    }
    // ShadowResultReceiver.send directly calls the local onReceiveResult even for a
    // parcelled endpoint. Run the SDK's real send implementation to exercise Binder.
    static void sendThroughBinder(ResultReceiver wire,int what){
        org.robolectric.shadow.api.Shadow.directlyOn(wire,ResultReceiver.class,"send",
            org.robolectric.util.ReflectionHelpers.ClassParameter.from(int.class,what),
            org.robolectric.util.ReflectionHelpers.ClassParameter.from(Bundle.class,null));
    }
    static final class SystemHost extends ContextWrapper {
        int binds,unbound,broadcasts,received;
        boolean bindOk=true;
        ServiceConnection link;
        Intent signal;
        Bundle incoming;
        final Messenger listener=new Messenger(new Handler(Looper.getMainLooper(),m->{
            received++;incoming=new Bundle(m.getData());return true;
        }));
        SystemHost(Context app){super(app);}
        @Override public Context getApplicationContext(){return this;}
        @Override public boolean bindService(Intent i,ServiceConnection c,int flags){
            if(!ReplyLink.SERVICE.equals(i.getComponent())||(flags&Context.BIND_AUTO_CREATE)==0)
                throw new IllegalArgumentException();
            binds++;link=c;return bindOk;
        }
        @Override public void unbindService(ServiceConnection c){if(c==link){unbound++;link=null;}}
        @Override public void sendBroadcast(Intent i){broadcasts++;signal=i;}
        void ready(){link.onServiceConnected(ReplyLink.SERVICE,listener.getBinder());}
        ReplyOrientation.Ticket tap(int rotation){
            ReplyOrientation.Ticket t=ReplyOrientation.arm(this,forRotation(rotation));
            new ReplyLink(this,t,ReplyBanner.signal(t.goal).putExtra("session",t.endpoint())).connect();
            return t;
        }
    }
    @Test public void threeConsecutiveRepliesWithoutBroadcast(){
        SystemHost host=new SystemHost(app);
        ShadowLooper loop=Shadows.shadowOf(Looper.getMainLooper());
        for(int i=1;i<=3;i++){
            ReplyOrientation.Ticket t=host.tap(i==3?1:0);
            try{
                assertEquals(i,host.binds);
                host.ready();host.ready();loop.idle();
                assertEquals(i,host.received);
                assertEquals(encode(t.goal),host.incoming.getString("rect"));
                ResultReceiver endpoint=host.incoming.getParcelable("session",ResultReceiver.class);
                sendThroughBinder(endpoint,400+i);
                loop.idleFor(6000,TimeUnit.MILLISECONDS);
                assertEquals(400+i,t.id);assertEquals(i-1,host.unbound);
                assertEquals(0,host.broadcasts);
                sendThroughBinder(endpoint,0);loop.idle();
                assertNull(ReplyOrientation.current);assertNull(t.link);
                assertEquals(i,host.unbound);
            }finally{t.end();}
        }
    }
    @Test public void lateReplyConnectionDoesNotStealNewSession(){
        SystemHost host=new SystemHost(app);
        ReplyOrientation.Ticket old=host.tap(0);
        ServiceConnection late=host.link;
        ReplyOrientation.Ticket current=host.tap(0);
        try{
            late.onServiceConnected(ReplyLink.SERVICE,host.listener.getBinder());
            sendThroughBinder(old.endpoint(),0);
            host.ready();Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(1,host.received);assertEquals(1,host.unbound);
            assertSame(current,ReplyOrientation.current);
            assertSame(current.link,host.link);
        }finally{current.end();}
        assertEquals(2,host.unbound);
    }
    @Test public void stalledConnectionFallsBackOnceThenReleases(){
        SystemHost host=new SystemHost(app);
        ReplyOrientation.Ticket t=host.tap(0);
        try{
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(5000,TimeUnit.MILLISECONDS);
            assertEquals(1,host.broadcasts);assertEquals(1,host.unbound);
            assertNull(t.link);
        }finally{t.end();}
        host.bindOk=false;
        ReplyOrientation.Ticket second=host.tap(1);
        try{
            assertEquals(2,host.broadcasts);
            assertEquals(2,host.unbound);assertNull(host.link);
            assertEquals(encode(WIDE),host.signal.getStringExtra("rect"));
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(5000,TimeUnit.MILLISECONDS);
            assertEquals(2,host.broadcasts);
        }finally{second.end();}
    }
    @Test public void sessionBindsOnlyConfirmedTask(){
        ReplyOrientation.Ticket s=ReplyOrientation.arm(app,forRotation(0));
        try{
            ResultReceiver wire=s.endpoint();
            sendThroughBinder(wire,24128);
            assertEquals(24128,s.id);
            assertTrue(ReplyOrientation.target(s,s.start+3500,24128,WX,0,0,true,false,false,openFrame()));
            assertFalse(ReplyOrientation.target(s,s.start+3500,24129,WX,0,0,true,false,false,openFrame()));
            assertFalse(ReplyOrientation.target(s,s.start+90001,24128,WX,0,0,true,false,false,openFrame()));
            sendThroughBinder(wire,0);assertFalse(s.active(s.start+3600));
        }finally{s.end();}
    }
    @Test public void earlierSessionDoesNotCancelNewReply(){
        ReplyOrientation.Ticket old=ReplyOrientation.arm(app,forRotation(0));
        ReplyOrientation.Ticket now=ReplyOrientation.arm(app,forRotation(0));
        try{old.end();assertTrue(now.active(now.start+5));assertFalse(old.active(old.start+5));}
        finally{now.end();}
    }
    @Test public void animationIsNotUserScale(){
        Box desired=initial(STRIP);
        for(Box surface:new Box[]{new Box(99,188,1341,1146),new Box(178,175,1262,1579),
            new Box(206,171,1234,1728),new Box(216,169,1656,2473),new Box(53,196,1959,1200)}){
            assertNull(BoxAgent.Windows.correction(STRIP,desired,surface,.70f,1));
            assertNull(BoxAgent.Windows.correction(STRIP,desired,surface,.70f,2));
        }
        assertNull(BoxAgent.Windows.correction(STRIP,desired,STRIP,.70f,5));
        assertTrue(desired.near(BoxAgent.Windows.correction(STRIP,new Box(216,169,1656,2473),
            new Box(216,169,1224,1782),.70f,1),0));
    }
    @Test public void noCorrectionAtLaunchTarget()throws Exception{
        Simulation w=new Simulation();w.raw=initial(STRIP);w.visible=STRIP;
        assertEquals("ALIGNED",w.align(7,new CountDownLatch(1)));assertEquals(0,w.changes);
    }
    @Test public void changingFocus()throws Exception{
        Simulation w=new Simulation();
        assertEquals("STALE",w.align(3,new CountDownLatch(1)));
        assertEquals("ENDED",w.align(7,new CountDownLatch(0)));
        assertEquals(0,w.changes);
    }
    @Test public void singlePixelDrift()throws Exception{
        Simulation w=new Simulation();w.raw=initial(STRIP);
        w.visible=new Box(53,196,1387,900);
        assertFalse(exact(STRIP,w.visible));
        assertFalse(refine(STRIP,w.raw,w.visible).near(w.raw,0));
        assertTrue(SizeLock.changed(w.raw,new Box(53,196,1958,1200),.7f,.7f));
        assertTrue(SizeLock.changed(w.raw,w.raw,.7f,.71f));assertFalse(SizeLock.changed(w.raw,w.raw,.7f,.7f));
    }
    @Test public void inputAndSendAreDistinct(){
        android.view.accessibility.AccessibilityEvent e=android.view.accessibility.AccessibilityEvent.obtain(1);
        e.setPackageName(WX);e.setClassName("android.widget.EditText");
        assertTrue(SendClick.inputClick(e));assertFalse(SendClick.matches(e));
        e.setClassName("android.widget.Button");e.setContentDescription("发送");
        assertFalse(SendClick.inputClick(e));assertTrue(SendClick.matches(e));
        e.setPackageName("other");assertFalse(SendClick.matches(e));
    }
    @Test public void eventWakeRequiresFreshPost() throws Exception{
        assertTrue(WakeReceiver.recent(17000,17500));
        assertFalse(WakeReceiver.recent(0,17500));
        assertFalse(WakeReceiver.recent(1000,17500));
        assertFalse(WakeReceiver.recent(25000,17500));
        PackageManager pm=app.getPackageManager();
        ActivityInfo info=pm.getReceiverInfo(new ComponentName(app,WakeReceiver.class),PackageManager.MATCH_DISABLED_COMPONENTS);
        assertEquals("android.permission.STATUS_BAR_SERVICE",info.permission);
        assertFalse(info.enabled);
    }
    @Test public void noServiceOrPermission(){
        String[] outcome={null};
        Bridge.start(app,"open",STRIP,r->outcome[0]=r);assertEquals("DENIED",outcome[0]);assertFalse(Bridge.busy);
        Bridge.start(app,"open",new Box(0,0,20,20),r->outcome[0]=r);assertEquals("SCREEN",outcome[0]);
    }
    @Test public void refuseNonChat(){
        Notification n=new Notification();n.category=Notification.CATEGORY_MESSAGE;
        assertFalse(ReplyBanner.accepts(null));
        assertFalse(ReplyBanner.accepts(notice(WX,n)));
        n.contentIntent=PendingIntent.getActivity(app,0,new Intent(app,Home.class),PendingIntent.FLAG_IMMUTABLE);
        assertFalse(ReplyBanner.accepts(notice(WX,n)));
        assertFalse(ReplyBanner.accepts(notice(app.getPackageName(),n)));
        n.flags=Notification.FLAG_ONGOING_EVENT;
        assertFalse(ReplyBanner.accepts(notice(WX,n)));
        Intent signal=Home.signal();assertEquals("com.android.systemui",signal.getPackage());
        assertEquals(1,signal.getExtras().size());
    }
    @Test public void actualActivityIntent(){
        Notification n=new Notification();n.category=Notification.CATEGORY_MESSAGE;
        PendingIntent p=PendingIntent.getActivity(app,11,new Intent(app,Home.class),PendingIntent.FLAG_IMMUTABLE);
        Shadows.shadowOf(p).setCreatorPackage(WX);
        Shadows.shadowOf(p).setCreatorUid(android.os.Process.myUid());
        n.contentIntent=p;
        assertTrue(ReplyBanner.accepts(notice(WX,n)));
        n.category=Notification.CATEGORY_CALL;
        assertFalse(ReplyBanner.accepts(notice(WX,n)));
        n.category=Notification.CATEGORY_MESSAGE;n.flags=Notification.FLAG_GROUP_SUMMARY;
        assertFalse(ReplyBanner.accepts(notice(WX,n)));
    }
    public static final class TestPanel extends FrameLayout{
        boolean expanded;
        public TestPanel(Context c){super(c);}
        public boolean getIsExpanded(){return expanded;}
    }
    public static final class TestRow extends FrameLayout{
        boolean removed,summary,child,parentExpanded,pinned,redacted;
        public StatusBarNotification mSbn;
        final TextView body;
        public TestRow(Context c){
            super(c);body=new TextView(c);body.setPadding(5,7,9,11);addView(body,new FrameLayout.LayoutParams(-1,-1));
        }
        public TestRow getEntry(){return this;}
        public boolean isPinned(){return pinned;}
        public boolean isRemoved(){return removed;}
        public boolean isSummaryWithChildren(){return summary;}
        public boolean isChildInGroup(){return child;}
        public boolean isParentGroupExpanded(){return parentExpanded;}
        public java.util.List<TestRow> getAttachedChildren(){return java.util.Collections.emptyList();}
        public TestRow getPrivateLayout(){return this;}
        public View getShowingLayout(){return redacted?body:this;}
        public int getActualHeight(){return 270;}
        public View getContractedChild(){return body;}
        public View getHeadsUpChild(){return body;}
        public View getExpandedChild(){return null;}
    }
    public static final class TestBar{
        int collapsed;
        public void collapsePanels(){collapsed++;}
    }
    @Test public void panelMembership()throws Exception{
        ShadeRows h=new ShadeRows(TestPanel.class,TestRow.class);
        TestPanel stack=new TestPanel(app);
        TestRow row=new TestRow(app);stack.addView(row);
        assertFalse(h.eligible(row));
        stack.expanded=true;assertTrue(h.eligible(row));
        row.summary=true;assertFalse(h.eligible(row));
        row.summary=false;row.child=true;assertFalse(h.eligible(row));
        row.parentExpanded=true;assertTrue(h.eligible(row));
        row.removed=true;assertFalse(h.eligible(row));
        row.removed=false;stack.removeView(row);assertFalse(h.eligible(row));
    }
    @Test public void panelCollapseRequest(){
        TestBar bar=new TestBar();
        Context c=new ContextWrapper(app){
            @Override public Object getSystemService(String key){
                return "statusbar".equals(key)?bar:super.getSystemService(key);
            }
        };
        assertTrue(ShadeRows.collapse(c));assertEquals(1,bar.collapsed);
        assertFalse(ShadeRows.collapse(new ContextWrapper(app){
            @Override public Object getSystemService(String key){return null;}
        }));
    }
    @Test @Config(qualifiers="port-600dpi") public void portraitPanel()throws Exception{checkPanel(0);}
    @Test @Config(qualifiers="land-600dpi") public void landscapePanel()throws Exception{checkPanel(1);}
    @Test @Config(qualifiers="land-600dpi") public void reversePanel()throws Exception{checkPanel(3);}
    @Test @Config(qualifiers="port-480dpi") public void portrait1200Panel()throws Exception{checkPanel(layout(1200,2608,0,480,1116,0));}
    @Test @Config(qualifiers="port-420dpi") public void portrait1080Panel()throws Exception{checkPanel(layout(1080,2400,0,420,1014,0));}
    @Test @Config(qualifiers="land-480dpi") public void rotated1220Panel()throws Exception{checkPanel(layout(2712,1220,3,480,1250,0));}
    private void checkPanel(int rotation)throws Exception{checkPanel(forRotation(rotation));}
    private void checkPanel(Plan b)throws Exception{
        int rotation=b.rotation;
        ActivityController<Activity> lifecycle=Robolectric.buildActivity(Activity.class).setup();
        Activity a=lifecycle.get();
        ShadeRows host=new ShadeRows(TestPanel.class,TestRow.class);ShadeRows.host=host;
        TestPanel stack=new TestPanel(a);a.setContentView(stack);
        TestBar bar=new TestBar();
        TestRow row=new TestRow(new ContextWrapper(a){
            @Override public Object getSystemService(String key){
                return "statusbar".equals(key)?bar:super.getSystemService(key);
            }
        });
        stack.addView(row,new FrameLayout.LayoutParams(b.w(),376));
        ShadowDisplay d=Shadows.shadowOf(a.getWindowManager().getDefaultDisplay());
        d.setRotation(rotation);d.setRealWidth(b.screenWidth);d.setRealHeight(b.screenHeight);
        ShadowKeyguardManager key=Shadows.shadowOf(a.getSystemService(KeyguardManager.class));
        key.setKeyguardLocked(false);key.setIsDeviceLocked(false);
        Notification n=new Notification();n.category=Notification.CATEGORY_MESSAGE;
        PendingIntent p=PendingIntent.getActivity(app,23,new Intent(app,Home.class),PendingIntent.FLAG_IMMUTABLE);
        Shadows.shadowOf(p).setCreatorPackage(WX);Shadows.shadowOf(p).setCreatorUid(android.os.Process.myUid());
        n.contentIntent=p;row.mSbn=notice(WX,n);
        app.getPackageManager().setComponentEnabledSetting(ReplyBanner.RECEIVER,PackageManager.COMPONENT_ENABLED_STATE_ENABLED,PackageManager.DONT_KILL_APP);
        try{
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            row.layout(0,0,b.w(),376);
            assertTrue(b.near(screen(row.getDisplay(),row.getResources().getDisplayMetrics().densityDpi,b.w(),0),0));
            assertTrue(row.isShown());assertEquals(1,row.getChildCount());
            stack.expanded=true;host.panel(stack,false);
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(400,TimeUnit.MILLISECONDS);
            assertEquals(2,row.getChildCount());assertTrue(ReplyBanner.mounted(row));
            assertFalse(row.isPinned());
            TextView reply=(TextView)row.getChildAt(1);
            assertTrue(reply.isClickable());assertEquals("回复",reply.getText().toString());
            assertEquals(135f,reply.getTranslationY()+reply.getLayoutParams().height/2f,1f);
            host.changed(row);host.panel(stack,true);
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(19,TimeUnit.SECONDS);
            assertSame(reply,row.getChildAt(1));assertEquals(2,row.getChildCount());
            row.pinned=true;ReplyBanner.update(row);row.pinned=false;ReplyBanner.update(row);
            assertSame(reply,row.getChildAt(1));assertEquals(2,row.getChildCount());
            stack.expanded=false;host.panel(stack,false);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(1,row.getChildCount());assertEquals(9,row.body.getPaddingRight());
            stack.expanded=true;row.redacted=true;host.panel(stack,false);
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(1700,TimeUnit.MILLISECONDS);
            assertEquals(1,row.getChildCount());
            row.redacted=false;key.setKeyguardLocked(true);host.changed(row);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(1,row.getChildCount());
            key.setKeyguardLocked(false);host.changed(row);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(2,row.getChildCount());
            // This pending intent targets a local test Activity. No chat client or real device is involved.
            assertEquals(0,bar.collapsed);
            int before=Shadows.shadowOf(app).getBroadcastIntents().size();
            assertTrue(row.getChildAt(1).performClick());
            assertEquals(1,bar.collapsed);
            assertFalse(ReplyBanner.mounted(row));
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(1200,TimeUnit.MILLISECONDS);
            java.util.List<Intent> recorded=Shadows.shadowOf(app).getBroadcastIntents();
            Intent dispatch=null;
            for(int index=before;index<recorded.size();index++){
                Intent sent=recorded.get(index);
                if(ReplyBanner.ACTION.equals(sent.getAction()))dispatch=sent;
            }
            assertNotNull(dispatch);assertEquals(ReplyBanner.RECEIVER,dispatch.getComponent());
            assertTrue(b.near(parseBanner(dispatch.getStringExtra("rect")),0));
            assertEquals(rotation,ReplyOrientation.current.rotation);
            assertEquals(Home.class.getName(),Shadows.shadowOf(app).getNextStartedActivity().getComponent().getClassName());
            ReplyOrientation.current.end();
            host.changed(row);Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(2,row.getChildCount());
            row.mSbn=notice("other.application",n);host.changed(row);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(1,row.getChildCount());
        }finally{
            stack.expanded=false;ReplyBanner.panelClosed();ShadeRows.host=null;
            lifecycle.pause().stop().destroy();
        }
    }
    @Test public void mountReplyButton(){
        FrameLayout row=new FrameLayout(app);
        View body=new View(app);body.setPadding(9,8,7,6);row.addView(body);
        ReplyBanner button=new ReplyBanner(row);
        button.mount(body,281);
        assertEquals(2,row.getChildCount());assertTrue(body.getPaddingRight()>7);
        TextView v=(TextView)row.getChildAt(1);
        assertTrue(v.isClickable());assertEquals("回复",v.getText().toString());
        assertEquals(android.view.Gravity.RIGHT|android.view.Gravity.TOP,((FrameLayout.LayoutParams)v.getLayoutParams()).gravity);
        button.finish();button.finish();assertEquals(1,row.getChildCount());assertEquals(7,body.getPaddingRight());
    }
    @Test public void ordinaryTapUnaffected(){
        FrameLayout row=new FrameLayout(app);
        View body=new View(app);row.addView(body);boolean[] called={false};
        body.setOnClickListener(v->called[0]=true);
        ReplyBanner b=new ReplyBanner(row);b.mount(body,281);
        body.performClick();assertTrue(called[0]);b.finish();
    }
    @Test public void preLaunchRequest(){
        Bundle request=ReplyBanner.launchOptions(app,STRIP);
        assertEquals(5,request.getInt("android.activity.windowingMode"));
        boolean found=false;
        for(String k:request.keySet()){
            Object field=request.get(k);
            if(field instanceof android.graphics.Rect){
                android.graphics.Rect rect=(android.graphics.Rect)field;
                if(rect.equals(new android.graphics.Rect(53,196,1959,1200)))found=true;
            }
        }
        assertTrue(found);
    }
    @Test public void keyboardWakeup() throws Exception{
        CountDownLatch stop=new CountDownLatch(1);
        java.util.concurrent.Semaphore tap=new java.util.concurrent.Semaphore(0);
        Simulation w=new Simulation(){
            int passes;
            @Override String align(int id,CountDownLatch s)throws Exception{
                String state=super.align(id,s);
                if(++passes==1){
                    raw=new Box(216,169,1656,2473);visible=new Box(216,169,1224,1782);
                    tap.release();
                }else{stop.countDown();}
                return state;
            }
        };
        assertEquals("ENDED",SizeLock.hold(w,7,stop,tap));
        assertEquals(2,w.changes);assertTrue(exact(STRIP,w.visible));
    }
    @Test public void minimalSignal(){
        Intent i=ReplyBanner.signal(STRIP);
        assertEquals(ReplyBanner.RECEIVER,i.getComponent());assertEquals(2,i.getExtras().size());
        assertTrue(banner(parseBanner(i.getStringExtra("rect"))));assertTrue(i.hasExtra("at"));
    }
    @Test public void sendFilter(){
        android.view.accessibility.AccessibilityEvent e=android.view.accessibility.AccessibilityEvent.obtain(1);
        e.setPackageName(WX);e.setClassName("android.widget.Button");e.getText().add("发送");
        assertTrue(SendClick.matches(e));
        e.setClassName("android.widget.EditText");assertFalse(SendClick.matches(e));
        e.setClassName("android.widget.TextView");assertFalse(SendClick.matches(e));
        e.setClassName("android.widget.Button");e.setPackageName("other");assertFalse(SendClick.matches(e));
        e.setPackageName(WX);e.getText().clear();e.setContentDescription("Enviar");assertTrue(SendClick.matches(e));
        e.setContentDescription("语音");assertFalse(SendClick.matches(e));
        e.setContentDescription("Send");e.setEventType(16);assertFalse(SendClick.matches(e));
    }
    private static android.view.accessibility.AccessibilityNodeInfo chatEditor(){
        android.view.accessibility.AccessibilityNodeInfo n=android.view.accessibility.AccessibilityNodeInfo.obtain();
        n.setPackageName(WX);n.setClassName("android.widget.EditText");
        n.setVisibleToUser(true);n.setEnabled(true);n.setFocusable(true);n.setEditable(true);n.setClickable(true);
        n.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        n.setBoundsInScreen(new android.graphics.Rect(211,730,995,866));
        n.addAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_FOCUS);
        n.addAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK);
        return n;
    }
    @Test public void focusOnlyChatActivities(){
        assertTrue(ReplyFocus.chat(new ComponentName(WX,WX+".ui.LauncherUI")));
        assertTrue(ReplyFocus.chat(new ComponentName(WX,WX+".ui.chatting.ChattingUI")));
        assertFalse(ReplyFocus.chat(new ComponentName(WX,WX+".ui.SearchUI")));
        assertFalse(ReplyFocus.chat(new ComponentName("other",WX+".ui.LauncherUI")));
        assertFalse(ReplyFocus.chat(null));
    }
    @Test public void notificationChattingMainUiIsRecognisedExactly(){
        String page=WX+".ui.chatting.variants.ChattingMainUI";
        assertTrue(ReplyFocus.chat(new ComponentName(WX,page)));
        assertFalse(ReplyFocus.chat(new ComponentName("other",page)));
        assertFalse(ReplyFocus.chat(new ComponentName(WX,page+"Preview")));
        assertFalse(ReplyFocus.chat(new ComponentName(WX,WX+".ui.chatting.variants.SearchUI")));
    }
    @Test @Config(qualifiers="land-600dpi") public void focusAtBottomOfLandscapeChatBothDirections(){
        for(int rotation:new int[]{1,3}){
            Plan measured=layout(3200,1440,rotation,600,1471,0);
            assertEquals(1471,measured.w());assertEquals(690,measured.h());
            for(Plan p:new Plan[]{measured,layout(2608,1200,rotation,480,1185,0),
                    layout(2400,1080,rotation,420,1080,47)}){
                for(Box b:new Box[]{p,initial(p)}){
                    android.graphics.Rect area=new android.graphics.Rect(b.l,b.t,b.r,b.b);
                    android.view.accessibility.AccessibilityNodeInfo n=chatEditor();
                    int left=b.l+b.w()/7,right=b.r-b.w()/4;
                    n.setBoundsInScreen(new android.graphics.Rect(left,b.b-b.h()/4,right,b.b-b.h()/19));
                    assertEquals(android.view.accessibility.AccessibilityNodeInfo.ACTION_FOCUS,ReplyFocus.action(n,area));
                    n.setFocused(true);assertEquals(0,ReplyFocus.action(n,area));n.setFocused(false);
                    n.setBoundsInScreen(new android.graphics.Rect(left,b.t+12,right,b.t+b.h()/5));
                    assertEquals(0,ReplyFocus.action(n,area));
                }
            }
        }
    }
    @Test public void focusAbortsIfRotatedDuringWindowAlignment(){
        for(int old:new int[]{0,1,3}){
            Plan now=forRotation(old==0?1:old==1?3:0);
            boolean[] checked={false};
            BoxAgent.Windows w=new BoxAgent.Windows(forRotation(old)){
                @Override boolean sameDisplay(){
                    checked[0]=true;
                    return goal.matches(now.screenWidth,now.screenHeight,now.rotation);
                }
            };
            ReplyFocus focus=new ReplyFocus();
            java.util.concurrent.Semaphore keyboard=new java.util.concurrent.Semaphore(0);
            focus.aligned.countDown();
            assertFalse(w.goal.matches(now.screenWidth,now.screenHeight,now.rotation));
            focus.request(null,w,42,new CountDownLatch(1),keyboard);
            assertTrue(checked[0]);assertFalse(focus.claim());assertEquals(0,keyboard.availablePermits());
        }
    }
    private static String footerRows(int w,int h){
        return "A com.tencent.mm/.ui.chatting.variants.ChattingMainUI userId=0 uid=10326 displayId=0(type=INTERNAL)\n"
            +"7 com.android.internal.policy.DecorView V.ED..... R....... 0,0-"+w+","+h+"\n"
            +"9 android.widget.LinearLayout V.E...... ........ 0,140-"+w+","+(h-85)+"\n"
            +"11 com.tencent.mm.pluginsdk.ui.chat.ChattingUILayout VFE...CL. ........ 0,173-"+w+","+(h-225)+"\n"
            +"13 com.tencent.mm.pluginsdk.ui.chat.ChatFooter V.E...... ........ 0,403-"+w+",1158\n"
            +"15 android.widget.LinearLayout G.E...... ......I. 0,0-0,0\n"
            +"17 com.tencent.mm.ui.widget.MMEditText V.ED...L. ......I. 0,0-0,0\n"
            +"15 android.widget.LinearLayout V.E...... ........ 0,1-1906,174\n"
            +"17 android.widget.RelativeLayout V.E...... ........ 144,29-1618,173\n"
            +"19 android.widget.RelativeLayout V.E...... ........ 29,0-1445,144\n"
            +"21 com.tencent.mm.ui.widget.MMEditText VFED..CL. ........ 0,0-1416,144\n";
    }
    private static EditorTap readFooter(String s)throws Exception{
        return EditorTap.read(new BufferedReader(new StringReader(s)));
    }
    @Test public void actualChatFooterPortrait()throws Exception{
        EditorTap hit=readFooter(footerRows(1906,1004));assertNotNull(hit);
        assertEquals(10326,hit.uid);
        assertEquals(new android.graphics.Rect(173,746,1589,890),hit.field);
        android.graphics.Rect physical=hit.map(STRIP,initial(STRIP),STRIP);
        assertNotNull(physical);
        assertTrue(Math.abs(670-physical.centerX())<=1);assertTrue(Math.abs(769-physical.centerY())<=1);
    }
    @Test public void actualChatFooterLandscapeAndRotations()throws Exception{
        for(int rotation:new int[]{1,3}){
            Plan goal=forRotation(rotation);
            EditorTap hit=readFooter(footerRows(2101,986));
            assertNotNull(hit);
            android.graphics.Rect physical=hit.map(goal,initial(goal),goal);
            assertNotNull(physical);
            assertTrue(Math.abs(1482-physical.centerX())<=1);assertTrue(Math.abs(599-physical.centerY())<=1);
            assertNull(hit.map(goal,initial(STRIP),STRIP));
            assertNull(hit.map(goal,initial(goal),new Box(0,0,1471,690)));
        }
    }
    @Test public void refusesAmbiguousHiddenOrFocusedFooter()throws Exception{
        String one=footerRows(1906,1004);
        assertNull(readFooter(one+one));
        assertNull(readFooter(one.replace("VFED..CL. ........","VFED..CL. .F......")));
        assertNull(readFooter(one.replace("VFED..CL.","V.ED...L.")));
        assertNull(readFooter(one.replace("ChatFooter","OtherPanel")));
        assertNull(readFooter(one.replace("ChattingMainUI","OtherUI")));
        assertNull(readFooter(one.replace("userId=0","userId=1")));
        assertNull(readFooter(one.replace("displayId=0","displayId=1")));
        assertNull(readFooter(one.replace("1416,144","1416,145")));
        assertNull(readFooter(one.replace("V.E...... ........ 0,403","G.E...... ........ 0,403")));
        assertFalse(readFooter(one).same(readFooter(one.replace("10326","10327"))));
        assertTrue(readFooter(one).same(readFooter(one)));
    }
    @Test public void skipsWrongAreaAndStaleScale()throws Exception{
        EditorTap hit=readFooter(footerRows(1906,1004));
        assertNull(hit.map(STRIP,scaled(STRIP,.65),STRIP));
        assertNull(hit.map(STRIP,initial(STRIP),null));
        assertNull(readFooter(footerRows(1906,1004).replace("0,403","0,100")).map(STRIP,initial(STRIP),STRIP));
        assertNull(readFooter(footerRows(1906,1004).replace("1416,144","200,144")).map(STRIP,initial(STRIP),STRIP));
    }
    @Test public void stableFrameIsRecentAndSessionLocal()throws Exception{
        for(int rot:new int[]{0,1,3}){
            Simulation w=new Simulation(rot);
            assertNull(w.recentFrame(7,w.raw,SystemClock.elapsedRealtime()));
            assertEquals("ALIGNED",w.align(7,new CountDownLatch(1)));
            long now=SystemClock.elapsedRealtime();
            assertTrue(w.visible.near(w.recentFrame(7,w.raw,now),0));
            assertNull(w.recentFrame(8,w.raw,now));
            assertNull(w.recentFrame(7,new Box(w.raw.l+1,w.raw.t,w.raw.r+1,w.raw.b),now));
            assertNull(w.recentFrame(7,w.raw,now+151));
            assertEquals("ENDED",w.align(7,new CountDownLatch(0)));
            assertNull(w.recentFrame(7,w.raw,now));
        }
    }
    @Test public void measureTimeCountsTowardsSpacing(){
        assertEquals(95,BoxAgent.Windows.settleDelay(0));
        assertEquals(65,BoxAgent.Windows.settleDelay(30));
        assertEquals(28,BoxAgent.Windows.settleDelay(160));
        assertEquals(95,BoxAgent.Windows.settleDelay(-1));
    }
    @Test public void stalePreviewNotReused()throws Exception{
        EditorTap hit=readFooter(footerRows(1906,1004));
        EditorTap.Preview p=new EditorTap.Preview(7,initial(STRIP),hit,2000);
        assertSame(hit,p.reuse(7,initial(STRIP),2400));
        assertNull(p.reuse(7,initial(STRIP),2501));
        assertNull(p.reuse(7,initial(STRIP),1999));
        assertNull(p.reuse(8,initial(STRIP),2001));
        assertNull(p.reuse(7,initial(WIDE),2001));
    }
    @Test public void finalChecksOverlapAndBothMustMatch()throws Exception{
        CountDownLatch probe=new CountDownLatch(1),input=new CountDownLatch(1);
        EditorTap hit=readFooter(footerRows(1906,1004));
        Simulation w=new Simulation(){
            @Override Box touch(){
                input.countDown();
                try{assertTrue(probe.await(2,TimeUnit.SECONDS));}
                catch(InterruptedException ex){throw new AssertionError(ex);}
                return visible;
            }
        };
        w.visible=STRIP;
        assertTrue(EditorTap.verifyTogether(hit,STRIP,w,()->{
            probe.countDown();assertTrue(input.await(2,TimeUnit.SECONDS));return hit;
        }));
        EditorTap other=readFooter(footerRows(1906,1004).replace("1416,144","1300,144"));
        assertFalse(EditorTap.verifyTogether(hit,STRIP,w,()->other));
        assertFalse(EditorTap.verifyTogether(hit,STRIP,w,()->null));
        w.visible=WIDE;
        assertFalse(EditorTap.verifyTogether(hit,STRIP,w,()->hit));
    }
    @Test public void preparedGeometryCannotBypassAlignmentOrStop()throws Exception{
        ReplyFocus once=new ReplyFocus();
        CountDownLatch stop=new CountDownLatch(1);
        java.util.concurrent.Semaphore keyboard=new java.util.concurrent.Semaphore(0);
        Simulation w=new Simulation(){@Override boolean sameDisplay(){fail("must stop before checking the task");return false;}};
        EditorTap.Preview p=new EditorTap.Preview(7,initial(STRIP),readFooter(footerRows(1906,1004)),SystemClock.elapsedRealtime());
        EditorTap.attempt(once,null,0,w,7,stop,keyboard,p);
        once.aligned.countDown();once.cancel();
        EditorTap.attempt(once,null,0,w,7,stop,keyboard,p);
        assertEquals(0,keyboard.availablePermits());
    }
    @Test public void focusEditableOnly(){
        android.graphics.Rect frame=new android.graphics.Rect(53,196,1387,899);
        android.view.accessibility.AccessibilityNodeInfo n=chatEditor();
        assertEquals(android.view.accessibility.AccessibilityNodeInfo.ACTION_FOCUS,ReplyFocus.action(n,frame));
        n.setClickable(false);
        assertEquals(android.view.accessibility.AccessibilityNodeInfo.ACTION_FOCUS,ReplyFocus.action(n,frame));
        n.setFocused(true);assertEquals(0,ReplyFocus.action(n,frame));
        n.setClickable(true);assertEquals(0,ReplyFocus.action(n,frame));n.setFocused(false);n.setClassName("android.widget.Button");assertEquals(0,ReplyFocus.action(n,frame));
        n.setClassName("android.widget.EditText");n.setPackageName("other");assertEquals(0,ReplyFocus.action(n,frame));
        n.setPackageName(WX);n.setVisibleToUser(false);assertEquals(0,ReplyFocus.action(n,frame));
        n.setVisibleToUser(true);n.setEditable(false);assertEquals(0,ReplyFocus.action(n,frame));
    }
    @Test public void clickableAloneCannotTriggerFocus(){
        android.view.accessibility.AccessibilityNodeInfo n=chatEditor();
        n.removeAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_FOCUS);
        assertEquals(0,ReplyFocus.action(n,new android.graphics.Rect(53,196,1387,899)));
    }
    @Test public void focusRejectsPasswordsAndSearch(){
        android.graphics.Rect frame=new android.graphics.Rect(53,196,1387,899);
        android.view.accessibility.AccessibilityNodeInfo n=chatEditor();
        n.setPassword(true);assertEquals(0,ReplyFocus.action(n,frame));n.setPassword(false);
        n.setInputType(1|android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        assertEquals(0,ReplyFocus.action(n,frame));
        n.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);assertEquals(0,ReplyFocus.action(n,frame));
        n.setInputType(1);n.setBoundsInScreen(new android.graphics.Rect(199,225,1095,308));
        assertEquals(0,ReplyFocus.action(n,frame));
        n.setBoundsInScreen(new android.graphics.Rect(1115,730,1180,866));assertEquals(0,ReplyFocus.action(n,frame));
        n.setBoundsInScreen(new android.graphics.Rect(211,730,1600,866));assertEquals(0,ReplyFocus.action(n,frame));
    }
    @Test public void focusRequestIsBoundedAndNeverReclaims(){
        CountDownLatch stop=new CountDownLatch(1);
        ReplyFocus once=new ReplyFocus();
        assertTrue(once.live(stop));assertTrue(once.claim());assertFalse(once.claim());assertFalse(once.live(stop));
        ReplyFocus manual=new ReplyFocus();manual.cancel();assertFalse(manual.claim());
        ReplyFocus expired=new ReplyFocus();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(2700,TimeUnit.MILLISECONDS);
        assertFalse(expired.live(stop));
        ReplyFocus closed=new ReplyFocus();stop.countDown();assertFalse(closed.live(stop));
    }
    @Test public void onlyAlignedWindowUnlocksFocus()throws Exception{
        CountDownLatch stop=new CountDownLatch(1),aligned=new CountDownLatch(1);
        Simulation w=new Simulation(){@Override boolean sameDisplay(){return false;}};
        assertEquals("STALE",SizeLock.hold(w,7,stop,new java.util.concurrent.Semaphore(0),aligned));
        assertEquals(1,aligned.getCount());
        Simulation matched=new Simulation(){
            @Override Box bounds(int id){if(aligned.getCount()==0)stop.countDown();return raw;}
        };
        assertEquals("ENDED",SizeLock.hold(matched,7,stop,new java.util.concurrent.Semaphore(0),aligned));
        assertEquals(0,aligned.getCount());
    }
    @Test public void rootOnly(){
        String path="/data/app/~~sGZ0eEc==/cn.yin.island-x27_2xx9a==/base.apk";
        assertTrue(Bridge.command(path,"probe").contains("RootWindow probe"));
        assertTrue(Bridge.command(path,"open").contains("app_process"));
        try{Bridge.command("/data/app/../base.apk","probe");fail();}catch(IllegalArgumentException expected){}
        try{Bridge.command(path,"other");fail();}catch(IllegalArgumentException expected){}
        assertFalse(Bridge.permitted(app));

    }
    private StatusBarNotification notice(String pkg,Notification n){
        return new StatusBarNotification(pkg,pkg,1,null,android.os.Process.myUid(),-1,0,n,android.os.Process.myUserHandle(),System.currentTimeMillis());
    }
}
