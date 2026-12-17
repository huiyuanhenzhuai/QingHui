package cn.yin.island;
import java.util.regex.*;
import java.util.*;
final class Geometry {
    static final String WX="com.tencent.mm";
    static final int WIDTH=1440,HEIGHT=3200;
    static final Pattern PACKAGE=Pattern.compile("(?:^|[^A-Za-z0-9._])com\\.tencent\\.mm(?![A-Za-z0-9._])");
    static final Pattern FRAME=Pattern.compile("(?:^|\\s)frame=\\[(-?\\d+),(-?\\d+)\\]\\[(-?\\d+),(-?\\d+)\\]");
    static final class Box {
        final int l,t,r,b;
        Box(int a,int y,int c,int d){l=a;t=y;r=c;b=d;}
        int w(){return r-l;} int h(){return b-t;}
        boolean valid(){return l>=-3200&&l<=3200&&t>=-3200&&t<=3200&&r>l&&b>t&&r<=5400&&b<=7000&&w()>0&&h()>0;}
        boolean near(Box o,int e){return o!=null && Math.abs(l-o.l)<=e&&Math.abs(t-o.t)<=e&&Math.abs(r-o.r)<=e&&Math.abs(b-o.b)<=e;}
        public String toString(){return l+","+t+","+r+","+b;}
    }
    // Keep the measured banner origin and width. Only the reply task grows to 703 physical pixels.
    static final Box STRIP=new Box(53,196,1387,196+703);
    // OS4 landscape: pinned region [1229,865][1440,2336] in natural coordinates.
    // Measured banner content starts 27 px below the edge and is 184 px high.
    // Extend the previous 460 px reply downward by 50%, keeping the native banner intact.
    static final Box WIDE=new Box(865,27,2336,27+690);
    static boolean banner(Box b){return STRIP.near(b,0)||WIDE.near(b,0);}
    static Box parseBanner(String text){
        return STRIP.toString().equals(text)?STRIP:WIDE.toString().equals(text)?WIDE:null;
    }
    static Box forRotation(int rotation){
        return rotation==0?STRIP:(rotation==1||rotation==3)?WIDE:null;
    }
    static Box forScreen(int x,int y,int rotation,int dpi){
        Box plan=forRotation(rotation);
        if(dpi!=600||plan==null)return null;
        if(plan==WIDE)return x==HEIGHT&&y==WIDTH?plan:null;
        return x==WIDTH&&y==HEIGHT?plan:null;
    }
    static Box screen(android.view.Display d,int dpi){
        if(d==null||d.getDisplayId()!=0)return null;
        android.graphics.Point p=new android.graphics.Point();d.getRealSize(p);
        return forScreen(p.x,p.y,d.getRotation(),dpi);
    }
    // InputDispatcher reports frames in natural panel coordinates. Task bounds
    // are in the rotated display coordinates already. Convert the input frame once.
    static Box logical(Box n,int rotation){
        if(n==null||!n.valid())return null;
        if(rotation==0)return n;
        if(rotation==1)return new Box(n.t,WIDTH-n.r,n.b,WIDTH-n.l);
        if(rotation==3)return new Box(HEIGHT-n.b,n.l,HEIGHT-n.t,n.r);
        return null;
    }
    static Box initial(Box b){return scaled(b,.70);}
    static Box scaled(Box b,double factor){
        if(!banner(b)||!(factor>=.34&&factor<=1.01))return null;
        return new Box(b.l,b.t,b.l+(int)Math.round(b.w()/factor),b.t+(int)Math.round(b.h()/factor));
    }
    static Box frame(String line){
        Matcher m=FRAME.matcher(line);
        return m.find()?new Box(Integer.parseInt(m.group(1)),Integer.parseInt(m.group(2)),Integer.parseInt(m.group(3)),Integer.parseInt(m.group(4))):null;
    }
    static Box target(Box goal,Box raw,Box touch){
        if(!banner(goal)||raw==null||touch==null||!raw.valid()||!touch.valid()||touch.w()<400||touch.h()<140||touch.w()>(WIDE.near(goal,0)?HEIGHT:WIDTH)||
           Math.abs(raw.l-touch.l)>4||Math.abs(raw.t-touch.t)>4)return null;
        double scale=(double)touch.w()/raw.w();
        if(scale<.34||scale>1.01||Math.abs(scale*raw.h()-touch.h())>5)return null;
        if(Math.abs(scale-.70)<.001&&Math.abs(raw.h()*.70-touch.h())<1.6)return initial(goal);
        int w=(int)Math.round(goal.w()/scale),h=(int)Math.round((double)goal.h()*raw.h()/touch.h());
        if(Math.abs((long)w*goal.h()-(long)h*goal.w())>1500)h=(int)Math.round(goal.h()/scale);
        return new Box(goal.l,goal.t,goal.l+w,goal.t+h);
    }
    static boolean exact(Box b,Box touch){
        return b!=null&&touch!=null&&touch.w()==b.w()&&touch.h()==b.h();
    }
    static Box refine(Box goal,Box raw,Box touch){
        Box b=target(goal,raw,touch);
        if(b==null)return null;
        if(!exact(goal,touch)&&b.near(raw,1)){
            int w=raw.w()+(int)Math.round((double)(goal.w()-touch.w())*raw.w()/touch.w());
            int h=raw.h()+(int)Math.round((double)(goal.h()-touch.h())*raw.h()/touch.h());
            return new Box(goal.l,goal.t,goal.l+w,goal.t+h);
        }
        return b;
    }
}
