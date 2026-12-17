package cn.yin.island;

import android.content.*;
import android.os.*;
import android.view.*;
import android.view.inspector.WindowInspector;
import android.widget.FrameLayout;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.Method;

// API 102. No system_server, app, or global input hooks.
public final class IslandModule extends XposedModule {
    private static final String HOST="com.android.systemui";
    private boolean eligible,registered;
    private static volatile boolean ready,orientationReady,shadeReady;
    private Handler main;
    private int tries;

    @Override public void onModuleLoaded(ModuleLoadedParam p){
        try{eligible=!p.isSystemServer()&&HOST.equals(p.getProcessName())&&getApiVersion()>=XposedInterface.API_102;}
        catch(Throwable ignored){eligible=false;}
    }
    @Override public void onPackageReady(PackageReadyParam p){
        try{
            if(!eligible||!p.isFirstPackage()||!HOST.equals(p.getPackageName()))return;
            eligible=false;main=new Handler(Looper.getMainLooper());
            attach(p.getClassLoader());
            main.postDelayed(this::prepare,1100);
        }catch(Throwable ignored){}
    }
    private void attachOrientation(ClassLoader loader){
        if(orientationReady)return;
        try{
            ReplyOrientation guard=new ReplyOrientation(loader);
            hook(guard.transition).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain->{
                boolean hold=false;
                try{hold=guard.skip(chain.getArg(0));}catch(Throwable ignored){}
                if(hold)return null; // No transition has been started, so no finish callback is owed.
                return chain.proceed();
            });
            orientationReady=true;
        }catch(Throwable ignored){}
    }
    private void attachShade(ClassLoader loader,Class<?> row){
        if(shadeReady)return;
        try{
            Class<?> type=Class.forName(ShadeRows.STACK,false,loader);
            if(!ViewGroup.class.isAssignableFrom(type))return;
            ShadeRows shade=new ShadeRows(type,row);
            Method state=type.getDeclaredMethod("setIsExpanded",boolean.class);
            hook(state).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain->{
                Object result=chain.proceed();
                try{shade.panel((ViewGroup)chain.getThisObject(),false);}catch(Throwable ignored){}
                return result;
            });
            ShadeRows.host=shade;
            shadeReady=true;
            try{
                Method config=type.getDeclaredMethod("onConfigurationChanged",android.content.res.Configuration.class);
                hook(config).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain->{
                    Object result=chain.proceed();
                    try{shade.panel((ViewGroup)chain.getThisObject(),true);}catch(Throwable ignored){}
                    return result;
                });
            }catch(Throwable ignored){}
            for(Method m:row.getDeclaredMethods()){
                String n=m.getName();
                if(!n.equals("onAttachedToWindow")&&!n.equals("onNotificationUpdated")
                   &&!n.equals("setOnKeyguard")&&!n.equals("setChildrenExpanded")&&!n.equals("setUserExpanded"))continue;
                try{
                    hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain->{
                        Object result=chain.proceed();
                        try{shade.changed((FrameLayout)chain.getThisObject());}catch(Throwable ignored){}
                        return result;
                    });
                }catch(Throwable ignored){}
            }
        }catch(Throwable ignored){}
    }
    private void attach(ClassLoader loader){
        attachOrientation(loader);
        if(ready&&shadeReady)return;
        try{
            Class<?> row=Class.forName("com.android.systemui.statusbar.notification.row.ExpandableNotificationRow",false,loader);
            if(!FrameLayout.class.isAssignableFrom(row))return;
            for(String name:new String[]{"isPinned","getActualHeight","getPrivateLayout","getShowingLayout"})
                row.getMethod(name);
            attachShade(loader,row);
            if(ready)return;
            for(Method m:row.getDeclaredMethods()){
                String n=m.getName();
                if(!(n.equals("setPinnedStatus")||n.equals("setHeadsUp"))||m.getParameterTypes().length!=1)continue;
                try{
                    hook(m).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain->{
                        Object result=chain.proceed();
                        try{
                            FrameLayout view=(FrameLayout)chain.getThisObject();
                            // Leave the native layout pass intact. Never change child lists inside a traversal.
                            main.post(()->{try{ReplyBanner.update(view);}catch(Throwable ignored){}});
                        }catch(Throwable ignored){}
                        return result;
                    });
                    ready=true;
                }catch(Throwable ignored){}
            }
        }catch(Throwable ignored){}
    }
    private void prepare(){
        if(registered)return;
        try{
            for(View v:WindowInspector.getGlobalWindowViews()){
                if(!v.isAttachedToWindow())continue;
                Context c=v.getContext().getApplicationContext();
                if(c!=null&&HOST.equals(c.getPackageName())){
                    if(!ready||!orientationReady||!shadeReady)attach(c.getClassLoader());
                    c.registerReceiver(new PulseReceiver(),new IntentFilter("cn.yin.island.PULSE"),
                        "cn.yin.island.ANIMATE",main,Context.RECEIVER_EXPORTED);
                    registered=true;return;
                }
            }
        }catch(Throwable ignored){}
        try{if(++tries<5)main.postDelayed(this::prepare,2500);}catch(Throwable ignored){}
    }
    static final class PulseReceiver extends BroadcastReceiver{
        public void onReceive(Context c,Intent i){
            try{
                if(!"cn.yin.island.PULSE".equals(i.getAction())||!isOrderedBroadcast())return;
                long age=SystemClock.elapsedRealtime()-i.getLongExtra("ts",-10000);
                if(age>=0&&age<2500)setResultCode(!ready?102:!shadeReady?310:orientationReady?412:311);
            }catch(Throwable ignored){}
        }
    }
}
