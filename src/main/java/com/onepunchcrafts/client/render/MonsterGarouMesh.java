package com.onepunchcrafts.client.render;

import java.util.ArrayList;
import java.util.List;
import static com.onepunchcrafts.client.render.MonsterGarouGeometry.Bone;

/** Authored faceted anatomy in player-model units; shared verbatim with the orbit preview. */
public final class MonsterGarouMesh {
    public enum Material { SHELL, RIDGE, FISSURE, EYE, MEMBRANE, VOID }
    public record V(float x, float y, float z) {
        V add(V b) { return new V(x+b.x,y+b.y,z+b.z); }
        V sub(V b) { return new V(x-b.x,y-b.y,z-b.z); }
        V mul(float s) { return new V(x*s,y*s,z*s); }
        V cross(V b) { return new V(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x); }
        V unit() { float d=(float)Math.sqrt(x*x+y*y+z*z);return d<1e-7f?new V(0,1,0):mul(1/d); }
    }
    public record Vertex(V p, V normal, float material, float variation) {}
    public record Part(Bone bone, boolean forearm, List<Vertex> vertices) {}
    public record ExtraPose(float x, float y, float z, float roll, float pitch, float elbow) {}
    public static final float EXTRA_ELBOW_Y = 5.5f;
    /** Lower rib attachment; elbows fan outward and forearms stay in front of the wings. */
    public static ExtraPose extraPose(int hand, float age) {
        return extraPose(hand, age, Float.MAX_VALUE);
    }
    /** A guarded primary jab and the subsequent two hits retain independent contact beats. */
    public static ExtraPose extraPose(int hand, float age, float guardedAge) {
        float sign = hand == 0 ? 1 : -1;
        float extension = Math.max(MonsterGarouGeometry.punch(age, hand),
                hand == 0 ? Math.max(0, 1 - Math.abs(guardedAge) / 1.25f) : 0);
        return new ExtraPose(sign * 4.8f, 8, 2.2f, -sign * (55 - extension * 18),
                -12 - extension * 78, -70 * (1 - extension));
    }
    public record PrimaryPose(float roll, float pitch, float elbow) {}
    /** Upper hands guard the chest; lower hands have a distinct working lane below them. */
    public static PrimaryPose primaryPose(int stage, int hand) {
        float sign = hand == 0 ? 1 : -1;
        return stage >= 4 ? new PrimaryPose(-sign * 48, -20, -50)
                : new PrimaryPose(-sign * 8, -8, 0);
    }
    /** Normal clicks open the guarding elbow into a straight punch, then recover smoothly. */
    public static PrimaryPose attackPose(int stage, int hand, float swing, boolean attacking, boolean guarding) {
        PrimaryPose rest = guarding ? guardPose(hand) : primaryPose(stage, hand);
        float phase = Math.max(0, Math.min(1, swing));
        float extension = attacking ? (float) Math.sin(Math.PI * phase) : 0;
        float sign = hand == 0 ? 1 : -1;
        return new PrimaryPose(rest.roll() * (1 - extension) - sign * 8 * extension,
                rest.pitch() + (-95 - rest.pitch()) * extension,
                rest.elbow() * (1 - extension));
    }
    /** Upper fists cover the jaw and temples while the lower pair works below the chest. */
    public static PrimaryPose guardPose(int hand) {
        return new PrimaryPose(hand == 0 ? -20 : 20, -45, -115);
    }
    private final List<Part> parts = new ArrayList<>();
    private List<Vertex> current;
    private MonsterGarouMesh() {}
    public static List<Part> build(int stage) {
        var mesh = new MonsterGarouMesh();
        if (stage < 1) return List.of();
        mesh.arms(stage, false);
        if (stage >= 2) { mesh.torso(stage); mesh.head(stage); mesh.legs(stage); }
        if (stage >= 3) { mesh.wing(1); mesh.wing(-1); }
        if (stage >= 4) mesh.arms(stage, true);
        return List.copyOf(mesh.parts);
    }
    /** Separate two-arm Cosmic Fear anatomy; shares only mesh construction primitives. */
    public static List<Part> buildCosmic() {
        var mesh = new MonsterGarouMesh();
        mesh.cosmicBody();
        return List.copyOf(mesh.parts);
    }
    private void cosmicBody() {
        begin(Bone.BODY, false);
        bodyProfile(new V[]{v(0,-.4,0),v(0,2.6,0),v(0,5.2,0),v(0,8.5,0),v(0,12,0)},
                new double[]{4.8,6.0,5.0,3.6,4.1},new double[]{2.6,3.2,2.8,2.05,2.5},16,Material.SHELL,.8);
        for(int sign : new int[]{-1,1}) {
            plate(v(sign*2.5,2.8,-3.65),Material.SHELL,v(sign*.2,.5,-2.7),v(sign*4.3,.6,-2.6),
                    v(sign*4.8,3.1,-2.8),v(sign*2.8,5,-3),v(sign*.2,4.4,-2.9));
            seam(.2,v(sign*.25,1,-2.9),v(sign*2,1.2,-3.5),v(sign*4.25,.7,-2.95));
            seam(.16,v(sign*.3,4.6,-3.05),v(sign*2.3,5,-3.2),v(sign*4.4,3.8,-2.9));
            for(int row=0;row<3;row++) {
                double y=6+row*1.7,z=-2.9+row*.12;
                plate(v(sign*1.1,y+.5,z-.2),Material.SHELL,v(sign*.15,y,z),v(sign*2.2,y+.2,z+.1),v(sign*1.8,y+1.35,z+.1),v(sign*.2,y+1.4,z));
            }
            seam(.08,v(sign*1.3,6.4,-3),v(sign*1.8,8.2,-2.8),v(sign*1,10.8,-2.6));
            seam(.18,v(sign*.5,1.2,2.8),v(sign*3.8,2.2,3.12),v(sign*2.6,6,2.8));
        }
        begin(Bone.HEAD,false);
        bodyProfile(new V[]{v(0,-8.4,.1),v(0,-6,.1),v(0,-2.8,0),v(0,.2,-.35)},
                new double[]{3.55,4.0,3.3,1.8},new double[]{3.65,4.05,3.7,2.7},16,Material.SHELL,.8);
        // Featureless cosmic face: no eyes, teeth, or human mouth.
        for(int crest=-1;crest<=1;crest++)
            spine(new V[]{v(crest*.9,-7.7,.7),v(crest*1.1,-9.4,.8),v(crest*1.4,-11.4+Math.abs(crest)*.8,1)},
                    new double[]{.9,.6,0},Material.SHELL,6);
        for(int sign:new int[]{-1,1}) {
            begin(Bone.HEAD,false);
            spine(new V[]{v(sign*2.7,-7,0),v(sign*4.4,-10.2,.3),v(sign*7,-13.7,.8),v(sign*9.3,-17,1)},new double[]{2.3,1.8,.85,0},Material.SHELL,10);
            spine(new V[]{v(sign*3.8,-7.6,-1.6),v(sign*5.6,-11,-.7),v(sign*9.3,-17,1)},new double[]{.38,.25,0},Material.RIDGE,5);
            spine(new V[]{v(sign*3.1,-7,1.5),v(sign*6,-10,3.4),v(sign*7.2,-12,4)},new double[]{1.2,.6,0},Material.SHELL,7);
            for(int tuft=0;tuft<3;tuft++) {
                double baseX=2.2+tuft*1.15,baseY=-8.3-tuft*2.05;
                spine(new V[]{v(sign*baseX,baseY,-.6),v(sign*(baseX+.5),baseY-1.6,-.3),v(sign*(baseX+.65),baseY-3,.1)},
                        new double[]{.8,.5,0},Material.SHELL,6);
            }
            seam(.2,v(sign*3.4,-6.4,-3.2),v(sign*2.9,-2.5,-3.4),v(0,.5,-2.9));
            begin(sign>0?Bone.LEFT_ARM:Bone.RIGHT_ARM,false);
            double x=sign;
            bodyProfile(new V[]{v(x,-1.8,0),v(x,.5,0),v(x,3,0),v(x,5.5,0)},new double[]{2,2.65,2.2,1.65},new double[]{2.2,2.65,2.45,1.8},14,Material.SHELL,.85);
            spine(new V[]{v(x+sign*.8,-.8,1),v(x+sign*2.7,-3.5,2),v(x+sign*4,-5,2.6)},new double[]{1.3,.6,0},Material.SHELL,7);
            seam(.16,v(x-sign*.5,.2,-2.7),v(x+sign*.8,2.4,-2.6),v(x+sign*.4,4.5,-2));
            begin(sign>0?Bone.LEFT_ARM:Bone.RIGHT_ARM,true);
            bodyProfile(new V[]{v(x,5,0),v(x,6.5,0),v(x,9,0),v(x,10.5,0)},new double[]{1.7,2.05,1.65,1.5},new double[]{1.9,2.1,1.85,1.7},14,Material.SHELL,.85);
            seam(.16,v(x-sign*.4,5.4,-2.05),v(x+sign*.5,7.4,-2.2),v(x,9.9,-1.9));
            int cosmicHandStart = current.size();
            hand(sign,x);
            for (int i=cosmicHandStart; i<current.size(); i++) {
                Vertex vertex = current.get(i);
                current.set(i, new Vertex(vertex.p, vertex.normal, Material.SHELL.ordinal(), vertex.variation));
            }
            begin(sign>0?Bone.LEFT_LEG:Bone.RIGHT_LEG,false);
            bodyProfile(new V[]{v(0,0,0),v(0,2.5,0),v(0,5.7,0),v(0,7,0),v(0,10,0),v(0,12,0)},new double[]{2.15,2.55,1.95,2.05,1.6,1.65},new double[]{2.35,2.5,1.9,2.1,1.75,2},14,Material.SHELL,.85);
            seam(.16,v(sign*.5,.5,-2.4),v(sign*1.6,3,-2.25),v(sign*.65,5.4,-2));
            seam(.09,v(sign*.2,7.4,-2.15),v(-sign*.6,9,-1.8),v(0,11.8,-2.1));
            bodyProfile(new V[]{v(0,11,-.5),v(0,12.2,-1)},new double[]{1.65,1.75},new double[]{2.2,2.5},10,Material.SHELL,.65);
        }
    }
    private void begin(Bone bone, boolean forearm) {
        current=new ArrayList<>();parts.add(new Part(bone,forearm,current));
    }
    private static V v(double x,double y,double z) { return new V((float)x,(float)y,(float)z); }
    private void tri(V a,V b,V c,Material material) {
        V n=b.sub(a).cross(c.sub(a)).unit();
        float variation=(float)(0.5+0.5*Math.sin(a.x*1.9+a.y*.7+a.z*1.3));
        for(V p:new V[]{a,b,c}) current.add(new Vertex(p,n,material.ordinal(),variation));
    }
    private void quad(V a,V b,V c,V d,Material m) { tri(a,b,c,m);tri(a,c,d,m); }
    private void curvedQuad(V a,V b,V c,V d,V first,V second,Material m) {
        V[] points={a,b,c,a,c,d};
        V[] centers={first,second,second,first,second,first};
        for(int i=0;i<points.length;i++)current.add(new Vertex(points[i],points[i].sub(centers[i]).unit(),m.ordinal(),.5f));
    }
    /** Superelliptic profiles retain angular armor while enclosing the vanilla limb underneath. */
    private V ring(V center,double rx,double rz,double angle,double square) {
        double c=Math.cos(angle),s=Math.sin(angle);
        return center.add(v(Math.copySign(Math.pow(Math.abs(c),square),c)*rx,0,
                Math.copySign(Math.pow(Math.abs(s),square),s)*rz));
    }
    private void bodyProfile(V[] centers,double[] widths,double[] depths,int sides,Material m,double square) {
        for(int r=0;r<centers.length-1;r++) for(int i=0;i<sides;i++) {
            double a=i*Math.PI*2/sides,b=(i+1)*Math.PI*2/sides;
            curvedQuad(ring(centers[r],widths[r],depths[r],a,square),ring(centers[r+1],widths[r+1],depths[r+1],a,square),
                    ring(centers[r+1],widths[r+1],depths[r+1],b,square),ring(centers[r],widths[r],depths[r],b,square),centers[r],centers[r+1],m);
        }
        for(int i=0;i<sides;i++) {
            double a=i*Math.PI*2/sides,b=(i+1)*Math.PI*2/sides;
            tri(centers[0],ring(centers[0],widths[0],depths[0],b,square),ring(centers[0],widths[0],depths[0],a,square),m);
            int j=centers.length-1;
            tri(centers[j],ring(centers[j],widths[j],depths[j],a,square),ring(centers[j],widths[j],depths[j],b,square),m);
        }
    }
    /** Swept tapered spines, with rings perpendicular to their path rather than upright cones. */
    private void spine(V[] centers,double[] radii,Material m,int sides) {
        V[][] rings=new V[centers.length][sides];
        for(int r=0;r<centers.length;r++) {
            V axis=centers[Math.min(r+1,centers.length-1)].sub(centers[Math.max(0,r-1)]).unit();
            V side=axis.cross(Math.abs(axis.y)<.9?v(0,1,0):v(1,0,0)).unit();
            V up=axis.cross(side).unit();
            for(int i=0;i<sides;i++) {
                double t=i*Math.PI*2/sides;
                rings[r][i]=centers[r].add(side.mul((float)(Math.cos(t)*radii[r]))).add(up.mul((float)(Math.sin(t)*radii[r])));
            }
        }
        for(int r=0;r<centers.length-1;r++)for(int i=0;i<sides;i++)
            quad(rings[r][i],rings[r+1][i],rings[r+1][(i+1)%sides],rings[r][(i+1)%sides],m);
        for(int i=0;i<sides;i++)tri(centers[0],rings[0][(i+1)%sides],rings[0][i],m);
    }
    private void seam(double width,V... points) {
        for(int i=0;i<points.length-1;i++) {
            V d=points[i+1].sub(points[i]);V side=v(-d.y,d.x,0).unit().mul((float)(width*.5));
            quad(points[i].sub(side),points[i+1].sub(side),points[i+1].add(side),points[i].add(side),Material.FISSURE);
        }
    }
    private void plate(V center,Material m,V... outline) {
        for(int i=0;i<outline.length;i++)tri(center,outline[i],outline[(i+1)%outline.length],m);
    }
    private void torso(int stage) {
        begin(Bone.BODY,false);
        bodyProfile(new V[]{v(0,-.5,0),v(0,2.5,0),v(0,5.5,0),v(0,8.5,0),v(0,12.2,0)},
                new double[]{5.1,6.5,5.3,3.4,4.6},new double[]{2.9,3.5,3.2,2.2,2.8},12,Material.SHELL,.48);
        for(int sign:new int[]{-1,1}) {
            plate(v(sign*2.5,2.8,-4.0),Material.RIDGE,v(sign*.25,.4,-3.1),v(sign*4.6,.5,-2.8),
                    v(sign*5.3,3.5,-2.8),v(sign*2.7,5.6,-3.4),v(sign*.3,4.6,-3.45));
            for(int row=0;row<3;row++) {
                double y=6+row*1.6,z=-3.15+row*.1;
                plate(v(sign*1.2,y+.45,z-.25),Material.SHELL,v(sign*.25,y,z),v(sign*2.5,y+.15,z+.2),
                        v(sign*2.0,y+1.3,z+.2),v(sign*.3,y+1.45,z));
            }
            seam(.22,v(sign*.2,2.0,-4.03),v(sign*1.4,2.5,-4.06),v(sign*3.4,1.8,-3.94),v(sign*4.5,.8,-3.3));
            seam(.16,v(sign*.2,3,-4.05),v(sign*1.6,4.1,-3.94),v(sign*3.4,4.5,-3.65),v(sign*4.5,4.1,-3.4));
            seam(.07,v(sign*1.7,4.1,-3.97),v(sign*2.4,3.2,-4.0),v(sign*3.3,3.1,-3.95));
            seam(.09,v(sign*.2,6,-3.53),v(sign*1.5,6.8,-3.46),v(sign*2.7,6.9,-3.1));
            // Scapular blades and spine armor remain visible from behind.
            spine(new V[]{v(sign*3,1.5,2),v(sign*4,-.5,4),v(sign*5.2,-3.8,5)},new double[]{1.5,.9,0},Material.SHELL,6);
            seam(.1,v(sign*.3,2,3.53),v(sign*2.2,3,3.45),v(sign*3.8,1,3.1));
        }
        seam(.34,v(-.3,1.2,-4.12),v(.2,2.5,-4.22),v(-.24,3.7,-4.2),v(.12,4.5,-4.02),v(-.12,5.8,-3.66));
        seam(.19,v(.1,2.6,-4.23),v(-1.4,1.8,-4.24),v(-2.3,2,-4.15),v(-3.7,.8,-3.65));
        seam(.14,v(.1,3.7,-4.21),v(1.7,3.3,-4.17),v(2.6,3.5,-4.04),v(3.3,2.9,-3.96));
        seam(.12,v(-.1,5.7,-3.66),v(-1,6.7,-3.53),v(-.6,7.7,-3.5),v(-1.8,8.3,-3.0));
        spine(new V[]{v(0,-.2,2.5),v(0,4,3.5),v(0,10,2.8)},new double[]{.6,.45,.1},Material.RIDGE,6);
    }
    private void head(int stage) {
        begin(Bone.HEAD,false);
        bodyProfile(new V[]{v(0,-8.8,.2),v(0,-7,.2),v(0,-3,.2),v(0,.4,0)},
                new double[]{4.3,4.6,4.2,2.9},new double[]{4.5,4.8,4.6,3.3},12,Material.SHELL,.42);
        // Closed faceted mask: the center ridge projects into a pointed chin.
        plate(v(0,-5.0,-5.9),Material.RIDGE,v(0,-9.4,-4.4),v(-4.9,-6.8,-4.2),v(-3.8,-2.6,-4.5),
                v(0,.8,-4.1),v(3.8,-2.6,-4.5),v(4.9,-6.8,-4.2));
        for(int sign:new int[]{-1,1}) {
            double height=stage>=3?1.2:1;
            spine(new V[]{v(sign*2.8,-7,-.7),v(sign*3.7,-11,-.7),v(sign*5.5,-15*height,-1),v(sign*7.1,-18.5*height,-1.6)},
                    new double[]{2.5,1.9,.85,0},Material.SHELL,8);
            // White crest follows the front edge of each swept horn into the mask.
            seam(.16,v(sign*6.7,-17.5*height,-1.95),v(sign*5.1,-14.3*height,-2),
                    v(sign*3.2,-10.5,-2.5),v(sign*2.8,-8,-4.6),v(sign*.7,-5,-5.96));
            tri(v(sign*.9,-4.7,-5.84),v(sign*3.35,-5.6,-5.1),v(sign*2.8,-4.8,-5.53),Material.EYE);
            spine(new V[]{v(sign*4,-4.5,0),v(sign*5.7,-6,1.8),v(sign*7.6,-6.5,3.6)},new double[]{1.5,.7,0},Material.SHELL,6);
        }
        if(stage>=3) {
            plate(v(0,-1.7,-5.13),Material.VOID,v(-2.5,-2.7,-4.97),v(2.5,-2.7,-4.97),v(2,-.3,-4.6),v(-2,-.3,-4.6));
            for(int i=-3;i<=3;i++) {
                double x=i*.55,z=-5.18+Math.abs(i)*.035;
                tri(v(x-.19,-2.5,z),v(x+.19,-2.5,z),v(x,-1.65,z-.05),Material.RIDGE);
                tri(v(x-.17,-.6,z+.15),v(x,-1.4,z+.05),v(x+.17,-.6,z+.15),Material.RIDGE);
            }
        }
    }
    private void arms(int stage,boolean extra) {
        for(int sign:new int[]{-1,1}) {
            Bone bone=extra?(sign>0?Bone.EXTRA_LEFT:Bone.EXTRA_RIGHT):(sign>0?Bone.LEFT_ARM:Bone.RIGHT_ARM);
            double x=extra?0:sign;
            begin(bone,false);
            if(stage>=2||extra) {
                bodyProfile(new V[]{v(x,-2,0),v(x,0,0),v(x,3,0),v(x,5.5,0)},
                        extra ? new double[]{1.9,2.35,2.15,1.6} : new double[]{2.6,3.5,2.6,1.9},
                        extra ? new double[]{2,2.3,2.1,1.8} : new double[]{2.8,3,2.8,2.45},10,Material.SHELL,.45);
                for(int spike=0;spike<(extra ? 0 : 3);spike++) {
                    spine(new V[]{v(x+sign,spike-1,spike*.9),v(x+sign*(4.4+spike*.4),-3.5+spike*.7,1+spike),
                            v(x+sign*(6.5+spike*.5),-6+spike*1.1,1.5+spike*1.4)},
                            new double[]{1.8,1.1,0},spike==0?Material.RIDGE:Material.SHELL,6);
                }
                seam(.1,v(x,0,-3.05),v(x+sign*1.4,2,-2.95),v(x+sign*.6,4.2,-2.7));
            }
            begin(bone,true);
            bodyProfile(new V[]{v(x,5,0),v(x,6.8,0),v(x,9,0),v(x,10.5,0)},
                    new double[]{1.9,2.35,1.9,1.5},new double[]{2.1,2.4,2.1,1.7},10,Material.SHELL,.42);
            spine(new V[]{v(x+sign*1.7,9,1),v(x+sign*3.2,6.5,1.5),v(x+sign*4.3,2.4,1)},new double[]{1,.8,0},Material.RIDGE,6);
            seam(.09,v(x-sign*.5,5.3,-2.45),v(x+sign*.7,6.8,-2.8),v(x+sign*.1,8.1,-2.68),v(x+sign*.8,10,-2.4));
            hand(sign, x);
        }
    }
    private void hand(int sign, double x) {
            int handStart = current.size();
            // Build the complete hand before orienting its palm around the wrist.
            spine(new V[]{v(x-sign*1.6,10.4,.7),v(x-sign*2.2,11.0,1.8),
                    v(x-sign*1.6,11.8,2.6),v(x-sign*.65,11.5,2.75)},
                    new double[]{.6,.5,.32,0},Material.RIDGE,6);
            bodyProfile(new V[]{v(x,10.2,0),v(x,11.4,-.25)},new double[]{1.6,1.7},new double[]{1.8,1.8},10,Material.SHELL,.45);
            for(int digit=0;digit<4;digit++) {
                double dx=x+(digit-1.5)*.85;
                double reach=12.65+(digit==1||digit==2?.25:0);
                // Keep the knuckle attachment fixed; curl the distal joints across the
                // palm toward the torso instead of turning the entire hand over again.
                spine(new V[]{v(dx,11.05,.5),v(dx,reach,.6),v(dx,reach+.12,-.65),
                        v(dx,reach-.7,-2.05),v(dx,11.25,-2.3)},
                        new double[]{.47,.44,.36,.23,0},Material.RIDGE,6);
            }
            // Place the finger pads on the opposite side of the palm from the dorsal plate.
            // The arm pose supplies the final orientation in the character's guard.
            double angle = sign * Math.PI / 2;
            float c = (float)Math.cos(angle), sn = (float)Math.sin(angle);
            for (int i = handStart; i < current.size(); i++) {
                Vertex vertex = current.get(i);
                V p = vertex.p; V n = vertex.normal;
                float dx = p.x - (float)x;
                V position = new V((float)x + c * dx + sn * p.z, p.y, -sn * dx + c * p.z);
                V normal = new V(c * n.x + sn * n.z, n.y, -sn * n.x + c * n.z);
                current.set(i, new Vertex(position, normal, vertex.material, vertex.variation));
            }
    }
    private void legs(int stage) {
        for(int sign:new int[]{-1,1}) {
            begin(sign>0?Bone.LEFT_LEG:Bone.RIGHT_LEG,false);
            bodyProfile(new V[]{v(0,-.1,0),v(0,2,0),v(0,5.5,0),v(0,7,0),v(0,10.8,0),v(0,12,0)},
                    new double[]{2.5,2.8,2.4,2.65,2.3,2.3},new double[]{2.5,2.65,2.5,2.6,2.3,2.4},10,Material.SHELL,.42);
            plate(v(0,6.2,-3.3),Material.RIDGE,v(0,4.7,-2.65),v(-2.5,6,-2),v(0,8.3,-2.5),v(2.5,6,-2));
            spine(new V[]{v(sign*1.4,8,.3),v(sign*2.9,6.8,.5),v(sign*3.8,4.4,.8)},new double[]{.9,.7,0},Material.SHELL,6);
            seam(.1,v(-sign*.7,0,-2.6),v(sign*.5,1.7,-2.75),v(sign*1,3.2,-2.7),v(sign*.2,4.6,-2.6));
            seam(.09,v(sign*.1,7.3,-3.04),v(-sign*.6,9,-2.6),v(sign*.2,11,-2.46));
            for(int digit=0;digit<3;digit++)
                spine(new V[]{v((digit-1)*1.2,11.3,-1.2),v((digit-1)*1.3,12,-3.3),v((digit-1)*1.4,12,-4.3)},
                        new double[]{.6,.45,0},Material.RIDGE,5);
        }
    }
    private void wing(int sign) {
        begin(sign>0?Bone.LEFT_WING:Bone.RIGHT_WING,false);
        V root=v(0,0,0),elbow=v(sign*8,-6,1),tip=v(sign*20,-14,2);
        spine(new V[]{root,elbow,tip},new double[]{1.1,.8,0},Material.RIDGE,7);
        V[] fingers={tip,v(sign*17,-.5,2),v(sign*12,7,2),v(sign*6,12,1)};
        for(int i=1;i<fingers.length;i++)
            spine(new V[]{elbow,fingers[i]},new double[]{.5,0},Material.SHELL,6);
        for(int i=0;i<fingers.length-1;i++) {
            V a=fingers[i],b=fingers[i+1],notch=a.add(b).mul(.5f).add(v(-sign*2.5,-.8,1));
            tri(elbow,a,notch,Material.MEMBRANE);tri(elbow,notch,b,Material.MEMBRANE);
        }
        tri(root,elbow,fingers[3],Material.MEMBRANE);
        for(int i=0;i<current.size();i++) {
            Vertex vertex=current.get(i);
            current.set(i,new Vertex(vertex.p.mul(.82f),vertex.normal,vertex.material,vertex.variation));
        }
    }
}
