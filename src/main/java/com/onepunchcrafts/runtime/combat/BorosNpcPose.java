package com.onepunchcrafts.runtime.combat;

import java.util.EnumMap;
import java.util.Map;
import com.onepunchcrafts.runtime.combat.BorosNpcRules.Action;

/** Minecraft model-space degrees; also exported verbatim for the pose/skin review. */
public final class BorosNpcPose {
    public enum Bone { ROOT, HEAD, BODY, RIGHT_ARM, LEFT_ARM, RIGHT_LEG, LEFT_LEG, RIGHT_SHIN, LEFT_SHIN, RIGHT_FOREARM, LEFT_FOREARM }
    public record Angles(float x,float y,float z) {}
    private BorosNpcPose() {}
    private static float pulse(float age,float contact) {
        float start=contact-3,end=contact+3;
        if(age<start || age>end)return 0;
        float t=age<=contact?(age-start)/3:(end-age)/3;
        return t*t*(3-2*t);
    }
    private static float fastPulse(float age,float contact,float width) {
        float t=Math.max(0,1-Math.abs(age-contact)/width);return t*t*(3-2*t);
    }
    private static void put(Map<Bone,Angles> pose,Bone bone,double x,double y,double z){pose.put(bone,new Angles((float)x,(float)y,(float)z));}
    public static Map<Bone,Angles> sample(Action action,float age,int form,float speed,float walk,float lookPitch) {
        EnumMap<Bone,Angles> pose=new EnumMap<>(Bone.class);
        for(Bone bone:Bone.values())pose.put(bone,new Angles(0,0,0));
        put(pose,Bone.RIGHT_FOREARM,-35,0,0);put(pose,Bone.LEFT_FOREARM,-35,0,0);
        put(pose,Bone.HEAD,Math.max(-35,Math.min(35,lookPitch)),0,0);
        put(pose,Bone.RIGHT_ARM,-28,0,12);put(pose,Bone.LEFT_ARM,-28,0,-12);
        if(action==Action.GUARD) {
            double brace=Math.sin(Math.min(1,age/3.0)*Math.PI*.5);
            put(pose,Bone.RIGHT_ARM,-112-30*brace,-24,10);put(pose,Bone.LEFT_ARM,-108-27*brace,24,-10);
            put(pose,Bone.ROOT,8,0,0);put(pose,Bone.LEFT_LEG,-16,0,-8);put(pose,Bone.RIGHT_LEG,16,0,8);
        }
        if(action==Action.ORBIT || action==Action.BACKSTEP || action==Action.SIDESTEP) {
            double stride=Math.sin(age*.65)*18;
            put(pose,Bone.RIGHT_ARM,-65,-18,16);put(pose,Bone.LEFT_ARM,-65,18,-16);
            put(pose,Bone.ROOT,action==Action.BACKSTEP?-14:0,0,action==Action.ORBIT?8:0);
            put(pose,Bone.RIGHT_LEG,stride,0,10);put(pose,Bone.LEFT_LEG,-stride,0,-10);
            if(action==Action.ORBIT) {
                put(pose,Bone.BODY,0,-18,0);put(pose,Bone.HEAD,lookPitch,18,0);
                put(pose,Bone.RIGHT_ARM,-85,-20,16);put(pose,Bone.LEFT_ARM,-60,12,-12);
                put(pose,Bone.RIGHT_LEG,stride*.4,0,20+stride*.25);
                put(pose,Bone.LEFT_LEG,-stride*.4,0,-20+stride*.25);
            }
        }
        if(action==Action.SIDESTEP) {
            float slip=pulse(age,3);
            put(pose,Bone.ROOT,14*slip,0,0);put(pose,Bone.BODY,0,-18*slip,0);
            put(pose,Bone.HEAD,lookPitch,18*slip,0);
            put(pose,Bone.RIGHT_ARM,-60,-15,20);put(pose,Bone.LEFT_ARM,-90,20,-25);
            put(pose,Bone.RIGHT_FOREARM,-50,0,0);put(pose,Bone.LEFT_FOREARM,-45,0,0);
        }
        if(action==Action.ORBIT && form==0) {
            put(pose,Bone.ROOT,4,0,3);put(pose,Bone.BODY,0,-10,0);put(pose,Bone.HEAD,lookPitch,10,0);
            put(pose,Bone.RIGHT_ARM,-8,-8,8);put(pose,Bone.LEFT_ARM,-16,8,-8);
            put(pose,Bone.RIGHT_FOREARM,-25,0,0);put(pose,Bone.LEFT_FOREARM,-30,0,0);
            put(pose,Bone.RIGHT_LEG,-6,0,5);put(pose,Bone.LEFT_LEG,9,0,-5);
            put(pose,Bone.RIGHT_SHIN,6,0,0);put(pose,Bone.LEFT_SHIN,12,0,0);
        }
        if(action==Action.STANDOFF) {
            put(pose,Bone.ROOT,-5,0,0);put(pose,Bone.BODY,0,-8,0);put(pose,Bone.HEAD,lookPitch,8,0);
            put(pose,Bone.RIGHT_ARM,-14,-12,14);put(pose,Bone.LEFT_ARM,-22,12,-14);
            put(pose,Bone.RIGHT_FOREARM,-25,0,0);put(pose,Bone.LEFT_FOREARM,-25,0,0);
            put(pose,Bone.RIGHT_LEG,-10,0,6);put(pose,Bone.LEFT_LEG,12,0,-6);
        }
        if(action==Action.WATCH) {
            put(pose,Bone.RIGHT_ARM,4,-6,8);put(pose,Bone.LEFT_ARM,6,6,-8);
            put(pose,Bone.RIGHT_FOREARM,-14,0,0);put(pose,Bone.LEFT_FOREARM,-10,0,0);
            put(pose,Bone.RIGHT_LEG,0,0,5);put(pose,Bone.LEFT_LEG,-4,0,-5);
            put(pose,Bone.BODY,0,6,0);put(pose,Bone.HEAD,lookPitch,-6,0);
        }
        if(action==Action.TAUNT) {
            double laugh=age>6 && age<24?Math.sin((age-6)*.55)*Math.sin(Math.PI*(age-6)/18):0;
            put(pose,Bone.ROOT,-3+laugh*1.5,0,0);put(pose,Bone.BODY,0,6,0);
            put(pose,Bone.HEAD,-12-laugh*5,-6,-3);
            put(pose,Bone.RIGHT_ARM,-28,-8,12);put(pose,Bone.LEFT_ARM,6,8,-8);
            put(pose,Bone.RIGHT_FOREARM,-65,0,0);put(pose,Bone.LEFT_FOREARM,-12,0,0);
        }
        if(action==Action.IDLE) {
            double stride=Math.sin(walk*.65)*Math.min(25,speed*30);
            put(pose,Bone.RIGHT_LEG,stride,0,2);put(pose,Bone.LEFT_LEG,-stride,0,-2);
        }
        if(speed>.9 && (action==Action.DASH || action==Action.INTERCEPT || action==Action.IDLE || action==Action.RUSH && age<3)) {
            put(pose,Bone.ROOT,72,0,0);put(pose,Bone.HEAD,-18,0,0);
            put(pose,Bone.RIGHT_ARM,20,0,12);put(pose,Bone.LEFT_ARM,20,0,-12);
            put(pose,Bone.RIGHT_LEG,-12,0,6);put(pose,Bone.LEFT_LEG,12,0,-6);
        }
        if(action==Action.JAB || action==Action.CROSS || action==Action.KICK || action==Action.RUSH) {
            float hit=0;boolean left=action==Action.JAB;
            if(action==Action.RUSH) {
                for(int i=0;i<5;i++) {
                    float next=fastPulse(age,3+i*3,1.5f);
                    if(next>hit){hit=next;left=(i&1)==0;}
                }
            } else if(action!=Action.KICK)hit=fastPulse(age,action.contact,2);
            double wind=hit==0 && age<action.contact?Math.sin(Math.PI*Math.min(1,age/Math.max(1,action.contact-2)))*14:0;
            put(pose,Bone.RIGHT_ARM,-28+wind,-12,16);put(pose,Bone.LEFT_ARM,-28+wind,12,-16);
            if(hit>0) {
                put(pose,left?Bone.LEFT_FOREARM:Bone.RIGHT_FOREARM,0,0,0);
                put(pose,left?Bone.RIGHT_FOREARM:Bone.LEFT_FOREARM,-65,0,0);
                boolean bodyBlow=action==Action.RUSH && age>=10 && age<=14;
                float commitment=bodyBlow?54:action==Action.CROSS?76:72;
                put(pose,left?Bone.LEFT_ARM:Bone.RIGHT_ARM,-28-commitment*hit+lookPitch*.8*hit,
                        0,left?-3:3);
                put(pose,left?Bone.RIGHT_ARM:Bone.LEFT_ARM,-28-8*hit,left?-12:12,left?16:-16);
                double twist=(left?1:-1)*(bodyBlow?44:action==Action.CROSS?38:28)*hit;
                put(pose,Bone.BODY,-7*hit,twist,0);
                put(pose,Bone.HEAD,lookPitch,-twist,0);
                put(pose,Bone.ROOT,(bodyBlow?14:action==Action.CROSS?8:4)*hit,0,0);
                put(pose,Bone.RIGHT_LEG,8*hit,0,4);put(pose,Bone.LEFT_LEG,-8*hit,0,-4);
            }
            float kick=action==Action.KICK?pulse(age,action.contact):action==Action.RUSH?pulse(age,18):0;
            if(kick>0) {
                put(pose,Bone.RIGHT_LEG,-100*kick,0,12*kick);
                put(pose,Bone.LEFT_LEG,18*kick,0,-6*kick);
                put(pose,Bone.ROOT,-12*kick,0,-7*kick);
                put(pose,Bone.LEFT_ARM,-70,12,-15);put(pose,Bone.RIGHT_ARM,-45,-10,20);
            }
        }
        if(action==Action.GRAB_DRIVE) {
            double reach=age<5?Math.min(1,age/5):age<BorosNpcGrappleRules.THROW?1:Math.max(0,1-(age-BorosNpcGrappleRules.THROW)/7);
            put(pose,Bone.ROOT,age>=5 && age<BorosNpcGrappleRules.THROW?35:8,0,0);
            put(pose,Bone.HEAD,age>=5 && age<BorosNpcGrappleRules.THROW?-25:0,0,0);
            put(pose,Bone.RIGHT_ARM,-112*reach,-8,8);
            put(pose,Bone.LEFT_ARM,-80*reach,15,-20);
            put(pose,Bone.RIGHT_FOREARM,-12*reach,0,0);put(pose,Bone.LEFT_FOREARM,-85*reach,0,0);
            put(pose,Bone.RIGHT_LEG,12,0,8);put(pose,Bone.LEFT_LEG,-15,0,-8);
            put(pose,Bone.LEFT_SHIN,25,0,0);
            float slam=age<BorosNpcGrappleRules.THROW?(float)BorosNpcGrappleRules.punchPulse(age):0;
            put(pose,Bone.BODY,12*slam,-24*slam,0);
            // Right hand maintains the hold; the free left arm repeatedly punches.
            put(pose,Bone.LEFT_ARM,55-170*slam,15,-35+27*slam);
            put(pose,Bone.LEFT_FOREARM,-125*(1-slam),0,0);
            if(age>=BorosNpcGrappleRules.THROW-3 && age<=BorosNpcGrappleRules.THROW+2) {
                float throwing=pulse(age,BorosNpcGrappleRules.THROW);
                put(pose,Bone.RIGHT_FOREARM,-75*(1-throwing),0,0);
                put(pose,Bone.ROOT,20+15*throwing,0,0);
                put(pose,Bone.RIGHT_ARM,-70-65*throwing,0,8);
                put(pose,Bone.LEFT_ARM,-45,0,-20);
            }
        }
        if(action==Action.AERIAL_KNEE) {
            float hit=pulse(age,action.contact);
            put(pose,Bone.RIGHT_LEG,-125*hit,0,5);
            put(pose,Bone.RIGHT_SHIN,145*hit,0,0);
            put(pose,Bone.LEFT_LEG,24*hit,0,-8);
            put(pose,Bone.LEFT_SHIN,25*hit,0,0);
            put(pose,Bone.ROOT,-12*hit,0,0);
            put(pose,Bone.RIGHT_ARM,-15,-15,40);put(pose,Bone.LEFT_ARM,-15,15,-40);
            put(pose,Bone.RIGHT_FOREARM,-95,0,0);put(pose,Bone.LEFT_FOREARM,-95,0,0);
        }
        if(action==Action.ENERGY_BLAST || action==Action.CHEST_BEAM) {
            float contact=BorosNpcRules.contact(action,form);
            double charge=Math.max(0,Math.min(1,age/Math.max(1,contact-1)));
            double release=age<contact?0:Math.max(0,1-(age-contact)/8.0);
            if(action==Action.CHEST_BEAM && age>=contact)
                release=age<=contact+9?1:Math.max(0,1-(age-contact-9)/6.0);
            put(pose,Bone.RIGHT_ARM,5-8*charge+15*release,-15,65+10*release);
            put(pose,Bone.RIGHT_FOREARM,-15,0,0);put(pose,Bone.LEFT_FOREARM,-15,0,0);
            put(pose,Bone.LEFT_ARM,5-8*charge+15*release,15,-65-10*release);
            put(pose,Bone.ROOT,12*charge-24*release,0,0);
            put(pose,Bone.HEAD,lookPitch-8*charge+12*release,0,0);
            put(pose,Bone.RIGHT_LEG,-12*charge,0,8);put(pose,Bone.LEFT_LEG,8*charge,0,-8);
            if(action==Action.CHEST_BEAM && age<contact) {
                // Gather inward before the sustained chest discharge opens the silhouette.
                put(pose,Bone.ROOT,22*charge,0,0);
                put(pose,Bone.HEAD,lookPitch-15*charge,0,0);
                put(pose,Bone.RIGHT_ARM,-28-20*charge,-20*charge,12+20*charge);
                put(pose,Bone.LEFT_ARM,-28-20*charge,20*charge,-12-20*charge);
                put(pose,Bone.RIGHT_FOREARM,-35-40*charge,0,0);
                put(pose,Bone.LEFT_FOREARM,-35-40*charge,0,0);
                put(pose,Bone.RIGHT_LEG,-20*charge,0,8);put(pose,Bone.LEFT_LEG,12*charge,0,-8);
                put(pose,Bone.RIGHT_SHIN,18*charge,0,0);
            }
            if(action==Action.ENERGY_BLAST && age<contact) {
                // A compressed gathering beat contrasts with the wide release, even at four-tick cadence.
                put(pose,Bone.ROOT,16*charge,0,0);
                put(pose,Bone.HEAD,lookPitch-12*charge,0,0);
                put(pose,Bone.RIGHT_ARM,-28-28*charge,-15*charge,12+16*charge);
                put(pose,Bone.LEFT_ARM,-28-28*charge,15*charge,-12-16*charge);
                put(pose,Bone.RIGHT_FOREARM,-35-40*charge,0,0);
                put(pose,Bone.LEFT_FOREARM,-35-40*charge,0,0);
            }
            if(age>contact+(action==Action.CHEST_BEAM?15:10)) {
                put(pose,Bone.ROOT,0,0,0);put(pose,Bone.RIGHT_ARM,-28,0,12);put(pose,Bone.LEFT_ARM,-28,0,-12);
            }
        }
        if(action==Action.REGENERATE || action==Action.METEORIC_BURST || action==Action.RELEASE) {
            double rise=Math.min(1,age/Math.max(1,action.contact));
            put(pose,Bone.ROOT,action==Action.REGENERATE?8:14*(1-rise),0,0);
            put(pose,Bone.RIGHT_ARM,-40,-10,20+35*rise);put(pose,Bone.LEFT_ARM,-40,10,-20-35*rise);
            put(pose,Bone.HEAD,-12*rise,0,0);
            put(pose,Bone.RIGHT_LEG,-8,0,7);put(pose,Bone.LEFT_LEG,-8,0,-7);
        }
        if(action==Action.CSRC) {
            double charge=Math.min(1,age/90);
            put(pose,Bone.ROOT,4+22*charge,0,0);
            put(pose,Bone.HEAD,lookPitch+18-45*charge,0,0);
            put(pose,Bone.RIGHT_ARM,-12-58*charge,-25,12+58*charge);
            put(pose,Bone.LEFT_ARM,-12-58*charge,25,-12-58*charge);
            put(pose,Bone.RIGHT_LEG,-8-15*charge,0,12);put(pose,Bone.LEFT_LEG,-8-15*charge,0,-12);
            if(age>=90){
                put(pose,Bone.ROOT,-14,0,0);put(pose,Bone.HEAD,lookPitch+14,0,0);
                put(pose,Bone.RIGHT_ARM,-100,-12,18);put(pose,Bone.LEFT_ARM,-100,12,-18);
            }
        }
        return Map.copyOf(pose);
    }
}
