package cn.yin.island;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;

import android.os.*;

import android.view.*;
import android.widget.*;


public final class Home extends Activity {
    private static final int PAPER=0xff0d1015,PANEL=0xff1a2028,INK=0xfff0f3f8,MUTED=0xffacb7c5,GREEN=0xff63ecad;
    private LinearLayout page;
    TextView channel,permission,last;
    Switch toggle;
    private boolean syncing;
    private final Handler h=new Handler(Looper.getMainLooper());
    private final SharedPreferences.OnSharedPreferenceChangeListener changes=(prefs,key)->refresh();
    private int dp(int d){return Math.round(getResources().getDisplayMetrics().density*d);}
    private GradientDrawable shape(int color,int r){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(r));return g;
    }
    private TextView text(String s,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(s);v.setTextColor(color);v.setTextSize(size);v.setIncludeFontPadding(false);
        v.setLineSpacing(dp(3),1f);if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);return v;
    }
    private void add(LinearLayout parent,View item,int gap){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(gap);parent.addView(item,lp);
    }
    private TextView button(LinearLayout outer,String name,boolean primary,Runnable action){
        TextView b=text(name,15,primary?0xff042817:INK,true);b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(50));b.setPadding(dp(12),dp(10),dp(12),dp(10));
        b.setBackground(shape(primary?GREEN:0xff27303b,16));b.setFilterTouchesWhenObscured(true);
        b.setOnClickListener(v->action.run());add(outer,b,9);return b;
    }
    private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    private LinearLayout card(){
        LinearLayout group=new LinearLayout(this);group.setOrientation(LinearLayout.VERTICAL);
        group.setPadding(dp(17),dp(16),dp(17),dp(16));group.setBackground(shape(PANEL,22));add(page,group,16);return group;
    }
    private void grant(){
        if(Bridge.busy){toast("正在处理，请稍候");return;}
        permission.setText("正在申请 Root…");
        Bridge.start(this,"probe",state->{
            if(isDestroyed())return;
            refresh();WakeReceiver.sync(this);toast(Bridge.message(state));
        });
    }
    private String missing(){
        if(!Bridge.permitted(this))return "请先点「申请 Root」并在 KernelSU 中允许";
        return null;
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        ScrollView root=new ScrollView(this);root.setBackgroundColor(PAPER);root.setFillViewport(true);
        page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);root.addView(page,new ScrollView.LayoutParams(-1,-2));
        page.setPadding(dp(20),dp(36),dp(20),dp(32));
        root.setOnApplyWindowInsetsListener((v,wi)->{
            Insets a=wi.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            page.setPadding(a.left+dp(20),a.top+dp(22),a.right+dp(20),a.bottom+dp(26));return wi;
        });
        add(page,text("HYPEROS 4     /     API 102     /     0.3.11",12,GREEN,true),0);
        add(page,text("轻回",32,INK,true),7);
        add(page,text("从悬浮通知或下拉通知栏打开聊天小窗",15,MUTED,false),5);
        LinearLayout box=card();
        toggle=new Switch(this);toggle.setText("通知快捷回复");toggle.setTextSize(18);toggle.setTextColor(INK);
        toggle.setSwitchPadding(dp(12));toggle.setMinHeight(dp(48));toggle.setFilterTouchesWhenObscured(true);
        toggle.setThumbTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{GREEN,MUTED}));
        add(box,toggle,0);
        channel=text("正在检查系统界面",13,MUTED,false);add(box,channel,4);
        add(box,text("点「回复」打开小窗并尝试聚焦输入框，点「发送」后自动收起。点正文仍按原方式打开。",14,MUTED,false),12);
        toggle.setOnCheckedChangeListener((btn,on)->{
            if(syncing)return;
            String needed=on?missing():null;
            if(needed!=null){toast(needed);refresh();return;}
            Bridge.prefs(this).edit().putBoolean("enabled",on).apply();
            if(!on)Bridge.stopWatch();
            WakeReceiver.sync(this);refresh();
        });
        LinearLayout config=card();
        add(config,text("使用条件",17,INK,true),0);
        add(config,text("在 LSPosed 中只勾选「系统界面」。解锁后，横竖屏都能从通知栏回复。开启聊天应用的「悬浮通知」还可从横幅回复。",14,MUTED,false),8);
        permission=button(config,"申请 Root",true,this::grant);
        last=text("",13,MUTED,false);add(config,last,11);
        add(page,text("仅在点「回复」后使用 Root 调整窗口，最多 90 秒。必要时轻点一次已定位的聊天输入框，临时识别发送按钮点击。不读取聊天正文或输入内容，不代发。键盘回车和语音未适配。",13,MUTED,false),17);
        add(page,text("小窗宽度跟随通知卡片，高度随屏幕方向和显示大小调整。无需修改分辨率或 DPI。\n系统无法保持目标尺寸时，将尝试结束本次小窗。",13,MUTED,false),11);
        setContentView(root);
        Bridge.prefs(this).registerOnSharedPreferenceChangeListener(changes);
        refresh();
    }
    void refresh(){
        if(isDestroyed()||isFinishing()||toggle==null)return;
        syncing=true;toggle.setChecked(Bridge.prefs(this).getBoolean("enabled",false));syncing=false;
        permission.setText(Bridge.permitted(this)?"Root 已验证  ·  重新检查":"申请 Root");
        String info=Bridge.prefs(this).getString("last","");
        last.setVisibility(info.isEmpty()?View.GONE:View.VISIBLE);
        last.setText("上次操作  ·  "+info);
    }
    static Intent signal(){
        return new Intent("cn.yin.island.PULSE").setPackage("com.android.systemui")
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND).putExtra("ts",SystemClock.elapsedRealtime());
    }
    @Override public void onResume(){
        super.onResume();
        if(Bridge.prefs(this).getInt("revision",0)<7){
            Bridge.prefs(this).edit().putInt("revision",7).remove("last").remove("saved").remove("auto_close").apply();
        }
        refresh();WakeReceiver.sync(this);
        channel.setText("等待加载新版系统界面模块");channel.setTextColor(MUTED);
        try{
            sendOrderedBroadcast(signal(),null,new BroadcastReceiver(){
                public void onReceive(Context c,Intent i){
                    if(isDestroyed())return;
                    if(getResultCode()==414){channel.setText("API 102  ·  通知栏、横幅和方向控制已加载");channel.setTextColor(GREEN);}
                    else if(getResultCode()==310){channel.setText("通知栏按钮未加载，请检查系统版本");}
                    else if(getResultCode()==311){channel.setText("通知栏和横幅已加载，方向控制未加载");}
                    else if(getResultCode()==413||getResultCode()==412||getResultCode()==411||getResultCode()==410||getResultCode()==409||getResultCode()==308||getResultCode()==408||getResultCode()==407||getResultCode()==302||getResultCode()==403){channel.setText("系统界面仍在运行旧版模块");}
                    else if(getResultCode()==102){channel.setText("横幅组件与当前系统不兼容");}
                }
            },null,0,null,null);
        }catch(RuntimeException ignored){}
    }
    @Override public void onDestroy(){
        h.removeCallbacksAndMessages(null);Bridge.prefs(this).unregisterOnSharedPreferenceChangeListener(changes);
        super.onDestroy();
    }
}
