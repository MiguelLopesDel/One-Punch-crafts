package com.onepunchcrafts.client.model;

import com.onepunchcrafts.runtime.combat.BorosNpcPose.Bone;
import java.util.ArrayList;
import java.util.List;

/** Production mesh definitions in humanoid model units, shared with the offline skin review. */
public final class BorosNpcGeometry {
    public static final float RENDER_SCALE=1.3f;
    public enum Material { SKIN, GOLD, TRIM, WHITE, CAPE, HAIR, SHELL, VOID, EYE_WHITE, IRIS }
    public record Box(Bone bone,Material material,int u,int v,float x,float y,float z,float w,float h,float d,float inflation) {}
    public record Point(float x,float y,float z) {}
    public record Spike(Bone bone,Material material,Point base,Point tip,float radius) {}
    public static Point pivot(Bone bone) {
        return switch(bone){case ROOT->new Point(0,12,0);case HEAD,BODY->new Point(0,0,0);
            case RIGHT_ARM->new Point(-5,2.5f,0);case LEFT_ARM->new Point(5,2.5f,0);
            case RIGHT_FOREARM,LEFT_FOREARM->new Point(0,4,0);case RIGHT_SHIN,LEFT_SHIN->new Point(0,6,0);case RIGHT_LEG->new Point(-1.9f,12,0);case LEFT_LEG->new Point(1.9f,12,0);};
    }
    private BorosNpcGeometry() {}
    private static void box(List<Box> list,Bone bone,Material mat,int u,int v,float x,float y,float z,float w,float h,float d,float inflate){
        list.add(new Box(bone,mat,u,v,x,y,z,w,h,d,inflate));
    }
    private static void arm(List<Box> out,Bone upper,Bone lower,int u,int v,float x,float inflation) {
        box(out,upper,Material.SKIN,u,v,x,-2,-2,3,6,4,inflation);
        box(out,lower,Material.SKIN,u,v+6,x,0,-2,3,6,4,inflation);
    }
    private static void leg(List<Box> out,Bone thigh,Bone shin,int u,int v,float inflation) {
        box(out,thigh,Material.SKIN,u,v,-2,0,-2,4,6,4,inflation);
        box(out,shin,Material.SKIN,u,v+6,-2,0,-2,4,6,4,inflation);
    }
    public static List<Box> boxes(int form) {
        List<Box> out=new ArrayList<>();
        box(out,Bone.HEAD,Material.SKIN,0,0,-4,-8,-4,8,8,8,0);
        box(out,Bone.HEAD,Material.SKIN,32,0,-4,-8,-4,8,8,8,.25f);
        box(out,Bone.BODY,Material.SKIN,16,16,-4,0,-2,8,12,4,0);
        box(out,Bone.BODY,Material.SKIN,16,32,-4,0,-2,8,12,4,.20f);
        arm(out,Bone.RIGHT_ARM,Bone.RIGHT_FOREARM,40,16,-2,0);
        arm(out,Bone.LEFT_ARM,Bone.LEFT_FOREARM,32,48,-1,0);
        arm(out,Bone.RIGHT_ARM,Bone.RIGHT_FOREARM,40,32,-2,.2f);
        arm(out,Bone.LEFT_ARM,Bone.LEFT_FOREARM,48,48,-1,.2f);
        leg(out,Bone.RIGHT_LEG,Bone.RIGHT_SHIN,0,16,0);
        leg(out,Bone.LEFT_LEG,Bone.LEFT_SHIN,16,48,0);
        leg(out,Bone.RIGHT_LEG,Bone.RIGHT_SHIN,0,32,.2f);
        leg(out,Bone.LEFT_LEG,Bone.LEFT_SHIN,0,48,.2f);
        if(form==0) {
            box(out,Bone.BODY,Material.GOLD,0,0,-4.6f,.2f,-2.8f,9.2f,7.5f,5.6f,0);
            box(out,Bone.BODY,Material.TRIM,0,0,-4.8f,6.8f,-3,9.6f,1.2f,6,0);
            box(out,Bone.BODY,Material.CAPE,0,0,-4,8,-2.6f,8,3.3f,5.2f,0);
            box(out,Bone.BODY,Material.WHITE,0,0,-1.4f,1.4f,-3.2f,2.8f,3.1f,.6f,0);
            box(out,Bone.BODY,Material.VOID,0,0,-1.1f,2,-3.55f,.65f,.7f,.1f,0);
            box(out,Bone.BODY,Material.VOID,0,0,.45f,2,-3.55f,.65f,.7f,.1f,0);
            box(out,Bone.BODY,Material.WHITE,0,0,-.8f,4.2f,-3.2f,1.6f,.9f,.5f,0);
            for(Bone arm:List.of(Bone.RIGHT_ARM,Bone.LEFT_ARM)) {
                float x=arm==Bone.RIGHT_ARM?-2.7f:-1.7f;
                Bone forearm=arm==Bone.RIGHT_ARM?Bone.RIGHT_FOREARM:Bone.LEFT_FOREARM;
                box(out,arm,Material.GOLD,0,0,x,-2.8f,-3.1f,4.4f,4.5f,6.2f,0);
                box(out,forearm,Material.GOLD,0,0,x+.2f,1,-2.6f,4,5.1f,5.2f,0);
                box(out,forearm,Material.TRIM,0,0,x+.1f,1,-2.7f,4.2f,.7f,5.4f,0);
            }
            for(Bone leg:List.of(Bone.RIGHT_LEG,Bone.LEFT_LEG)) {
                Bone shin=leg==Bone.RIGHT_LEG?Bone.RIGHT_SHIN:Bone.LEFT_SHIN;
                box(out,leg,Material.WHITE,0,0,-2.3f,-.3f,-2.3f,4.6f,6.3f,4.6f,0);
                box(out,shin,Material.WHITE,0,0,-2.3f,0,-2.3f,4.6f,3.4f,4.6f,0);
                box(out,shin,Material.GOLD,0,0,-2.45f,2.5f,-2.7f,4.9f,3.5f,5.4f,0);
                box(out,shin,Material.TRIM,0,0,-2.5f,2.3f,-2.8f,5,.8f,5.6f,0);
            }
            // Three segments create the cape silhouette; animation is applied per segment.
            for(int i=0;i<3;i++)box(out,Bone.BODY,Material.CAPE,0,0,-5-i*.35f,1+i*5,3+i*.8f,
                    10+i*.7f,5.4f,.5f,0);
        }
        return List.copyOf(out);
    }
    public static List<Spike> spikes(int form) {
        List<Spike> out=new ArrayList<>();
        for(int sign:new int[]{-1,1}) {
            for(int row=0;row<3;row++) {
                out.add(new Spike(Bone.HEAD,Material.HAIR,new Point(sign*(2+row*.6f),-7+row*.7f,row-1),
                        new Point(sign*(4+row*1.6f),-15+row*1.8f,1+row*1.7f),1.8f));
            }
            out.add(new Spike(Bone.HEAD,Material.HAIR,new Point(sign*2,-5,3),new Point(sign*5,-6,11),2));
            if(form==0) {
                Bone arm=sign>0?Bone.LEFT_ARM:Bone.RIGHT_ARM;
                out.add(new Spike(arm,Material.GOLD,new Point(sign,-1,0),new Point(sign*7,-6,0),2.2f));
                out.add(new Spike(arm,Material.GOLD,new Point(sign,-1,1.4f),new Point(sign*5,-3,5),1.8f));
            } else {
                Bone arm=sign>0?Bone.LEFT_ARM:Bone.RIGHT_ARM;
                out.add(new Spike(arm,Material.SHELL,new Point(sign,-1,1),new Point(sign*4,-4,4),1.5f));
            }
        }
        out.add(new Spike(Bone.HEAD,Material.HAIR,new Point(0,-7,1),new Point(0,-17,4),2.2f));
        return List.copyOf(out);
    }
    public static float[] color(Material material,int form) {
        return switch(material){case GOLD->new float[]{.91f,.66f,.21f};case TRIM->new float[]{1,.84f,.42f};
            case WHITE->new float[]{.92f,.90f,.90f};case CAPE->new float[]{.56f,.025f,.075f};
            case HAIR->form==2?new float[]{1,.85f,.91f}:new float[]{.84f,.23f,.51f};
            case SHELL->form==2?new float[]{.89f,.78f,.89f}:new float[]{.06f,.09f,.16f};
            case EYE_WHITE->form==2?new float[]{1,.84f,.91f}:new float[]{.38f,.87f,.96f};
            case IRIS->form==2?new float[]{1,.08f,.30f}:new float[]{1,.72f,.13f};
            case VOID->new float[]{.02f,.015f,.035f};default->new float[]{1,1,1};};
    }
    public record Eye(Material material,Point center,float rx,float ry) {}
    public static List<Eye> eyes() {
        return List.of(new Eye(Material.VOID,new Point(0,-3.7f,-4.28f),3.25f,2.05f),
                new Eye(Material.EYE_WHITE,new Point(0,-3.7f,-4.31f),2.85f,1.7f),
                new Eye(Material.IRIS,new Point(0,-3.7f,-4.34f),1.05f,1.35f),
                new Eye(Material.VOID,new Point(0,-3.7f,-4.37f),.36f,.95f),
                new Eye(Material.WHITE,new Point(-.32f,-4.4f,-4.40f),.22f,.22f));
    }
    public static List<Point[]> faces(Eye eye) {
        List<Point[]> faces=new ArrayList<>();
        for(int i=0;i<20;i++) {
            double a=i*Math.PI*2/20,b=(i+1)*Math.PI*2/20;Point c=eye.center;
            faces.add(new Point[]{c,new Point(c.x+(float)Math.cos(a)*eye.rx,c.y+(float)Math.sin(a)*eye.ry,c.z),
                    new Point(c.x+(float)Math.cos(b)*eye.rx,c.y+(float)Math.sin(b)*eye.ry,c.z),c});
        }
        return faces;
    }
    /** Four side faces and a base; repeated tip vertices form triangles in a quad buffer. */
    public static List<Point[]> faces(Spike spike) {
        Point a=spike.base,b=spike.tip;
        double dx=b.x-a.x,dy=b.y-a.y,dz=b.z-a.z,len=Math.sqrt(dx*dx+dy*dy+dz*dz);
        dx/=len;dy/=len;dz/=len;
        double sx=-dz,sy=0,sz=dx,sl=Math.hypot(sx,sz);
        if(sl<.001){sx=1;sz=0;sl=1;}sx/=sl;sz/=sl;
        double ux=dy*sz-dz*sy,uy=dz*sx-dx*sz,uz=dx*sy-dy*sx;
        Point[] ring=new Point[4];
        for(int i=0;i<4;i++) {
            double angle=Math.PI*.25+i*Math.PI*.5;
            ring[i]=new Point((float)(a.x+spike.radius*(Math.cos(angle)*sx+Math.sin(angle)*ux)),
                    (float)(a.y+spike.radius*(Math.cos(angle)*sy+Math.sin(angle)*uy)),
                    (float)(a.z+spike.radius*(Math.cos(angle)*sz+Math.sin(angle)*uz)));
        }
        List<Point[]> faces=new ArrayList<>();
        for(int i=0;i<4;i++)faces.add(new Point[]{ring[i],ring[(i+1)%4],b,b});
        faces.add(new Point[]{ring[3],ring[2],ring[1],ring[0]});return faces;
    }
}
