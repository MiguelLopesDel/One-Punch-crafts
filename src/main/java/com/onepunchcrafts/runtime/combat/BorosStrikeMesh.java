package com.onepunchcrafts.runtime.combat;

import java.util.ArrayList;
import java.util.List;
import com.onepunchcrafts.runtime.combat.BorosNpcBrain.V;

/** World-oriented pressure geometry, shared verbatim with the offline visual review. */
public final class BorosStrikeMesh {
    public record Quad(V a,V b,V c,V d,float shade,float alpha) {}
    public static int style(BorosNpcRules.Action action,int age,boolean counter) {
        return action==BorosNpcRules.Action.KICK || action==BorosNpcRules.Action.AERIAL_KNEE
                || action==BorosNpcRules.Action.RUSH && age==18?2:counter || action==BorosNpcRules.Action.CROSS?1:0;
    }
    public static float frameDuration(float strength){return 60+50*Math.max(0,Math.min(1,strength));}
    public static float strength(int style){return style==0?.6f:style==3?.45f:style==4?1.4f:style==2?1.2f:1;}
    private static void stroke(List<Quad> out,V a,V b,V width,float shade,float alpha) {
        out.add(new Quad(a.add(width),a.add(width.mul(-1)),b.add(width.mul(-.12)),b.add(width.mul(.12)),shade,alpha));
    }
    public static List<Quad> impact(V origin,V direction,int style,double age,boolean connected) {
        var out=new ArrayList<Quad>();
        double life=style==0?3:style==3?2.5:style==2 || style==4?5:4;
        if(age<0 || age>=life)return out;
        V forward=direction.unit();
        V side=new V(forward.z(),0,-forward.x()).unit();
        if(side.length()<.01)side=new V(1,0,0);
        V up=new V(forward.y()*side.z()-forward.z()*side.y(),forward.z()*side.x()-forward.x()*side.z(),forward.x()*side.y()-forward.y()*side.x()).unit();
        double power=strength(style),progress=age/life,fade=(1-progress)*(1-progress);
        // Broken pressure shell: expands immediately, rather than slowly revealing a sphere.
        double radius=(.3+Math.sqrt(progress)*2.6)*power*(connected?1:.45);
        V center=origin.add(forward.mul(.15+progress*1.4));
        for(int i=0;i<32;i++) {
            if(i%8<3)continue;
            double a=i*Math.PI/16,b=(i+.9)*Math.PI/16;
            V ra=side.mul(Math.cos(a)).add(up.mul(Math.sin(a))),rb=side.mul(Math.cos(b)).add(up.mul(Math.sin(b)));
            double thick=(.035+.04*(1-progress))*power;
            out.add(new Quad(center.add(ra.mul(radius-thick)),center.add(ra.mul(radius+thick)),
                    center.add(rb.mul(radius+thick)),center.add(rb.mul(radius-thick)),.9f,(float)(fade*.5)));
        }
        if(connected && age<2)for(int i=0;i<11;i++) {
            double angle=i*Math.PI*2/11+.13,extent=(.28+(i*7%11)*.04)*power*(1+age*.45);
            V radial=side.mul(Math.cos(angle)).add(up.mul(Math.sin(angle)));
            V tangent=side.mul(-Math.sin(angle)).add(up.mul(Math.cos(angle)));
            stroke(out,origin.add(radial.mul(.06)),origin.add(radial.mul(extent)),tangent.mul(.045*power),.035f,(float)(fade*.95));
            stroke(out,origin.add(forward.mul(-.012)).add(radial.mul(.04)),origin.add(forward.mul(-.012)).add(radial.mul(extent*.86)),tangent.mul(.023*power),1,(float)fade);
        }
        for(int i=0;i<5;i++) {
            double angle=i*Math.PI*2/5;
            V radial=side.mul(Math.cos(angle)).add(up.mul(Math.sin(angle)));
            V start=origin.add(radial.mul(radius*.55)).add(forward.mul(progress*2));
            stroke(out,start,start.add(forward.mul(.8*power)),radial.mul(.018),.8f,(float)(fade*.4));
        }
        return out;
    }
    public static List<Quad> trail(List<V> samples) {
        var out=new ArrayList<Quad>();
        for(int i=1;i<samples.size();i++) {
            V a=samples.get(i-1),b=samples.get(i);double t=(double)i/samples.size();
            V width=new V(0,.025+.045*t,0);
            stroke(out,a,b,width.mul(1.8),.04f,(float)(t*.5));
            stroke(out,a,b,width, .95f,(float)(t*.7));
        }
        return out;
    }
    private BorosStrikeMesh() {}
}
