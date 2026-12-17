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
        Box region=logical(new Box(1229,865,1440,2336),1);
        assertEquals("865,0,2336,211",region.toString());
        int notificationHeight=region.h()-27;
        assertEquals(184,notificationHeight);
        assertEquals(region.l,WIDE.l);assertEquals(region.r,WIDE.r);
        assertEquals("865,27,2336,717",WIDE.toString());
        assertEquals(1471,WIDE.w());assertEquals(Math.round(notificationHeight*2.5f*1.5f),WIDE.h());
        assertSame(WIDE,parseBanner("865,27,2336,717"));
        assertNull(parseBanner("865,27,2336,718"));
        assertSame(WIDE,forScreen(3200,1440,1,600));
        assertSame(WIDE,forScreen(3200,1440,3,600));
        assertSame(STRIP,forScreen(1440,3200,0,600));
        assertNull(forScreen(3200,1440,0,600));
        assertNull(forScreen(1440,3200,1,600));
        assertNull(forScreen(3200,1440,1,420));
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
        Box left=logical(frame(" frame=[723,865][1413,2336]"),1);
        Box right=logical(frame(" frame=[27,864][717,2335]"),3);
        assertTrue(left.near(WIDE,0));assertTrue(right.near(WIDE,0));
        assertTrue(exact(WIDE,left));assertFalse(exact(STRIP,left));
        assertSame(STRIP,logical(STRIP,0));
        assertNull(logical(STRIP,2));assertNull(logical(null,3));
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
            ReplyOrientation.Ticket s=ReplyOrientation.arm(app,r);
            try{
                android.graphics.Rect rect=new android.graphics.Rect(865,27,2966,1013);
                assertTrue(ReplyOrientation.target(s,s.start+710,24128,WX,0,0,true,false,false,rect));
                assertFalse(ReplyOrientation.target(s,s.start+710,24128,WX,0,0,false,false,false,rect));
                assertFalse(ReplyOrientation.target(s,s.start+710,24128,WX,0,0,true,false,false,openFrame()));
                assertSame(WIDE,parseBanner(ReplyBanner.signal(s.goal).getStringExtra("rect")));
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
        assertTrue(banner(parseBanner("53,196,1387,899")));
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
        Simulation(int rotation){super(rotation);}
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
        ReplyOrientation.Ticket s=ReplyOrientation.arm(app,0);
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
            ReplyOrientation.Ticket t=ReplyOrientation.arm(this,rotation);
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
                assertEquals(t.goal.toString(),host.incoming.getString("rect"));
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
            assertEquals(WIDE.toString(),host.signal.getStringExtra("rect"));
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(5000,TimeUnit.MILLISECONDS);
            assertEquals(2,host.broadcasts);
        }finally{second.end();}
    }
    @Test public void sessionBindsOnlyConfirmedTask(){
        ReplyOrientation.Ticket s=ReplyOrientation.arm(app,0);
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
        ReplyOrientation.Ticket old=ReplyOrientation.arm(app,0);
        ReplyOrientation.Ticket now=ReplyOrientation.arm(app,0);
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
    private void checkPanel(int rotation)throws Exception{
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
        Box b=forRotation(rotation);
        stack.addView(row,new FrameLayout.LayoutParams(b.w(),376));
        ShadowDisplay d=Shadows.shadowOf(a.getWindowManager().getDefaultDisplay());
        d.setRotation(rotation);d.setRealWidth(rotation==0?1440:3200);d.setRealHeight(rotation==0?3200:1440);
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
            assertSame(b,screen(row.getDisplay(),row.getResources().getDisplayMetrics().densityDpi));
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
            assertSame(b,parseBanner(dispatch.getStringExtra("rect")));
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
